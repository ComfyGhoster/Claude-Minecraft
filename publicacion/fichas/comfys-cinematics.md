# Comfy's Cinematics

## Para el formulario de CurseForge

| Campo | Qué poner |
|---|---|
| Name | Comfy's Cinematics |
| Summary | Short in-game cinematics when you join a world, sleep, die, teleport or meet a zombie horde, with black bars. |
| Avatar | `publicacion/iconos/comfys-cinematics.png` |
| Main category | Cosmetic |
| Additional categories | Adventure and RPG |
| License | All Rights Reserved |
| Archivo | `comfys-cinematics/build/libs/comfyscinematics-0.1.0.jar` |
| Release type | Beta |
| Game version | 1.21.1, NeoForge, Java 21 |
| Environment | Client (optional on the server) |

**Relations (dependencias)**

| Mod | Tipo |
|---|---|
| playerAnimator | Required Dependency |

## Descripción (copiar desde aquí)

**Comfy's Cinematics** adds short scenes with a directed camera to the moments that matter in your world.

### Cinematics
- **Entering a world:** a clean loading screen that waits for the terrain, then a camera flight around your character.
- **Your first time in a world:** you fall from above the clouds, steer on the way down, land and get up. You take no damage while it lasts.
- **Dying:** the camera rises over the scene and you respawn on your own, without the Respawn / Title Screen window.
- **Sleeping:** instead of jumping straight to the morning, you watch the night go by. The moon, the stars and the clouds race across the sky until the sun rises, and you get up. It takes about 7 seconds.
- **Zombie hordes:** a quick look at the zombies, just over a second long, when many of them are near and in sight.
- **Teleports:** a gust of wind, leaves and light. On long ones under open sky, the camera flies down from the clouds to you.

### Made not to get in the way
- Space or Esc skips the cinematics, except the first fall.
- If something hurts you during the horde, teleport or sleep scene, you go back to your view right away.
- Windows that other mods open during a cinematic wait until it ends.
- In single player, the game is paused during most of them, but not while you sleep.
- Each cinematic can be turned off, and you can change the horde size, the height of the black bars and the strength of the teleport effect.

### Client and server
The mod works on the client alone, on any server. The first fall and the teleport effects also need it on the server, and so do players who are awake to see the sky speed up while others sleep; with it, other players see you fall and see your teleports.

### Good to know
- The sleep scene is only visual. The world skips the night as usual, so time, weather and phantoms work the same.
- Hardcore worlds keep the normal death window.
- With Comfy's Camera, cinematics end by flying to the view you were using. With Comfy's Voice, your character screams during the first fall. Both are optional.

### Requirements
- playerAnimator.

---

## Español

**Comfy's Cinematics** añade escenas cortas, con cámara dirigida, a los momentos importantes de tu mundo.

- **Entrar a un mundo:** una pantalla de carga limpia que espera al terreno y un vuelo de cámara alrededor de tu personaje.
- **Tu primera vez en un mundo:** caes desde encima de las nubes, puedes moverte mientras caes, aterrizas y te levantas. No recibes daño mientras dura.
- **Morir:** la cámara se eleva sobre la escena y reapareces sin pulsar nada, sin la ventana de Reaparecer / Menú principal.
- **Dormir:** en vez de saltar de golpe a la mañana, ves pasar la noche. La luna, las estrellas y las nubes cruzan el cielo a toda velocidad hasta que sale el sol, y te levantas. Dura unos 7 segundos.
- **Hordas de zombis:** un vistazo rápido a los zombis, de poco más de un segundo, cuando hay muchos cerca y a la vista.
- **Teletransportes:** una ráfaga de viento, hojas y luz. En los largos a cielo abierto, la cámara baja volando desde las nubes hasta ti.

Espacio o Esc omiten las cinemáticas, salvo la primera caída. Si algo te hace daño durante la de la horda, la del teletransporte o la de dormir, vuelves enseguida a tu vista. Las ventanas que otros mods abran a mitad de una cinemática esperan a que acabe. En un jugador, el juego se pausa durante casi todas, pero no mientras duermes. Cada una se puede apagar, y se puede cambiar el tamaño de la horda, la altura de las franjas negras y la fuerza del efecto de teletransporte.

Funciona solo en el cliente, en cualquier servidor. La primera caída y los efectos de teletransporte necesitan el mod también en el servidor, igual que ver acelerarse el cielo si estás despierto mientras otros duermen; así, los demás jugadores te ven caer y ven tus teletransportes.

La escena de dormir es solo visual: el mundo se salta la noche como siempre, así que la hora, el clima y los fantasmas funcionan igual.

Los mundos en modo extremo conservan la ventana de muerte normal. Con Comfy's Camera, las cinemáticas acaban volando hasta la vista que usabas. Con Comfy's Voice, tu personaje grita en la primera caída. Los dos son opcionales. Necesita playerAnimator.
