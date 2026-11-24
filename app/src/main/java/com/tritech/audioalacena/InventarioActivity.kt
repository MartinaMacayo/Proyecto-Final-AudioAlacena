
package com.tritech.audioalacena

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tritech.audioalacena.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.Color
import android.widget.LinearLayout

import com.tritech.audioalacena.data.Producto

class InventarioActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech
    private lateinit var txtListaInventario: TextView

    private lateinit var contenedorInventario: LinearLayout
    private lateinit var txtTituloInventario: TextView


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inventario)

        // Relacionamos el TextView del XML
        txtListaInventario = findViewById(R.id.txtListaInventario)

        contenedorInventario = findViewById(R.id.contenedorInventario)

        txtTituloInventario = findViewById(R.id.txtTituloInventario)

        aplicarContraste()

        // Inicializamos el sintetizador de voz
        textToSpeech = TextToSpeech(this, this)

        // Cargamos los productos de la base de datos
        cargarInventario()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech.language = Locale("es", "AR")
        }
    }

    private fun hablar(mensaje: String) {
        if (::textToSpeech.isInitialized) {
            textToSpeech.speak(
                mensaje,
                TextToSpeech.QUEUE_FLUSH,
                null,
                "inventario_audio"
            )
        }
    }

   private fun cargarInventario() {
        val db = AppDatabase.getDatabase(this)
        val dao = db.productoDao()

        lifecycleScope.launch {
            val listaProductos = dao.obtenerTodosLosProductos().first()

            //Pausa para que al volver a ingresar al inventario no se tilde el lector de pantalla
            kotlinx.coroutines.delay(300)

            if (listaProductos.isEmpty()) {
                txtListaInventario.text = "El inventario está vacío."
                hablar("El inventario está vacío.")
            } else {

                // Formateamos la lista para mostrarla en pantalla
                val textoInventario = listaProductos.joinToString(
                    separator = "\n\n"
                ) { producto ->

                    val vencimiento = producto.fechaVencimiento?.let {
                        SimpleDateFormat(
                            "dd/MM/yyyy",
                            Locale("es", "AR")
                        ).format(Date(it))
                    } ?: "Pendiente de revisión"

                    "📦 ${producto.nombre}\n" +
                            "Cantidad: ${producto.cantidad}\n" +
                            "Vencimiento: $vencimiento"
                }

                txtListaInventario.text = textoInventario

                // Formateamos un texto fluido para la lectura por voz
                val detalleAudio = listaProductos.joinToString(", ") { producto ->
                    "${producto.cantidad} unidades de ${producto.nombre}"
                }

                hablar("Tienes los siguientes productos: $detalleAudio")
            }
        }
    }

    private fun aplicarContraste() {

        val preferencias =
            getSharedPreferences("configuracion", MODE_PRIVATE)

        val contrasteActivado =
            preferencias.getBoolean("contraste", false)

        if (contrasteActivado) {

            contenedorInventario.setBackgroundColor(Color.BLACK)
            txtTituloInventario.setTextColor(Color.WHITE)
            txtListaInventario.setTextColor(Color.WHITE)

        } else {

            contenedorInventario.setBackgroundColor(Color.WHITE)
            txtTituloInventario.setTextColor(Color.BLACK)
            txtListaInventario.setTextColor(Color.BLACK)
        }
    }

    override fun onResume() {
        super.onResume()
        aplicarContraste()
    }

    override fun onDestroy() {
        if (::textToSpeech.isInitialized) {
            textToSpeech.stop()
            textToSpeech.shutdown()
        }
        super.onDestroy()
    }
}
