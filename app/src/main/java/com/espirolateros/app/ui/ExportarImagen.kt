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
import com.espirolateros.app.geometria.Config
import com.espirolateros.app.geometria.Figura
import com.espirolateros.app.geometria.FondoPng
import com.espirolateros.app.geometria.TRAZO_PNG_POR_GROSOR
import com.espirolateros.app.geometria.ajustarColoresAlFondo
import com.espirolateros.app.geometria.colocar
import com.espirolateros.app.geometria.construirTrazado
import com.espirolateros.app.geometria.limites
import com.espirolateros.app.geometria.lienzoPng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// === EXPORTACIÓN A PNG ===
// Compartir (hoja del sistema) o guardar en la galería, con el fondo que se
// elige cada vez. Sin cuadrícula y a tamaño fijo (ver geometria/ImagenPng.kt).

enum class DestinoPng { COMPARTIR, GALERIA }

/** Figura -> Bitmap, centrada, sin cuadrícula. Se puede llamar fuera del hilo principal. */
fun renderizarPng(figura: Figura, config: Config, fondo: FondoPng): Bitmap {
    val lienzo = lienzoPng(limites(figura.segmentos))
    val segmentos = colocar(figura.segmentos, lienzo.factor, lienzo.ancho / 2.0, lienzo.alto / 2.0)
    val subtrazados = ajustarColoresAlFondo(
        construirTrazado(segmentos, config.curvas, config.radioEsquina, config.color),
        fondo,
    )

    val bitmap = createBitmap(lienzo.ancho, lienzo.alto)
    val canvas = Canvas(bitmap)
    when (fondo) {
        FondoPng.BLANCO -> canvas.drawColor(android.graphics.Color.WHITE)
        FondoPng.NEGRO -> canvas.drawColor(android.graphics.Color.BLACK)
        FondoPng.TRANSPARENTE -> Unit
    }
    // Mismas puntas y uniones que en el lienzo.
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
    return bitmap
}

// Se reescribe siempre el mismo archivo de la caché: solo hace falta mientras
// la otra app lo lee, y así no se acumulan imágenes.
private fun escribirParaCompartir(contexto: Context, bitmap: Bitmap): Uri {
    val carpeta = File(contexto.cacheDir, "imagenes").apply { mkdirs() }
    val archivo = File(carpeta, "espirolatero.png")
    archivo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return FileProvider.getUriForFile(contexto, "${contexto.packageName}.archivos", archivo)
}

private fun abrirHojaCompartir(contexto: Context, uri: Uri) {
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        // ClipData: algunas apps solo muestran la vista previa si va aquí.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    contexto.startActivity(Intent.createChooser(envio, "Compartir imagen"))
}

private const val CARPETA_GALERIA = "Espirolateros"

/** Necesita permiso de escritura solo antes de Android 10 (MediaStore sin RELATIVE_PATH). */
private fun necesitaPermisoGaleria(contexto: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
        ContextCompat.checkSelfPermission(contexto, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

/** Guarda en Imágenes/Espirolateros. Devuelve false si algo falla (y no deja un archivo a medias). */
@Suppress("DEPRECATION") // DATA y getExternalStoragePublicDirectory: solo en Android 8 y 9.
private fun guardarEnGaleria(contexto: Context, bitmap: Bitmap): Boolean {
    val resolver = contexto.contentResolver
    val nombre = "espirolatero_${System.currentTimeMillis()}.png"
    val moderno = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val valores = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, nombre)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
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
        salida.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (moderno) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        }
        true
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        false
    }
}

private class PeticionPng(val figura: Figura, val config: Config, val destino: DestinoPng)

/** Lo que devuelve [rememberExportadorPng]: pide el fondo y exporta. */
class ExportadorPng internal constructor(private val pedir: (Figura, Config, DestinoPng) -> Unit) {
    fun exportar(figura: Figura, config: Config, destino: DestinoPng) = pedir(figura, config, destino)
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
        alcance.launch {
            val correcto = runCatching {
                val bitmap = withContext(Dispatchers.Default) { renderizarPng(p.figura, p.config, fondo) }
                when (p.destino) {
                    DestinoPng.COMPARTIR -> {
                        val uri = withContext(Dispatchers.IO) { escribirParaCompartir(contexto, bitmap) }
                        abrirHojaCompartir(contexto, uri)
                        true
                    }
                    DestinoPng.GALERIA -> withContext(Dispatchers.IO) { guardarEnGaleria(contexto, bitmap) }
                }
            }.getOrDefault(false)
            when {
                p.destino == DestinoPng.GALERIA && correcto ->
                    vm.mostrarMensaje("Imagen guardada en Imágenes/$CARPETA_GALERIA.", TipoMensaje.EXITO)
                p.destino == DestinoPng.GALERIA ->
                    vm.mostrarMensaje("No se pudo guardar la imagen.", TipoMensaje.ERROR)
                !correcto -> vm.mostrarMensaje("No se pudo compartir la imagen.", TipoMensaje.ERROR)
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

    return remember { ExportadorPng { figura, config, destino -> pendiente = PeticionPng(figura, config, destino) } }
}

@Composable
private fun DialogoFondoPng(alCancelar: () -> Unit, alElegir: (FondoPng) -> Unit) {
    AlertDialog(
        onDismissRequest = alCancelar,
        title = { Text("Fondo de la imagen") },
        text = {
            Column {
                for (fondo in FondoPng.entries) {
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
