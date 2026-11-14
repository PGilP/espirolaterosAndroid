package com.espirolateros.app.datos

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Grupo
import com.espirolateros.app.geometria.Red
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

// === DIBUJOS GUARDADOS (pestaña Dibujo) ===
// Solo en el móvil, no en Supabase. Cada dibujo son dos archivos en
// filesDir/dibujos: <id>.json (la figura) y <id>.png (la capa de relleno, con
// transparencia donde no hay color). Las líneas no se guardan: se vuelven a
// generar a partir de la figura, así siguen al tema como en el editor.

@Serializable
data class GrupoGuardado(val longitudes: List<Int>, val anguloVisible: Double, val color: String)

/** Lo necesario para regenerar la figura (equivale a [Config]). */
@Serializable
data class FiguraGuardada(
    val complejo: Boolean,
    val red: String = Red.CUADRADA.name,
    val patron: List<Int> = emptyList(),
    val angulosEntrada: List<Double> = emptyList(),
    val grupos: List<GrupoGuardado> = emptyList(),
    val color: String,
    val grosor: Int,
    val curvas: Boolean,
    val radioEsquina: Double,
) {
    fun aConfig() = Config(
        complejo = complejo,
        patron = patron,
        angulosEntrada = angulosEntrada,
        grupos = grupos.map { Grupo(it.longitudes, it.anguloVisible, it.color) },
        color = color,
        grosor = grosor,
        curvas = curvas,
        radioEsquina = radioEsquina,
        red = Red.entries.firstOrNull { it.name == red } ?: Red.CUADRADA,
    )

    companion object {
        fun de(c: Config) = FiguraGuardada(
            complejo = c.complejo,
            red = c.red.name,
            patron = c.patron,
            angulosEntrada = c.angulosEntrada,
            grupos = c.grupos.map { GrupoGuardado(it.longitudes, it.anguloVisible, it.color) },
            color = c.color,
            grosor = c.grosor,
            curvas = c.curvas,
            radioEsquina = c.radioEsquina,
        )
    }
}

@Serializable
data class DibujoGuardado(
    val id: String,
    /** Milisegundos desde 1970; la lista se ordena del más reciente al más antiguo. */
    val modificado: Long,
    val figura: FiguraGuardada,
)

class AlmacenDibujos(raiz: File) {
    private val carpeta = File(raiz, "dibujos").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }

    private fun archivoDatos(id: String) = File(carpeta, "$id.json")
    private fun archivoRelleno(id: String) = File(carpeta, "$id.png")

    /** Del más reciente al más antiguo. Se saltan los que estén dañados. */
    fun listar(): List<DibujoGuardado> =
        carpeta.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { json.decodeFromString<DibujoGuardado>(f.readText()) }.getOrNull() }
            .filter { archivoRelleno(it.id).exists() }
            .sortedByDescending { it.modificado }

    /** Escribe primero en archivos temporales: un fallo a medias no estropea el dibujo anterior. */
    fun guardar(dibujo: DibujoGuardado, relleno: Bitmap) {
        val pngTemporal = File(carpeta, "${dibujo.id}.png.tmp")
        val jsonTemporal = File(carpeta, "${dibujo.id}.json.tmp")
        pngTemporal.outputStream().use { relleno.compress(Bitmap.CompressFormat.PNG, 100, it) }
        jsonTemporal.writeText(json.encodeToString(DibujoGuardado.serializer(), dibujo))
        pngTemporal.renameTo(archivoRelleno(dibujo.id).also { it.delete() })
        jsonTemporal.renameTo(archivoDatos(dibujo.id).also { it.delete() })
    }

    /** Capa de relleno a tamaño completo, mutable (para seguir coloreando). */
    fun cargarRelleno(id: String): Bitmap? = runCatching {
        BitmapFactory.decodeFile(archivoRelleno(id).path, BitmapFactory.Options().apply { inMutable = true })
    }.getOrNull()

    /** Capa de relleno reducida para las miniaturas (1/8 del tamaño). */
    fun cargarMiniatura(id: String): Bitmap? = runCatching {
        BitmapFactory.decodeFile(archivoRelleno(id).path, BitmapFactory.Options().apply { inSampleSize = 8 })
    }.getOrNull()

    fun borrar(id: String) {
        archivoDatos(id).delete()
        archivoRelleno(id).delete()
    }
}
