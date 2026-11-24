package com.tritech.audioalacena

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tritech.audioalacena.data.Producto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProductoAdapter(
    private var productos: List<Producto>,
    private val onProductoClick: (Producto) -> Unit
) : RecyclerView.Adapter<ProductoAdapter.ProductoViewHolder>() {

    // Relacionamos los TextViews del item_producto.xml
    class ProductoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtNombre: TextView = view.findViewById(R.id.txtItemNombre)
        val txtCantidad: TextView = view.findViewById(R.id.txtItemCantidad)
        val txtVencimiento: TextView = view.findViewById(R.id.txtItemVencimiento)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_producto, parent, false)
        return ProductoViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProductoViewHolder, position: Int) {
        val producto = productos[position]

        holder.txtNombre.text = "${producto.nombre}"
        holder.txtCantidad.text = "Cantidad: ${producto.cantidad}"

        // Formateamos la fecha si existe, sino, mostramos que está pendiente
        val vencimiento = producto.fechaVencimiento?.let {
            SimpleDateFormat("dd/MM/yyyy", Locale("es", "AR")).format(Date(it))
        } ?: "Pendiente de revisión"

        holder.txtVencimiento.text = "Vencimiento: $vencimiento"

        // Cuando tocan la tarjeta, manda el producto a la Activity
        holder.itemView.setOnClickListener {
            onProductoClick(producto)
        }
    }

    override fun getItemCount() = productos.size

    // Esta función nos va a servir para actualizar la lista cuando editemos o borremos algo
    fun actualizarLista(nuevaLista: List<Producto>) {
        productos = nuevaLista
        notifyDataSetChanged()
    }
}