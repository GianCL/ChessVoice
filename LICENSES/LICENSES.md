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

## 6. Playlist moderna y enérgica de fondo opcional (10 pistas Nihonichi Free BGM — `AUT-93`)

En **`AUT-93`**, tras auditar explícitamente `https://nihonichi-bgm.com/en/commercial-music-license/` y `https://nihonichi-bgm.com/terms/`, las 10 pistas anteriores (`bg_v90_01..10_*.ogg`) fueron reemplazadas por **10 pistas instrumentales modernas y enérgicas de Nihonichi Free BGM**.

### Cláusulas literales de licencia verificadas (`2026-12-26`)
- **Uso comercial:** *"Commercial use is allowed."* (`商用利用（広告・企業VP・店舗BGMなど）`)
- **Empaquetado en juegos y apps (APK / Google Play):** *"Can I put the music in a game or an app? **Yes. You can build the tracks into games, apps and video works. Trim, loop, fade and edit them as you need.**"* (`販売するゲームやアプリに組み込めますか。当サイトとしては、同人・商用を問わず、有料で販売する作品に組み込んでいただいて構いません。ループポイントの設定やカットなど、組み込みに必要な加工も自由です。`)
- **Atribución:** *"No. A credit is optional and not a condition of use. If you want one, use: Music: Nihonichi Free BGM."*
- **Restricciones obligatorias:** prohibida la redistribución o venta de los archivos de audio por separado (biblioteca/stock de audio), su uso como datos de entrenamiento de modelos IA o reclamar derechos exclusivos. **Los `.ogg` empaquetados en Reyes del Ajedrez se incluyen únicamente como música ambiental integrada en la app y no están licenciados para extracción ni redistribución independiente.**
- **Aviso de transparencia (Suno AI):** el sitio declara que sus pistas son generadas con **Suno AI** (plan de pago del operador), sin garantía de exclusividad ni de ausencia de reclamos de terceros / Content ID, y que no restringirá retroactivamente pistas ya descargadas.

Codificadas con `ffmpeg` a `.ogg` mono `22,050 Hz`, Vorbis `48 kbps`, `70.0 s`, `loudnorm=I=-16:TP=-1.5:LRA=11`, *fade-in* `1.0 s` y *fade-out* `2.2 s` (**`4,677,871 B` / `4.46 MiB` totales**). Se mantiene intacto el selector de carpeta propia vía **Storage Access Framework (`OpenDocumentTree`)**, sin permisos `READ_MEDIA_AUDIO` ni `READ_EXTERNAL_STORAGE`. *(Nota: `nihonichi-bgm.com` no expone una API pública de votos/puntuaciones numéricas; las 10 pistas fueron curadas entre su catálogo instrumental `16,388` temas por género, BPM y energía aptos para ajedrez.)*

| # | Archivo (`res/raw/`) | Título en app (Original) | Género / BPM | Dur. | Tamaño | URL exacta (`cdn.nihonichi-bgm.com`) | SHA-256 (prefijo) |
|---:|---|---|---|---:|---:|---|---|
| 1 | `bg_v93_01_battle_chess.ogg` | *Pacto Carmesí* (`Crimson Covenant`) | Battle BGM · 142 BPM | `70.0 s` | `426.7 KiB` | https://cdn.nihonichi-bgm.com/audio/battle-bgm/crimson-covenant_d45c2127.mp3 | `6c5c14b58dabfea4` |
| 2 | `bg_v93_02_power_rock.ogg` | *Bis de Rock* (`Clapping for the Encore Ⅱ`) | Hard Rock · 146 BPM | `70.0 s` | `453.7 KiB` | https://cdn.nihonichi-bgm.com/audio/rock/clapping-for-the-encore-ii_4c02d050.mp3 | `548bca389b2c44d4` |
| 3 | `bg_v93_03_neon_synth.ogg` | *Señal Neón* (`Neon Afterimage Signal`) | Synthwave · 130 BPM | `70.0 s` | `464.9 KiB` | https://cdn.nihonichi-bgm.com/audio/electronic/neon-afterimage_33b1cbc6.mp3 | `a4f5e7fbd966504c` |
| 4 | `bg_v93_04_edm_rush.ogg` | *Onda de Pulso* (`Pulsewave Riot`) | EDM / Dance · 129 BPM | `70.0 s` | `456.6 KiB` | https://cdn.nihonichi-bgm.com/audio/electronic/pulsewave-riot_72bced5c.mp3 | `4900366ac004fe7f` |
| 5 | `bg_v93_05_turbo_dnb.ogg` | *Carril Turbo* (`Turbo Lane`) | Drum & Bass · 174 BPM | `70.0 s` | `449.1 KiB` | https://cdn.nihonichi-bgm.com/audio/electronic/turbo-lane_76887e16.mp3 | `9973ea9f91f612bd` |
| 6 | `bg_v93_06_electro_funk.ogg` | *Soda en Azotea* (`Soda on the Rooftop`) | City Pop / Funk · 112 BPM | `70.0 s` | `469.9 KiB` | https://cdn.nihonichi-bgm.com/audio/pop/soda-on-the-rooftop_f8da48f8.mp3 | `c25a9583ef0d01ec` |
| 7 | `bg_v93_07_urban_trap.ogg` | *Fiebre del Oro* (`Gold Rush`) | Trap / Hip-Hop · 140 BPM | `70.0 s` | `463.0 KiB` | https://cdn.nihonichi-bgm.com/audio/hip-hop-rnb/gold-rush_f9260202.mp3 | `62b57a69496f59c3` |
| 8 | `bg_v93_08_arcade_game.ogg` | *Aventura 8-Bit* (`An 8-Bit Adventure Begins`) | Chiptune / Arcade · 140 BPM | `70.0 s` | `473.5 KiB` | https://cdn.nihonichi-bgm.com/audio/game-bgm/an-8-bit-adventure-begins_788b8704.mp3 | `8cacda3d9adfa1a7` |
| 9 | `bg_v93_09_hero_cinema.ogg` | *Juramento Celestial* (`Skybound Oath`) | Épico híbrido · 135 BPM | `70.0 s` | `436.6 KiB` | https://cdn.nihonichi-bgm.com/audio/cinematic/skybound-oath_022b3f63.mp3 | `b958ac4c029eb1f8` |
| 10 | `bg_v93_10_house_focus.ogg` | *Euforia de Festival* (`Festival Euphoria`) | House progresivo · 126 BPM | `70.0 s` | `474.4 KiB` | https://cdn.nihonichi-bgm.com/audio/electronic/festival-euphoria_4d158b04.mp3 | `2f2f360e80a6554f` |

*Crédito opcional:* `Music: Nihonichi Free BGM` (`https://nihonichi-bgm.com/en/`).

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

## 8. Paquete táctico suplementario por temas Lichess (`lichess_themes_cc0_v1.tsv`, CC0 1.0 — `AUT-91`)

- **Archivo empaquetado:** `app/src/main/assets/tactics/lichess_themes_cc0_v1.tsv`
- **Fuente oficial:** https://database.lichess.org/#puzzles (`lichess_db_puzzle.csv`)
- **Licencia:** **Creative Commons CC0 1.0 Universal (Dominio Público)** — https://creativecommons.org/publicdomain/zero/1.0/
- **Contenido:** **`167`** ejercicios únicos curados de alta popularidad (`Popularity >= 75`, `NbPlays >= 20`) cubriendo **`70/73`** etiquetas tácticas oficiales y **`12/12`** aperturas principales (`cozioMate`, `pillsburyMate` y `morphyMate` no figuran como etiquetas en el CSV oficial y muestran `0` local).
- **Tamaño:** `24,940 B` (`24.36 KiB`) sin comprimir / **`9,788 B` (`9.56 KiB`)** comprimido con gzip (muy por debajo del tope de `600 KiB`).
- **SHA-256:** `db9382f948ab654267e0c3270122fbdd210856836ea7004e473c30519aa09e12`.
- **Conservación:** los **167 PGN** originales de `assets/tactics/` permanecen intactos.
- **Academia «Desde Cero»:** textos, estructura de 3 módulos (15 lecciones) y lógica 100 % originales en español; no incluye textos, SVGs, audios ni código AGPL de `lichess.org/learn`.
