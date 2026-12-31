# Comfy's Monitor

## Para el formulario de CurseForge

| Campo | Qué poner |
|---|---|
| Name | Comfy's Monitor |
| Summary | Find out which mod is behind your stutters and low FPS, with an easy-to-read panel. Client-side only. |
| Avatar | `publicacion/iconos/comfys-monitor.png` |
| Main category | Utility & QoL |
| Additional categories | Performance |
| License | All Rights Reserved |
| Archivo | `comfys-monitor/build/libs/comfysmonitor-0.1.0.jar` |
| Release type | Beta |
| Game version | 1.21.1, NeoForge, Java 21 |
| Environment | Client |

**Relations (dependencias):** ninguna.

## Descripción (copiar desde aquí)

**Comfy's Monitor** shows what is slowing your game down, and which mod it comes from, in plain language.

Press **Y** to open the panel and **F6** for a small overlay in a corner (FPS, 1% low, RAM, CPU, GPU and TPS). Both keys can be changed.

### What the panel shows
- **Summary:** FPS, CPU, RAM, the graphics card and what is holding your game back right now.
- **Advice:** what you can change, based on your PC and your mods, step by step.
- **Mods:** how much of the drawing and server time each mod takes, and its stutters.
- **Stutters:** every short freeze, with the mod that was working at that moment.
- **Entities and World:** which mobs, blocks, particles, sounds, network packets and log messages are the heaviest, and the busiest chunks.
- **Memory and Graphics:** garbage collector pauses, and how long each part of the picture takes to draw.
- **Analysis:** what each mod adds, what it depends on and how long it takes to load.
- **History:** saved sessions, sorted by day, week or month. You can open them again or compare two of them. The last 100 are kept, plus every one you mark with the star.

### Automatic sessions
While you play in a world, the monitor rests for 5 minutes, measures for 10 and saves a report, and then repeats. A small REC mark shows when it is measuring. You can change both times or turn this off.

### Client-side only
Install it on your own game. Servers do not need it, and you can join any server with it. On a server you do not see the server's own times (TPS, ticks); those are measured in single player.

### Internet and privacy
- The mod does not go online on its own. There is one optional button, in **Analysis**, that asks Modrinth for each mod's description, categories and newest version. It explains what it sends and asks before doing it.
- It sends the SHA-1 hashes (fingerprints) of your mod files, the project ids Modrinth answers with, the loader (NeoForge) and the game version. It does not send your name, your folders or your reports. As with any website, Modrinth sees your IP address.
- Reports stay in the `comfysmonitor` folder of your game. Nothing is uploaded.

### Good to know
- Measuring has a cost: the panel always shows how much the monitor itself is using.
- The culprit of a stutter is an estimate, made by looking at what the game is doing many times per second. Treat it as a good clue, not as proof.
- The panel is in English and Spanish. The saved text reports are only in Spanish for now.

### Requirements
- NeoForge. No other mods are needed.

---

## Español

**Comfy's Monitor** enseña qué frena tu juego, y de qué mod viene, explicado con palabras sencillas.

Pulsa **Y** para abrir el panel y **F6** para un mini panel en una esquina (FPS, 1 % bajo, RAM, procesador, gráfica y TPS). Las dos teclas se pueden cambiar.

- **Resumen:** FPS, procesador, RAM, gráfica y qué es lo que más frena ahora mismo.
- **Consejos:** qué puedes cambiar, según tu PC y tus mods, paso a paso.
- **Mods:** cuánto tiempo de dibujo y de servidor se lleva cada uno, y sus tirones.
- **Tirones:** cada parón corto, con el mod que estaba trabajando en ese momento.
- **Entidades y Mundo:** qué mobs, bloques, partículas, sonidos, paquetes de red y mensajes del registro pesan más, y los chunks más cargados.
- **Memoria y Gráfica:** las pausas del recolector de basura y cuánto tarda en dibujarse cada parte de la imagen.
- **Análisis:** qué añade cada mod, de qué depende y cuánto tarda en cargar.
- **Histórico:** las sesiones guardadas, por días, semanas o meses. Se pueden volver a abrir y comparar de dos en dos. Se guardan las 100 últimas y todas las que marques con la estrella.

**Sesiones automáticas:** mientras juegas en un mundo, el monitor descansa 5 minutos, mide 10, guarda un informe y vuelve a empezar. Una marca REC avisa de que está midiendo. Se pueden cambiar los dos tiempos o apagarlo.

**Solo de cliente:** se instala en tu juego; los servidores no lo necesitan y puedes entrar en cualquiera con él puesto. En un servidor no verás sus tiempos (TPS y ticks): esos se miden en un jugador.

**Internet y privacidad:** el mod no se conecta por su cuenta. Hay un botón opcional, en Análisis, que pide a Modrinth la descripción, las categorías y la última versión de cada mod; explica qué envía y pregunta antes de hacerlo. Envía las huellas SHA-1 de los archivos de tus mods, los identificadores de proyecto que responde Modrinth, el cargador (NeoForge) y la versión del juego. No envía tu nombre, tus carpetas ni tus informes. Como cualquier web, Modrinth ve tu dirección IP. Los informes se quedan en la carpeta `comfysmonitor` del juego.

**Conviene saber:** medir cuesta algo, y el panel enseña siempre cuánto gasta el propio monitor. El culpable de un tirón es una estimación (se mira muchas veces por segundo qué está haciendo el juego): es una buena pista, no una prueba. El panel está en español y en inglés; los informes de texto, por ahora, solo en español. No necesita otros mods.
