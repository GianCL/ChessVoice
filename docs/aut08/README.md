# AUT-CHESSVOICE-08 · Motor y laboratorio de rivales

18 de diciembre de 2026 · Trabajo local sobre a62784c, separado de main. El rediseño 39c7cc4 coincide únicamente en ChessVoiceController.kt, en secciones distintas. La rama de laboratorio conserva los valores de versión de su base. No usar esta rama para distribuir una versión. En una integración autorizada deberá conservarse la versión de destino, el paquete y el certificado.

## Evidencia reproducible

Se ejecutó el Stockfish ARM64 ya incluido en app/src/main/jniLibs, sin compilar ni instalar un APK. Se usó un Pixel 7 virtual temporal de solo lectura con Android API 37, sistema x86_64, traducción ARM64 y páginas de 4096 bytes. Se comprobó el SHA-256 tras copiar únicamente el ejecutable a un directorio temporal. Se retiró la copia y se cerró la instancia. No se probó el arranque desde nativeLibraryDir en la aplicación modificada.

SHA-256 de ARM64 · 5fc2e3e65f55bc0b6b49ce3b046c359e5c4a637325f3174b5e3f861d40313e81

Secuencia UCI observada, con las respuestas principales intercaladas. Esperar la respuesta a cada búsqueda antes de enviar la siguiente orden.

```text
> uci
id name Stockfish 16
uciok
> setoption name Threads value 1
> setoption name MultiPV value 3
> isready
readyok
> position startpos moves e2e4 e7e5 g1f3
> go depth 5
info string NNUE evaluation using nn-5af11540bbfe.nnue enabled
info depth 5 seldepth 3 multipv 1 score cp -43 nodes 973 nps 125 hashfull 0 tbhits 0 time 7769 pv b8c6 b1c3 a7a6
info depth 5 seldepth 4 multipv 2 score cp -46 nodes 973 nps 125 hashfull 0 tbhits 0 time 7769 pv d7d5 e4d5 e5e4
info depth 5 seldepth 4 multipv 3 score cp -60 nodes 973 nps 125 hashfull 0 tbhits 0 time 7769 pv g8f6 f3e5 f6e4
bestmove b8c6 ponder b1c3
> setoption name UCI_LimitStrength value true
> setoption name UCI_Elo value 1600
> isready
readyok
> position fen 6k1/5ppp/8/8/8/8/5PPP/3Q2K1 w - - 0 1
> go depth 5
info string NNUE evaluation using nn-5af11540bbfe.nnue enabled
info depth 5 seldepth 2 multipv 1 score mate 1 nodes 1917 nps 1433 hashfull 1 tbhits 0 time 1337 pv d1d8
bestmove d1d8
> quit
```

Código de salida 0. La traducción de CPU y el arranque en frío impiden extrapolar tiempos a un teléfono. El ajuste 1600 tampoco representa una medición de Elo.

## Qué cambia en el código pendiente de compilación

- Cada búsqueda conserva únicamente puntuaciones exactas de la última profundidad recibida. Si el mejor movimiento legal no tiene una variante correspondiente, se conserva sin puntuación, mate ni WDL. Las respuestas ilegales del motor pasan por la recuperación normal. El diagnóstico distingue el saludo UCI de la línea que confirma la red.
- Posición inicial más historia UCI comprobada para rival, análisis y pistas. Si la reproducción falla o discrepa, se usa la FEN actual. Análisis y pistas solicitan fuerza completa con 350 ms y una línea.
- Identificación del origen en cada medio movimiento de la máquina, incluidos libros y respaldo. Se guarda en sesión y biblioteca, se recorta al deshacer y se restaura al cargar. Las partidas antiguas admiten ausencia de datos. Un resultado con respaldo conserva sus estadísticas pero queda fuera de la serie Elo. El respaldo sigue siendo una búsqueda Kotlin de emergencia.
- Stockfish limitado por Elo o Skill conserva su elección como referencia. El estilo puede cambiarla entre alternativas cercanas, hasta 30 centipeones o el límite menor del perfil. No se añade otra lotería de fuerza. En una decisión sin evaluación se respeta bestmove. Se evitan mates en contra conocidos cuando hay alternativa. Maestro solicita tres líneas. La limitación de 30 cp y el mínimo de dos candidatas son hipótesis a medir.
- Los intercambios se estiman en hasta cuatro medios movimientos legales de la variante sobre la casilla disputada. Ganancia neta entre −40 y +40 cp indica cambio equilibrado. Una inversión de al menos un peón requiere además superar el filtro objetivo para recibir incentivo. Falta validar sacrificios a largo plazo y compensación en otras casillas.
- Presupuesto por jugada limitado por el tiempo restante, dividido entre 12 y 32 según sensibilidad. Reloj monotónico, cobro antes de cambiar turno y comprobación de expiración antes de aplicar la respuesta. El cálculo sale del hilo de interfaz. La regla temporal requiere calibración e integración con el incremento en una futura versión.

### Verificación sin Gradle

Desde la raíz de la rama aislada, con Python y el módulo chess local disponible, ejecutar `python -B docs/aut08/verificar.py`. Acepta como argumentos rutas APK o AAR. La opción `--strict` devuelve error si falta una ABI solicitada o si detecta LOAD inferior a 16 KiB en 64 bits. No reemplaza las verificaciones de empacado ni de ejecución Android.

Se validaron en memoria el catálogo de 16, los ocho nombres e identificadores originales, las 73 respuestas de las 43 entradas actuales, las variantes de intercambio, el mate, el esquema, las claves foráneas, el rechazo de pesos negativos, el color, las preferencias individuales y la búsqueda de la misma posición por dos órdenes de jugadas. Se usaron python-chess 1.11.2 y SQLite 3.45.1. La implementación Kotlin se comprobará por separado.

### Ventana de compilación reservada en el futuro

Sin ejecutar todavía. En el árbol aislado, con el SDK, JDK y cachés locales ya disponibles, ejecutar una única invocación secuencial.

```powershell
.\gradlew.bat --offline --no-parallel --max-workers=1 :core-chess:test :core-engine:test :core-personalities:test :core-data:test :core-voice:test :app:testDebugUnitTest
```

Revisar UciSearchTest, DecisionRegressionTest, CoreDataTest y EngineClockTest. Luego, con autorización para pruebas de APK, verificar en partida las rutas libro → motor → respaldo forzado mediante inyector de prueba → recuperación, una partida antigua restaurada, deshacer, timeout durante búsqueda, eco, cambios de pantalla, reloj con incremento y reapertura. Inspeccionar la procedencia por medio movimiento y confirmar que el Elo no cambia tras respaldo. Ejecutar con datos de prueba aislados.

## Compatibilidad y plan de 16 KiB

| Componente | ARM64 | ARMv7 | x86_64 |
|---|---:|---:|---:|
| Stockfish 16 | 4096 | 4096 | Ausente |
| Vosk 0.3.75 | 16384 | 4096 | 16384 |
| JNA 5.18.1 | 16384 | 16384 | 16384 |
| Graphics Path 1.0.1 | 16384 | 16384 | 16384 |

Cifras de alineación mínima PT_LOAD obtenidas de los binarios y AAR locales. El APK 1.0 contiene solo los dos destinos ARM. Esta evidencia no certifica BlueStacks ni ARMv7 físico.

1. Mantener [Stockfish sf_16](https://github.com/official-stockfish/Stockfish/tree/sf_16) y la red nn-5af11540bbfe como referencia. Fijar fuente, NDK, scripts, herramientas, opciones y hashes. Comprobar GPLv3 y fuente correspondiente antes de distribuir.
2. En una ventana autorizada, usar NDK r28 o superior con soporte de páginas flexibles. Para un enlazado manual revisar explícitamente `-Wl,-z,max-page-size=16384` y `-Wl,-z,common-page-size=16384`. Compilar para Android API 26 y verificar por separado arm64-v8a, armeabi-v7a y x86_64. No suponer soporte de instrucciones opcionales. Mantener el ejecutable en nativeLibraryDir y verificar sus permisos. Los binarios actuales no se sustituyeron.
3. Revisar LOAD mediante llvm-readelf y el verificador. Validar el APK final con `zipalign -c -P 16 -v 4 archivo.apk` y asegurar la extracción de ejecutables según el empaquetado. Habilitar el filtro x86_64 solo cuando estén listas todas sus bibliotecas.
4. Probar API 26, ARM64 de 4 y 16 KiB, ARMv7 y BlueStacks x86_64. Comprobar el tamaño de página con getconf PAGE_SIZE. Exigir arranque, identificación UCI, mensaje NNUE, jugada legal, respuesta a stop y recuperación, además de Vosk y TTS sin Internet.

Referencias de Android sobre [páginas de 16 KiB](https://developer.android.com/guide/practices/page-sizes), [ABI](https://developer.android.com/ndk/guides/abis) y [ejecución desde ubicaciones escribibles](https://developer.android.com/about/versions/10/behavior-changes-10#execute-permission).

## Comparativa controlada propuesta

**Orden de evaluación: Stockfish actual como control y Rodent IV como primer candidato adicional.** No se descargó ni integró ningún motor nuevo. Solicitar autorización individual para los siguientes recursos.

| Candidato | Procedencia y licencia | Tamaño documentado | Requisitos y decisión |
|---|---|---|---|
| Rodent IV | [Fuentes GPLv3 fijadas](https://github.com/nescitus/rodent-iv/tree/5760f4752a84172ffc20fa28f542bdf86f77dcec) | 449.907 bytes para 39 archivos .cpp/.h/.hpp de sources/src según el índice público. El [ZIP comunitario Android 0.33](https://sourceforge.net/projects/chess-engines-for-android/files/) figura con 45,8 MB. El tamaño final de nuestro ejecutable es desconocido | Compilación propia C++14/NDK, UCI por proceso, API 26, bibliotecas por ABI, ensayos 16 KiB. Usar solo ajustes y libros originales. No importar el ZIP |
| Maia-3 5M | [CSSLab](https://github.com/CSSLab/maia3), [pesos](https://huggingface.co/UofTCSSLab/Maia3-5M/tree/main), AGPLv3 | 21 MB para el archivo oficial, sin entorno | Conversión reproducible y revisión de licencia del conjunto, historia de posiciones, máscara legal y entorno móvil compatible. Probar CPU local antes de considerar aceleración |
| Maia-2 Rapid | [CSSLab](https://github.com/CSSLab/maia2#license), MIT incluyendo pesos publicados | Unos 280 MB de origen. [Conversiones comunitarias](https://www.npmjs.com/package/@indiefoundry/maia2-onnx) de 27–85 MB según formato | Alternativa si conviene MIT o si la calidad compensa el coste. Requiere validación de conversión, runtime, memoria y ABI |

### Experimento prioritario con Rodent IV

Comprobar las [opciones reales de esa compilación](https://github.com/nescitus/rodent-iv/blob/5760f4752a84172ffc20fa28f542bdf86f77dcec/sources/src/uci_options.cpp) mediante uci antes de fijarlas. Algunos controles se exponen en modos alternativos. UCI_Elo 800–2800 cuando está habilitado, MultiPV, PersonalityFile, valores de piezas, KeepQueen, OwnAttack, OppAttack, OwnMobility, OppMobility, GuideBookFile y MainBookFile. No extrapolar la banda de 650. [Ejemplo NDK de referencia](https://github.com/vidar808/pawncraft/blob/b34c7cd1b5dc2f50fcfc5bed4ee1e0e2dce0922d/droidfish/DroidFishApp/src/main/cpp/rodent/Android.mk).

- Medir cuatro ajustes propios alrededor de una configuración neutra. Variar por separado presión ofensiva, movilidad, conservación de damas y defensa. Leer rangos y confirmar aceptación. Mantener fijos el resto de parámetros, fuerza, hash y un hilo. Reiniciar el proceso entre perfiles.
- Primera ronda sin libros para aislar el estilo. Segunda con idéntico repertorio externo y semilla en ambos motores. Tercera con libros individuales. Solo después comparar el sistema de libro guía de Rodent con el mismo material autorizado convertido a Polyglot. Evitar dos sorteos sobre una misma posición.
- Rechazar un ajuste si solo aumenta sacrificios perdedores o si las diferencias desaparecen al igualar fuerza. Registrar cualquier opción omitida o ignorada.

### Diseño y métricas

Usar [piloto.csv](piloto.csv) como propuesta independiente del catálogo activo. Los ocho primeros conservan identidad y objetivo. Los repertorios y métricas son metas del laboratorio. Las ocho altas todavía no existen en la interfaz. Ninguna cifra es Elo FIDE ni resultado medido.

1. Fijar hardware, SO, ABI, hash del binario/modelo, versión del perfil, paquete, semilla, hilos, temperatura y estado de carga. Comparar siempre por dispositivo. Registrar también la jugada y la variante real porque los motores pueden tener aleatoriedad interna.
2. Usar 240 posiciones originales o CC0 separadas por partida, 40 por bloque de ataque, defensa, estrategia, sacrificio, táctica y finales. Reservar 30 % para evaluación ciega. Aparte, 1.000 decisiones humanas por banda y ritmo, sin mezclar jugadores de ajuste y prueba. Dar a cada motor la misma historia legal.
3. Alternar colores en 50 aperturas por pareja y repetir con 250 y 750 ms, un hilo, dos semillas y reloj adicional 5+3 para validar presión. Comparar por tiempo en móvil. Dentro de un mismo motor repetir con nodos fijos para reproducibilidad. Una inferencia de Maia no equivale a un nodo de Stockfish. Comparar primero la política sola y después el filtro objetivo como variante independiente.
4. Evaluador común de fuerza completa, sin libro y con presupuesto fijo superior, desde la perspectiva del jugador. Medir pérdida en centipeones y expectativa, mates por separado, amenazas evitadas, aciertos tácticos, presión sobre el rey, movilidad, estructura, cambios de damas e inversiones de material compensadas por oportunidad. Comprobar con la réplica rival y revisar manualmente la muestra dudosa.
5. Naturalidad mediante coincidencia top 1/top 3 con humanos, distribución de errores por fase y dificultad, diversidad mediante entropía de las ocho primeras medias jugadas y porcentaje de repeticiones. Comparar probabilidades solo cuando estén disponibles y normalizadas.
6. Fuerza por resultados de partidas, tablas como medio punto y modelo Elo interno con anclas comunes. Remuestrear por pares de apertura para intervalos del 95 %. Ampliar la muestra si la incertidumbre supera ±75 puntos. Exigir para estilos próximos una diferencia de fuerza compatible con ±75 y al menos tres métricas con efecto estandarizado ≥0,5 que se repitan fuera de libro en ambos tiempos. Son umbrales experimentales.
7. Medir arranque frío y caliente, latencia p50/p95, CPU, PSS pico agregado del proceso y sus hijos, energía por 100 decisiones y temperatura. Tres corridas intercaladas tras calentamiento, pantalla fija y comparación con reposo. Repetir con Vosk y TTS activos en modo avión. Si el dispositivo carece de contador eléctrico fiable, declarar el dato ausente. Excluir del Elo toda partida con respaldo y contabilizar los fallos por separado.

El generador `python -B docs/aut08/pareos.py` escribe en la salida estándar un calendario CSV para una pareja control/candidato con 50 posiciones legales distintas, dos colores, dos presupuestos y dos semillas. Son 400 partidas planificadas por comparación. Los prefijos son propios y cortos, aún sin evaluar el equilibrio ni la representatividad. Este calendario mide decisiones tras tres medios movimientos. Para comparar repertorios desde la jugada inicial, repetir las partidas desde la posición inicial y medir por separado las líneas elegidas. No se han jugado torneos.

Formato mínimo de registro por decisión

```text
run,device,abi,engine_sha,profile_id,profile_version,pack,seed,fen,history,side,clock_ms,budget_ms,source,move,pv,cp,mate,wdl,latency_ms,cpu_ms,pss_kib,energy_mwh,temperature,game_result
```

## Diseño SQLite de repertorios

[repertorios.sql](repertorios.sql) solo se prueba en memoria. No migra datos de la app. Un paquete contiene dos asignaciones independientes por rival, una por color. Las líneas se comparten y la tabla preference permite cambiar o desactivar una respuesta para una personalidad.

La clave cv-repetition-v1 sigue ChessBoard.computeRepetitionKey con piezas, turno, máscara numérica de enroques y casilla al paso únicamente si la captura es legal. No incorpora los contadores de jugadas. Conservar aparte el historial completo. Consultar la vista candidates por profile, side y pos, filtrar contra legalMoves y sortear por peso acumulado usando Long y semilla de partida. Si no hay candidatas válidas, salir al motor. El peso cero excluye una jugada. Validar legalidad también al preparar el paquete.

Fuentes iniciales propuestas: [partidas estándar de Lichess](https://database.lichess.org/) y [clasificación de aperturas](https://github.com/lichess-org/chess-openings), CC0. Separar por nivel, color y ritmo, exigir muestra suficiente, suavizar frecuencias, filtrar pérdidas y documentar origen y licencia por versión. Excluir las retransmisiones CC BY-SA y material sin licencia compatible de los paquetes CC0.

Futura actualización opcional de datos sin reinstalar. Manifiesto firmado con id, revisión, versión mínima, tamaño, SHA-256, licencia y versión de clave. Crear una base nueva desde registros validados y esquema local de confianza. Rechazar datos malformados, duplicados y regresiones. Ejecutar integrity_check y foreign_key_check, activar con cambio atómico y conservar la revisión anterior para partidas en curso. Guardar ajustes del usuario en otra base. Nunca aceptar SQL descargado, bibliotecas, código o APK por este canal. Requiere autorización de arquitectura antes de implementar.
