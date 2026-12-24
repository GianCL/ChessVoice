# Análisis del nivel Principiante (650 Elo nominal) y alternativas para niños y principiantes

> **Documento técnico de AUT-CHESSVOICE-10B** — Conserva intactas las 16 personalidades originales de `Reyes del Ajedrez v1.2` y documenta el diagnóstico real observado en calibración PC junto con alternativas reproducibles para futuras iteraciones.

---

## 1. Discrepancia observada (hechos verificados en calibración PC)

Durante las rondas de calibración en PC con `Rodent IV 0.33` (`AUT-CHESSVOICE-09` y pase de validación de `AUT-CHESSVOICE-10` con 60 partidas a 200 ms/jugada), el perfil **`principiante` (*Lucas Soto*)**, configurado con un objetivo nominal de **`650 Elo`**, rindió muy por encima de su etiqueta:

| Perfil | Elo nominal | Elo observado (35 ms, AUT-09, n=20/perfil) | Elo observado (200 ms, AUT-10, n=12/perfil) | Diferencia nominal vs observado |
|---|---:|---:|---:|---:|
| **`principiante` (*Lucas Soto*)** | **650** | **~1026** (IC95 ±141) | **~1239** (IC95 ±185) | **+376 a +589 puntos** |
| **`lab08_nora` (*Nora Alba*)** | **720** | **~906** (IC95 ±141) | **~1023** (IC95 ±185) | **+186 a +303 puntos** |
| **`defensivo` (*Sofía Paredes*)** | **1350** | ~1259 | ~1062 | −91 a −288 (solapado con novatos a 200 ms) |

> **Nota metodológica:** Estas cifras son estimaciones relativas sobre una escala interna de anclas (`Stockfish UCI_Elo` y `Rodent IV`) con muestra reducida (`12–20` partidas por perfil) y **no equivalen a Elo FIDE**. El torneo ampliado nocturno (`≥ 100` partidas/perfil) se ejecutará por separado cuando el propietario lo autorice.

---

## 2. Causas técnicas de la sobre-fuerza del nivel Principiante

1. **Piso real de fuerza de Rodent IV (`UCI_Elo` + búsqueda quiescence):**
   - Aunque `principiante` configure `UCI_LimitStrength = true` y `UCI_Elo = 650` junto con `SearchSkill = 1` y `SlowMover = 60`, Rodent IV sigue ejecutando búsqueda alfa-beta con extensión de capturas (*quiescence search*) que evita automáticamente colgar piezas en 1 jugada.
   - A `200 ms/jugada`, el aumento de tiempo de pensamiento respecto a `35 ms` permite a Rodent IV completar más iteraciones antes de aplicar su freno interno, elevando su rendimiento efectivo desde `~1026` hasta `~1239`.
2. **Selector MultiPV con `maxStyleEvalDropCp` aún conservador:**
   - El selector de personalidad sobre `Rodent IV` elige entre líneas razonables (y el libro de aperturas básico `book_beginner` juega sus primeras 4–6 jugadas sin errores graves), por lo que un niño o principiante que se deja un caballo o una torre en 1 jugada es castigado casi de inmediato.
3. **Diferencia psicológica de un humano de 500–750 Elo:**
   - Un principiante humano real comete errores tácticos de 1 jugada (ignora una amenaza indirecta, deja una pieza sin defender o no ve un ataque doble), juega movimientos de desarrollo simples y falla remates no triviales. Los motores clásicos con *quiescence search* casi nunca producen este patrón de forma natural solo bajando `UCI_Elo`.

---

## 3. Alternativas técnicas para lograr niveles genuinamente accesibles (`400–800 Elo`)

Todas las alternativas siguientes son **100 % offline, gratuitas, sin archivos propietarios** y preservan la legalidad estricta de las jugadas y la transparencia del motor:

### Alternativa A — Modo Principiante de profundidad fija (`depth = 1` o `nodes` acotados) + tasa calibrada de descuidos tácticos humanos *(Recomendada a corto plazo)*
- **Cómo funciona:** Para perfiles con `targetElo < 850` (como `principiante` 650, `lab08_nora` 720 y futuros niveles infantiles de 400–600):
  1. Limitar la búsqueda por **nodos fijos (`go nodes N`) o `depth = 1`** (independiente de la velocidad del CPU del teléfono y del `moveTimeMs`!), evitando que a `200 ms` o en un celular potente el rival suba `+300 Elo`.
  2. Evaluar con `MultiPV = 6..10` o evaluar las jugadas legales con `LocalAlphaBetaEngine` en modo 1-ply / sin *quiescence* profunda.
  3. Aplicar una distribución **Softmax de temperatura controlada** (`T` escalada por `targetElo`) con una probabilidad explícita de «descuido humano» (`blunderRate` p. ej. 15–25 % en 500–650 Elo, permitiendo errores de `150–450 cp`, pero **evitando siempre jugadas absurdas repetitivas** y manteniendo afinidad por jugadas naturales de desarrollo).
  4. Desactivar o acortar el libro de aperturas a 1–2 jugadas muy simples en `< 650 Elo`.
- **Ventajas:** Coste de APK `0 B`, latencia `< 30 ms`, fuerza **constante entre PC y celulares rápidos o lentos**, reproducible y calibrable en el torneo nocturno.
- **Riesgo a vigilar:** Calibrar la temperatura para que el rival no juegue al azar completo, sino «como un aprendiz real» (captura piezas regaladas ~70 % de las veces, pero a veces pasa por alto horquillas o clavadas).

### Alternativa B — Evaluador ligero sin *quiescence* en `:core-engine` (`BeginnerHumanizedEngine` basado en `LocalAlphaBetaEngine`)
- **Cómo funciona:** Un modo dedicado dentro de `:core-engine` que valora material + tablas posicionales básicas a 1 ply con «miopía táctica» configurable (p. ej., solo revisa recapturas con probabilidad `p`, descuida amenazas de rayos X o descubiertos).
- **Ventajas:** Cero dependencia de peculiaridades de `UCI_LimitStrength` en motores fuertes; comportamiento muy humano para niños de 400–700 Elo; consumo mínimo de batería y RAM.
- **Consideración:** Debe identificarse claramente en metadatos (`rodent`/`beginner-humanized`) sin confundirse con fallo de Stockfish/Rodent.

### Alternativa C — Paquete descargable opcional **Maia-2** (1100 Elo) para transición principiante → club *(A mediano plazo)*
- **Cómo funciona:** Maia-2 (`1100` Elo humano de Lichess) imita muy bien errores humanos en el rango `900–1200`, aunque sigue siendo demasiado fuerte para un niño que recién aprende a mover las piezas (`400–650 Elo`).
- **Conclusión:** Maia-2 es un excelente complemento futuro para el rango `950–1500`, pero **no sustituye** a la Alternativa A/B para el tramo infantil y principiante puro (`400–800 Elo`).

---

## 4. Plan recomendado para la siguiente iteración (post-v1.2)

1. Conservar intactas las **16 personalidades actuales** en `Reyes del Ajedrez v1.2` para la prueba del propietario.
2. En el **torneo nocturno independiente** (cuando se autorice), medir primero la línea base completa (`≥ 100` partidas/perfil) de las 16 personalidades actuales para obtener intervalos de confianza estrechos (`±40–50 Elo`).
3. Implementar la **Alternativa A** (`go nodes` / `depth` acotado + Softmax humanizado por `targetElo < 850`) en una rama posterior y verificar con torneo reproducible que `principiante` (650) y los futuros perfiles infantiles queden claramente escalonados debajo de `lab08_nora` (720) y `equilibrado` (1150).
