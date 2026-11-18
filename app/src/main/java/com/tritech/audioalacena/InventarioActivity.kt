package com.tritech.audioalacena

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.accessibility.AccessibilityManager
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

class InventarioActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var textToSpeech: TextToSpeech
    private lateinit var rvInventario: RecyclerView
    private lateinit var adaptador: ProductoAdapter

    // Variable para recordar qué producto estamos editando temporalmente
    private var productoAEditar: Producto? = null

    // Lanzador del micrófono (igual al de MainActivity)
    private val reconocimientoVoz = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { resultado ->
        if (resultado.resultCode == Activity.RESULT_OK) {
            val datos = resultado.data
            val resultados = datos?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val nombreDictado = resultados?.firstOrNull()

            if (!nombreDictado.isNullOrBlank() && productoAEditar != null) {
                confirmarYActualizarProducto(nombreDictado)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_inventario)

        // 1. Configuramos la lista interactiva
        rvInventario = findViewById(R.id.rvInventario)
        rvInventario.layoutManager = LinearLayoutManager(this)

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
                adaptador.actualizarLista(emptyList())
                if (LeerListaEnVozAlta)hablar("El inventario está vacío.")
            } else {
                // Le pasamos la lista al adaptador para que dibuje las tarjetas
                adaptador.actualizarLista(listaProductos)

                val detalleAudio = listaProductos.joinToString(", ") {
                    "${it.cantidad} unidades de ${it.nombre}"
                }
                if(LeerListaEnVozAlta)hablar("Tienes los siguientes productos: $detalleAudio")
            }
        }
    }

    // Menú que se abre al tocar un producto de la lista
    private fun mostrarMenuOpciones(producto: Producto) {
        val mensaje = "Opciones. ¿Desea editar el nombre por voz o eliminar el producto?"

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Opciones: ${producto.nombre}")
            .setMessage("¿Qué desea hacer con este producto?")
            .setPositiveButton("Editar por voz") { _, _ ->
                productoAEditar = producto
                iniciarEdicionPorVoz()
            }
            .setNegativeButton("Eliminar") { _, _ ->
                eliminarProducto(producto)
            }
            .setNeutralButton("Cancelar", null)
            .create()

            dialogo.setOnShowListener {
                val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
                // Si TalkBack NO está activo, lo leemos nosotros. Si está activo, Android lo lee solo.
                if (!accessibilityManager.isTouchExplorationEnabled) {
                    hablar(mensaje)
                }
            }
        dialogo.show()
    }

    private fun iniciarEdicionPorVoz() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-AR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga el nuevo nombre del producto")
        }
        reconocimientoVoz.launch(intent)
    }

    private fun confirmarYActualizarProducto(nuevoNombre: String) {
        productoAEditar?.let { productoViejo ->
            // Usamos .copy() para mantener el ID y vencimiento, pero cambiarle el nombre
            val productoActualizado = productoViejo.copy(nombre = nuevoNombre)

            lifecycleScope.launch {
                val db = AppDatabase.getDatabase(this@InventarioActivity)
                db.productoDao().actualizarProducto(productoActualizado) // Llamada al @Update

                hablar("Producto actualizado a $nuevoNombre")
                cargarInventario(false) // Refresca la lista sin leerla toda de nuevo
            }
        }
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