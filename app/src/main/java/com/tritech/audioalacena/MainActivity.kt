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

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech

    private lateinit var contenedorPrincipal: LinearLayout
    private lateinit var txtTitulo: TextView

    private lateinit var btnEscanear: Button
    private lateinit var btnInventario: Button
    private lateinit var btnConfiguracion: Button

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
            hablar("Iniciando escaneo de producto")
        }

        btnConfiguracion.setOnClickListener {
            val intent = Intent(this, ConfiguracionActivity::class.java)
            startActivity(intent)
        }

        aplicarContraste()
    }

    override fun onInit(status: Int) {

        if (status == TextToSpeech.SUCCESS) {

            textToSpeech.language = Locale("es", "AR")

            aplicarVelocidadVoz()
        }
    }

    private fun hablar(mensaje: String) {

        textToSpeech.speak(
            mensaje,
            TextToSpeech.QUEUE_FLUSH,
            null,
            null
        )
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

        val tamanoTexto = 18f + tamanoGuardado

        txtTitulo.textSize = tamanoTexto + 8
        btnEscanear.textSize = tamanoTexto
        btnInventario.textSize = tamanoTexto
        btnConfiguracion.textSize = tamanoTexto
    }

    override fun onResume() {
        super.onResume()

        aplicarContraste()
        aplicarTamanoLetra()

        if (::textToSpeech.isInitialized) {
            aplicarVelocidadVoz()
        }
    }


    override fun onDestroy() {

        textToSpeech.stop()
        textToSpeech.shutdown()

        super.onDestroy()
    }
}