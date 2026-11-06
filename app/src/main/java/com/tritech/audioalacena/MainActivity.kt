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

// IMPORT PARA EDITAR TEXTO RECONOCIDO
import android.app.AlertDialog
import android.widget.EditText

// IMPORT PARA RECONOCIMIENTO DE VOZ
import android.app.Activity
import android.speech.RecognizerIntent

import android.speech.tts.UtteranceProgressListener



class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech

    private lateinit var contenedorPrincipal: LinearLayout
    private lateinit var txtTitulo: TextView

    private lateinit var btnEscanear: Button
    private lateinit var btnInventario: Button
    private lateinit var btnConfiguracion: Button

    private var fotoUri: Uri? = null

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
                textToSpeech.speak(
                    "Foto tomada.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "foto_tomada"
                )

                textToSpeech.setOnUtteranceProgressListener(
                    object : UtteranceProgressListener() {

                        override fun onStart(utteranceId: String?) {}

                        override fun onDone(utteranceId: String?) {
                            if (utteranceId == "foto_tomada") {
                                runOnUiThread {
                                    fotoUri?.let { uri ->
                                        reconocerTexto(uri)
                                    }
                                }
                            }
                        }

                        override fun onError(utteranceId: String?) {}
                    }
                )

            } else {
                hablar("No se pudo sacar la foto.")
            }
        }


    private val reconocimientoVoz =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { resultado ->

            if (resultado.resultCode == Activity.RESULT_OK) {

                val opciones = resultado.data?.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS
                )

                val nombreDictado = opciones?.firstOrNull()?.trim()

                if (!nombreDictado.isNullOrBlank()) {
                    confirmarNombreDictado(nombreDictado)
                } else {
                    hablar(
                        "No pude reconocer el nombre. " +
                                "Podés intentarlo nuevamente."
                    )
                }

            } else {
                hablar("No se recibió ningún nombre. Podés intentarlo nuevamente.")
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


        btnConfiguracion.setOnClickListener {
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






    private fun reconocerTexto(uri: Uri) {
        try {
            val imagen = InputImage.fromFilePath(this, uri)

            val reconocedor = TextRecognition.getClient(
                TextRecognizerOptions.DEFAULT_OPTIONS
            )

            reconocedor.process(imagen)
                .addOnSuccessListener { resultado ->

                    val textoDetectado = resultado.text.trim()

                    if (textoDetectado.isNotBlank()) {

                        val nombrePropuesto = textoDetectado

                        val dialogo = AlertDialog.Builder(this)
                            .setTitle("Producto reconocido")
                            .setMessage(
                                "El nombre detectado es: $nombrePropuesto. " +
                                        "¿Querés confirmar el nombre o editarlo por voz?"
                            )
                            .setPositiveButton("Confirmar nombre") { _, _ ->

                                anunciarResultado(
                                    "Nombre confirmado: $nombrePropuesto"
                                )
                            }
                            .setNegativeButton("Editar por voz") { _, _ ->
                                textToSpeech.stop()
                                iniciarEdicionPorVoz()
                            }
                            .create()

                        dialogo.setOnShowListener {
                            hablar(
                                "Producto reconocido. " +
                                        "El nombre detectado es: $nombrePropuesto. " +
                                        "Para aceptar, elegí confirmar nombre. " +
                                        "Para corregirlo, elegí editar por voz."
                            )
                        }

                        dialogo.show()

                    } else {

                        anunciarResultado(
                            "No se encontró texto en la imagen. " +
                                    "Podés intentar sacar otra fotografía."
                        )
                    }
                }
                .addOnFailureListener {

                    anunciarResultado(
                        "No se pudo reconocer el texto. " +
                                "Intentá nuevamente."
                    )
                }
                .addOnCompleteListener {
                    reconocedor.close()
                }

        } catch (e: Exception) {

            anunciarResultado(
                "No se pudo procesar la fotografía"
            )
        }
    }



    private fun iniciarEdicionPorVoz() {

        //hablar("Decime cómo querés guardar el nombre del producto.")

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
                "Decí el nombre del producto"
            )

            putExtra(
                RecognizerIntent.EXTRA_MAX_RESULTS,
                1
            )
        }

        try {
            reconocimientoVoz.launch(intent)
        } catch (e: Exception) {
            hablar("No se pudo iniciar el reconocimiento de voz.")
        }
    }



    private fun confirmarNombreDictado(nombre: String) {

        AlertDialog.Builder(this)
            .setTitle("Confirmar nombre")
            .setMessage(
                "El nombre reconocido es: $nombre. " +
                        "¿Querés utilizar este nombre?"
            )
            .setPositiveButton("Confirmar") { _, _ ->

                hablar("Nombre confirmado: $nombre")
            }
            .setNegativeButton("Editar nuevamente") { _, _ ->

                iniciarEdicionPorVoz()
            }
            .show()

        hablar(
            "Escuché: $nombre. " +
                    "¿Querés confirmar este nombre o editarlo nuevamente?"
        )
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
        }
    }

    override fun onResume() {
        super.onResume()

        aplicarContraste()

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