package com.espirolateros.app.geometria

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

// === GEOMETRÍA ===
// Port directo de js/geometria.js de la versión web. Funciones puras: sin
// Android, lienzo ni píxeles. Coordenadas en "unidades": un paso mide 1.

const val RUMBO_INICIAL = 90.0      // grados; 90 = hacia abajo en coordenadas de pantalla
const val MAX_REPETICIONES = 10000  // límite de seguridad
const val MAX_SEGMENTOS = 5000      // límite de seguridad
private const val PRECISION = 1e9   // redondeo para evitar errores de coma flotante
private const val TOLERANCIA = 1e-6 // margen para comparar posiciones y ángulos

data class Punto(val x: Double, val y: Double)

/** Paso unitario; `color` solo viene relleno en patrón complejo. */
data class Segmento(val x1: Double, val y1: Double, val x2: Double, val y2: Double, val color: String? = null)

data class Figura(val segmentos: List<Segmento>, val repeticiones: Int, val cerrada: Boolean)

data class Limites(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double)

sealed interface Comando {
    val de: Punto
    val a: Punto
    val color: String
}

data class Linea(override val de: Punto, override val a: Punto, override val color: String) : Comando

data class Curva(override val de: Punto, val control: Punto, override val a: Punto, override val color: String) : Comando

// roundToLong, no roundToInt: v·1e9 no cabe en un Int en cuanto |v| > 2,1.
private fun redondear(v: Double): Double = (v * PRECISION).roundToLong() / PRECISION

private fun normalizarAngulo(grados: Double): Double = ((grados % 360) + 360) % 360

private fun mismoAngulo(a: Double, b: Double): Boolean {
    val d = abs(normalizarAngulo(a) - normalizarAngulo(b))
    return d < TOLERANCIA || 360 - d < TOLERANCIA
}

// Vector de un paso para un rumbo dado: se ajusta al octante más cercano
// (45°) para moverse siempre una casilla entera, también en diagonal.
private fun direccion(rumbo: Double): Punto {
    val octante = (normalizarAngulo(rumbo) / 45).roundToInt() % 8
    val rad = octante * 45 * Math.PI / 180
    return Punto(cos(rad).roundToInt().toDouble(), sin(rad).roundToInt().toDouble())
}

private val RAIZ3_MEDIOS = sqrt(3.0) / 2

/**
 * Red sobre la que se mueve la tortuga. La tortuga trabaja siempre en
 * coordenadas ENTERAS de la red (así la detección de duplicados y de cierre es
 * exacta) y solo al emitir cada segmento se pasa a coordenadas cartesianas.
 */
enum class Red(val angulosPermitidos: List<Double>) {
    /** Cuadrícula cuadrada: pasos en 8 direcciones (también en diagonal). */
    CUADRADA(listOf(45.0, 90.0, 135.0,225.0,270.0,315.0)) {
        override fun paso(rumbo: Double): Punto = direccion(rumbo)
        override fun aCartesiano(a: Double, b: Double): Punto = Punto(a, b)
    },

    /**
     * Red triangular (isométrica): pasos en 6 direcciones separadas 60°. Base
     * v0 = rumbo 90° (el inicial) = (0, 1) y v1 = rumbo 150° = (-√3/2, 1/2).
     */
    TRIANGULAR(listOf(60.0, 120.0)) {
        private val pasos = listOf(Punto(1.0, 0.0), Punto(0.0, 1.0), Punto(-1.0, 1.0), Punto(-1.0, 0.0), Punto(0.0, -1.0), Punto(1.0, -1.0))

        override fun paso(rumbo: Double): Punto {
            val k = Math.floorMod(((normalizarAngulo(rumbo) - RUMBO_INICIAL) / 60).roundToInt(), 6)
            return pasos[k]
        }

        override fun aCartesiano(a: Double, b: Double): Punto = Punto(-b * RAIZ3_MEDIOS, a + b / 2)
    };

    /** Paso unitario, en coordenadas de la red, para un rumbo dado. */
    abstract fun paso(rumbo: Double): Punto

    abstract fun aCartesiano(a: Double, b: Double): Punto
}

// Clave única de un segmento, independiente del sentido en que se recorra.
// La tortuga sale de (0,0) y cada paso mueve una casilla entera (también en
// diagonal), así que sus coordenadas son siempre enteras: el segmento se
// identifica por su extremo "menor" y su dirección, empaquetados en un Long.
// Mucho más barato que una clave de texto, y «Aleatorio» llega a generar
// cientos de figuras de miles de segmentos seguidas.
// Tiene que ser Long: el empaquetado usa 64 bits (shl 33 en un Int no funciona).
private fun claveSegmento(x1: Double, y1: Double, x2: Double, y2: Double): Long {
    var ax = x1.roundToLong()
    var ay = y1.roundToLong()
    var bx = x2.roundToLong()
    var by = y2.roundToLong()
    if (ax > bx || (ax == bx && ay > by)) {
        ax = bx.also { bx = ax }
        ay = by.also { by = ay }
    }
    // Tras ordenar: dx en {0, 1} y dy en {-1, 0, 1} -> 6 direcciones (3 bits).
    val direccion = (bx - ax) * 3 + (by - ay + 1)
    return ((ax and 0x3FFFFFFFL) shl 33) or ((ay and 0x3FFFFFFFL) shl 3) or direccion
}

// x, y: coordenadas de la red (enteras); los segmentos se emiten en cartesianas.
private class Tortuga(val red: Red, var x: Double = 0.0, var y: Double = 0.0, var rumbo: Double = RUMBO_INICIAL) {
    // La figura está cerrada si la tortuga vuelve al origen con el rumbo inicial.
    fun haVueltoAlInicio(): Boolean =
        abs(x) < TOLERANCIA && abs(y) < TOLERANCIA && mismoAngulo(rumbo, RUMBO_INICIAL)

    // Cada paso unitario se guarda aparte: así los solapamientos parciales
    // también cuentan como duplicados.
    fun avanzar(longitud: Int, color: String?, vistos: MutableSet<Long>, segmentos: MutableList<Segmento>) {
        val d = red.paso(rumbo)
        repeat(longitud) {
            val x2 = redondear(x + d.x)
            val y2 = redondear(y + d.y)
            if (vistos.add(claveSegmento(x, y, x2, y2))) {
                val p1 = red.aCartesiano(x, y)
                val p2 = red.aCartesiano(x2, y2)
                segmentos.add(Segmento(p1.x, p1.y, p2.x, p2.y, color))
            }
            x = x2
            y = y2
        }
    }
}

/**
 * Genera un espirolateral. [patron]: longitud de cada tramo (p. ej. [1,1,2]).
 * [angulos]: giro tras cada tramo; con varios, cada repetición usa el
 * siguiente de forma cíclica, y el giro que prepara un tramo ya usa el ángulo
 * de la repetición a la que pertenece, no el de la anterior.
 */
fun generarEspirolateral(patron: List<Int>, angulos: List<Double>, red: Red = Red.CUADRADA): Figura {
    val segmentos = mutableListOf<Segmento>()
    if (patron.isEmpty() || angulos.isEmpty()) return Figura(segmentos, 0, false)

    val tortuga = Tortuga(red)
    val vistos = HashSet<Long>()
    var repeticiones = 0
    var tramosCompletados = 0

    while (repeticiones < MAX_REPETICIONES && segmentos.size < MAX_SEGMENTOS) {
        for (longitud in patron) {
            tortuga.avanzar(longitud, null, vistos, segmentos)
            tramosCompletados++
            val repeticionSiguiente = tramosCompletados / patron.size
            val giro = angulos[repeticionSiguiente % angulos.size]
            tortuga.rumbo = normalizarAngulo(tortuga.rumbo + giro)
        }

        repeticiones++

        // Pasar por el origen con el rumbo inicial a mitad de un ciclo de
        // ángulos no cuenta como cierre hasta haber usado cada ángulo al menos
        // una vez (repeticiones múltiplo de angulos.size).
        if (repeticiones % angulos.size == 0 && tortuga.haVueltoAlInicio()) {
            return Figura(segmentos, repeticiones, true)
        }
    }

    return Figura(segmentos, repeticiones, false)
}

/**
 * Patrón complejo: cada grupo lleva su propio ángulo (y color) pegado a sus
 * tramos. El giro tras un tramo usa el ángulo del grupo al que pertenece el
 * SIGUIENTE tramo. Un segmento ya "visto" conserva el color de la primera vez.
 */
fun generarPatronComplejo(grupos: List<Grupo>, red: Red = Red.CUADRADA): Figura {
    class Tramo(val longitud: Int, val angulo: Double, val color: String)

    val tramos = grupos.flatMap { g -> g.longitudes.map { Tramo(it, g.angulo, g.color) } }
    val segmentos = mutableListOf<Segmento>()
    if (tramos.isEmpty()) return Figura(segmentos, 0, false)

    val tortuga = Tortuga(red)
    val vistos = HashSet<Long>()
    var repeticiones = 0
    var tramosCompletados = 0

    while (repeticiones < MAX_REPETICIONES && segmentos.size < MAX_SEGMENTOS) {
        for (tramo in tramos) {
            tortuga.avanzar(tramo.longitud, tramo.color, vistos, segmentos)
            tramosCompletados++
            tortuga.rumbo = normalizarAngulo(tortuga.rumbo + tramos[tramosCompletados % tramos.size].angulo)
        }

        repeticiones++

        if (tortuga.haVueltoAlInicio()) {
            return Figura(segmentos, repeticiones, true)
        }
    }

    return Figura(segmentos, repeticiones, false)
}

/** Rectángulo que ocupa un conjunto de segmentos. */
fun limites(segmentos: List<Segmento>): Limites {
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    for ((x1, y1, x2, y2) in segmentos) {
        minX = min(minX, min(x1, x2))
        maxX = max(maxX, max(x1, x2))
        minY = min(minY, min(y1, y2))
        maxY = max(maxY, max(y1, y2))
    }
    return Limites(minX, maxX, minY, maxY)
}

/**
 * Mayor factor (unidades -> píxeles) con el que una figura, más [margen]
 * unidades alrededor, cabe entera en el hueco disponible sin superar
 * [factorDeseado]: solo encoge cuando no cabe, nunca agranda.
 */
fun factorParaEncajar(
    limitesUnidades: Limites,
    margen: Double,
    anchoDisponible: Double,
    altoDisponible: Double,
    factorDeseado: Double,
): Double {
    val anchoUnidades = (limitesUnidades.maxX - limitesUnidades.minX) + 2 * margen
    val altoUnidades = (limitesUnidades.maxY - limitesUnidades.minY) + 2 * margen
    if (anchoUnidades <= 0 || altoUnidades <= 0 || anchoDisponible <= 0 || altoDisponible <= 0) {
        return factorDeseado
    }
    val factorQueCabe = min(anchoDisponible / anchoUnidades, altoDisponible / altoUnidades)
    return min(factorDeseado, factorQueCabe)
}

/**
 * Escala los segmentos y los coloca con el centro de [l] en ([centroX],
 * [centroY]). Por defecto [l] es el rectángulo de los propios segmentos; para
 * colocar varias figuras en el mismo marco (pestaña Comparar) se pasa el común.
 */
fun colocar(
    segmentos: List<Segmento>,
    factor: Double,
    centroX: Double,
    centroY: Double,
    l: Limites = limites(segmentos),
): List<Segmento> {
    val medioX = (l.minX + l.maxX) / 2
    val medioY = (l.minY + l.maxY) / 2
    return segmentos.map { s ->
        Segmento(
            centroX + (s.x1 - medioX) * factor,
            centroY + (s.y1 - medioY) * factor,
            centroX + (s.x2 - medioX) * factor,
            centroY + (s.y2 - medioY) * factor,
            s.color,
        )
    }
}

/** Líneas de la cuadrícula de fondo (en unidades) para unos límites y un margen. */
fun rangoCuadricula(l: Limites, margen: Double): Limites =
    Limites(floor(l.minX - margen), ceil(l.maxX + margen), floor(l.minY - margen), ceil(l.maxY + margen))

/**
 * Fondo de la red triangular: las tres familias de rectas que pasan por los
 * nodos (vertical, 150° y 30°), lo bastante largas para cubrir [l] más
 * [margen]. Quien dibuja recorta al rectángulo.
 */
fun lineasCuadriculaTriangular(l: Limites, margen: Double): List<Segmento> {
    val minX = l.minX - margen
    val maxX = l.maxX + margen
    val minY = l.minY - margen
    val maxY = l.maxY + margen
    val diagonal = hypot(maxX - minX, maxY - minY)
    val lineas = mutableListOf<Segmento>()

    // Verticales (dirección v0): x = -b·√3/2.
    val bDesde = ceil(-maxX / RAIZ3_MEDIOS).toInt()
    val bHasta = floor(-minX / RAIZ3_MEDIOS).toInt()
    for (b in bDesde..bHasta) {
        val x = -b * RAIZ3_MEDIOS
        lineas.add(Segmento(x, minY, x, maxY))
    }

    // Las otras dos familias (v1 = 150° y v1 - v0 = 210°) son rectas de
    // pendiente ∓1/√3. La que pasa por el nodo (a, b) corta x = 0 en y = a
    // (pendiente -1/√3) o en y = a + b (pendiente 1/√3): siempre en un entero,
    // y cada entero es el corte de una recta de la red.
    for (pendiente in listOf(-1 / sqrt(3.0), 1 / sqrt(3.0))) {
        // Corte con x = 0 de una recta que pasa por (x, y): y - pendiente·x.
        val cortes = listOf(minY - pendiente * minX, minY - pendiente * maxX, maxY - pendiente * minX, maxY - pendiente * maxX)
        val desde = floor(cortes.min()).toInt()
        val hasta = ceil(cortes.max()).toInt()
        for (c in desde..hasta) {
            val c0 = c.toDouble()
            val dx = diagonal * 2
            lineas.add(Segmento(minX - dx, c0 + pendiente * (minX - dx), maxX + dx, c0 + pendiente * (maxX + dx)))
        }
    }
    return lineas
}

private fun distancia(a: Punto, b: Punto): Double = hypot(a.x - b.x, a.y - b.y)

// Punto sobre el segmento origen->destino, a una distancia `dist` del origen
// (recortada para no sobrepasar destino).
private fun puntoHacia(origen: Punto, destino: Punto, dist: Double): Punto {
    val d = distancia(origen, destino).let { if (it == 0.0) 1.0 else it }
    val t = min(1.0, dist / d)
    return Punto(origen.x + (destino.x - origen.x) * t, origen.y + (destino.y - origen.y) * t)
}

private fun direccionUnitaria(a: Punto, b: Punto): Punto {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
    return Punto(dx / len, dy / len)
}

// Indica si prev->v y v->siguiente mantienen la misma dirección (v no es una
// esquina real, sino un punto de paso).
private fun sonColineales(prev: Punto, v: Punto, siguiente: Punto): Boolean {
    val dAnterior = direccionUnitaria(prev, v)
    val dNueva = direccionUnitaria(v, siguiente)
    return abs(dAnterior.x - dNueva.x) < TOLERANCIA && abs(dAnterior.y - dNueva.y) < TOLERANCIA
}

/** `colores[i]` es el color del tramo entre `puntos[i]` y `puntos[i + 1]`. */
data class Polilinea(val puntos: List<Punto>, val colores: List<String?>, val cerrado: Boolean)

// Colapsa los puntos colineales consecutivos de un recorrido abierto, dejando
// solo las esquinas reales. Dos tramos colineales solo se fusionan si además
// comparten color, para no perder nunca una frontera de color.
private fun fusionarColineales(puntos: List<Punto>, colores: List<String?>): Pair<List<Punto>, List<String?>> {
    val resPuntos = mutableListOf(puntos[0])
    val resColores = mutableListOf<String?>()
    for (i in 1 until puntos.size) {
        val actual = puntos[i]
        val colorEntrante = colores[i - 1]
        val mismoColorQueAnterior = resColores.isNotEmpty() && resColores.last() == colorEntrante
        if (resPuntos.size >= 2 && mismoColorQueAnterior &&
            sonColineales(resPuntos[resPuntos.size - 2], resPuntos[resPuntos.size - 1], actual)
        ) {
            resPuntos[resPuntos.size - 1] = actual
            continue
        }
        resPuntos.add(actual)
        resColores.add(colorEntrante)
    }
    return resPuntos to resColores
}

// Como fusionarColineales, para un ciclo cerrado puro (primer y último punto
// iguales). El arranque lo elige el recorrido del grafo de forma arbitraria y
// puede no ser una esquina real; si no lo es, rota la lista hasta la
// siguiente esquina real para no dejar una falsa.
private fun fusionarColinealesCerrado(
    puntosCerrados: List<Punto>,
    coloresCerrados: List<String?>,
): Pair<List<Punto>, List<String?>> {
    var (puntos, colores) = fusionarColineales(puntosCerrados, coloresCerrados)
    var vueltas = 0
    while (puntos.size > 3 && vueltas < puntos.size) {
        val previo = puntos[puntos.size - 2]
        val siguiente = puntos[1]
        val colorEntrante = colores[colores.size - 1]
        val colorSaliente = colores[0]
        if (colorEntrante != colorSaliente || !sonColineales(previo, puntos[0], siguiente)) break
        val vertices = puntos.subList(1, puntos.size - 1).toList()
        val coloresMedio = colores.subList(1, colores.size - 1).toList()
        puntos = vertices + vertices[0]
        colores = coloresMedio + colorEntrante
        vueltas++
    }
    return puntos to colores
}

private class Arista(val ka: String, val kb: String, val pa: Punto, val pb: Punto, val color: String?) {
    var usada = false
}

// Grafo no dirigido de los segmentos ya colocados: nodo = punto, arista =
// segmento. LinkedHashMap para recorrer los nodos en orden de inserción,
// igual que el Map de JavaScript de la versión web.
private class Grafo(val nodos: LinkedHashMap<String, MutableList<Int>>, val aristas: List<Arista>)

private fun construirGrafo(segmentos: List<Segmento>): Grafo {
    // Redondeo a 6 decimales, como el toFixed(6) de la web; al pasar por un
    // entero, -0 y 0 dan la misma clave. Long: en píxeles, x·1e6 no cabe en un Int.
    fun clave(p: Punto) = "${(p.x * 1e6).roundToLong()},${(p.y * 1e6).roundToLong()}"

    val nodos = LinkedHashMap<String, MutableList<Int>>()
    val aristas = segmentos.mapIndexed { i, s ->
        val pa = Punto(s.x1, s.y1)
        val pb = Punto(s.x2, s.y2)
        val ka = clave(pa)
        val kb = clave(pb)
        nodos.getOrPut(ka) { mutableListOf() }.add(i)
        nodos.getOrPut(kb) { mutableListOf() }.add(i)
        Arista(ka, kb, pa, pb, s.color)
    }
    return Grafo(nodos, aristas)
}

// Si el nodo tiene grado 2, devuelve el índice de la otra arista; si no
// (extremo suelto o cruce real), null: ese nodo corta el recorrido.
private fun otraArista(grafo: Grafo, claveNodo: String, indiceEntrada: Int): Int? {
    val aristasNodo = grafo.nodos.getValue(claveNodo)
    if (aristasNodo.size != 2) return null
    return aristasNodo.firstOrNull { it != indiceEntrada }
}

// Descompone el grafo en recorridos: primero los que arrancan en un nodo que
// no es simple paso (grado != 2), nunca "cerrado"; lo que queda son ciclos
// puros sin cruces, que sí son "cerrado".
private fun recorrerGrafo(grafo: Grafo): List<Polilinea> {
    val recorridos = mutableListOf<Polilinea>()

    fun extender(claveInicio: String, indiceArista: Int, cerrado: Boolean) {
        val arista = grafo.aristas[indiceArista]
        arista.usada = true
        val desdeA = claveInicio == arista.ka
        val inicio = if (desdeA) arista.pa else arista.pb
        var punto = if (desdeA) arista.pb else arista.pa
        var clave = if (desdeA) arista.kb else arista.ka
        val puntos = mutableListOf(inicio, punto)
        val colores = mutableListOf(arista.color)

        var siguienteIndice = otraArista(grafo, clave, indiceArista)
        while (siguienteIndice != null && !grafo.aristas[siguienteIndice].usada) {
            val siguiente = grafo.aristas[siguienteIndice]
            siguiente.usada = true
            val haciaB = clave == siguiente.ka
            punto = if (haciaB) siguiente.pb else siguiente.pa
            clave = if (haciaB) siguiente.kb else siguiente.ka
            puntos.add(punto)
            colores.add(siguiente.color)
            siguienteIndice = otraArista(grafo, clave, siguienteIndice)
        }
        recorridos.add(Polilinea(puntos, colores, cerrado))
    }

    for ((clave, aristasNodo) in grafo.nodos) {
        if (aristasNodo.size == 2) continue
        for (indice in aristasNodo) {
            if (!grafo.aristas[indice].usada) extender(clave, indice, false)
        }
    }
    for ((clave, aristasNodo) in grafo.nodos) {
        for (indice in aristasNodo) {
            if (!grafo.aristas[indice].usada) extender(clave, indice, true)
        }
    }

    return recorridos
}

/**
 * Segmentos unidad (ya colocados) -> polilíneas por conectividad real, no por
 * orden de lista: un punto de simple paso no corta la figura, solo un extremo
 * suelto o un cruce real (3+ tramos).
 */
fun agruparEnPolilineas(segmentos: List<Segmento>): List<Polilinea> =
    recorrerGrafo(construirGrafo(segmentos))
        .map { r ->
            val (puntos, colores) =
                if (r.cerrado) fusionarColinealesCerrado(r.puntos, r.colores)
                else fusionarColineales(r.puntos, r.colores)
            Polilinea(puntos, colores, r.cerrado)
        }
        .filter { it.puntos.size > 1 }

private class Esquina(val entrada: Punto, val salida: Punto, val v: Punto)

// Recorta v hacia prev/siguiente una distancia proporcional a radioFraccion
// (mitad del tramo adyacente más corto) y devuelve entrada/salida de la curva.
private fun esquinaRedondeada(prev: Punto, v: Punto, siguiente: Punto, radioFraccion: Double): Esquina {
    val radio = min(distancia(prev, v), distancia(v, siguiente)) * 0.5 * radioFraccion
    return Esquina(puntoHacia(v, prev, radio), puntoHacia(v, siguiente, radio), v)
}

/**
 * Polilíneas + modo de esquina -> subtrazados (listas de [Comando]). Con
 * [curvas] recorta cada vértice e inserta una curva cuadrática; el vértice
 * redondeado usa el color del tramo de ENTRADA. [colorBase] rellena los
 * tramos sin color propio (modo simple).
 */
fun trazarEsquinas(
    poliLineas: List<Polilinea>,
    curvas: Boolean,
    radioFraccion: Double,
    colorBase: String,
): List<List<Comando>> {
    fun col(c: String?) = c ?: colorBase

    if (!curvas) {
        return poliLineas.map { p ->
            (0 until p.puntos.size - 1).map { i -> Linea(p.puntos[i], p.puntos[i + 1], col(p.colores[i])) }
        }
    }

    return poliLineas.map { p ->
        val puntos = p.puntos
        val colores = p.colores
        val vertices = if (p.cerrado) puntos.subList(0, puntos.size - 1) else puntos
        val n = vertices.size

        if (n < 3) {
            return@map listOf<Comando>(Linea(puntos[0], puntos[puntos.size - 1], col(colores[0])))
        }

        val comandos = mutableListOf<Comando>()

        if (!p.cerrado) {
            var anterior = vertices[0]
            for (i in 1 until n - 1) {
                val e = esquinaRedondeada(vertices[i - 1], vertices[i], vertices[i + 1], radioFraccion)
                val color = col(colores[i - 1])
                comandos.add(Linea(anterior, e.entrada, color))
                comandos.add(Curva(e.entrada, e.v, e.salida, color))
                anterior = e.salida
            }
            comandos.add(Linea(anterior, vertices[n - 1], col(colores[n - 2])))
        } else {
            val esquinas = vertices.indices.map { i ->
                esquinaRedondeada(vertices[(i - 1 + n) % n], vertices[i], vertices[(i + 1) % n], radioFraccion)
            }
            for (i in 0 until n) {
                val sig = (i + 1) % n
                val color = col(colores[i])
                comandos.add(Linea(esquinas[i].salida, esquinas[sig].entrada, color))
                comandos.add(Curva(esquinas[sig].entrada, esquinas[sig].v, esquinas[sig].salida, color))
            }
        }

        comandos
    }
}

/** Trazado final (con o sin esquinas redondeadas) de unos segmentos ya colocados. */
fun construirTrazado(
    segmentos: List<Segmento>,
    curvas: Boolean,
    radioFraccion: Double,
    colorBase: String,
): List<List<Comando>> = trazarEsquinas(agruparEnPolilineas(segmentos), curvas, radioFraccion, colorBase)
