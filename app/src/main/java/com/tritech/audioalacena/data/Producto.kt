package com.tritech.audioalacena.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "productos")
data class Producto(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val nombre: String,
    val fechaVencimiento: Long? = null,
    val cantidad: Int = 1,
    val textoOcrCrudo: String? = null,
    val requiereRevision: Boolean = false
)