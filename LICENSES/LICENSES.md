# Licencias, atribuciones y código fuente correspondiente de Reyes del Ajedrez (tecnología Chess Voice)

Todos los componentes externos de Reyes del Ajedrez (con tecnología de voz Chess Voice) son gratuitos y de código abierto o dominio público, verificados mediante sus fuentes oficiales. No se utiliza ningún motor, personaje, texto ni recurso propietario de Chessmaster ni de Chess.com.

## 1. Motores de ajedrez locales (GNU GPLv3)

### 1.1 Stockfish 19 NNUE (Análisis, Pistas, Tácticas y Élite)

- **Componente distribuido:** Ejecutable UCI nativo de **Stockfish 19** compilado desde fuentes oficiales sin modificar con `-DNNUE_EMBEDDING_OFF`, empaquetado como proceso independiente para Android (`arm64-v8a` con alineación ELF de 16 KiB, `armeabi-v7a`, y `x86_64` 16 KiB solo en desarrollo) en `app/src/main/jniLibs/*/libstockfish.so`, junto con una única copia compartida de la red NNUE oficial (`nn-1a298aa575a0.nnue`, `98,511,183` bytes, SHA-256 `1a298aa575a085434d29027978dc36867fe9c5bcea9376654b7a8eba1e52dfc2`) en `app/src/main/assets/nnue/nn-1a298aa575a0.nnue`.
- **Modo de invocación:** Reyes del Ajedrez ejecuta Stockfish 19 como proceso independiente del sistema operativo mediante el protocolo estándar UCI (`stdin`/`stdout`), pasando `setoption name EvalFile value <ruta_local>` sin enlazar código fuente ni símbolos C++ de Stockfish dentro de los módulos Kotlin.
- **Autores:** Equipo oficial de desarrolladores de Stockfish.
- **Licencia:** GNU General Public License v3.0 (**GPLv3**) — https://www.gnu.org/licenses/gpl-3.0.html (copia íntegra incluida en `LICENSES/Copying_Stockfish_GPLv3.txt`).
- **Código fuente correspondiente (GPLv3 Sección 6):**
  - Repositorio oficial y etiqueta exacta (`sf_19`, commit `edb0d9db6731067ec50ce619ff372b463bc4dd5d`): https://github.com/official-stockfish/Stockfish/tree/sf_19
  - Red neuronal NNUE correspondiente (`nn-1a298aa575a0.nnue`): https://tests.stockfishchess.org/api/nn/nn-1a298aa575a0.nnue
  - Procedimiento reproducible de compilación con Android NDK (`26.3.11579264`), API 26 y alineación 16 KiB (`-Wl,-z,max-page-size=16384`): `scripts/build_native_engines.ps1`.

### 1.2 Rodent IV 0.33 (Personalidades originales de ajedrez)

- **Componente distribuido:** Ejecutable UCI nativo de **Rodent IV 0.33** compilado desde fuentes oficiales sin modificar (`-DANDROID -DNO_MM_POPCNT`), empaquetado como proceso independiente para Android (`arm64-v8a` 16 KiB, `armeabi-v7a` y `x86_64` 16 KiB) en `app/src/main/jniLibs/*/librodent.so`.
- **Modo de invocación:** Ejecutado como proceso UCI independiente (`stdin`/`stdout`) únicamente cuando la personalidad seleccionada lo requiere, liberando el motor inactivo para no mantener procesos duplicados.
- **Autores:** Pawel Koziol, Bernhard C. Maerz (derivado de Sungorus 1.4 de Pablo Vazquez).
- **Licencia:** GNU General Public License v3.0 (**GPLv3**) — https://www.gnu.org/licenses/gpl-3.0.html.
- **Código fuente correspondiente (GPLv3 Sección 6):**
  - Repositorio oficial de Rodent IV: https://github.com/nescitus/rodent-iv (etiqueta `v0.33` / versión 0.33).
  - Procedimiento reproducible de compilación con Android NDK y alineación 16 KiB: `scripts/build_native_engines.ps1`.

### 1.3 Motor de respaldo interno

- **`LocalAlphaBetaEngine`** en `:core-engine`: implementación original en Kotlin puro utilizada únicamente si los binarios nativos no están disponibles, siempre identificada explícitamente en la interfaz y excluida del cálculo de Elo estimado.

## 2. Piezas de ajedrez (conjuntos abiertos verificados en Lichess)

Todos los conjuntos integrados en Reyes del Ajedrez permiten uso comercial y distribución en Google Play (sin cláusulas `NC` ni recursos propietarios de Chess.com). Los archivos vectoriales SVG originales se conservan en el repositorio bajo `art/` junto con sus recursos derivados `.webp`/`.xml` para Android:

- **Cburnett (predeterminado):** `cburnett` (`wP`–`bK`), autor Colin M. L. Burnett · **GPLv2+** · https://github.com/lichess-org/lila/tree/master/public/piece/cburnett (`art/cburnett_svg/` → `app/src/main/res/drawable/piece_*.xml`).
- **Mérida:** `merida` (`wP`–`bK`), autor Armando Hernández Marroquín · **GPLv2+** · https://github.com/lichess-org/lila/tree/master/public/piece/merida (`art/merida_svg/` → `app/src/main/res/drawable/piece_merida_*.webp`).
- **Kosal:** `kosal` (`wP`–`bK`), autor Philatype · **CC BY 4.0** · https://github.com/lichess-org/lila/tree/master/public/piece/kosal (`art/kosal_svg/` → `app/src/main/res/drawable/piece_kosal_*.webp`).
- **Chessnut:** `chessnut` (`wP`–`bK`), autor Alexis Luengas · **Apache 2.0** · https://github.com/lichess-org/lila/tree/master/public/piece/chessnut (`art/chessnut_svg/` → `app/src/main/res/drawable/piece_chessnut_*.webp`).
- **Fantasy:** `fantasy` (`wP`–`bK`), autor Maurizio Monge · **MIT** · https://github.com/lichess-org/lila/tree/master/public/piece/fantasy (`art/fantasy_svg/` → `app/src/main/res/drawable/piece_fantasy_*.webp`).
- **Spatial:** `spatial` (`wP`–`bK`), autor Maurizio Monge · **MIT** · https://github.com/lichess-org/lila/tree/master/public/piece/spatial (`art/spatial_svg/` → `app/src/main/res/drawable/piece_spatial_*.webp`).
- **Celtic:** `celtic` (`wP`–`bK`), autor Maurizio Monge · **MIT** · https://github.com/lichess-org/lila/tree/master/public/piece/celtic (`art/celtic_svg/` → `app/src/main/res/drawable/piece_celtic_*.webp`).
- **MP Chess:** `mpchess` (`wP`–`bK`), autor Maxime Chupin · **GPLv3+** · https://github.com/lichess-org/lila/tree/master/public/piece/mpchess (`art/mpchess_svg/` → `app/src/main/res/drawable/piece_mpchess_*.webp`).
- **Kiwen Suwi:** `kiwen-suwi` (`wP`–`bK`), autor neverRare · **CC BY 4.0** · https://github.com/lichess-org/lila/tree/master/public/piece/kiwen-suwi (`art/kiwen_suwi_svg/` → `app/src/main/res/drawable/piece_kiwen_*.webp`).

**Conjuntos evaluados y excluidos por licencia no comercial (`NC`) o indefinida (verificado en `lichess-org/lila/master/COPYING.md`):**

- `maestro`, `fresca`, `staunty`, `cardinal` (sadsnake1): **CC BY-NC-SA 4.0** (cláusula no comercial `NC`; excluidos para publicación comercial en Google Play).
- `alpha` (Eric Bentzen): *"free for personal non commercial use"* (excluido por restricción no comercial).
- `chess7`, `companion`, `leipzig`: etiquetados únicamente como *"freeware"* sin licencia comercial explícita (excluidos).
- `reillycraig`, `riohacha`: sin licencia declarada en `COPYING.md` (excluidos).
- **Política de propiedad intelectual:** No se utilizan piezas propietarias de Chess.com ni conjuntos bajo licencias no comerciales (`NC`).

## 3. Reconocimiento de voz sin conexión (Vosk y JNA)

- **Vosk Android:** `com.alphacephei:vosk-android` (0.3.75) y modelo acústico compacto en español `vosk-model-small-es` embebido en `app/src/main/assets/vosk-model-small-es/`.
  - Autor: Alpha Cephei Inc.
  - Fuentes oficiales: https://github.com/alphacep/vosk-android-demo y https://alphacephei.com/vosk/models
  - Licencia: **Apache License 2.0** — https://www.apache.org/licenses/LICENSE-2.0
- **Java Native Access (JNA):** `net.java.dev.jna:jna` (5.18.1)
  - Fuente oficial: https://github.com/java-native-access/jna
  - Licencia: dual **Apache License 2.0 / LGPL 2.1+** (utilizado bajo Apache 2.0).

## 4. Problemas de entrenamiento táctico

- **Colección integrada v1.0:** 20 posiciones tácticas originales y motivos clásicos de dominio público (mates en 1 y 2, horquillas, clavadas, descubiertos, desviaciones, pasillo y coronación) validados algorítmicamente mediante `:core-chess`.
- **Fuente abierta verificada para futuras ampliaciones:** Base de datos de problemas de Lichess (`https://database.lichess.org/#puzzles`), publicada oficialmente bajo **Creative Commons CC0 1.0 Universal (Dominio Público)** — https://creativecommons.org/publicdomain/zero/1.0/.

## 5. Personalidades, repertorios SQLite, retratos, diseño y estilos de tablero

- Las 16 personalidades integradas de Chess Voice (8 originales conservadas + 8 personalidades avanzadas: *Nora Alba*, *Tomás Lago*, *Elisa Robles*, *Leo Rivas*, *Inés Montes*, *Saúl Vidal*, *Ada Bernal* y *Bruno Pazos*), sus retratos `.webp` y las 5 paletas geométricas de tablero son originales de Chess Voice.
- El paquete de repertorios SQLite (`app/src/main/assets/openings/repertoires_v1.db`, generado por `scripts/build_opening_repertoires_db.py`) contiene únicamente teoría clásica abierta y preferencias propias de Chess Voice con códigos ECO estándar; no incorpora libros ni parámetros propietarios de Chessmaster.
- El sistema visual y la interacción del tablero en Kotlin / Jetpack Compose de Chess Voice v1.1+ toman como referencia de calidad y ergonomía los proyectos abiertos **Lichess Mobile** (`https://github.com/lichess-org/mobile`, GNU GPLv3) y **flutter-chessground** (`https://github.com/lichess-org/flutter-chessground`, GNU GPLv3), implementados desde cero en código nativo Android Kotlin/Compose.

## 6. Playlist moderna y enérgica de fondo opcional (10 grabaciones reales CC0 1.0 — `AUT-90`)

En **`AUT-90`**, las 10 pistas anteriores (`bg_v82_01..10_*.ogg`) fueron reemplazadas por **10 grabaciones instrumentales reales, modernas y enérgicas verificadas bajo Creative Commons CC0 1.0 Universal (Dominio Público)** — https://creativecommons.org/publicdomain/zero/1.0/ — descargadas de **OpenGameArt** (filtro `CC0`, sin cláusulas `NC`, `SA` ni `BY`, 100 % aptas para distribución comercial en Google Play Store).

Codificadas con `ffmpeg` a `.ogg` mono `22,050 Hz`, Vorbis `48 kbps`, `64.0–72.0 s`, `loudnorm=I=-16:TP=-1.5:LRA=11`, *fade-in* `1.0 s` y *fade-out* `2.2 s` para bucle limpio (**`4,626,076 B` / `4.41 MiB` totales**). Se mantiene intacto el selector de carpeta propia vía **Storage Access Framework (`OpenDocumentTree`)**, sin permisos `READ_MEDIA_AUDIO` ni `READ_EXTERNAL_STORAGE`.

| # | Archivo (`res/raw/`) | Título | Género / BPM | Duración | Tamaño | Autor / Fuente | SHA-256 (prefijo) | Licencia |
|---:|---|---|---|---:|---:|---|---|---|
| 1 | `bg_v90_01_rock_champion.ogg` | *Riff de Campeón* | Rock instrumental · 132 BPM | `64.0 s` | `382.6 KiB` | [OpenGameArt · rock-theme-song](https://opengameart.org/content/rock-theme-song) | `f7e20dd649b2c8f4` | **CC0 1.0** |
| 2 | `bg_v90_02_steel_tower.ogg` | *Torre de Acero* | Hard Rock / Power Chords · 140 BPM | `72.0 s` | `494.4 KiB` | [OpenGameArt · steel-commander](https://opengameart.org/content/steel-commander) | `10bc0807f89301c9` | **CC0 1.0** |
| 3 | `bg_v90_03_golden_pulse.ogg` | *Pulso Dorado* | Electrónica / EDM · 128 BPM | `72.0 s` | `487.0 KiB` | [OpenGameArt · espelhar-loud-melodic-edm](https://opengameart.org/content/espelhar-loud-melodic-edm) | `32a2c1fd675b6dbf` | **CC0 1.0** |
| 4 | `bg_v90_04_neon_64.ogg` | *Neón 64* | Synthwave Retro · 124 BPM | `72.0 s` | `463.4 KiB` | [OpenGameArt · synthwave-1](https://opengameart.org/content/synthwave-1) | `e5a6e94a4f40319e` | **CC0 1.0** |
| 5 | `bg_v90_05_lightning_dnb.ogg` | *Ataque Relámpago* | Drum & Bass / Breakbeat · 160 BPM | `72.0 s` | `459.9 KiB` | [OpenGameArt · drum-and-bass](https://opengameart.org/content/drum-and-bass) | `7f21275a45b652cb` | **CC0 1.0** |
| 6 | `bg_v90_06_gambit_funk.ogg` | *Gambito Funk* | Electro-Funk · 118 BPM | `72.0 s` | `460.7 KiB` | Pro Sensory · [wednesday-night-funk-fusion](https://opengameart.org/content/wednesday-night-funk-fusion) | `5da1d699f857738d` | **CC0 1.0** |
| 7 | `bg_v90_07_urban_check.ogg` | *Jaque Urbano* | Trap / Hip-Hop motivacional · 135 BPM | `72.0 s` | `455.9 KiB` | [OpenGameArt · trance-trap-electronic-237](https://opengameart.org/content/trance-trap-electronic-237) | `fd018a403ee54894` | **CC0 1.0** |
| 8 | `bg_v90_08_turbo_knight.ogg` | *Caballo Turbo* | Arcade Rock / Chiptune · 144 BPM | `72.0 s` | `461.5 KiB` | [OpenGameArt · ciptuned-rock-tune](https://opengameart.org/content/ciptuned-rock-tune) | `42c6cb33c4035483` | **CC0 1.0** |
| 9 | `bg_v90_09_flow_house.ogg` | *Mente en Flujo* | House progresivo · 126 BPM | `68.7 s` | `439.8 KiB` | Of Far Different Nature / ali_kilinc · [funky-house](https://opengameart.org/content/funky-house) | `500908df3061f5b7` | **CC0 1.0** |
| 10 | `bg_v90_10_legend_finale.ogg` | *Final de Leyenda* | Épico híbrido / Tráiler · 130 BPM | `72.0 s` | `412.6 KiB` | DbT2YA_w90tm · [generic-trailer-music](https://opengameart.org/content/generic-trailer-music) | `556e43f621b3e2d8` | **CC0 1.0** |

*Efecto de error/ilegal (`AUT-82`):* `app/src/main/res/raw/move_error_sfx.wav` (`6,278 B`, mono `22,050 Hz` PCM 16-bit, `140.6 ms`), derivado del recurso propio `E:\ReyesDelAjedrez-Web\src\assets\sounds\wrong.wav` del propietario de Reyes del Ajedrez.

## 7. Base oficial de aperturas Lichess (`chess-openings`, CC0 1.0 — `AUT-87`)

- **Archivo empaquetado:** `app/src/main/assets/openings/lichess_eco.tsv` (fusión offline de `a.tsv`, `b.tsv`, `c.tsv`, `d.tsv` y `e.tsv`).
- **Fuente oficial:** https://github.com/lichess-org/chess-openings
- **Licencia:** **Creative Commons CC0 1.0 Universal (Dominio Público)** — https://creativecommons.org/publicdomain/zero/1.0/
- **Desglose por archivo:** `a.tsv` (`823`), `b.tsv` (`781`), `c.tsv` (`1,250`), `d.tsv` (`644`), `e.tsv` (`367`).
- **Total de líneas de apertura:** **`3,865`** (ECO `A00`–`E99`).
- **Tamaño sin comprimir:** `395,025 B` (`385.77 KiB`).
- **SHA-256:** `ea20307b7d5edba152ca69f2f9c8f92cb2260169d53e3596ea6fadbeca916b18`.
- **Conservación:** `repertoires_v1.db` (`rev=2`, 16 guías en español en `opening_guide`), `assets/books/rodent.bin` y `assets/books/gm2001.bin` permanecen intactos.
