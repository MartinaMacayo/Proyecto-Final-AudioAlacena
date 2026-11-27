package com.tritech.audioalacena

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

//IMPORT PARA CAMARA
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager


// IMPORT PARA GOOGLE ML KIT
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

import android.app.Activity
import android.app.AlertDialog
import android.speech.RecognizerIntent
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.tritech.audioalacena.data.Producto

import androidx.lifecycle.lifecycleScope
import com.tritech.audioalacena.data.AppDatabase
import kotlinx.coroutines.launch


class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech

    private lateinit var contenedorPrincipal: LinearLayout
    private lateinit var txtTitulo: TextView

    private lateinit var btnEscanear: Button
    private lateinit var btnInventario: Button
    private lateinit var btnConfiguracion: Button

    private var fotoUri: Uri? = null
    private var productoEnRevision: Producto? = null
    private var textoOcrEnRevision: String? = null

    private var fechaDetectadaEnRevision: Long? = null
    private enum class ModoCaptura { NOMBRE, VENCIMIENTO }
    private var modoCamara = ModoCaptura.NOMBRE
    private var modoVoz = ModoCaptura.NOMBRE
    private var nombreEnRevision: String? = null

    private val solicitarPermisoCamara =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { concedido ->
            if (concedido) {
                abrirCamara()
            } else {
                hablar("Se necesita permiso para utilizar la cámara")
            }
        }

    private val tomarFoto =
        registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { guardada ->
            if (guardada) {
                fotoUri?.let { uri ->
                    reconocerTexto(uri)
                }
            } else {
                anunciarResultado("No se pudo capturar la imagen")
            }
        }

    private val reconocimientoVoz =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { resultado ->

            if (resultado.resultCode == Activity.RESULT_OK) {
                val datos = resultado.data
                val resultados = datos?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                val textoDictado = resultados?.firstOrNull()

                if (!textoDictado.isNullOrBlank()) {
                    if (modoVoz == ModoCaptura.NOMBRE) {
                        confirmarNombreDictado(textoDictado)
                    } else {
                        procesarFechaDictada(textoDictado)
                    }
                } else {
                    anunciarResultado("No se pudo reconocer lo dictado. Intente nuevamente.")
                }
            } else {
                anunciarResultado("No se recibió ningún audio.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)


        // Relacionamos los controles del XML
        contenedorPrincipal = findViewById(R.id.contenedorPrincipal)
        txtTitulo = findViewById(R.id.txtTitulo)

        btnEscanear = findViewById(R.id.btnEscanear)
        btnInventario = findViewById(R.id.btnInventario)
        btnConfiguracion = findViewById(R.id.btnConfiguracion)

        // Inicializamos la voz
        textToSpeech = TextToSpeech(this, this)


        btnEscanear.setOnClickListener {
            modoCamara = ModoCaptura.NOMBRE
            nombreEnRevision = null
            fechaDetectadaEnRevision = null
            hablar("Paso uno: nombre del producto. Apunte la cámara al frente del envase, saque la foto y luego presione OK para confirmar.")

            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                abrirCamara()
            } else {
                solicitarPermisoCamara.launch(
                    Manifest.permission.CAMERA
                )
            }
        }

        btnInventario.setOnClickListener {
            hablar("Abriendo inventario")

            // Abrimos la nueva pantalla de inventario
            val intent = Intent(this, InventarioActivity::class.java)
            startActivity(intent)
        }

        btnConfiguracion.setOnClickListener {
            hablar("Abriendo configuracion")
            val intent = Intent(this, ConfiguracionActivity::class.java)
            startActivity(intent)

        }

        aplicarContraste()
    }

    private fun abrirCamara() {
        try {
            val directorio = getExternalFilesDir(
                Environment.DIRECTORY_PICTURES
            ) ?: throw IllegalStateException()

            if (!directorio.exists()) {
                directorio.mkdirs()
            }

            val archivo = File.createTempFile(
                "producto_",
                ".jpg",
                directorio
            )

            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                archivo
            )

            fotoUri = uri
            tomarFoto.launch(uri)

        } catch (e: Exception) {
            hablar("No se pudo abrir la cámara")
        }
    }

    override fun onInit(status: Int) {

        if (status == TextToSpeech.SUCCESS) {

            textToSpeech.language = Locale("es", "AR")

            aplicarVelocidadVoz()
        }
    }

    private fun hablar(mensaje: String) {
        if (::textToSpeech.isInitialized) {
            textToSpeech.speak(
                mensaje,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "mensaje_audioalacena"
            )
        }
    }

    private fun iniciarEdicionPorVoz(mensajePrompt: String = "Dictar nombre por voz. Diga el nombre del producto") {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, mensajePrompt)
        }

        val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager

        if (!accessibilityManager.isTouchExplorationEnabled && ::textToSpeech.isInitialized) {
            hablar(mensajePrompt)

            lifecycleScope.launch {
                kotlinx.coroutines.delay(300)
                while (textToSpeech.isSpeaking) {
                    kotlinx.coroutines.delay(150)
                }
                kotlinx.coroutines.delay(250)
                reconocimientoVoz.launch(intent)
            }
        } else {
            reconocimientoVoz.launch(intent)
        }
    }


    private fun confirmarNombreDictado(nombreDictado: String) {

        val mensaje = "¿El nombre del producto es $nombreDictado?"

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Confirmar nombre")
            .setMessage(mensaje)
            .setPositiveButton("Confirmar") { _, _ ->
                if (::textToSpeech.isInitialized) {
                    textToSpeech.stop()
                }
                nombreEnRevision = nombreDictado // <-- Guarda el nombre para no perderlo
                pedirFechaVencimiento(nombreDictado) // <-- Pasa directo al Paso 2 (foto/voz de fecha)
            }
            .setNegativeButton("Volver a dictar") { _, _ ->
                if (::textToSpeech.isInitialized) {
                    textToSpeech.stop()
                }
                modoVoz = ModoCaptura.NOMBRE
                iniciarEdicionPorVoz("Volver a dictar. Diga el nombre del producto")
            }
            .create()

        dialogo.setOnShowListener {
            val accessibilityManager =
                getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager

            if (accessibilityManager.isTouchExplorationEnabled) {
                dialogo.window?.decorView?.announceForAccessibility(mensaje)
            } else {
                hablar(mensaje)
            }
        }

        dialogo.show()
    }

    private fun pedirFechaVencimiento(nombre: String) {
        val mensaje = "Paso dos: fecha de vencimiento para $nombre. " +
                "¿Desea sacar una foto de la fecha, dictarla por voz o dejarla pendiente?"

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Fecha de vencimiento")
            .setMessage("Producto: $nombre\n\n¿Cómo desea cargar la fecha de vencimiento?")
            .setPositiveButton("Sacar foto") { _, _ ->
                if (::textToSpeech.isInitialized) textToSpeech.stop()
                modoCamara = ModoCaptura.VENCIMIENTO
                hablar("Apunte de cerca a la fecha de vencimiento, saque la foto y luego presione OK para confirmar.")
                abrirCamara()
            }
            .setNegativeButton("Dictar por voz") { _, _ ->
                if (::textToSpeech.isInitialized) textToSpeech.stop()
                modoVoz = ModoCaptura.VENCIMIENTO
                iniciarEdicionPorVoz("Diga la fecha de vencimiento, por ejemplo: julio de 2028")
            }
            .setNeutralButton("Dejar pendiente") { _, _ ->
                fechaDetectadaEnRevision = null
                mostrarRevisionProducto(nombre)
            }
            .create()

        dialogo.setOnShowListener {
            val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (!accessibilityManager.isTouchExplorationEnabled) {
                hablar(mensaje)
            }
        }
        dialogo.show()
    }

    private fun procesarFechaDictada(textoDictado: String) {
        val nombre = nombreEnRevision ?: "Producto sin nombre"
        val fecha = FechaUtils.interpretarFechaDeVoz(textoDictado)

        if (fecha != null) {
            fechaDetectadaEnRevision = fecha
            mostrarRevisionProducto(nombre)
        } else {
            anunciarResultado("No entendí la fecha. Pruebe diciendo por ejemplo: 15 de diciembre de 2026.")
            pedirFechaVencimiento(nombre)
        }
    }

    private fun mostrarRevisionProducto(nombre: String) {
        nombreEnRevision = nombre
        val textoFecha = fechaDetectadaEnRevision?.let {
            FechaUtils.formatearFecha(it)
        } ?: "no detectada (pendiente de revisión)"

        val mensaje = "Revisar producto. " +
                "Nombre del producto: $nombre. " +
                "Fecha de vencimiento: $textoFecha. " +
                "¿Los datos son correctos? Puede confirmar o corregir el nombre por voz."

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Revisar producto")
            .setMessage(
                "Nombre del producto: $nombre\n\n" +
                        "Fecha de vencimiento: $textoFecha\n\n" +
                        "¿Los datos son correctos?"
            )
            .setPositiveButton("Confirmar") { _, _ ->

                val producto = Producto(
                    nombre = nombre,
                    fechaVencimiento = fechaDetectadaEnRevision,
                    cantidad = 1,
                    textoOcrCrudo = textoOcrEnRevision,
                    requiereRevision = (fechaDetectadaEnRevision == null)
                )

                lifecycleScope.launch {
                    try {
                        val db = AppDatabase.getDatabase(this@MainActivity)
                        db.productoDao().insertarProducto(producto)

                        productoEnRevision = producto

                        anunciarResultado(
                            "Producto guardado correctamente en el inventario."
                        )

                    } catch (e: Exception) {
                        anunciarResultado("No se pudo guardar el producto.")
                        Log.e("AudioAlacena", "Error al guardar producto", e)
                    }
                }
            }
            .setNegativeButton("Cambiar fecha") { _, _ ->
                if (::textToSpeech.isInitialized) textToSpeech.stop()
                pedirFechaVencimiento(nombre)
            }
            .setNeutralButton("Cancelar", null)
            .create()

        dialogo.setOnShowListener {
            val accessibilityManager =
                getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager

            if (accessibilityManager.isTouchExplorationEnabled) {
                dialogo.window?.decorView?.announceForAccessibility(mensaje)
            } else {
                hablar(mensaje)
            }
        }

        dialogo.show()
    }
    private fun reconocerTexto(uri: Uri) {
        try {
            val imagen = InputImage.fromFilePath(this, uri)

            val reconocedor = TextRecognition.getClient(
                TextRecognizerOptions.DEFAULT_OPTIONS
            )

            reconocedor.process(imagen)
                .addOnSuccessListener { resultado ->
                    val textoDetectado = resultado.text.trim()

                    if (modoCamara == ModoCaptura.NOMBRE) {
                        // --- PASO 1: SOLO BUSCAMOS EL NOMBRE ---
                        textoOcrEnRevision = textoDetectado

                        if (textoDetectado.isNotBlank()) {
                            val nombrePropuesto = resultado.textBlocks
                                .flatMap { bloque -> bloque.lines }
                                .filter { linea -> linea.text.count { letra -> letra.isLetter() } >= 3 }
                                .maxByOrNull { linea -> linea.boundingBox?.height() ?: 0 }
                                ?.text
                                ?.trim()
                                ?: textoDetectado.lines().firstOrNull { it.isNotBlank() }?.trim()

                            if (!nombrePropuesto.isNullOrBlank()) {
                                val dialogo = AlertDialog.Builder(this)
                                    .setTitle("Nombre detectado")
                                    .setMessage(
                                        "Se detectó: $nombrePropuesto\n\n¿Desea utilizarlo como nombre del producto?"
                                    )
                                    .setPositiveButton("Aceptar") { _, _ ->
                                        nombreEnRevision = nombrePropuesto
                                        pedirFechaVencimiento(nombrePropuesto)
                                    }
                                    .setNegativeButton("Dictar nombre por voz") { _, _ ->
                                        if (::textToSpeech.isInitialized) textToSpeech.stop()
                                        modoVoz = ModoCaptura.NOMBRE
                                        iniciarEdicionPorVoz("Dictar nombre por voz. Diga el nombre del producto")
                                    }
                                    .setNeutralButton("Sacar otra foto") { _, _ ->
                                        if (::textToSpeech.isInitialized) textToSpeech.stop()
                                        modoCamara = ModoCaptura.NOMBRE
                                        hablar("Volviendo a sacar foto del producto. Apunte, saque la foto y presione OK.")
                                        abrirCamara()
                                    }
                                    .create()

                                dialogo.setOnShowListener {
                                    anunciarResultado(
                                        "Nombre detectado: $nombrePropuesto. ¿Desea utilizarlo, dictar el nombre por voz o sacar otra foto?"
                                    )
                                }
                                dialogo.show()
                            } else {
                                anunciarResultado("No se pudo identificar el nombre del producto")
                            }
                        } else {
                            anunciarResultado("No se encontró texto en la imagen")
                        }

                    } else {
                        // --- PASO 2: SOLO BUSCAMOS LA FECHA DE VENCIMIENTO ---
                        val fecha = FechaUtils.extraerFechaDeOcr(textoDetectado)
                        val nombre = nombreEnRevision ?: "Producto sin nombre"

                        if (fecha != null) {
                            fechaDetectadaEnRevision = fecha
                            mostrarRevisionProducto(nombre)
                        } else {
                            // No encontró fecha: le avisamos y volvemos a ofrecer foto o voz
                            anunciarResultado("No pude detectar una fecha de vencimiento en la foto. Puede volver a intentar o dictarla por voz.")
                            pedirFechaVencimiento(nombre)
                        }
                    }
                }

                .addOnFailureListener {
                    anunciarResultado("No se pudo reconocer el texto")
                }
                .addOnCompleteListener {
                    reconocedor.close()
                }

        } catch (e: Exception) {
            anunciarResultado("No se pudo procesar la fotografía")
        }
    }



    private fun anunciarResultado(mensaje: String) {
        val accessibilityManager =
            getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager

        if (accessibilityManager.isTouchExplorationEnabled) {
            val vista = findViewById<View>(R.id.contenedorPrincipal)
            vista.announceForAccessibility(mensaje)
        } else {
            hablar(mensaje)
        }
    }

    private fun aplicarVelocidadVoz() {

        val preferencias =
            getSharedPreferences("configuracion", MODE_PRIVATE)

        val velocidadGuardada =
            preferencias.getInt("velocidad", 10)

        // Convertimos el valor de la barra a velocidad de voz
        val velocidad = 0.5f + (velocidadGuardada / 20f)

        textToSpeech.setSpeechRate(velocidad)
    }

    private fun aplicarContraste() {

        val preferencias =
            getSharedPreferences("configuracion", MODE_PRIVATE)

        val contrasteActivado =
            preferencias.getBoolean("contraste", false)

        if (contrasteActivado) {

            // Modo alto contraste
            contenedorPrincipal.setBackgroundColor(Color.BLACK)

            txtTitulo.setTextColor(Color.WHITE)

            btnEscanear.setTextColor(Color.BLACK)
            btnInventario.setTextColor(Color.BLACK)
            btnConfiguracion.setTextColor(Color.BLACK)

        } else {

            // Modo normal
            contenedorPrincipal.setBackgroundColor(Color.WHITE)

            txtTitulo.setTextColor(Color.BLACK)

            btnEscanear.setTextColor(Color.BLACK)
            btnInventario.setTextColor(Color.BLACK)
            btnConfiguracion.setTextColor(Color.BLACK)
        }
    }

    private fun aplicarTamanoLetra() {

        val preferencias =
            getSharedPreferences("configuracion", MODE_PRIVATE)

        val tamanoGuardado =
            preferencias.getInt("tamanoLetra", 10)

        val tamanoBotones = 16f + (tamanoGuardado * 0.5f)
        val tamanoTitulo = 24f + (tamanoGuardado * 0.5f)

        txtTitulo.textSize = tamanoTitulo
        btnEscanear.textSize = tamanoBotones
        btnInventario.textSize = tamanoBotones
        btnConfiguracion.textSize = tamanoBotones
    }

    override fun onResume() {
        super.onResume()

        aplicarContraste()
        aplicarTamanoLetra()

        if (::textToSpeech.isInitialized) {
            aplicarVelocidadVoz()
        }
    }

    // Para evitar intentar detener la voz si todavía no termino de inicializarse
    override fun onDestroy() {
        if (::textToSpeech.isInitialized) {
            textToSpeech.stop()
            textToSpeech.shutdown()
        }

        super.onDestroy()
    }
}