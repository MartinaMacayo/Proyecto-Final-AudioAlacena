package com.tritech.audioalacena

import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ConfiguracionActivity : AppCompatActivity() {

    private lateinit var seekVelocidad: SeekBar
    private lateinit var switchContraste: Switch
    private lateinit var btnGuardarConfiguracion: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_configuracion)

        seekVelocidad = findViewById(R.id.seekVelocidad)
        switchContraste = findViewById(R.id.switchContraste)
        btnGuardarConfiguracion = findViewById(R.id.btnGuardarConfiguracion)

        val preferencias = getSharedPreferences("configuracion", MODE_PRIVATE)

        // Recuperar valores guardados
        val velocidadGuardada = preferencias.getInt("velocidad", 10)
        val contrasteGuardado = preferencias.getBoolean("contraste", false)

        seekVelocidad.progress = velocidadGuardada
        switchContraste.isChecked = contrasteGuardado

        btnGuardarConfiguracion.setOnClickListener {

            val velocidadSeleccionada = seekVelocidad.progress
            val contrasteSeleccionado = switchContraste.isChecked

            preferencias.edit()
                .putInt("velocidad", velocidadSeleccionada)
                .putBoolean("contraste", contrasteSeleccionado)
                .apply()

            Toast.makeText(
                this,
                "Configuración guardada",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}