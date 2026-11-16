# Espirolateros

Aplicación Android para crear, animar y guardar **espirolaterales**: figuras geométricas que dibuja una "tortuga" avanzando tramos de longitud fija y girando un ángulo constante tras cada uno, repitiendo el patrón hasta volver al punto de partida.

Es el port nativo (Kotlin + Jetpack Compose) de la versión web de Espirolateros. Las dos aplicaciones comparten la misma base de datos y las mismas cuentas en Supabase, así que los favoritos guardados en una aparecen en la otra.

## Capturas

|                                                    Editor                                                     |                                            Aleatorio                                             |                                           Ajustes                                            |                                           Galería                                            |
| :-----------------------------------------------------------------------------------------------------------: | :----------------------------------------------------------------------------------------------: | :------------------------------------------------------------------------------------------: | :------------------------------------------------------------------------------------------: |
| <img src="docs/capturas/editor.png" width="200" alt="Editor con un espirolateral naranja de esquinas curvas"> | <img src="docs/capturas/aleatorio.png" width="200" alt="Figura generada con el botón Aleatorio"> | <img src="docs/capturas/ajustes.png" width="200" alt="Panel de patrón, aspecto y animación"> | <img src="docs/capturas/galeria.png" width="200" alt="Galería con las figuras de la sesión"> |

## Funcionalidades

- **Patrón simple**: una lista de longitudes de tramo (p. ej. `1,1,2`) y uno o varios ángulos (45°, 90°, 135°, 225°, 270° o 315°). Con varios ángulos, cada repetición del patrón usa el siguiente de forma cíclica.
- **Patrón complejo**: varios grupos de tramos, cada uno con su propio ángulo y su propio color (p. ej. `1,2 a 90° #e63946 y 3 a 45° #457b9d`).
- **Aleatorio**: genera figuras aleatorias que cierran.
- **Trazado animado** con velocidad configurable (lenta, normal, rápida o sin animación).
- **Esquinas rectas o redondeadas**, con radio ajustable, además de color, grosor de línea y escala.
- **Zoom y desplazamiento** sobre el lienzo. La figura se ajusta sola para caber en pantalla.
- **Cuadrícula de fondo opcional**: un botón de la barra la muestra u oculta, y la app lo recuerda. Solo afecta a la pantalla: las imágenes exportadas nunca la llevan.
- **Deshacer** y limpiar el lienzo.
- **Galería de la sesión** con las figuras generadas.
- **Favoritos** sincronizados con Supabase (inicio de sesión con email y contraseña).
- **Compartir y exportar**: el botón de descarga abre un menú para **compartir la imagen** (PNG) con otras apps, **guardarla en la galería** (Imágenes/Espirolateros) o **guardar un SVG**. El PNG mide 2048 px en su lado mayor, va sin cuadrícula y se elige el fondo cada vez: transparente, blanco o negro (sobre blanco, las líneas blancas salen negras, y al revés). También desde el menú de las tarjetas de la Galería y de Favoritos.
- **Animación en GIF**: desde el mismo menú (y las tarjetas) se puede **compartir o guardar el trazado animado** como GIF: 720 px, a la velocidad de dibujo elegida en la app, en bucle y con la figura terminada quieta 1,5 s al final. Fondo blanco o negro a elegir; suele ocupar unas decenas de KB.
- **Pestaña Dibujo (mandalas)**: colorea por zonas la figura del editor. Toca una zona para rellenarla; con la **simetría** activada se colorean a la vez todas las zonas equivalentes (la app detecta si la figura se repite cada 90°, 120°, 60°…). Paleta con color personalizado, goma, deshacer y rehacer, borrar todo, zoom y desplazamiento. Los dibujos **se guardan solos en el móvil** y se recuperan desde «Mis dibujos», donde también se pueden compartir, guardar como PNG o borrar.
- **Pestaña Comparar**: pon dos figuras, A y B, una junto a otra. Cada lado tiene un mini-editor (patrón y ángulos; la cuadrícula se deduce de los ángulos) y un botón para elegir la figura del editor, una de la galería o un favorito. También se envían con «Comparar como A/B» desde el menú de las tarjetas de Galería y Favoritos, o desde el menú de tres puntos del editor.
  - **Apiladas**: cada figura en su lienzo, con su color, su zoom (independiente del otro) y su animación. Al cambiar cualquiera de las dos figuras, ambas vuelven a verse enteras.
  - **Superpuestas**: las dos en el mismo lienzo y a la misma escala, A en índigo y B en naranja. Se alinean **por el centro** (ajustado a un nodo de la cuadrícula) o **por el origen** (el punto de salida de la tortuga).
  - **Diferencias**: una tabla plegable con tipo, cuadrícula, patrón y ángulos de cada una, resaltando lo que cambia.
  - **Exportar**: un PNG con las dos figuras, apiladas o superpuestas según el modo, con el fondo a elegir.
  - Lo que se compara no se guarda al cerrar la app.
- **Tema claro, oscuro o el del sistema**.
- **Pantalla de carga animada**: la espiral del logo se dibuja trazo a trazo (Android 12+; en versiones anteriores, quieta), con fondo claro u oscuro según el sistema.
- **Cuadrícula triangular** *(prototipo, solo Android)*: con ángulos de 60° y 120°, en patrón simple y complejo. Ver [Cuadrícula triangular](#cuadrícula-triangular-prototipo).

## Requisitos

| Componente                               | Versión                                                      |
| ---------------------------------------- | ------------------------------------------------------------ |
| Android mínimo (`minSdk`)                | 26 (Android 8.0)                                             |
| `targetSdk` / `compileSdk`               | 35 / 37                                                      |
| JDK                                      | 21 (Gradle lo descarga solo mediante el toolchain de Foojay) |
| Android Gradle Plugin                    | 9.5.1 (incluye Kotlin integrado)                             |
| Kotlin (plugins Compose y Serialization) | 2.4.21                                                       |

## Compilar y ejecutar

Abre el proyecto en Android Studio o usa el wrapper de Gradle desde la raíz:

```bash
# Compilar el APK de depuración
./gradlew assembleDebug

# Instalarlo en un dispositivo o emulador conectado
./gradlew installDebug

# Ejecutar los tests unitarios
./gradlew test
```

En Windows usa `gradlew.bat` en lugar de `./gradlew`.

El APK de depuración queda en `app/build/outputs/apk/debug/`.

## Estructura del proyecto

```
app/src/main/java/com/espirolateros/app/
├── MainActivity.kt              Punto de entrada
├── geometria/                   Lógica pura, sin dependencias de Android
│   ├── Geometria.kt             Generación de la figura (tortuga), agrupado en polilíneas y esquinas redondeadas
│   ├── Config.kt                Parseo y serialización de patrones, ángulos y grupos
│   ├── Svg.kt                   Exportación a SVG
│   ├── ImagenPng.kt             Tamaño y colores del PNG (cálculos puros)
│   ├── Gif.kt                   Codificador de GIF animado (paleta, LZW, fotogramas)
│   ├── Regiones.kt              Zonas cerradas de una imagen y simetría de giro (pestaña Dibujo)
│   └── Comparacion.kt           Alineación de dos figuras superpuestas y tabla de diferencias (pestaña Comparar)
├── datos/
│   ├── RepositorioFavoritos.kt  Autenticación y CRUD de favoritos en Supabase
│   └── AlmacenDibujos.kt        Dibujos coloreados guardados en el móvil
└── ui/                          Jetpack Compose + Material 3
    ├── App.kt                   Estructura general, pestañas y diálogo de inicio de sesión
    ├── EspiroViewModel.kt       Estado de la app y lógica de pantalla
    ├── PantallaEditor.kt        Formulario del patrón y ajustes
    ├── PantallaDibujo.kt        Pestaña Dibujo: colorear, herramientas, paleta y «Mis dibujos»
    ├── DibujoViewModel.kt       Estado de la pestaña Dibujo (zonas, rellenos, deshacer, guardado)
    ├── PantallaComparar.kt      Pestaña Comparar: lienzos de A y B, mini-editores, diferencias y selector de figuras
    ├── Comparacion.kt           Estado de la pestaña Comparar (figuras A y B, modo, alineación)
    ├── PantallaGaleria.kt       Galería de la sesión y favoritos
    ├── ExportarImagen.kt        Exportación a PNG y GIF (también el PNG de una comparación): compartir, guardar en la galería y elegir el fondo
    ├── Lienzo.kt                Dibujo animado (una figura o varias superpuestas), zoom y desplazamiento
    ├── Componentes.kt           Componentes reutilizables
    └── Tema.kt                  Colores y tipografía
```

El paquete `geometria` es un port directo de los módulos JavaScript de la web (`js/geometria.js`, `js/config.js`, `js/exportar.js`) y está cubierto por los tests de `app/src/test/.../GeometriaTest.kt`. La cuadrícula triangular, que no existe en la web, tiene sus propios tests en `GeometriaTriangularTest.kt`, los cálculos del PNG, en `ImagenPngTest.kt`, y la alineación y las diferencias de la pestaña Comparar, en `ComparacionTest.kt`.

## Cómo se genera una figura

1. La tortuga sale de `(0, 0)` mirando hacia abajo (rumbo 90°).
2. Por cada tramo del patrón avanza `n` pasos unitarios y gira el complementario del ángulo indicado (`180° − ángulo`). Así, el ángulo que escribe el usuario es el que se ve en el vértice.
3. Repite el patrón hasta volver al origen con el rumbo inicial (**figura cerrada**) o hasta llegar a los límites de seguridad (10 000 repeticiones o 5 000 segmentos). En ese caso la figura queda **abierta**.
4. Los segmentos repetidos se descartan, y los que quedan se agrupan en polilíneas para el trazado y las esquinas redondeadas.

La tortuga se mueve siempre por coordenadas enteras de una red (`enum Red` en `Geometria.kt`), y cada segmento se pasa a coordenadas reales solo al guardarlo. Así la detección de cierre y de segmentos repetidos es exacta en cualquier red.

## Cuadrícula triangular (prototipo)

Con la cuadrícula cuadrada solo valen 45°, 90°, 135°, 225°, 270° y 315°. Para ángulos de 60° o 120° hace falta otra red: la **triangular** (isométrica), donde la tortuga avanza en 6 direcciones separadas 60°.

- **Cómo activarla:** en Ajustes, con el interruptor «Cuadrícula triangular». Los ángulos permitidos pasan a ser **60° y 120°** y los que no valen se cambian solos. Al abrir la app siempre empieza en la cuadrada.
- **Qué incluye:** patrón simple y complejo, Aleatorio, esquinas curvas, exportación a PNG y SVG, galería, favoritos y un fondo de triángulos. El resumen del patrón y las tarjetas de la galería muestran «△».
- **Cuándo cierra una figura:** con `n` tramos, cada repetición gira la figura `n × (180° − ángulo)`. Si `n` no es múltiplo de 3, cierra siempre. Si lo es, solo cierra cuando una repetición no desplaza la tortuga (por ejemplo `1,1,1` a 60°). Con 90° pasa lo mismo con los múltiplos de 4.
- **Favoritos:** se guardan en la misma tabla de Supabase, sin columnas nuevas. La red no se guarda: al leer un favorito se **deduce de sus ángulos** (`redDeAngulos` en `Config.kt`). Como los ángulos de las dos redes no coinciden (45/90/135/225/270/315 frente a 60/120), si todos son 60 o 120 la figura es triangular y, si no, cuadrada.
- **Versión web:** no admite la cuadrícula triangular. Los favoritos triangulares aparecerán también allí, pero no se dibujarán bien.

Ejemplos para probar: `1` a 60° (triángulo), `1` a 120° (hexágono), `1,1,2` a 120°.

<img src="docs/capturas/triangular.png" width="1080" alt="Figura aleatoria a 60° y 120° sobre la cuadrícula triangular">

## Favoritos y Supabase

Los favoritos se guardan en la tabla `favoritos` del mismo proyecto de Supabase que usa la web. El **formato de texto de `patron` y `grados` debe seguir siendo idéntico al de la web** para que las dos aplicaciones lean los datos de la otra.

| Columna                     | Contenido                                                                                                              |
| --------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `patron`                    | Longitudes (`1,1,2`) o, en patrón complejo, los grupos serializados (`1,2 a 90° #rrggbb y …`)                          |
| `grados`                    | Ángulos separados por comas. Vacío en un patrón complejo. Si todos son 60 o 120, la figura es de cuadrícula triangular |
| `color`, `grosor`           | Color y ancho de línea                                                                                                 |
| `esquinas`, `radio_esquina` | `rectas` o `curvas`, y el radio en una escala de 0 a 100                                                               |

La URL y la *publishable key* de Supabase están en el código a propósito: son de cliente y no son secretas. La seguridad la dan las políticas de Row Level Security de la tabla, por las que cada usuario solo ve y modifica sus propias filas. Hay además una restricción `unique(user_id, patron, grados)` que evita guardar dos veces el mismo favorito.

## Licencias

La tipografía [Outfit](https://fonts.google.com/specimen/Outfit) se distribuye bajo la SIL Open Font License; el texto completo está en `app/src/main/assets/licencias/OFL-Outfit.txt`.
