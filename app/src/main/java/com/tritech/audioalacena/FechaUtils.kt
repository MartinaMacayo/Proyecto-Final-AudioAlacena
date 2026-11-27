package com.tritech.audioalacena

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object FechaUtils {

    private data class CandidatoFecha(
        val millis: Long,
        val esVencimientoExplicito: Boolean
    )

    private val mesesAbreviados = mapOf(
        "ENE" to 0, "JAN" to 0,
        "FEB" to 1,
        "MAR" to 2,
        "ABR" to 3, "APR" to 3,
        "MAY" to 4,
        "JUN" to 5,
        "JUL" to 6,
        "AGO" to 7, "AUG" to 7,
        "SEP" to 8, "SET" to 8,
        "OCT" to 9,
        "NOV" to 10,
        "DIC" to 11, "DEC" to 11
    )

    /**
     * Analiza todo el texto crudo de ML Kit y devuelve la fecha de vencimiento en milisegundos,
     * o null si no encontró ninguna fecha válida.
     */
    fun extraerFechaDeOcr(textoOcr: String): Long? {
        val texto = textoOcr.uppercase(Locale("es", "AR"))
        val candidatos = mutableListOf<CandidatoFecha>()

        // 1. Formato completo numérico: DD/MM/YYYY, DD-MM-YY, DD.MM.YYYY (ej: 15/12/2026 o 09-05-27)
        val regexCompleta = Regex("(?<!\\d)(\\d{1,2})\\s*[/.-]\\s*(\\d{1,2})\\s*[/.-]\\s*(\\d{2,4})(?!\\d)")
        regexCompleta.findAll(texto).forEach { match ->
            val dia = match.groupValues[1].toInt()
            val mes = match.groupValues[2].toInt() - 1
            val anio = normalizarAnio(match.groupValues[3].toInt())
            crearFechaMillis(dia, mes, anio)?.let { millis ->
                candidatos.add(CandidatoFecha(millis, tienePalabraVencimiento(texto, match.range.first)))
            }
        }

        // 2. Formato con mes en letras (con o sin espacios): 09MAY27, VENC09MAY27, 15 DIC 2026
        val patronMeses = mesesAbreviados.keys.joinToString("|")
        val regexMesLetras = Regex("(\\d{1,2})\\s*[/.-]?\\s*($patronMeses)\\s*[/.-]?\\s*(\\d{2,4})(?!\\d)")
        regexMesLetras.findAll(texto).forEach { match ->
            val dia = match.groupValues[1].toInt()
            val mes = mesesAbreviados[match.groupValues[2]] ?: return@forEach
            val anio = normalizarAnio(match.groupValues[3].toInt())
            crearFechaMillis(dia, mes, anio)?.let { millis ->
                candidatos.add(CandidatoFecha(millis, tienePalabraVencimiento(texto, match.range.first)))
            }
        }

        // 3. Formato solo mes y año (4 dígitos): VTO 07/2028, V:07/2030
        // (?<![\d/.-]) evita volver a leer el "12/2026" de adentro de un "15/12/2026"
        val regexMesAnio4 = Regex("(?<![\\d/.-])(\\d{1,2})\\s*[/.-]\\s*(20\\d{2})(?!\\d)")
        regexMesAnio4.findAll(texto).forEach { match ->
            val mes = match.groupValues[1].toInt() - 1
            val anio = match.groupValues[2].toInt()
            crearFechaMillis(1, mes, anio)?.let { millis ->
                candidatos.add(CandidatoFecha(millis, tienePalabraVencimiento(texto, match.range.first)))
            }
        }

        // 4. Formato solo mes y año (2 dígitos): VTO 07/28
        val regexMesAnio2 = Regex("(?<![\\d/.-])(\\d{1,2})\\s*[/.-]\\s*(\\d{2})(?![\\d/.-])")
        regexMesAnio2.findAll(texto).forEach { match ->
            val mes = match.groupValues[1].toInt() - 1
            val anio = normalizarAnio(match.groupValues[2].toInt())
            crearFechaMillis(1, mes, anio)?.let { millis ->
                candidatos.add(CandidatoFecha(millis, tienePalabraVencimiento(texto, match.range.first)))
            }
        }

        if (candidatos.isEmpty()) return null

        // Prioridad 1: Si alguna fecha tiene VTO/VENC/V: adelante, elegimos la más lejana entre esas
        val explicitas = candidatos.filter { it.esVencimientoExplicito }
        if (explicitas.isNotEmpty()) {
            return explicitas.maxByOrNull { it.millis }?.millis
        }

        // Prioridad 2: Si no detectó etiqueta, devolvemos la fecha más lejana
        // (el vencimiento siempre es posterior a la fecha de elaboración/lote)
        return candidatos.maxByOrNull { it.millis }?.millis
    }

    /**
     * Revisa los caracteres previos en la misma línea para ver si la fecha está marcada como vencimiento.
     */
    private fun tienePalabraVencimiento(texto: String, indiceInicio: Int): Boolean {
        val inicioLinea = texto.lastIndexOf('\n', (indiceInicio - 1).coerceAtLeast(0))
        val desde = maxOf(inicioLinea + 1, indiceInicio - 20)
        val prefijo = texto.substring(desde, indiceInicio)

        val palabrasVencimiento = listOf("VTO", "VENC", "VEN", "EXP", "CAD", "VAL", "CONSUMIR", "V:", "V.")
        return palabrasVencimiento.any { prefijo.contains(it) } ||
                Regex("(^|\\s)V\\s*$").containsMatchIn(prefijo)
    }

    private fun normalizarAnio(anio: Int): Int {
        return if (anio < 100) 2000 + anio else anio
    }

    private fun crearFechaMillis(dia: Int, mes: Int, anio: Int): Long? {
        // Filtramos años ilógicos (como códigos ISO 9001 o números de lote)
        if (anio !in 2020..2040 || mes !in 0..11 || dia !in 1..31) return null

        return try {
            val calendario = Calendar.getInstance().apply {
                isLenient = false // Rechaza fechas imposibles como 31/02
                set(anio, mes, dia, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            calendario.timeInMillis
        } catch (e: Exception) {
            null
        }
    }

    fun interpretarFechaDeVoz(texto: String): Long? {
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

        // 1. Si Google devolvió formato numérico (ej: "15/12/2026" o "07/2028"), reutilizamos el parser de OCR
        extraerFechaDeOcr(texto)?.let { return it }

        // 2. Si el mes vino en palabras (ej: "15 diciembre 2026" o "julio 2028")
        val mesEncontrado = meses.entries.firstOrNull { textoLimpio.contains(it.key) }
        if (mesEncontrado != null) {
            val numeros = Regex("\\d+").findAll(textoLimpio).map { it.value.toInt() }.toList()
            val anioActual = Calendar.getInstance().get(Calendar.YEAR)
            val anio = numeros.firstOrNull { it >= 2024 } ?: anioActual
            val dia = numeros.firstOrNull { it in 1..31 } ?: 1

            return crearFechaMillis(dia, mesEncontrado.value, anio)
        }

        return null
    }

    fun formatearFecha(millis: Long): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale("es", "AR")).format(Date(millis))
    }
}