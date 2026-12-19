# Guía Sencilla de Pruebas con Micrófono Físico — Reyes del Ajedrez (AUT-12B)

Esta guía te permite comprobar en **5 minutos** el reconocimiento de voz real en tu celular físico, **100 % sin conexión a Internet**.

---

## Paso 1 — Instalar y activar Modo Avión
1. Instala **`ReyesDelAjedrez-1.2-VOZ-HP-CANDIDATO.apk`** encima de tu versión actual (sin desinstalar: conservarás tus partidas, estadísticas y preferencias).
2. Activa el **Modo Avión** en tu teléfono para verificar que todo funciona 100 % offline.
3. Abre **Reyes del Ajedrez** y verifica en Inicio los dos indicadores verdes: `Stockfish 19 + Rodent IV` y `Chess Voice ES · Offline`.

---

## Paso 2 — Calibración y diagnóstico de tu voz (1 minuto)
1. Ve a **Más → Preferencias → Tecnología de voz Chess Voice (offline)**.
2. Pulsa **«Calibrar y diagnosticar mi voz (10 frases)»**.
3. Pronuncia cada una de las 10 frases con tu voz natural (a 25–40 cm del micrófono):
   - *Hache tres*, *Ce tres*, *Caballo a efe tres*, *Peón a de cuatro*, *E cuatro*, *Be tres*, *Ge tres*, *A cuatro*, *Retrocede la jugada*, *Repite la última jugada*.
4. Observa en la parte superior el panel de diagnóstico en vivo:
   - **Nivel dB** y **Ruido base dB** (en habitación tranquila: ruido base entre `-55` y `-42 dB`).
   - **Hardware:** `AEC=SÍ`, `NS=SÍ`, `AGC=SÍ`, `Pérdidas=0`, y **Latencia en ms**.
5. Si alguna frase (p. ej. *«Hache tres»*) se transcribiera diferente con tu acento, pulsa **«Aprender …»** para guardarla localmente en tu teléfono.
6. Anota el resumen final: **`Aciertos al 1.er intento: X / 10`** y **`Latencia media: Y ms`**.

---

## Paso 3 — Comprobar las 3 modalidades
### A. Tablero digital (silencioso por defecto)
1. Entra a **Jugar → Digital → Iniciar partida**.
2. Juega `e4` tocando el tablero: confirma que **NO anuncia jugadas por voz por defecto**.
3. Si deseas probar la opción, ve a **Ajustes** y activa **«Anunciar jugadas por voz en tablero digital»**.

### B. Tablero físico (confirmación dual + anti-eco)
1. Entra a **Jugar → Físico → Iniciar con tablero físico** (con altavoz a volumen normal).
2. Di con tu voz: **«Caballo a efe tres»**.
3. Verifica que la app:
   - Anuncia primero tu jugada: *«Has jugado caballo a efe tres.»*
   - Anuncia después la respuesta del rival sin cortarse ni escucharse a sí misma.
4. Prueba **«Hache tres»**, **«A ce tres»** (debe preguntar confirmación, nunca mover silenciosamente `c3`), **«Peón a e cinco»** en jugada 1 (debe explicar que es ilegal sin cambiarla por otra jugada) y **«Retrocede la jugada»**.

### C. Partida a ciegas (sin tablero + oferta de retroceso)
1. Entra a **Inicio → Partida a ciegas → Iniciar partida a ciegas**.
2. Confirma que **NO aparece ningún tablero visual**.
3. Juega `1. e4` por voz. En la jugada 2, di a propósito una jugada ilegal (p. ej. **«Alfil a hache seis»**):
   - Verifica que indica el **número de jugada**, explica por qué no es posible y pregunta **«¿Deseas retroceder la jugada?»**.
4. Prueba los comandos: **«Repite la última jugada»**, **«Retrocede»**, **«Pausa»**, **«Continúa»** y **«Nueva partida»**.

---

## Qué enviarme después de tus pruebas
- Modelo de tu celular y versión de Android.
- Resultado de las 10 frases de calibración (`X / 10` y latencia en `ms`), y si `AEC`/`NS` aparecen en `SÍ`.
- Si hubo alguna frase que falló al primer intento (especialmente `h3` vs `c3` o eco del altavoz).
