package com.espirolateros.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.createBitmap
import android.graphics.PathMeasure
import com.espirolateros.app.geometria.CENTESIMAS_FINAL
import com.espirolateros.app.geometria.CENTESIMAS_POR_FOTOGRAMA
import com.espirolateros.app.geometria.CodificadorGif
import com.espirolateros.app.geometria.Alineacion
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.Segmento
import com.espirolateros.app.geometria.FondoPng
import com.espirolateros.app.geometria.LADO_MAYOR_GIF
import com.espirolateros.app.geometria.MARGEN_GIF
import com.espirolateros.app.geometria.MapeadorPaleta
import com.espirolateros.app.geometria.TRAZO_PNG_POR_GROSOR
import com.espirolateros.app.geometria.paletaGif
import com.espirolateros.app.geometria.ajustarColoresAlFondo
import com.espirolateros.app.geometria.colocar
import com.espirolateros.app.geometria.construirTrazado
import com.espirolateros.app.geometria.limites
import com.espirolateros.app.geometria.lienzoPng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.ceil
import kotlin.math.max

// === EXPORTACIÓN A PNG Y GIF ANIMADO ===
// Compartir (hoja del sistema) o guardar en la galería, con el fondo que se
// elige cada vez. Sin cuadrícula y a tamaño fijo (ver geometria/ImagenPng.kt
// y geometria/Gif.kt).

enum class DestinoPng { COMPARTIR, GALERIA }

enum class FormatoExportacion(val extension: String, val mime: String) {
    PNG("png", "image/png"),

    /** Animación del trazado; sin fondo transparente (en GIF los bordes quedarían dentados). */
    GIF("gif", "image/gif"),
}

/**
 * Figura -> GIF animado del trazado: mismo orden de contornos y misma
 * velocidad que la animación del lienzo («Sin animación» cuenta como Normal),
 * a 20 fotogramas por segundo, con la figura terminada quieta al final.
 * Tarda unos segundos: llamar fuera del hilo principal.
 */
fun renderizarGif(figura: Figura, config: Config, fondo: FondoPng, velocidad: VelocidadTrazado): ByteArray {
    val lienzo = lienzoPng(limites(figura.segmentos), LADO_MAYOR_GIF, MARGEN_GIF)
    val segmentos = colocar(figura.segmentos, lienzo.factor, lienzo.ancho / 2.0, lienzo.alto / 2.0)
    val contornos = construirContornos(
        ajustarColoresAlFondo(construirTrazado(segmentos, config.curvas, config.radioEsquina, config.color), fondo)
    )
    val total = contornos.fold(0f) { suma, c -> suma + c.longitud }

    // Misma duración que en el lienzo: el «lápiz» avanza a velocidad constante.
    val v = if (velocidad == VelocidadTrazado.NINGUNA) VelocidadTrazado.NORMAL else velocidad
    val duracionMs = (total / lienzo.factor / v.unidadesPorSegundo * 1000).toInt().coerceIn(v.minMs, v.maxMs)
    val pasos = ceil(duracionMs / (CENTESIMAS_POR_FOTOGRAMA * 10.0)).toInt().coerceAtLeast(1)

    val colorFondo = if (fondo == FondoPng.NEGRO) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    val paleta = paletaGif(colorFondo, contornos.map { it.color.toArgb() })
    val mapeador = MapeadorPaleta(paleta)

    val bitmap = createBitmap(lienzo.ancho, lienzo.alto)
    val canvas = Canvas(bitmap)
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        // Mismo grosor relativo que en un móvil de ~410 dp de ancho.
        strokeWidth = max(1.5f, config.grosor * LADO_MAYOR_GIF / 410f)
        strokeCap = if (config.curvas) Paint.Cap.ROUND else Paint.Cap.BUTT
        strokeJoin = if (config.curvas) Paint.Join.ROUND else Paint.Join.MITER
    }
    val rutas = contornos.map { it.ruta.asAndroidPath() }
    val medidor = PathMeasure()
    val parcial = android.graphics.Path()
    val pixeles = IntArray(lienzo.ancho * lienzo.alto)
    val indices = ByteArray(pixeles.size)

    val salida = ByteArrayOutputStream()
    val gif = CodificadorGif(salida, lienzo.ancho, lienzo.alto, paleta)
    for (paso in 1..pasos) {
        // Cada fotograma se pinta entero (no encima del anterior): así los
        // bordes suavizados no se oscurecen al repasar el mismo punto.
        canvas.drawColor(colorFondo)
        val meta = total * paso / pasos
        var recorrido = 0f
        for (i in contornos.indices) {
            val c = contornos[i]
            pincel.color = c.color.toArgb()
            if (recorrido + c.longitud <= meta) {
                canvas.drawPath(rutas[i], pincel)
            } else {
                val resto = meta - recorrido
                if (resto > 0f) {
                    medidor.setPath(rutas[i], false)
                    parcial.reset()
                    medidor.getSegment(0f, resto, parcial, true)
                    canvas.drawPath(parcial, pincel)
                }
                break
            }
            recorrido += c.longitud
        }
        bitmap.getPixels(pixeles, 0, lienzo.ancho, 0, 0, lienzo.ancho, lienzo.alto)
        // Casi todo es fondo: atajo antes de buscar en la paleta.
        for (p in pixeles.indices) {
            val color = pixeles[p]
            indices[p] = if (color == colorFondo) 0 else mapeador.indice(color).toByte()
        }
        gif.agregarFotograma(indices, if (paso == pasos) CENTESIMAS_FINAL else CENTESIMAS_POR_FOTOGRAMA)
    }
    gif.terminar()
    bitmap.recycle()
    return salida.toByteArray()
}

/**
 * Figura -> Bitmap, centrada, sin cuadrícula. Se puede llamar fuera del hilo
 * principal. [relleno]: la capa de color de un dibujo de la pestaña Dibujo,
 * que se escala debajo de las líneas (tiene la misma proporción y margen).
 */
fun renderizarPng(figura: Figura, config: Config, fondo: FondoPng, relleno: Bitmap? = null): Bitmap {
    val lienzo = lienzoPng(limites(figura.segmentos))
    val segmentos = colocar(figura.segmentos, lienzo.factor, lienzo.ancho / 2.0, lienzo.alto / 2.0)

    val bitmap = createBitmap(lienzo.ancho, lienzo.alto)
    val canvas = Canvas(bitmap)
    pintarFondo(canvas, fondo)
    if (relleno != null) {
        canvas.drawBitmap(relleno, null, Rect(0, 0, lienzo.ancho, lienzo.alto), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    pintarSegmentos(canvas, segmentos, config, fondo)
    return bitmap
}

private fun pintarFondo(canvas: Canvas, fondo: FondoPng) {
    when (fondo) {
        FondoPng.BLANCO -> canvas.drawColor(android.graphics.Color.WHITE)
        FondoPng.NEGRO -> canvas.drawColor(android.graphics.Color.BLACK)
        FondoPng.TRANSPARENTE -> Unit
    }
}

// Segmentos ya colocados en píxeles, con el estilo de [config] y los colores
// ajustados al fondo. Mismas puntas y uniones que en el lienzo.
private fun pintarSegmentos(canvas: Canvas, segmentos: List<Segmento>, config: Config, fondo: FondoPng) {
    val subtrazados = ajustarColoresAlFondo(
        construirTrazado(segmentos, config.curvas, config.radioEsquina, config.color),
        fondo,
    )
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = config.grosor * TRAZO_PNG_POR_GROSOR
        strokeCap = if (config.curvas) Paint.Cap.ROUND else Paint.Cap.BUTT
        strokeJoin = if (config.curvas) Paint.Join.ROUND else Paint.Join.MITER
    }
    for (r in construirRutas(subtrazados)) {
        pincel.color = r.color.toArgb()
        canvas.drawPath(r.ruta.asAndroidPath(), pincel)
    }
}

/** Lado mayor de cada figura en el PNG de una comparación apilada (la imagen mide el doble de alto). */
private const val LADO_MAYOR_APILADA = 1536

// Franja para la etiqueta «A» / «B» encima de la figura: dentro del margen
// se montaba sobre el trazo cuando la figura llega a la esquina.
private const val BANDA_ETIQUETA = 120

/**
 * Las dos figuras de la pestaña Comparar en un PNG, sin cuadrícula y con una
 * etiqueta «A» / «B». Apiladas: cada una encajada en su mitad, una encima de
 * otra. Superpuestas: en el mismo marco y a la misma escala, con los colores
 * fijos de A y B. Se puede llamar fuera del hilo principal.
 */
fun renderizarComparacionPng(
    a: FiguraComparada,
    b: FiguraComparada,
    modo: ModoComparacion,
    alineacion: Alineacion,
    fondo: FondoPng,
): Bitmap = when (modo) {
    ModoComparacion.APILADAS -> {
        val lienzoA = lienzoPng(limites(a.figura.segmentos), LADO_MAYOR_APILADA)
        val lienzoB = lienzoPng(limites(b.figura.segmentos), LADO_MAYOR_APILADA)
        val ancho = max(lienzoA.ancho, lienzoB.ancho)
        // Cada figura con su franja de etiqueta encima.
        val inicioB = BANDA_ETIQUETA + lienzoA.alto
        val bitmap = createBitmap(ancho, inicioB + BANDA_ETIQUETA + lienzoB.alto)
        val canvas = Canvas(bitmap)
        pintarFondo(canvas, fondo)
        val segA = colocar(a.figura.segmentos, lienzoA.factor, ancho / 2.0, BANDA_ETIQUETA + lienzoA.alto / 2.0)
        val segB = colocar(b.figura.segmentos, lienzoB.factor, ancho / 2.0, inicioB + BANDA_ETIQUETA + lienzoB.alto / 2.0)
        pintarSegmentos(canvas, segA, a.config, fondo)
        pintarSegmentos(canvas, segB, b.config, fondo)
        pintarEtiqueta(canvas, "A", 0f, null, fondo)
        pintarEtiqueta(canvas, "B", inicioB.toFloat(), null, fondo)
        bitmap
    }
    ModoComparacion.SUPERPUESTAS -> {
        val capas = capasSuperpuestas(a, b, alineacion)
        val comunes = limites(capas.flatMap { it.segmentos })
        val lienzo = lienzoPng(comunes)
        val bitmap = createBitmap(lienzo.ancho, BANDA_ETIQUETA + lienzo.alto)
        val canvas = Canvas(bitmap)
        pintarFondo(canvas, fondo)
        for (capa in capas) {
            val segmentos = colocar(capa.segmentos, lienzo.factor, lienzo.ancho / 2.0, BANDA_ETIQUETA + lienzo.alto / 2.0, comunes)
            pintarSegmentos(canvas, segmentos, capa.config, fondo)
        }
        pintarEtiqueta(canvas, "A", 0f, colorDeHex(COLOR_A), fondo)
        pintarEtiqueta(canvas, "B", 0f, colorDeHex(COLOR_B), fondo, segunda = true)
        bitmap
    }
}

// Letra en la esquina superior izquierda (a [y] px del borde superior). Sin
// color propio va en gris, que se lee sobre blanco, negro y transparente.
private fun pintarEtiqueta(canvas: Canvas, texto: String, y: Float, color: Color?, fondo: FondoPng, segunda: Boolean = false) {
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 56f
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        this.color = color?.toArgb() ?: if (fondo == FondoPng.NEGRO) 0xFFBDBDBD.toInt() else 0xFF757575.toInt()
    }
    val x = 40f + if (segunda) 64f else 0f
    canvas.drawText(texto, x, y + 40f + pincel.textSize * 0.8f, pincel)
}

// Se reescribe siempre el mismo archivo de la caché (uno por formato): solo
// hace falta mientras la otra app lo lee, y así no se acumulan imágenes.
private fun escribirParaCompartir(contexto: Context, formato: FormatoExportacion, escribir: (OutputStream) -> Unit): Uri {
    val carpeta = File(contexto.cacheDir, "imagenes").apply { mkdirs() }
    val archivo = File(carpeta, "espirolatero.${formato.extension}")
    archivo.outputStream().use(escribir)
    return FileProvider.getUriForFile(contexto, "${contexto.packageName}.archivos", archivo)
}

private fun abrirHojaCompartir(contexto: Context, uri: Uri, formato: FormatoExportacion) {
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = formato.mime
        putExtra(Intent.EXTRA_STREAM, uri)
        // ClipData: algunas apps solo muestran la vista previa si va aquí.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val titulo = if (formato == FormatoExportacion.GIF) "Compartir animación" else "Compartir imagen"
    contexto.startActivity(Intent.createChooser(envio, titulo))
}

private const val CARPETA_GALERIA = "Espirolateros"

/** Necesita permiso de escritura solo antes de Android 10 (MediaStore sin RELATIVE_PATH). */
private fun necesitaPermisoGaleria(contexto: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

/** Guarda en Imágenes/Espirolateros. Devuelve false si algo falla (y no deja un archivo a medias). */
@Suppress("DEPRECATION") // DATA y getExternalStoragePublicDirectory: solo en Android 8 y 9.
private fun guardarEnGaleria(contexto: Context, formato: FormatoExportacion, escribir: (OutputStream) -> Unit): Boolean {
    val resolver = contexto.contentResolver
    val nombre = "espirolatero_${System.currentTimeMillis()}.${formato.extension}"
    val moderno = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val valores = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
        put(MediaStore.Images.Media.MIME_TYPE, formato.mime)
        if (moderno) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$CARPETA_GALERIA")
            // Oculta hasta que esté escrita del todos.
            put(MediaStore.Images.Media.IS_PENDING, 1)
        } else {
            val carpeta = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), CARPETA_GALERIA)
            carpeta.mkdirs()
            put(MediaStore.Images.Media.DATA, File(carpeta, nombre).absolutePath)
        }
    }
    val coleccion = if (moderno) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val uri = resolver.insert(coleccion, valores) ?: return false
    return try {
        val salida = resolver.openOutputStream(uri) ?: error("Sin flujo de salida")
        salida.use(escribir)
        if (moderno) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
        true
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        false
    }
}

/**
 * Qué exportar: [destino], [formato] y cómo pintarlo con el fondo elegido.
 * [pintarGif] solo hace falta si el formato es GIF.
 */
internal class PeticionPng(
    val destino: DestinoPng,
    val formato: FormatoExportacion,
    val pintarPng: (FondoPng) -> Bitmap,
    val pintarGif: ((FondoPng, VelocidadTrazado) -> ByteArray)? = null,
)

/** Lo que devuelve [rememberExportadorPng]: pide el fondo y exporta. */
class ExportadorPng internal constructor(private val pedir: (PeticionPng) -> Unit) {
    /** [relleno]: capa de color de un dibujo (pestaña Dibujo); null para una figura normal. */
    fun exportar(
        figura: Figura,
        config: Config,
        destino: DestinoPng,
        formato: FormatoExportacion = FormatoExportacion.PNG,
        relleno: Bitmap? = null,
    ) = pedir(
        PeticionPng(
            destino, formato,
            pintarPng = { fondo -> renderizarPng(figura, config, fondo, relleno) },
            pintarGif = { fondo, velocidad -> renderizarGif(figura, config, fondo, velocidad) },
        )
    )

    /** Un PNG pintado por [pintar] (p. ej. la comparación de dos figuras). */
    fun exportarPng(destino: DestinoPng, pintar: (FondoPng) -> Bitmap) =
        pedir(PeticionPng(destino, FormatoExportacion.PNG, pintar))
}

/**
 * Exportador a PNG para una pantalla. Al llamar a [ExportadorPng.exportar] se
 * muestra el diálogo de fondo; al elegir, se pinta la imagen fuera del hilo
 * principal y se comparte o se guarda. Los avisos van por el ViewModel.
 */
@Composable
fun rememberExportadorPng(vm: EspiroViewModel): ExportadorPng {
    val contexto = LocalContext.current
    val alcance = rememberCoroutineScope()
    var pendiente by remember { mutableStateOf<PeticionPng?>(null) }
    var esperandoPermiso by remember { mutableStateOf<Pair<PeticionPng, FondoPng>?>(null) }

    fun ejecutar(p: PeticionPng, fondo: FondoPng) {
        val gif = p.formato == FormatoExportacion.GIF
        // El GIF tarda unos segundos en generarse: que se sepa que está en marcha.
        if (gif) vm.mostrarMensaje("Creando la animación…", TipoMensaje.AVISO)
        val velocidad = vm.velocidad
        alcance.launch {
            val correcto = runCatching {
                // Lo que se escribe en el archivo, sea PNG o GIF.
                val escribir: (OutputStream) -> Unit = withContext(Dispatchers.Default) {
                    if (gif) {
                        val bytes = p.pintarGif!!(fondo, velocidad)
                        val escritor: (OutputStream) -> Unit = { it.write(bytes) }
                        escritor
                    } else {
                        val bitmap = p.pintarPng(fondo)
                        val escritor: (OutputStream) -> Unit = { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        escritor
                    }
                }
                when (p.destino) {
                    DestinoPng.COMPARTIR -> {
                        val uri = withContext(Dispatchers.IO) { escribirParaCompartir(contexto, p.formato, escribir) }
                        abrirHojaCompartir(contexto, uri, p.formato)
                        true
                    }
                    DestinoPng.GALERIA -> withContext(Dispatchers.IO) { guardarEnGaleria(contexto, p.formato, escribir) }
                }
            }.getOrDefault(false)
            val que = if (gif) "la animación" else "la imagen"
            when {
                p.destino == DestinoPng.GALERIA && correcto ->
                    vm.mostrarMensaje("${if (gif) "Animación guardada" else "Imagen guardada"} en Imágenes/$CARPETA_GALERIA.", TipoMensaje.EXITO)
                p.destino == DestinoPng.GALERIA ->
                    vm.mostrarMensaje("No se pudo guardar $que.", TipoMensaje.ERROR)
                !correcto -> vm.mostrarMensaje("No se pudo compartir $que.", TipoMensaje.ERROR)
            }
        }
    }

    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        val espera = esperandoPermiso
        esperandoPermiso = null
        if (espera != null) {
            if (concedido) ejecutar(espera.first, espera.second)
            else vm.mostrarMensaje("Sin permiso de almacenamiento no se puede guardar en la galería.", TipoMensaje.AVISO)
        }
    }

    pendiente?.let { p ->
        DialogoFondoPng(
            formato = p.formato,
            alCancelar = { pendiente = null },
            alElegir = { fondo ->
                pendiente = null
                if (p.destino == DestinoPng.GALERIA && necesitaPermisoGaleria(contexto)) {
                    esperandoPermiso = p to fondo
                    pedirPermiso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    ejecutar(p, fondo)
                }
            },
        )
    }

    return remember { ExportadorPng { peticion -> pendiente = peticion } }
}

@Composable
private fun DialogoFondoPng(formato: FormatoExportacion, alCancelar: () -> Unit, alElegir: (FondoPng) -> Unit) {
    // El GIF no ofrece transparente: su transparencia es de todo o nada.
    val opciones = if (formato == FormatoExportacion.GIF) FondoPng.entries - FondoPng.TRANSPARENTE else FondoPng.entries
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text(if (formato == FormatoExportacion.GIF) "Fondo de la animación" else "Fondo de la imagen") },
        text = {
            Column {
                for (fondo in opciones) {
                    ListItem(
                        headlineContent = { Text(fondo.etiqueta) },
                        leadingContent = { MuestraFondo(fondo) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { alElegir(fondo) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = alCancelar) { Text("Cancelar") } },
    )
}

// Círculo con el fondo; el transparente, como un tablero de dos tonos.
@Composable
private fun MuestraFondo(fondo: FondoPng) {
    val borde = MaterialTheme.colorScheme.outline
    val forma = CircleShape
    val modificador = Modifier.size(28.dp).clip(forma).border(1.dp, borde, forma)
    when (fondo) {
        FondoPng.BLANCO -> Box(modificador.background(Color.White))
        FondoPng.NEGRO -> Box(modificador.background(Color.Black))
        FondoPng.TRANSPARENTE -> Column(modificador) {
            val claro = Color.White
            val gris = Color(0xFFBDBDBD)
            Row {
                Box(Modifier.size(14.dp).background(claro))
                Box(Modifier.size(14.dp).background(gris))
            }
            Row {
                Box(Modifier.size(14.dp).background(gris))
                Box(Modifier.size(14.dp).background(claro))
            }
        }
    }
}
