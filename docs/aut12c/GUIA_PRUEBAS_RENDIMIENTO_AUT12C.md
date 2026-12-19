# Guía Breve de Pruebas en Teléfono Físico — Reyes del Ajedrez (AUT-12C)

Esta guía de **5 minutos** permite comprobar las mejoras de **arranque, fluidez, temperatura y rapidez del micrófono** en tu teléfono físico (**Redmi Note 10 Pro**, **Samsung Galaxy A12 3 GB** o cualquier Android 8+ compatible), **100 % offline**.

---

## Paso 1 — Instalar y activar Modo Avión
1. Instala **`ReyesDelAjedrez-1.2-VOZ-OPTIMIZADA-CANDIDATO.apk`** encima de tu versión actual (sin desinstalar: conservarás partidas, estadísticas y preferencias).
2. Cierra la app completamente desde apps recientes y activa el **Modo Avión**.

---

## Paso 2 — Comprobar arranque instantáneo y temperatura en reposo (1 minuto)
1. Abre **Reyes del Ajedrez** y mide la sensación desde que tocas el icono hasta que puedes desplazarte por **Inicio**.
   - **Antes (AUT-12B):** la pantalla tardaba en responder porque al abrir Inicio cargaba Stockfish 19 (SHA-256 de 98.5 MB + red NNUE), Rodent IV y el modelo Vosk (57.5 MiB) a la vez.
   - **Ahora (AUT-12C):** al abrir Inicio **no se carga ningún motor ni modelo de voz** (carga 100 % bajo demanda).
2. Deja la app abierta **1 minuto en Inicio** y comprueba que el teléfono permanece **frío** y el scroll responde al instante.
3. Entra en **Más → Preferencias → Rendimiento, batería y temperatura** y confirma que aparece detectado automáticamente tu perfil de hardware (RAM, núcleos y arquitectura 32/64 bits) en modo **Inteligente automático**.

---

## Paso 3 — Comprobar rapidez del micrófono y fin de frase (2 minutos)
1. En **Ajustes**, pulsa **«Calibrar y diagnosticar mi voz (10 frases)»**.
2. Pulsa **«Grabar muestra»**:
   - Verifica que aparece brevemente **«Preparando mic…»** y pasa enseguida a **«Escuchando»** (en la primera muestra carga Vosk una sola vez; en las siguientes muestras el arranque debe ser casi instantáneo).
   - Observa en la tarjeta superior el campo **`Arranque mic: X ms`** y **`Decodificación: Y ms`**.
3. Pronuncia varias muestras (*«Hache tres»*, *«Ce tres»*, *«Caballo a efe tres»*):
   - Comprueba que **detecta el inicio de tu voz sin demora** y responde notablemente más rápido al terminar de hablar (hangover inteligente de `320 ms` en frases completas en lugar de `560 ms`).

---

## Paso 4 — Comprobar partida fluida sin calentamiento (2 minutos)
1. Inicia una partida en **Tablero digital** (juega 3–4 jugadas tocando el tablero):
   - Confirma que **no anuncia jugadas por voz por defecto**, que Vosk no se carga si no usas micrófono y que el teléfono no se calienta.
2. Inicia una partida en **Tablero físico** con escucha activa:
   - Dicta 4–5 jugadas (p. ej. *«Peón a e cuatro»*, *«Caballo a efe tres»*, *«Hache tres»*) y una jugada ilegal a propósito (p. ej. *«Peón a e cinco»* en jugada 1):
   - Verifica que:
     - **Nunca** ejecuta silenciosamente otra jugada cuando dices una jugada ilegal.
     - La respuesta de tu jugada y la del rival suenan sin auto-escucharse.
     - El botón de micrófono responde con fluidez y el teléfono mantiene temperatura normal.

---

## Qué enviarme después de tus pruebas
1. Modelo de teléfono y RAM (p. ej. *Redmi Note 10 Pro 6/8 GB* o *Galaxy A12 3 GB*).
2. Sensación al abrir la app (rápida / lenta) y temperatura tras 5 minutos de uso.
3. Valores que mostró la tarjeta de calibración: **`Arranque mic: X ms`**, **`Decodificación: Y ms`** y **`Aciertos al 1.er intento: Z / 10`**.
4. Si detectaste algún retraso, corte de palabra o confusión (p. ej. `h3` vs `c3`).
