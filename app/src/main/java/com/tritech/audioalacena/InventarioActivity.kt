package com.tritech.audioalacena

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tritech.audioalacena.data.AppDatabase
import com.tritech.audioalacena.data.Producto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import android.graphics.Color
import android.widget.LinearLayout

import com.tritech.audioalacena.data.Producto

class InventarioActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech
    private lateinit var rvInventario: RecyclerView

    private lateinit var txtCantidadTotal: TextView
    private lateinit var adaptador: ProductoAdapter

    // Variable para recordar qué producto estamos editando temporalmente
    private var productoAEditar: Producto? = null

    private enum class CampoAEditar { NOMBRE, CANTIDAD, FECHA }
    private var campoActual: CampoAEditar? = null

    // Lanzador del micrófono (igual al de MainActivity)
    private val reconocimientoVoz = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { resultado ->
        if (resultado.resultCode == Activity.RESULT_OK) {
            val datos = resultado.data
            val resultados = datos?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val textoDictado = resultados?.firstOrNull()

            if (!textoDictado.isNullOrBlank() && productoAEditar != null) {
                procesarDictado(textoDictado)
            }
        }
    }

    private lateinit var contenedorInventario: LinearLayout
    private lateinit var txtTituloInventario: TextView


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inventario)

        // 1. Configuramos la lista interactiva
        txtCantidadTotal = findViewById(R.id.txtCantidadTotal)
        rvInventario = findViewById(R.id.rvInventario)
        rvInventario.layoutManager = LinearLayoutManager(this)

        contenedorInventario = findViewById(R.id.contenedorInventario)

        txtTituloInventario = findViewById(R.id.txtTituloInventario)

        aplicarContraste()

        // Inicializamos el sintetizador de voz
        // 2. Inicializamos el adaptador y definimos qué pasa al tocar un producto
        adaptador = ProductoAdapter(emptyList()) { productoSeleccionado ->
            mostrarMenuOpciones(productoSeleccionado)
        }
        rvInventario.adapter = adaptador

        // 3. Inicializamos la voz
        textToSpeech = TextToSpeech(this, this)

        cargarInventario()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech.language = Locale("es", "AR")
        }
    }

    private fun hablar(mensaje: String, limpiarFila: Boolean = true) {
        // Validación de accesibilidad para no pisar el audio de TalkBack
        val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        if (accessibilityManager.isTouchExplorationEnabled) {
            rvInventario.announceForAccessibility(mensaje)
        } else {
            if (::textToSpeech.isInitialized) {
                // Si limpiarFila es true, pisa el audio (FLUSH). Si es false, lo pone en la fila (ADD).
                val modo = if (limpiarFila) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                textToSpeech.speak(mensaje, modo, null, "inventario_audio")
            }
        }
    }

    private fun cargarInventario(LeerListaEnVozAlta: Boolean = true) {
        val db = AppDatabase.getDatabase(this)

        lifecycleScope.launch {
            val listaProductos = db.productoDao().obtenerTodosLosProductos().first()

            // Pausa para que al volver a ingresar al inventario no se tilde el lector
            kotlinx.coroutines.delay(300)

            if (listaProductos.isEmpty()) {
                txtCantidadTotal.text = "Total de productos: 0"
                adaptador.actualizarLista(emptyList())
                if (LeerListaEnVozAlta)hablar("El inventario está vacío.")
            } else {
                // Le pasamos la lista al adaptador para que dibuje las tarjetas

                adaptador.actualizarLista(listaProductos)
                val total = listaProductos.size
                val palabra = if(total == 1) "producto" else "productos"
                txtCantidadTotal.text = "Total: $total $palabra"

                val detalleAudio = listaProductos.joinToString(", ") {
                    "${it.cantidad} unidades de ${it.nombre}"
                }
                if(LeerListaEnVozAlta){
                    hablar("Tienes $total $palabra en tu inventario: $detalleAudio")
                }
            }
        }
    }

    // Menú que se abre al tocar un producto de la lista
    private fun mostrarMenuOpciones(producto: Producto) {
        val opciones = arrayOf(
            "Editar nombre por voz",
            "Editar cantidad por voz",
            "Editar fecha de vencimiento por voz",
            "Eliminar producto"
        )

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Opciones: ${producto.nombre}")
            .setItems(opciones) { _, indice ->
                productoAEditar = producto
                when (indice) {
                    0 -> {
                        campoActual = CampoAEditar.NOMBRE
                        iniciarEdicionPorVoz("Editar nombre. Diga el nuevo nombre del producto")
                    }
                    1 -> {
                        campoActual = CampoAEditar.CANTIDAD
                        iniciarEdicionPorVoz("Editar cantidad. Diga la nueva cantidad")
                    }
                    2 -> {
                        campoActual = CampoAEditar.FECHA
                        iniciarEdicionPorVoz("Diga la fecha de vencimiento, por ejemplo: 15 de diciembre de 2026")
                    }
                    3 -> eliminarProducto(producto)
                }
            }
            .setNegativeButton("Cancelar", null)
            .create()

        dialogo.setOnShowListener {
            val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
            if (!accessibilityManager.isTouchExplorationEnabled) {
                hablar("Opciones para ${producto.nombre}. Elija editar nombre, cantidad, fecha de vencimiento o eliminar.")
            }
        }
        dialogo.show()
    }

    private fun iniciarEdicionPorVoz(mensajePrompt: String) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, mensajePrompt)
        }

        val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager

        if (!accessibilityManager.isTouchExplorationEnabled && ::textToSpeech.isInitialized) {
            // 1. Corta cualquier audio anterior (QUEUE_FLUSH) y anuncia la opción elegida
            hablar(mensajePrompt)

            // 2. Espera a que termine de hablar antes de abrir el micrófono
            lifecycleScope.launch {
                kotlinx.coroutines.delay(300) // Pequeño margen para que el TTS arranque a hablar
                while (textToSpeech.isSpeaking) {
                    kotlinx.coroutines.delay(150) // Revisa cada 150ms si sigue hablando
                }
                kotlinx.coroutines.delay(250) // Pausa breve de silencio antes del "bip" de Google
                reconocimientoVoz.launch(intent)
            }
        } else {
            // Con TalkBack activado lo lanzamos directo
            reconocimientoVoz.launch(intent)
        }
    }

    private fun procesarDictado(textoDictado: String) {
        val productoViejo = productoAEditar ?: return

        when (campoActual) {
            CampoAEditar.NOMBRE -> {
                val actualizado = productoViejo.copy(nombre = textoDictado)
                guardarCambios(actualizado, "Nombre actualizado a $textoDictado")
            }

            CampoAEditar.CANTIDAD -> {
                val nuevaCantidad = interpretarCantidad(textoDictado)
                if (nuevaCantidad != null && nuevaCantidad > 0) {
                    val actualizado = productoViejo.copy(cantidad = nuevaCantidad)
                    guardarCambios(actualizado, "Cantidad actualizada a $nuevaCantidad")
                } else {
                    hablar("No entendí la cantidad. Por favor, diga un número válido.")
                }
            }

            CampoAEditar.FECHA -> {
                val nuevaFecha = interpretarFecha(textoDictado)
                if (nuevaFecha != null) {
                    val fechaFormateada = SimpleDateFormat("dd/MM/yyyy", Locale("es", "AR")).format(Date(nuevaFecha))
                    val actualizado = productoViejo.copy(
                        fechaVencimiento = nuevaFecha,
                        requiereRevision = false
                    )
                    guardarCambios(actualizado, "Fecha de vencimiento actualizada al $fechaFormateada")
                } else {
                    hablar("No entendí la fecha. Pruebe diciendo por ejemplo: 15 de diciembre de 2026.")
                }
            }

            null -> {}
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
    private fun guardarCambios(productoActualizado: Producto, mensajeConfirmacion: String) {
        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(this@InventarioActivity)
            db.productoDao().actualizarProducto(productoActualizado)

            hablar(mensajeConfirmacion)
            cargarInventario(false)
        }
    }

    private fun interpretarCantidad(texto: String): Int? {
        val textoLimpio = texto.lowercase(Locale("es", "AR")).trim()

        // 1. Si Google devolvió dígitos (ej: "3" o "3 unidades"), extraemos el número
        val digito = Regex("\\d+").find(textoLimpio)?.value?.toIntOrNull()
        if (digito != null) return digito

        // 2. Por si Google devolvió el número escrito en letras
        val letras = mapOf(
            "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4,
            "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10
        )
        return letras.entries.firstOrNull { textoLimpio.contains(it.key) }?.value
    }

    private fun interpretarFecha(texto: String): Long? {
        val textoLimpio = texto.lowercase(Locale("es", "AR"))
            .replace("del ", "")
            .replace("de ", "")
            .trim()

        val meses = mapOf(
            "enero" to 0, "febrero" to 1, "marzo" to 2, "abril" to 3,
            "mayo" to 4, "junio" to 5, "julio" to 6, "agosto" to 7,
            "septiembre" to 8, "setiembre" to 8, "octubre" to 9,
            "noviembre" to 10, "diciembre" to 11
        )

        val calendario = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Caso 1: Formato numérico (ej: "15/12/2026" o "15-12-26")
        val regexNumerico = Regex("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})")
        regexNumerico.find(textoLimpio)?.let { match ->
            val dia = match.groupValues[1].toInt()
            val mes = match.groupValues[2].toInt() - 1
            var anio = match.groupValues[3].toInt()
            if (anio < 100) anio += 2000

            if (dia in 1..31 && mes in 0..11) {
                calendario.set(anio, mes, dia)
                return calendario.timeInMillis
            }
        }

        // Caso 2: Mes dictado en palabras (ej: "15 diciembre 2026" o "julio 2028")
        val mesEncontrado = meses.entries.firstOrNull { textoLimpio.contains(it.key) }
        if (mesEncontrado != null) {
            val numeros = Regex("\\d+").findAll(textoLimpio).map { it.value.toInt() }.toList()
            val anio = numeros.firstOrNull { it >= 2024 } ?: calendario.get(Calendar.YEAR)
            val dia = numeros.firstOrNull { it in 1..31 } ?: 1

            calendario.set(anio, mesEncontrado.value, dia)
            return calendario.timeInMillis
        }

        return null
    }

    private fun eliminarProducto(producto: Producto) {
        lifecycleScope.launch {
            val db = AppDatabase.getDatabase(this@InventarioActivity)
            db.productoDao().eliminarProducto(producto) // Llamada al @Delete

            hablar("Producto eliminado")
            cargarInventario(false) // Refresca la lista sin leerla toda de nuevo
        }
    }

    override fun onDestroy() {
        if (::textToSpeech.isInitialized) {
            textToSpeech.stop()
            textToSpeech.shutdown()
        }
        super.onDestroy()
    }
}