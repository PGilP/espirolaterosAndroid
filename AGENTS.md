# AGENTS.md — Espirolateros Android

Guía para agentes de código. Léela antes de explorar el código: aquí está lo que suele hacer falta saber. Para la descripción funcional para usuarios, ver `README.md`.

## Qué es

App Android (Kotlin + Jetpack Compose + Material 3) para dibujar **espirolaterales**: una "tortuga" avanza tramos de longitud entera y gira tras cada uno, repitiendo el patrón hasta volver al origen con el rumbo inicial.

Es el port de una **versión web** (JavaScript, en otro repositorio que no está aquí). Las dos comparten la tabla `favoritos` de Supabase. Por defecto, el usuario **no quiere que se tenga en cuenta la web** en los cambios nuevos de Android, pero no rompas el formato de texto de la tabla sin preguntar (ver «Supabase»).

Todo el código, los identificadores, los comentarios, los textos de la interfaz y los mensajes de commit están **en español**. Sigue esa convención (`generarFigura`, `fijarPatron`, `Lienzo`…).

## Comandos

Se trabaja en Windows. Usa Git Bash (la herramienta Bash) con rutas POSIX.

```bash
./gradlew test             # tests unitarios (JUnit 4, solo geometría)
./gradlew assembleDebug    # APK en app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease  # APK firmado y con R8 en app/build/outputs/apk/release/app-release.apk
./gradlew lintDebug        # informe en app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt
./gradlew test assembleDebug -q 2>&1 | tail -20
# Resumen de resultados:
grep -ho 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*"' app/build/test-results/testDebugUnitTest/*.xml
```

- JDK 21 (lo descarga el toolchain de Foojay), AGP 9.5.1 con Kotlin integrado (no hay plugin `kotlin.android`), Compose BOM 2026.09.00, `compileSdk 37`, `targetSdk 35`, `minSdk 26`.
- Caché de configuración activada (`gradle.properties`).
- Si al mover o renombrar recursos falla `processDebugResources` con «resource … not found», es la caché incremental: `./gradlew clean`.

### Versiones debug y release

| Versión | Paquete                       | Nombre en el móvil  | Firma                | R8  |
| ------- | ----------------------------- | ------------------- | -------------------- | --- |
| debug   | `com.espirolateros.app.debug` | Espirolateros Debug | Clave de depuración  | No  |
| release | `com.espirolateros.app`       | Espirolateros       | Clave propia (abajo) | Sí  |

- Son **dos apps distintas** en el dispositivo (`applicationIdSuffix = ".debug"`); el nombre de la debug está en `app/src/debug/res/values/strings.xml`. Se pueden tener las dos instaladas.
- **Firma release:** `app/build.gradle.kts` lee `keystore.properties` (raíz del proyecto, **ignorado por git**) con `storeFile`, `storePassword`, `keyAlias` y `keyPassword`. El `.jks` está fuera del repositorio; su ruta está en `storeFile`. Si `keystore.properties` no existe, la release se compila **sin firmar** en vez de fallar.
- **Nunca** muestres, copies ni subas las contraseñas de `keystore.properties`. Para usarlas en un comando, pásalas por variable de entorno (`-storepass:env`), no en la línea de comandos.
- **R8:** `isMinifyEnabled` e `isShrinkResources` en release, reglas propias en `app/proguard-rules.pro` (de momento vacío: las librerías traen las suyas). Tras cambios que toquen Supabase o la serialización, prueba la **release**: es donde R8 puede romper cosas que en debug funcionan.
- Arranque en frío medido en el emulador: debug ≈ 2,1 s, release ≈ 0,64 s. Para medir: `adb shell am force-stop <paquete>` y `adb shell am start -W -n <paquete>/com.espirolateros.app.MainActivity` (mira `TotalTime`; descarta la primera vuelta).
- Una app instalada con una firma no se puede actualizar con otra: para cambiar de firma hay que desinstalar antes (se pierden las preferencias y la sesión, no los favoritos).

### Dispositivos (adb y emulador)

`adb` y `emulator` **no están en el PATH**:

```bash
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd Medium_Phone_API_37.0 -no-snapshot-save -no-audio -no-boot-anim   # en segundo plano
"$ADB" wait-for-device   # y después esperar a que `"$ADB" shell getprop sys.boot_completed` valga 1
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n com.espirolateros.app.debug/com.espirolateros.app.MainActivity   # debug
"$ADB" shell am start -n com.espirolateros.app/.MainActivity                             # release
"$ADB" exec-out screencap -p > captura.png
"$ADB" exec-out uiautomator dump /dev/tty | tr '>' '\n' | grep -oE '(text|content-desc)="[^"]+"[^/]*bounds="[^"]+"'
"$ADB" -s emulator-5554 emu kill
```

- AVD disponible: `Medium_Phone_API_37.0` (1080×2400).
- El usuario tiene un móvil físico que conecta por USB. Si hay varios dispositivos, usa `-s <serie>` (lista con `adb devices -l`). En su móvil tiene instalada la **release**.
- `sleep` en primer plano está bloqueado. Para esperas cortas usa `ping -n N 127.0.0.1 >/dev/null`.
- Git Bash convierte las rutas `/sdcard/...` en rutas de Windows: antepón `export MSYS_NO_PATHCONV=1;` a `adb shell ls` o `adb pull`, y da el destino local con `cygpath -w`.
- Las capturas de pantalla se leen escaladas a 900×2000: multiplica las coordenadas por 1,2 para `input tap`. Es más fiable sacar las coordenadas de `uiautomator dump`.
- Sin animación de trazado, el pintado es instantáneo. Con animación, espera unos 5-8 s antes de capturar.

## Estructura

```
app/src/main/java/com/espirolateros/app/
├── MainActivity.kt                 Punto de entrada; monta AppEspirolateros(vm)
├── geometria/                      Lógica PURA (sin Android). Aquí van los tests.
│   ├── Geometria.kt   (~550 l.)    Tortuga, enum Red, generación, polilíneas, esquinas curvas, red triangular de fondo
│   ├── Config.kt      (~140 l.)    Config/Grupo, parseo de textos, (de)serialización de grupos, redDeAngulos, textoAngulos, validarConfig
│   ├── Svg.kt         (~80 l.)     Exportación a SVG
│   ├── ImagenPng.kt   (~70 l.)     PNG: tamaño (lienzoPng), FondoPng, colorParaFondo/ajustarColoresAlFondo
│   ├── Gif.kt         (~250 l.)    GIF animado: CodificadorGif (GIF89a, bucle, LZW, solo el rectángulo que cambia), paletaGif, MapeadorPaleta
│   ├── Regiones.kt    (~150 l.)    Pestaña Dibujo: etiquetarZonas (BFS sobre la máscara de líneas), simetria/puntosSimetricos
│   └── Comparacion.kt (~80 l.)     Pestaña Comparar: Alineacion, nodoCercano, alinear/trasladar, diferenciasConfig
├── datos/
│   ├── RepositorioFavoritos.kt     Cliente Supabase (Auth email+contraseña, Postgrest), CRUD de `favoritos`
│   └── AlmacenDibujos.kt           Dibujos guardados en filesDir/dibujos: <id>.json (FiguraGuardada) + <id>.png (capa de relleno)
└── ui/
    ├── EspiroViewModel.kt (~880 l.) TODO el estado y la lógica de pantalla (formulario, pintar, aleatorio, historial, galería, favoritos, tema)
    ├── App.kt                      Scaffold, pestañas (Editor/Dibujo/Comparar/Galería/Favoritos), avisos (snackbar), diálogo de inicio de sesión
    ├── PantallaDibujo.kt           Pestaña Dibujo: LienzoColorear (toque = rellenar, zoom), BarraDibujo, paleta, «Mis dibujos»
    ├── DibujoViewModel.kt          Estado de Dibujo (ViewModel propio): máscara, zonas, color por zona, deshacer/rehacer, guardado automático
    ├── PantallaComparar.kt         Pestaña Comparar: PanelLado (apiladas), PanelSuperpuesto, TablaDiferencias, FilaEditorLado, HojaElegirFigura
    ├── Comparacion.kt              Estado de Comparar (clase dentro de EspiroViewModel): LadoComparacion A/B, modo, alineación, capasSuperpuestas, COLOR_A/COLOR_B
    ├── PantallaEditor.kt (~640 l.) Lienzo + barra de herramientas (MenuExportar: PNG/GIF/SVG) + hoja de ajustes (ModalBottomSheet) + editor de grupos
    ├── ExportarImagen.kt           PNG y GIF: renderizarPng / renderizarGif / renderizarComparacionPng, compartir (FileProvider), guardar en la galería (MediaStore), diálogo de fondo; rememberExportadorPng(vm)
    ├── PantallaGaleria.kt          Galería de la sesión y pestaña Favoritos (TarjetaFigura, textoTarjeta)
    ├── Lienzo.kt (~560 l.)         Lienzo (una figura) → LienzoCapas (varias CapaLienzo en un marco común), dibujo animado (PathMeasure), zoom/desplazamiento, cuadrícula de fondo, miniaturas
    ├── Componentes.kt              BotonHerramienta, BotonCuenta, MenuMas (tema/velocidad), modificadores
    └── Tema.kt                     Colores y tipografía (fuente Outfit en res/font)
app/src/test/java/com/espirolateros/app/geometria/
    ├── GeometriaTest.kt            Valores de referencia sacados de la web con Node: deben seguir dando lo mismo
    ├── GeometriaTriangularTest.kt  Cuadrícula triangular (solo Android)
    ├── ImagenPngTest.kt            PNG: tamaño de la imagen y colores según el fondo
    ├── GifTest.kt                  GIF: lo comprueba con un decodificador propio (LZW con reinicios, fotogramas parciales)
    ├── RegionesTest.kt             Zonas de una máscara y simetría de las figuras
    └── ComparacionTest.kt          Alineación (centro/origen, nodo de la red), colocar con límites comunes, diferencias, validarConfig
```

No hay inyección de dependencias, base de datos ni navegación: una sola Activity, `EspiroViewModel` (y `DibujoViewModel` para la pestaña Dibujo) y una `Vista` (`EDITOR`, `DIBUJO`, `COMPARAR`, `GALERIA`, `FAVORITOS`) que cambia la pestaña. El orden del enum es el de la barra: las transiciones usan el ordinal para el sentido.

## Flujo de datos

1. La interfaz edita `vm.formulario` (`Formulario`: textos tal cual se escriben: patrón, grados, grupos, escala, color, grosor, curvas, radio, `complejo`, `triangular`) con métodos `fijarX()`.
2. `pintar()` → `leerConfiguracion()` convierte el formulario en una `Config` y la valida con `validarConfig` (ángulos según `red.angulosPermitidos`) → `generarFigura(config)` → `aplicarFiguraGenerada()` guarda `config`, `figura` y `entrada` (texto para Supabase), la añade a la galería, muestra un aviso y lanza el pintado.
3. `Lienzo` usa `limites` → `factorParaEncajar` → `colocar` → `construirTrazado` (polilíneas + esquinas) y anima con `PathMeasure`. Cuando termina, llama a `vm.finPintado()`.
4. Historial (deshacer): pila de `Instantanea(config, figura, entrada)`, hasta 300. La galería: `ElementoGaleria`, hasta 300, sin duplicados según `configsIguales`.
5. Favoritos: filas de Supabase → `construirDesdeFila` / `reconstruirConfigGeometrica` (con `.conRedDeducida()`) → `ElementoGaleria`.

Pantalla de carga: `installSplashScreen()` en `MainActivity` (antes de `super.onCreate`) con el tema `Theme.Espirolateros.Arranque` (`res/values/themes.xml`), icono animado `res/drawable/espiral_arranque_animada.xml` (trimPathEnd, 700 ms) y colores en `res/values{,-night}/colores_arranque.xml`. Sigue el tema **elegido en la app**: `recordarTemaParaArranque()` lo pasa al sistema con `UiModeManager.setApplicationNightMode()` (Android 12+; en 8-11 sigue al del sistema) y la actividad declara `configChanges="uiMode"` para no recrearse. El fundido de salida espera a que termine la animación del icono: `iconAnimationStartMillis` va en **hora de reloj** (`System.currentTimeMillis()`), no en `uptimeMillis` (confundirlos dejó la pantalla de carga tapando la app para siempre); la espera se limita a la duración de la animación. Las barras del sistema llevan iconos oscuros en tema claro (`windowLightStatusBar` con `@bool/barras_con_iconos_oscuros`) y su estilo se vuelve a aplicar al cambiar `uiMode`.

Preferencias (`SharedPreferences "espirolateros"`): `modo_tema`, `velocidad` y `mostrar_cuadricula` (botón de la barra del editor; `Lienzo` recibe `mostrarCuadricula` y no pinta el fondo si es `false`; las exportaciones nunca llevan cuadrícula). El modo triangular **no** se guarda: la app siempre arranca en cuadrada.

## Geometría: invariantes importantes

- **Ángulo visible frente a giro:** el usuario escribe el ángulo que se ve en el vértice; la tortuga gira `180 − ángulo` (`giroDesdeAnguloVisible`). `Config.angulosEntrada` guarda los visibles y `Config.angulos` los giros.
- **Rumbo inicial 90°** (hacia abajo; la y de la pantalla crece hacia abajo).
- **Coordenadas enteras de red:** la `Tortuga` se mueve con enteros de la red (`enum Red`) y solo al emitir un `Segmento` lo pasa a cartesianas (`red.aCartesiano`). Gracias a eso, `claveSegmento` (empaqueta un segmento en un `Long`; tras ordenar, `dx ∈ {0,1}` y `dy ∈ {−1,0,1}`) y `haVueltoAlInicio` son exactos.
  - `CUADRADA`: 8 direcciones (ajuste al múltiplo de 45° más cercano); ángulos 45/90/135/225/270/315.
  - `TRIANGULAR`: base `v0=(0,1)` (rumbo 90°) y `v1=(−√3/2, 1/2)` (rumbo 150°); 6 direcciones; ángulos 60/120.
- **Cierre:** origen + rumbo inicial. En patrón simple con varios ángulos, además, `repeticiones % angulos.size == 0`. Límites de seguridad: `MAX_REPETICIONES = 10000` y `MAX_SEGMENTOS = 5000`, que se comprueban **al terminar cada repetición**, así que una figura abierta puede pasar un poco de 5000 segmentos.
- **Cuándo cierra:** con `n` tramos, si `n × giro` es múltiplo de 360° solo cierra cuando una repetición no desplaza la tortuga. Por ejemplo, con 90° y `n` múltiplo de 4, o con 60/120° y `n` múltiplo de 3, normalmente no cierra.
- **Patrón complejo:** el giro tras un tramo usa el ángulo del grupo del **siguiente** tramo. Un segmento repetido conserva el color de la primera vez.
- **Duplicados:** cada paso unitario se guarda por separado, así que los solapamientos parciales también cuentan como duplicados.
- **Polilíneas:** se agrupan por conectividad (grafo), no por orden. Solo se fusionan tramos colineales si tienen el mismo color. Las claves de nodo redondean a 1e-6.
- Los cambios en `geometria/` **no deben alterar** los resultados de `GeometriaTest.kt` (son los de la web).

## Supabase (`datos/RepositorioFavoritos.kt`)

- La URL y la *publishable key* están en el código **a propósito**: no son secretas, y la seguridad la da RLS.
- Tabla `favoritos`: `id`, `user_id`, `patron`, `grados`, `color`, `grosor`, `esquinas` (`"rectas"`/`"curvas"`), `radio_esquina` (0-100), `created_at`. Restricción `unique(user_id, patron, grados)`: un duplicado devuelve HTTP 409, que se trata como `ResultadoAgregar.YaExiste`.
- **Formato de texto compartido con la web:**
  - Simple: `patron="1,1,2"`, `grados="45"` o `"45,90"`.
  - Complejo: `grados=""` y `patron` contiene los grupos serializados: `"1,2 a 90° #rrggbb y 3 a 45° #rrggbb"` (`serializarGrupos` / `parsearGruposTexto`).
  - Los números se parsean como el `parseFloat` de JavaScript (`parsearNumero`) y se escriben como en JavaScript (`numeroTexto`: 45.0 → `"45"`).
- **La red no se guarda:** se deduce de los ángulos con `redDeAngulos` (todos en {60,120} → triangular). La web no admite la red triangular.
- **No pidas `order=created_at`** en la consulta: en este proyecto de Supabase devuelve una lista vacía. Se ordena en el cliente.

## Exportación a PNG y GIF

- PNG: 2048 px en el lado mayor (`LADO_MAYOR_PNG`), margen de 64 px, trazo = grosor × 5 px, sin cuadrícula. El fondo se elige en un diálogo cada vez.
- GIF animado (`FormatoExportacion.GIF`): 720 px (`LADO_MAYOR_GIF`), 20 fps, la figura terminada quieta 1,5 s, bucle infinito. Fondo solo blanco o negro (en GIF la transparencia es de 1 bit y los bordes suavizados quedarían dentados). `renderizarGif` reutiliza `construirContornos` de `Lienzo.kt` (mismo orden) y la misma fórmula de duración que el lienzo con `vm.velocidad` («Sin animación» cuenta como Normal). Cada fotograma se pinta entero; el codificador solo guarda el rectángulo que cambia. Paleta: fondo + 16 tonos por color de trazo (`paletaGif`).
- Compartir: se escribe `cacheDir/imagenes/espirolatero.{png,gif}` y se expone con un `FileProvider` de autoridad `${applicationId}.archivos` (`res/xml/rutas_compartidas.xml`).
- Galería: `MediaStore` en `Pictures/Espirolateros`. En Android 10 o posterior no hace falta permiso; en 8 y 9 se pide `WRITE_EXTERNAL_STORAGE` (declarado con `maxSdkVersion=28`).

## Pestaña Dibujo (mandalas)

- Colorea **siempre la figura del editor**: `PantallaDibujo` llama a `dvm.usarFigura(vm.config, vm.figura)`. Si cambia la forma (`configsIguales` + esquinas), se guarda el dibujo anterior y empieza uno nuevo; si solo cambia el color de las líneas (p. ej. el tema), se conserva lo coloreado.
- **Relleno por píxeles**: la figura se coloca como el PNG (`lienzoPng` con `LADO_MAYOR_DIBUJO = 1600` y `MARGEN_DIBUJO = 50`, misma proporción que el PNG de 2048/64, así la capa de color se escala sobre el PNG al exportar). Las líneas se rasterizan **sin suavizado** a 3 px (`GROSOR_MASCARA`) para que no haya huecos; `etiquetarZonas` da una zona por píxel (los de línea se reparten a la zona vecina, para que el color llegue bajo el trazo). Cada zona tiene un color (0 = sin color) y rellenar es pintar todos sus píxeles.
- En pantalla: fondo del tema + capa de relleno (`ImageBitmap`) + líneas como vectores con el color del editor (el fondo sigue al tema; los rellenos son fijos). `dvm.version` cambia en cada relleno para repintar.
- **Simetría**: `simetria(colocados)` busca giros de 360°/6, 4, 3, 2 que dejen la figura igual, con centro en la media de los puntos medios de los segmentos (en un triángulo no es el centro del rectángulo). Con la simetría activa, cada toque rellena las zonas de los puntos girados.
- **Guardado automático** (solo en el móvil, `AlmacenDibujos`): al salir de la pestaña, al pasar la app a segundo plano (`ON_STOP`), al cambiar de figura y en `onCleared`. Si se quitan todos los colores, se borra. Al abrir un dibujo de «Mis dibujos», su figura pasa al editor con `vm.cargarParaDibujo(config)` (sin cambiar de pestaña) y los colores se recuperan leyendo un píxel de cada zona del PNG guardado.
- Exportar: `ExportadorPng.exportar(..., relleno = bitmap)` pinta la capa de color bajo las líneas en `renderizarPng`.

## Pestaña Comparar

- Estado en `vm.comparacion` (`ui/Comparacion.kt`), **no** es un ViewModel aparte: así la galería, favoritos y el editor le mandan figuras (`vm.compararComo(lado, elemento)`, `vm.compararFiguraActual(lado)`; ambas cambian a `Vista.COMPARAR`). No se guarda entre arranques.
- Mini-editor por lado: solo patrón + ángulos (simple). La red se deduce con `redDeAngulos`; color = el del tema, grosor 1, esquinas rectas. Una figura compleja cargada vacía los campos del lado.
- **Apiladas**: dos `Lienzo` normales, cada uno con su `pintadoId`/`animar` (`LadoComparacion`) y su zoom independiente (el `Canvas` va con `clipToBounds` para no invadir el otro lado). Cambiar la figura de cualquier lado incrementa `comparacion.reinicioZoom` (parámetro `reinicioZoom` de `Lienzo`) y los dos vuelven a ×1. Color propio de la figura (pasado por `adaptarAlTema`; tras cambiar de tema, `comparacion.adaptarColores`).
- **Superpuestas**: un `LienzoCapas` con `capasSuperpuestas(a, b, alineacion)`: segmentos alineados (`alinear`), sin color por segmento y con `COLOR_A`/`COLOR_B`. Usa su propio `pintadoSuperpuesto`. Las capas se trazan a la vez (duración de la más larga). La cuadrícula solo si las dos comparten red (`red = null` la oculta).
- **Alineación por centro**: el centro del rectángulo se ajusta al nodo de la red más cercano (`nodoCercano`) para que la cuadrícula valga para ambas. Por origen: el (0,0) de la tortuga.
- `colocar(..., l)` acepta unos límites comunes: las capas superpuestas (en pantalla y en el PNG) se colocan respecto a la unión de límites.
- Exportar: `ExportadorPng.exportarPng(destino) { fondo -> renderizarComparacionPng(...) }`. `PeticionPng` ya no lleva figura/config sino `pintarPng`/`pintarGif`. Apiladas: cada figura con lado mayor 1536 px, una encima de otra; superpuestas: `lienzoPng` de la unión. Llevan etiquetas «A»/«B». Sin GIF.

## Convenciones y preferencias del usuario

- Responde en español.
- **Tests antes de fusionar:** pasa `./gradlew lintDebug test assembleDebug` antes de cualquier merge. Ojo con las correcciones automáticas de Android Studio `Math.round` → `roundToInt()`: en `Geometria.kt` los valores no caben en un `Int` (hay que usar `roundToLong()`), y ya rompieron la geometría una vez.
- **Commits y push:** normalmente los hace el usuario. No hagas commit ni push si no te lo pide. Para prototipos o cambios grandes, trabaja en una rama (por ejemplo `prototipo/...`). Cuando pida un merge, lo habitual es un avance directo (fast-forward) a `main`, y después borrar la rama en local y en `origin`.
- Las tablas Markdown van con las columnas alineadas (Android Studio marca las que no lo están; al centrar, el espacio impar va a la derecha).
- Antes de un cambio grande, el usuario prefiere que le preguntes (le gusta que lo «interrogues») y validar un plan.
- Verifica en el emulador cuando toques la interfaz, y cierra el emulador al terminar si te lo pide.
- Mantén el `README.md` al día cuando cambien las funcionalidades. Las capturas están en `docs/capturas/`.
- Comentarios: explican el **porqué** (compatibilidad con la web, decisiones de rendimiento), en español.

## Funciones y constantes que se reutilizan a menudo

| Qué                                                                                                                    | Dónde                                 |
| ---------------------------------------------------------------------------------------------------------------------- | ------------------------------------- |
| `generarFigura(config)`, `generarEspirolateral(patron, giros, red)`, `generarPatronComplejo(grupos, red)`              | `geometria/`                          |
| `Red.angulosPermitidos`, `angulosInvalidos(lista, red)`, `redDeAngulos`, `Config.conRedDeducida()`                     | `geometria/Config.kt`, `Geometria.kt` |
| `configsIguales(a, b)`: misma forma (ignora color, grosor y esquinas)                                                  | `Config.kt`                           |
| `construirTrazado(segmentos, curvas, radio, colorBase)`                                                                | `Geometria.kt`                        |
| `generarSVG` / `generarSVGDeFigura`                                                                                    | `Svg.kt`                              |
| `rememberExportadorPng(vm).exportar(figura, config, DestinoPng.COMPARTIR / GALERIA)`: pide el fondo y exporta          | `ui/ExportarImagen.kt`                |
| `construirRutas(subtrazados)`: Paths de Compose por color, reutilizables en un Canvas de Android con `asAndroidPath()` | `ui/Lienzo.kt`                        |
| `textoAngulos(red)` → «45, 90, 135, 225, 270 o 315»; `validarConfig(config)` → mensaje de error o null                 | `geometria/Config.kt`                 |
| `vm.mostrarMensaje(texto, TipoMensaje, accion?)`                                                                       | `EspiroViewModel.kt`                  |
| `FilaInterruptor(texto, activado, alCambiar)`                                                                          | `PantallaEditor.kt`                   |
| `HISTORIAL_MAX`, `GALERIA_MAX` e `INTENTOS_ALEATORIO_MAX` = 300; `PIXELES_POR_UNIDAD = 24`; `MARGEN_CUADRICULA = 1`    | ViewModel / `Svg.kt` / `Lienzo.kt`    |
