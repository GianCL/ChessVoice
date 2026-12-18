# Licencias, atribuciones y código fuente correspondiente de Chess Voice

Todos los componentes externos de Chess Voice son gratuitos y de código abierto o dominio público, verificados mediante sus fuentes oficiales. No se utiliza ningún motor, personaje, texto ni recurso propietario de Chessmaster ni de Chess.com.

## 1. Motor de ajedrez Stockfish 16 NNUE (GNU GPLv3)

- **Componente distribuido:** Ejecutable UCI nativo de **Stockfish 16** con red NNUE integrada (`nn-5af11540bbfe.nnue`), empaquetado como proceso independiente para Android (`arm64-v8a` y `armeabi-v7a`) en `app/src/main/jniLibs/*/libstockfish.so`.
- **Modo de invocación:** Chess Voice ejecuta Stockfish como un proceso independiente del sistema operativo mediante el protocolo estándar UCI (`stdin`/`stdout`), sin enlazar código fuente ni símbolos C++ de Stockfish dentro de los módulos Kotlin.
- **Autores:** Equipo oficial de desarrolladores de Stockfish.
- **Licencia:** GNU General Public License v3.0 (**GPLv3**) — https://www.gnu.org/licenses/gpl-3.0.html (copia íntegra incluida en `LICENSES/Copying_Stockfish_GPLv3.txt`).
- **Código fuente correspondiente (GPLv3 Sección 6):**
  - Repositorio oficial y etiqueta exacta (`sf_16`): https://github.com/official-stockfish/Stockfish/tree/sf_16
  - Red neuronal NNUE correspondiente (`nn-5af11540bbfe.nnue`): https://tests.stockfishchess.org/api/nn/nn-5af11540bbfe.nnue
  - Compilación para Android NDK: `make -j profile-build ARCH=armv8 COMP=ndk` (`arm64-v8a`) y `ARCH=armv7-neon COMP=ndk` (`armeabi-v7a`) desde `src/` del repositorio oficial de Stockfish `sf_16`.
- **Motor de respaldo interno:** `LocalAlphaBetaEngine` en `:core-engine`, implementación original en Kotlin puro para dispositivos donde el binario nativo no pueda ejecutarse.

## 2. Piezas de ajedrez (conjuntos abiertos verificados en Lichess)

Los archivos vectoriales SVG originales se conservan en el repositorio bajo `art/` junto con sus recursos derivados para Android:

- **Cburnett (predeterminado):** `cburnett` (`wP`–`bK`), autor Colin M. L. Burnett · **GPLv2+** · https://github.com/lichess-org/lila/tree/master/public/piece/cburnett (`art/cburnett_svg/` → `app/src/main/res/drawable/piece_*.xml`).
- **Mérida:** `merida` (`wP`–`bK`), autor Armando Hernández Marroquín · **GPLv2+** · https://github.com/lichess-org/lila/tree/master/public/piece/merida (`art/merida_svg/` → `app/src/main/res/drawable/piece_merida_*.webp`).
- **Kosal:** `kosal` (`wP`–`bK`), autor Philatype · **Creative Commons Attribution 4.0 (CC BY 4.0)** · https://github.com/lichess-org/lila/tree/master/public/piece/kosal (`art/kosal_svg/` → `app/src/main/res/drawable/piece_kosal_*.webp`).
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

## 5. Personalidades, retratos, diseño y estilos de tablero

- Las 8 personalidades iniciales de Chess Voice (*Lucas Soto*, *Sofía Ríos*, *Mateo Vega*, *Elena Cruz*, *Diego Lara*, *Clara Solís*, *Andrés Mora* y *Valeria Paz*), sus retratos y las 5 paletas geométricas de tablero son originales de Chess Voice.
- El sistema visual y la interacción del tablero en Kotlin / Jetpack Compose de Chess Voice v1.1 toman como referencia de calidad y ergonomía los proyectos abiertos **Lichess Mobile** (`https://github.com/lichess-org/mobile`, GNU GPLv3) y **flutter-chessground** (`https://github.com/lichess-org/flutter-chessground`, GNU GPLv3), implementados desde cero en código nativo Android Kotlin/Compose.
