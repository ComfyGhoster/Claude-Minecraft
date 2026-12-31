# Proyecto: Claude Minecraft

Carpeta principal para crear mods de Minecraft con Claude Code: la serie de mods "Comfy's".

## Sobre el usuario
- Es principiante con Claude Code y con la creación de mods.
- Responder siempre en español y explicar cada paso con detalle (qué se hace y por qué).
- Quiere aprender poco a poco Git/GitHub, VS Code y el lenguaje Java: al trabajar, explicar brevemente
  los conceptos que vayan saliendo (clase, método, evento, commit, push...), sin soltar toda la teoría de golpe.

## Entorno
- Windows 11 Pro (desde noviembre de 2026; antes Windows 10), PowerShell.
- Java 21 (Eclipse Temurin JDK), la versión que exige Minecraft 1.21.1 (`java -version`).
- VS Code con las extensiones de Java y Gradle (Extension Pack for Java, Gradle for Java).
- Launcher: Modrinth App.

## Los mods
- Todos para Minecraft 1.21.1 con NeoForge 21.1.x, compilados con Gradle 9.2.1 (ModDevGradle).
- Cada mod está en su carpeta `comfys-<nombre>/` (combat, companions, voice, thoughts...).
- Comandos, desde la carpeta del mod:
  - `.\gradlew.bat build` → genera el mod en `build\libs\<mod_id>-<versión>.jar`.
  - `.\gradlew.bat runClient` → abre un Minecraft de pruebas con el mod cargado (carpeta `run/`).
- La versión y el nombre del mod se cambian en `gradle.properties`.

## Repositorio Git / GitHub
- Toda la carpeta está en el repositorio PÚBLICO https://github.com/ComfyGhoster/Claude-Minecraft (rama `main`).
- Al ser público: nunca subir claves ni tokens (Modrinth, ElevenLabs, GitHub...). Revisar antes de cada commit.
- `build/`, `.gradle/` y `run/` de cada mod no se suben (están en su `.gitignore`).
- El usuario autorizó (2026-12-30) hacer commit y push cuando un cambio esté terminado y probado: un commit por mod,
  mensajes `tipo(mod): qué cambia` en español. Nunca `push --force` ni reescribir el historial sin preguntar.
- Le estamos enseñando GitHub poco a poco: `GUIA-GITHUB.md`.

## Modrinth API
- Base: `https://api.modrinth.com/v2` (documentación: https://docs.modrinth.com/api/)
- Leer datos (buscar mods, versiones, etc.) NO necesita clave.
- Hay que enviar siempre un `User-Agent` identificativo.
- Para publicar mods más adelante se necesitará un Personal Access Token (PAT) guardado en la
  variable de entorno `MODRINTH_TOKEN`. Nunca escribir el token en archivos del proyecto.
- Funciones de ayuda en `herramientas/modrinth.ps1`.

## Estructura
- `herramientas/` — scripts de ayuda.
- `comfys-*/` — un mod por carpeta.
