# Comfy's Thoughts

Mod de NeoForge 1.21.1 de la serie "Comfy's". Tu personaje piensa en voz alta: una frase hablada (voz de ElevenLabs, siempre en
inglés) con su subtítulo traducido al idioma del juego, según lo que pase en la partida. 21 situaciones y 76 frases.

## Qué pasa mientras el personaje habla
- **La voz** suena pegada a la cámara: el Mixin de `SoundEngine.updateSource` la coloca en cada fotograma donde está el oído, así
  suena siempre a su volumen, también en tercera persona, en las cinemáticas y yendo muy rápido.
- **Bajan los demás sonidos:** un 45 % (`duckAmount`) y la música un 25 % (`musicDuckAmount`). Entra en 0,9 s y sale en 1,8 s. Se hace con
  un Mixin sobre `SoundEngine.getVolume`; se libra la categoría `VOICE`, que es la de los pensamientos.
- **Bordes oscuros:** solo los bordes y las esquinas (`textures/gui/vignette.png`, la genera `herramientas/generar-vineta.ps1`). No salen
  con la frase de entrar al mundo.
- **Pequeño zoom:** del 3,5 al 5 %, solo en pensamientos tranquilos y nunca en combate (herido hace poco, atacando a un ser, o un
  monstruo a menos de 10 bloques).
- **Subtítulo:** texto blanco sin fondo, con la clave `comfysthoughts.thought.<id>.<n>`.

Los gritos de combate y las frases al matar solo llevan voz y subtítulo.

## Reglas
- Cada situación tiene su probabilidad (ver `Thought.java`): casi todas 70 %; combate y matar, 50 %; diamante 30 % (el primero de cada mundo,
  100 %); caída crítica y poner una luz 85 %; herramienta rota 100 %.
- Pausa general de 20 s entre pensamientos, y una pausa propia por situación. No esperan la general: entrar al mundo, reaparecer, Nether,
  End, poner una luz, herramienta rota, combate y matar.
- Nunca suenan dos a la vez; solo la herramienta rota corta al que esté sonando. No se repite la misma variante dos veces seguidas.
- **Oscuridad (`dark`):** solo bajo tierra (sin cielo y a más de 5 bloques bajo la superficie), 3 segundos seguidos con poca luz.
- **Poner una luz (`dark_relief`):** en los 30 s siguientes a una frase `dark`, si la luz de bloque sube a 8 o más (y al menos 5 más que antes).
- **Noche y amanecer:** no se dicen dentro de una cueva. **Lluvia:** solo cuando empieza, si llueve donde estás (no en el desierto ni en
  la nieve) y no estás en una cueva.
- **Diamante:** al recoger uno, al sacarlo de un cofre o al mirar una mena a menos de 10 bloques; pausa de 180 s. Los mundos en los que ya
  viste el primero se guardan en `config/comfysthoughts-memory.json`.
- **Combate:** al atacar a una criatura hostil con la mano vacía o un arma; pausa de 15 s. Mientras suena, Comfy's Voice calla su gruñido.
- **Matar a un enemigo:** el servidor avisa (`KillPayload`); suena 1,2 s después, con pausa de 30 s.
- **Herramienta gastada (`tool_low`):** una vez por herramienta, al bajar del 10 %.
- **Herramienta rota (`tool_broken`):** el servidor avisa (`ToolBrokenPayload`) desde un Mixin en `LivingEntity.onEquippedItemBroken`
  (el `PlayerDestroyItemEvent` de NeoForge no salta al romperse un pico o una espada en 1.21.1).

## Cliente y servidor
Funciona solo en el cliente, en cualquier servidor. Si el servidor también lo tiene, además suenan las frases de herramienta rota y de matar
a un enemigo. Quien no tenga el mod puede entrar igual a un servidor que lo tiene. Por eso los sonidos NO se apuntan en el registro del
juego (NeoForge echaría a quien no los tenga) y los paquetes son opcionales y solo se mandan a quien los entiende.

## Opciones
`config/comfysthoughts-client.toml` (o Mods → Comfy's Thoughts → Config): volumen, subtítulos, pausas, efectos, umbrales (vida, hambre,
luz...) y la probabilidad de cada situación (`<situacion>Chance`). `/thought <id>` hace sonar un pensamiento al momento.

## Con otros mods (todo opcional, por reflexión)
- **Comfy's Voice, Companions, Tales y Cinematics** llaman a `ThoughtsApi`: no cambiar sus nombres.
- **Cinematics** lanza las frases de entrar al mundo y de reaparecer con su cinemática. Si esa cinemática está apagada, las lanza Thoughts.
- **Movements y HUD:** el subtítulo sube si tapan la parte de abajo. **Cinematic Respawn:** se espera a que acabe su animación.

## Estructura
- `Thought.java` — lista de situaciones (id, nº de variantes, probabilidad, zoom, pausas).
- `ThoughtTriggers.java` — detecta cada situación (cliente, cada tick).
- `ThoughtManager.java` — decide si suena (reglas), reproduce y detecta cuándo termina.
- `ThoughtFx.java` — rampas de los efectos (volumen, bordes, zoom). `ThoughtOverlay.java` — dibuja los bordes y el texto.
- `HeadSoundInstance.java` — la voz pegada a la cámara. `ModSounds.java` — la lista de sonidos.
- `ThoughtMemory.java` — recuerda el primer diamante por mundo.
- `ModNetwork.java`, `ServerEvents.java` y los `*Payload.java` — los dos avisos del servidor.
- `mixin/` — `SoundEngineMixin` (cliente) y `LivingEntityMixin` (servidor).
- `herramientas/convertir-audios.ps1` — convierte los MP3 de ElevenLabs a `.ogg` (mono, sin silencios, -20 LUFS).
- `guion-elevenlabs*.md` — frases y tags usados para generar los audios.

## Añadir una situación nueva
1. Grábala en ElevenLabs en una carpeta (ej. `Dormir`) y añade la carpeta a `convertir-audios.ps1`.
2. Añade el valor en `Thought.java` y sus entradas en `sounds.json`.
3. Añade las claves `comfysthoughts.thought.<id>.<n>` a TODOS los archivos de `lang/`, y el nombre de su opción a los de inglés y español.
4. Añade el detector en `ThoughtTriggers.java`.

## Compilar
`.\gradlew.bat build` → el jar queda en `build/libs/`. Para probar sin tocar tu instancia: `.\gradlew.bat runClient`.
