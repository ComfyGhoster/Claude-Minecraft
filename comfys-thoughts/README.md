# Comfy's Thoughts

Mod de NeoForge 1.21.1 de la serie "Comfy's". Tu personaje piensa en voz alta: una frase hablada (voz IA de
ElevenLabs, en inglés) con su subtítulo traducido al idioma del juego, según lo que pase en la partida.

## Qué hace mientras el personaje habla
- **Ducking:** baja un 75 % el volumen de TODOS los demás sonidos (música incluida). Entra en 0,3 s y sale en 1,4 s.
  Se hace con un Mixin sobre `SoundEngine.getVolume`; el pensamiento va en la categoría `VOICE` (la única exenta).
- **Viñeta:** solo oscurece los bordes: el 80 % central de la pantalla queda intacto y las esquinas llegan a negro puro
  (`textures/gui/vignette.png`, la genera `herramientas/generar-vineta.ps1`; intensidad con `vignetteIntensity`).
- **Zoom:** el campo de visión baja un 3,5-5 % solo en pensamientos tranquilos y nunca en combate
  (herido hace poco, atacando a un ser, o un monstruo a menos de 10 bloques).
- **Subtítulo:** texto blanco, sin fondo ni cursiva, con la fuente por defecto de Minecraft (la cambia un resource pack), con la clave `comfysthoughts.thought.<id>.<n>`.

## Reglas
- Cada pensamiento suena con **70 %** de probabilidad (herramienta rota 100 %, diamante: primera vez 100 % y luego 30 %).
- Pausa general de 20 s entre pensamientos y pausa propia por situación (ver `Thought.java`).
- Nunca se pisan dos pensamientos; solo la herramienta rota corta al que esté sonando.
- Variante aleatoria sin repetir la anterior.
- `dark` solo bajo tierra (sin cielo y a más de 5 bloques bajo la superficie), no en bosques de noche.
- Diamante: al recoger uno o al mirar una mena a menos de 10 bloques; pausa de 180 s entre uno y otro.
  El mundo en el que ya viste tu primer diamante se guarda en `config/comfysthoughts-memory.json`.
- **Cuarta pared (`dark_relief`, 5 audios, 85 %):** tras terminar una frase `dark`, durante 30 s (`darkReliefWindowSeconds`)
  se vigila la luz de BLOQUE a la altura de los ojos; si sube a 8+ (y al menos 5 más que antes) estando bajo tierra,
  responde ("That's what I'm talking about!") con ~0,7 s de retraso. Detecta antorchas, linternas, lava... sin lista de objetos.
- **Combate (`combat`, 8 audios, 65 %):** al atacar con la mano vacía o un arma teniendo delante un ser vivo (cursor sobre
  él, o cercano y de frente si el cursor no apunta a nada, para los golpes en arco de Better Combat). Una tirada por
  oportunidad y pausa de 8 s (`combatCooldownSeconds`). Solo subtítulo: SIN bajar el volumen, viñeta ni zoom, y NO inicia la
  pausa general. Mientras suena, Comfy's Voice no reproduce su gruñido de ataque (`ThoughtsApi.onAttackClick`, que Voice
  consulta por reflexión desde `ThoughtsCompat`; hay que actualizar los dos jars a la vez).
- **Matar enemigo (`kill`, 3 audios, 50 %):** el servidor avisa (`KillPayload`) al morir un `Enemy` a manos del jugador;
  suena 1,2 s después, con pausa de 30 s. Sin efectos de cine.
- Poca durabilidad (`tool_low`, 3 audios, carpeta "Herramienta rota"): una sola vez por herramienta cuando el objeto de la
  mano baja del 10 % (`toolLowDurabilityPercent`), si tiene 30+ de durabilidad total. Probabilidad normal (70 %).
- Herramienta destruida (`tool_broken`, 6 audios, carpeta "Herramienta destruida"): 100 %. Un Mixin en `LivingEntity.onEquippedItemBroken` (servidor) avisa al cliente con `ToolBrokenPayload`.
  (`PlayerDestroyItemEvent` de NeoForge NO salta al romperse un pico o una espada en 1.21.1.)

## Opciones
`config/comfysthoughts-client.toml` (o Mods → Comfy's Thoughts → Config): volumen, subtítulos, pausa general, ducking,
viñeta, zoom, umbrales (vida, hambre, luz...) y la probabilidad de cada situación (`<situacion>Chance`).

## Estructura
- `Thought.java` — lista de situaciones (id, nº de variantes, probabilidad, zoom, pausas).
- `ThoughtTriggers.java` — detecta cada situación (cliente, cada tick).
- `ThoughtManager.java` — decide si suena (reglas), reproduce y detecta cuándo termina.
- `ThoughtFx.java` — rampas de los efectos (ducking, viñeta, zoom). `ThoughtOverlay.java` — dibuja viñeta y texto.
- `ThoughtMemory.java` — recuerda el primer diamante por mundo.
- `mixin/` — `SoundEngineMixin` (cliente) y `LivingEntityMixin` (servidor).
- `herramientas/convertir-audios.ps1` — convierte los MP3 de ElevenLabs a `.ogg` (mono, sin silencios, -20 LUFS).
- `guion-elevenlabs*.md` — frases y tags usados para generar los audios.

## Añadir una situación nueva
1. Grábala en ElevenLabs en una carpeta (ej. `Dormir`) y añade la carpeta a `convertir-audios.ps1`.
2. Añade el valor en `Thought.java` y sus entradas en `sounds.json`.
3. Añade las claves `comfysthoughts.thought.<id>.<n>` a TODOS los archivos de `lang/`.
4. Añade el detector en `ThoughtTriggers.java`.

## Compilar
`.\gradlew.bat build` → el jar queda en `build/libs/`. Para probar sin tocar tu instancia: `.\gradlew.bat runClient`.
