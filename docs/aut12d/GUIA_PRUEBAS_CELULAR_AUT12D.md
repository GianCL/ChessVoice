# Guía rápida de pruebas en celular físico — Reyes del Ajedrez v1.2 (AUT-CHESSVOICE-12D)

**APK candidato:** `C:\Users\Gian\Desktop\ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-CANDIDATO.apk`  
**Tiempo estimado:** 5 a 10 minutos · **Sin necesidad de internet (100 % offline)**

---

## 1. Instalación segura (sin perder partidas ni ajustes)
1. Copia `ReyesDelAjedrez-1.2-VOZ-INTELIGENTE-CANDIDATO.apk` a tu celular (Redmi Note 10 Pro o Samsung Galaxy A12).
2. Instálalo **encima** de la versión anterior **sin desinstalar** (conserva el mismo `applicationId = com.chessvoice.app` y certificado oficial `CN=Chess Voice`).
3. Activa el **Modo Avión** (o desactiva Wi-Fi/datos) para comprobar el funcionamiento 100 % sin conexión.

---

## 2. Prueba rápida de arranque, sonidos y vibración (1 min)
1. Abre la app: comprueba que la pantalla de **Inicio** carga rápido y el teléfono se mantiene frío.
2. Entra a **Más → Preferencias**:
   - Verifica que en **Confirmación de jugadas por voz (Reina)** está activo **`Siempre confirmar`** por defecto.
   - En **Sonidos del tablero y vibración**, pulsa **`Probar sonido de jugada`** (debe reproducir el sonido real `move.wav` con una vibración suave opcional).

---

## 3. Calibración inteligente y verificación separada (2–3 min)
1. En **Preferencias**, toca **`Calibración inteligente y verificación de voz`**.
2. Completa la sesión **Rápida (10)** hablando con tu voz normal, sin decir «a» (p. ej. *«Hache tres»*, *«Ce tres»*, *«Caballo efe tres»*, *«De cuatro»*, *«Sí»*, *«Retrocede»*).
   - Si alguna frase falla (p. ej. *«Hache tres»* se escucha como *«Ce tres»*), pulsa **`Guardar preferencia`** (esto solo prioriza alternativas N-best localmente; no guarda audios).
3. Al terminar, toca **`Ejecutar verificación separada (10 frases)`**:
   - Estas 10 frases son distintas y **no modifican** tu perfil; anota cuántas salieron **`EXACTA`** al 1.er intento vs **`CONFIRMAR`** o **`FALLÓ`**.

---

## 4. Prueba de partida con tablero físico y confirmación de Reina (3–4 min)
1. Inicia una partida en **Modo tablero físico** (o **Partida a ciegas**) con escucha continua activada.
2. Di de forma natural (sin «a»): **`Caballo efe tres`**.
   - **Esperado:** Reina pregunta **`«¿Caballo efe tres?»`**. La pieza **NO** se mueve todavía y el motor **NO** piensa todavía.
   - Di **`Sí`** (o toca **`Confirmar (Sí)`**): suena el tablero, se ejecuta `Cf3`, el rival calcula y Reina anuncia su respuesta en formato corto (p. ej. **`«Peón de cinco.»`** o **`«Caballo ce seis.»`**).
3. Prueba una corrección natural en una sola frase:
   - Di **`Hache tres`**. Si Reina pregunta `«¿Ce tres?»` (o para probar corrección en cualquier jugada), responde **`No, hache tres`**.
   - **Esperado:** Reina pregunta **`«¿Hache tres?»`**. Di **`Sí`** y verifica que solo se ejecutó `h3` y que el historial quedó limpio.
4. Prueba una jugada ilegal (p. ej. **`Peón e cinco`** en jugada 1 o mover una pieza bloqueada):
   - **Esperado:** sonido suave de error + explicación breve de Reina indicando el número de jugada, **sin sustituirla por otra jugada legal**.
5. Prueba los comandos de voz: **`Repite`**, **`Retrocede`**, **`Adelanta`**, **`Qué jugada estamos`**, **`Pausa`**, **`Continúa`**.
6. Prueba una jugada táctil (tocando o arrastrando una pieza en el tablero digital):
   - **Esperado:** se ejecuta al instante con sonido del tablero, **sin pedir confirmación hablada**.

---

## 5. Prueba de modos de confirmación y gestión del perfil (1 min)
1. Vuelve a **Preferencias**:
   - Revisa tus preferencias confirmadas en **Perfil local de preferencias de voz**: prueba eliminar una entrada individual (`×`) o usar **`Reiniciar`**.
   - Si deseas menos preguntas, prueba **`Confirmación inteligente`** o **`Modo directo`** (incluso en modo directo, ante dudas o baja confianza Reina seguirá preguntando).
2. Anota para tu devolución:
   - ¿Qué frases fallaron con tu voz real (p. ej. `h3`, `c3`, `e4`, `b3`)?
   - ¿Notaste algún corte de voz, eco propio, lentitud o calentamiento tras 5–10 minutos?
