package com.tritech.audioalacena

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale
import android.graphics.Color
import android.widget.LinearLayout

class ConfiguracionActivity : AppCompatActivity() {

    private var ttsListo = false

    private lateinit var seekVelocidad: SeekBar
    private lateinit var switchContraste: Switch
    private lateinit var btnGuardarConfiguracion: Button
    private lateinit var btnVolverMenu: Button

    private lateinit var seekTamanoLetra: SeekBar
    private lateinit var txtPorcentajeLetra: TextView

    private lateinit var textToSpeech: TextToSpeech

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_configuracion)

        // Inicializar TextToSpeech
        textToSpeech = TextToSpeech(this) { status ->

            if (status == TextToSpeech.SUCCESS) {

                val resultadoIdioma =
                    textToSpeech.setLanguage(Locale("es", "AR"))

                if (
                    resultadoIdioma != TextToSpeech.LANG_MISSING_DATA &&
                    resultadoIdioma != TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    ttsListo = true
                }
            }
        }

        // Relacionar controles con el XML
        seekVelocidad = findViewById(R.id.seekVelocidad)
        switchContraste = findViewById(R.id.switchContraste)
        btnGuardarConfiguracion = findViewById(R.id.btnGuardarConfiguracion)
        btnVolverMenu = findViewById(R.id.btnVolverMenu)

        seekTamanoLetra = findViewById(R.id.seekTamanoLetra)
        txtPorcentajeLetra = findViewById(R.id.txtPorcentajeLetra)

        // Preferencias guardadas
        val preferencias =
            getSharedPreferences("configuracion", MODE_PRIVATE)

        val velocidadGuardada =
            preferencias.getInt("velocidad", 10)

        val contrasteGuardado =
            preferencias.getBoolean("contraste", false)

        val tamanoLetraGuardado =
            preferencias.getInt("tamanoLetra", 10)

        // Mostrar valores guardados
        seekVelocidad.progress = velocidadGuardada
        switchContraste.isChecked = contrasteGuardado
        seekTamanoLetra.progress = tamanoLetraGuardado

        txtPorcentajeLetra.text =
            "Tamaño de letra: ${calcularPorcentaje(tamanoLetraGuardado)}%"

        // Barra de velocidad de voz
        seekVelocidad.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {
                    // No hace nada mientras se mueve
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {

                    val valor = seekBar?.progress ?: 10

                    if (ttsListo) {

                        val velocidad =
                            0.5f + (valor / 20f)

                        textToSpeech.setSpeechRate(velocidad)

                        textToSpeech.speak(
                            "Velocidad de voz ajustada",
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "velocidadVoz"
                        )
                    }
                }
            }
        )

        // Barra de tamaño de letra
        seekTamanoLetra.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {

                override fun onProgressChanged(
                    seekBar: SeekBar?,
                    progress: Int,
                    fromUser: Boolean
                ) {

                    val porcentaje =
                        calcularPorcentaje(progress)

                    txtPorcentajeLetra.text =
                        "Tamaño de letra: $porcentaje%"
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {
                }

                private fun aplicarContraste() {

                    val preferencias =
                        getSharedPreferences("configuracion", MODE_PRIVATE)

                    val contrasteActivado =
                        preferencias.getBoolean("contraste", false)

                    val contenedor =
                        findViewById<LinearLayout>(R.id.contenedorConfiguracion)

                    if (contrasteActivado) {

                        contenedor.setBackgroundColor(Color.BLACK)

                    } else {

                        contenedor.setBackgroundColor(Color.WHITE)
                    }
                }

                override fun onStopTrackingTouch(seekBar: SeekBar?) {

                    val valor =
                        seekBar?.progress ?: 10

                    val porcentaje =
                        calcularPorcentaje(valor)

                    Toast.makeText(
                        this@ConfiguracionActivity,
                        "Tamaño: $porcentaje%",
                        Toast.LENGTH_SHORT
                    ).show()

                    if (ttsListo) {
                        textToSpeech.speak(
                            "Tamaño de letra ajustado a $porcentaje por ciento",
                            TextToSpeech.QUEUE_FLUSH,
                            null,
                            "tamanoLetra"
                        )
                    }
                }
            }
        )

        switchContraste.setOnCheckedChangeListener { _, isChecked ->

            if (ttsListo) {

                val mensaje = if (isChecked) {
                    "Alto contraste activado"
                } else {
                    "Alto contraste desactivado"
                }

                textToSpeech.speak(
                    mensaje,
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "contraste"
                )
            }
        }

        // Guardar configuración
        btnGuardarConfiguracion.setOnClickListener {

            val velocidadSeleccionada =
                seekVelocidad.progress

            val contrasteSeleccionado =
                switchContraste.isChecked

            val tamanoLetraSeleccionado =
                seekTamanoLetra.progress

            preferencias.edit()
                .putInt(
                    "velocidad",
                    velocidadSeleccionada
                )
                .putBoolean(
                    "contraste",
                    contrasteSeleccionado
                )
                .putInt(
                    "tamanoLetra",
                    tamanoLetraSeleccionado
                )
                .apply()

            Toast.makeText(
                this,
                "Configuración guardada",
                Toast.LENGTH_SHORT
            ).show()

            if (ttsListo) {

                val velocidad =
                    0.5f + (velocidadSeleccionada / 20f)

                textToSpeech.setSpeechRate(velocidad)

                textToSpeech.speak(
                    "Configuración guardada correctamente",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "mensajeConfiguracion"
                )
            }
        }

        // Volver al menú principal
        btnVolverMenu.setOnClickListener {
            finish()
        }
    }

    private fun calcularPorcentaje(progress: Int): Int {
        return 100 + (progress - 10) * 5
    }

    override fun onDestroy() {
        textToSpeech.stop()
        textToSpeech.shutdown()
        super.onDestroy()
    }
}