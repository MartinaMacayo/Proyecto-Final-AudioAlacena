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
                val resultados = datos?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )

                val nombreDictado = resultados?.firstOrNull()

                if (!nombreDictado.isNullOrBlank()) {
                    confirmarNombreDictado(nombreDictado)
                } else {
                    anunciarResultado("No se pudo reconocer el nombre. Intente nuevamente.")
                }

            } else {
                anunciarResultado("No se recibió ningún nombre.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // --- PRUEBA TEMPORAL DE ROOM ---
        /*val db = AppDatabase.getDatabase(this)
        val dao = db.productoDao()

        lifecycleScope.launch {
            val productoPrueba = Producto(
                nombre = "Leche Descremada",
                fechaVencimiento = System.currentTimeMillis() + 604800000L,
                cantidad = 2,
                textoOcrCrudo = "VTO 21/11/26",
                requiereRevision = false
            )
            dao.insertarProducto(productoPrueba)

            dao.obtenerTodosLosProductos().collect { lista ->
                Log.d("PRUEBA_ROOM", "Productos guardados (${lista.size}): $lista")
            }
        }
        */
        // -------------------------------

        // Relacionamos los controles del XML
        contenedorPrincipal = findViewById(R.id.contenedorPrincipal)
        txtTitulo = findViewById(R.id.txtTitulo)

        btnEscanear = findViewById(R.id.btnEscanear)
        btnInventario = findViewById(R.id.btnInventario)
        btnConfiguracion = findViewById(R.id.btnConfiguracion)

        // Inicializamos la voz
        textToSpeech = TextToSpeech(this, this)


        btnEscanear.setOnClickListener {
            hablar("Escaneando producto. Apunte la cámara al producto y tome una foto.")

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

    private fun iniciarEdicionPorVoz() {

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "es-AR"
            )

            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Diga el nombre correcto del producto"
            )
        }

        reconocimientoVoz.launch(intent)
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
                mostrarRevisionProducto(nombreDictado)
            }
            .setNegativeButton("Volver a dictar") { _, _ ->
                if (::textToSpeech.isInitialized) {
                    textToSpeech.stop()
                }
                iniciarEdicionPorVoz()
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

    private fun mostrarRevisionProducto(nombre: String) {

        val mensaje = "Revisar producto. " +
                "Nombre del producto: $nombre. " +
                "Fecha de vencimiento: pendiente de revisión. " +
                "¿Los datos son correctos? Puede confirmar o corregir el nombre por voz."

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Revisar producto")
            .setMessage(
                "Nombre del producto: $nombre\n\n" +
                        "Fecha de vencimiento: pendiente de revisión.\n\n" +
                        "¿Los datos son correctos?"
            )
            .setPositiveButton("Confirmar") { _, _ ->

                val producto = Producto(
                    nombre = nombre,
                    fechaVencimiento = null,
                    cantidad = 1,
                    textoOcrCrudo = textoOcrEnRevision,
                    requiereRevision = true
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
            .setNegativeButton("Corregir por voz") { _, _ ->
                if (::textToSpeech.isInitialized) {
                    textToSpeech.stop()
                }
                iniciarEdicionPorVoz()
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
                    textoOcrEnRevision = textoDetectado

                    if (textoDetectado.isNotBlank()) {

                        val nombrePropuesto = textoDetectado
                            .lines()
                            .firstOrNull { it.isNotBlank() }
                            ?.trim()

                        if (!nombrePropuesto.isNullOrBlank()) {

                            val dialogo = AlertDialog.Builder(this)
                                .setTitle("Producto reconocido")
                                .setMessage(
                                    "El texto detectado es:\n\n$textoDetectado\n\n" +
                                            "¿Desea utilizarlo como nombre del producto?"
                                )
                                .setPositiveButton("Aceptar") { _, _ ->
                                    mostrarRevisionProducto(nombrePropuesto)
                                }
                                .setNegativeButton("Corregir por voz") { _, _ ->
                                    if (::textToSpeech.isInitialized) {
                                        textToSpeech.stop()
                                    }
                                    iniciarEdicionPorVoz()
                                }
                                .create()

                            dialogo.setOnShowListener {
                                anunciarResultado(
                                    "Producto reconocido. El texto detectado es: " +
                                            "$textoDetectado. ¿Desea utilizarlo como nombre del producto?"
                                )
                            }

                            dialogo.show()

                        } else {
                            anunciarResultado(
                                "No se pudo identificar el nombre del producto"
                            )
                        }

                    } else {
                        anunciarResultado("No se encontró texto en la imagen")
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