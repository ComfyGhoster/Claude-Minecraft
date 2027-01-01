# Guía para publicar en CurseForge

Cada mod tiene su ficha en `publicacion/fichas/`, con los datos del formulario y la descripción para copiar y pegar.
Los iconos (400×400) están en `publicacion/iconos/`.

## Antes de empezar

1. **Capturas.** CurseForge las pide en la pestaña *Images*. Haz 3 o 4 por mod, jugando de verdad.
2. **Prueba los jars** en tu juego. Lo que se sube es lo que descargará la gente.

## Orden de subida

Sube **Comfy's Core primero** y espera a que lo aprueben: los demás lo piden, y no puedes ponerlo como dependencia
hasta que exista.

1. Comfy's Core
2. Los que no dependen de Core: mira *Relations* en la ficha de cada uno (HUD, Atmosphere, Mod Menu...)
3. Comfy's Animations, Comfy's Movements, Comfy's Combat, Comfy's Scary Monsters y Comfy's Tales (dependen de Core)
4. Comfy's Melodies, Comfy's Voice, Comfy's First Person, Comfy's Camera, Comfy's Cinematics,
   Comfy's Thoughts y Comfy's Monitor, según las dependencias de su ficha

## Pasos para cada mod

1. Entra en https://authors.curseforge.com y pulsa **Create Project** → Minecraft → **Mods**.
2. Rellena *Name*, *Summary*, categorías y licencia con la tabla de la ficha, y sube el icono.
3. Pega la descripción (inglés y español).
4. En **Files** → *Upload file*, sube el `.jar` de la ficha. Marca **NeoForge**, **1.21.1**, **Java 21** y tipo **Beta**.
5. En **Relations**, añade las dependencias de la ficha.
6. Envía a revisión. Una persona de CurseForge lo mira; si pide un cambio, te llega por correo.

## Si te preguntan los moderadores

- **bendy-lib** va dentro de Comfy's Core con el sistema *Jar-in-Jar* de NeoForge. Es de KosmX, con licencia MIT, y no está
  en CurseForge para 1.21.1. La licencia va dentro del archivo.
- **La música de Melodies y las voces de Voice y Thoughts** se generaron con ElevenLabs, con un plan de pago que permite publicarlas.
- **Comfy's Mod Menu** se conecta a internet, solo a Modrinth (`api.modrinth.com` y `cdn.modrinth.com`).
  CurseForge permite descargar mods desde ahí. Solo descarga cuando el jugador acepta, y comprueba cada archivo.
- **Comfy's Monitor** solo se conecta a Modrinth si el jugador pulsa un botón de *Análisis* y acepta el aviso. Envía las huellas (SHA-1) de
  los archivos de los mods para saber sus nombres y versiones; no descarga archivos.
- **Comfy's Mod Menu** también abre un momento el Java del propio juego al cerrarlo, para añadir `.disabled` al nombre de los
  mods apagados y poner las versiones cambiadas (ya descargadas y comprobadas). El código va dentro del jar (`ApplyAfterExit`): no usa internet.
- **Comfy's Mod Menu**, tras cambiar mods, abre al arrancar otro Java pequeño (`CrashNotice`) que espera a que el juego se cierre. Si falló, enseña
  una ventana con los mods cambiados y un botón para volver a los de antes. No usa internet ni envía nada.

## Para sacar una versión nueva

1. Cambia `mod_version` en el `gradle.properties` del mod (por ejemplo, de `0.1.0` a `0.1.1`).
2. Compila con `.\gradlew.bat build`.
3. Sube el jar nuevo en *Files* y escribe en *Changelog* qué ha cambiado.
