# Preferencias de producto confirmadas — Chess Voice

1. **Control de micrófono dual:**
   - **Modo automático durante el turno del usuario:** escucha activa automática con bloqueo anti-auto-escucha mientras la app reproduce voz (TTS/Piper).
   - **Modo manual mediante botón:** control explícito *Push-to-Talk* / botón de micrófono para entornos ruidosos o partida con tablero físico.
2. **Menú principal de selección de modalidades:** pantalla inicial clara para elegir entre modalidades (Tablero digital, Entrenamiento con tablero físico, Práctica/Personalidades, PGN/Historial y Ajustes).
3. **Tablero digital y modalidad con tablero físico:** soporte completo tanto para interacción táctil/visual en pantalla como para juego manos libres con tablero real usando voz y confirmación auditiva.
4. **Relojes configurables:** soporte para partidas con reloj (controles con incremento) y partidas sin límite de tiempo.
5. **Arquitectura 100 % offline:** todos los módulos (reglas, motor, personalidades, reconocimiento/síntesis de voz y almacenamiento local) operan sin conexión a Internet ni dependencia de PC.
6. **Entrega incremental:** priorizar un primer APK usable en Fase 1 sin retrasarlo por motores pesados, voz o la creación completa de las 190 personalidades.

## Aplicación progresiva por fases

- **Fase 1 (actual):** núcleo de ajedrez (`:core-chess`), primer tablero funcional minimalista (`cburnett` GPLv2+), arquitectura modular con contratos preparados (`:core-engine`, `:core-personalities`, `:core-voice`, `:core-data`) y validación completa (`Perft` + APK funcional).
- **Fase 2:** compilación NDK de Stockfish (y Rodent IV) + `:core-engine` con soporte real `arm64-v8a` / `armeabi-v7a` / `x86_64` y relojes de partida.
- **Fase 3:** menú principal de modalidades, sistema incremental de personalidades y editor local en `:core-personalities` + `:core-data` (Room).
- **Fase 4:** pipeline de voz offline en español (`:core-voice`) con modo automático en turno del usuario + botón manual + bloqueo anti-eco + modalidad de tablero físico.
- **Fase 5:** calibración completa de 190 personalidades, estadísticas PGN y entrenamiento táctico offline.
