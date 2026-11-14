package com.tritech.audioalacena

import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import android.speech.tts.TextToSpeech
import java.util.Locale
class ConfiguracionActivity : AppCompatActivity() {

    private lateinit var seekVelocidad: SeekBar
    private lateinit var switchContraste: Switch
    private lateinit var btnGuardarConfiguracion: Button

    private lateinit var textToSpeech: TextToSpeech

    private lateinit var seekTamanoLetra: SeekBar


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_configuracion)

        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech.language = Locale("es", "AR")
            }
        }
        seekVelocidad = findViewById(R.id.seekVelocidad)
        switchContraste = findViewById(R.id.switchContraste)
        btnGuardarConfiguracion = findViewById(R.id.btnGuardarConfiguracion)
        seekTamanoLetra = findViewById(R.id.seekTamanoLetra)

        val preferencias = getSharedPreferences("configuracion", MODE_PRIVATE)

        // Recuperar valores guardados
        val velocidadGuardada = preferencias.getInt("velocidad", 10)
        val contrasteGuardado = preferencias.getBoolean("contraste", false)
        val tamanoLetraGuardado = preferencias.getInt("tamanoLetra", 10)
        seekTamanoLetra.progress = tamanoLetraGuardado


        seekVelocidad.progress = velocidadGuardada
        switchContraste.isChecked = contrasteGuardado
        btnGuardarConfiguracion.setOnClickListener {

            val velocidadSeleccionada = seekVelocidad.progress
            val contrasteSeleccionado = switchContraste.isChecked
            val tamanoLetraSeleccionado = seekTamanoLetra.progress

            preferencias.edit()
                .putInt("velocidad", velocidadSeleccionada)
                .putBoolean("contraste", contrasteSeleccionado)
                .putInt("tamanoLetra", tamanoLetraSeleccionado)
                .apply()

            Toast.makeText(
                this,
                "Configuración guardada",
                Toast.LENGTH_SHORT
            ).show()

            textToSpeech.speak(
                "Configuración guardada correctamente",
                TextToSpeech.QUEUE_FLUSH,
                null,
                null
            )
        }
    }
    override fun onDestroy() {
        textToSpeech.stop()
        textToSpeech.shutdown()
        super.onDestroy()
    }
}