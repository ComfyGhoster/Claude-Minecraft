# Proyecto: Claude Minecraft

Carpeta principal para crear mods de Minecraft con Claude Code.

## Sobre el usuario
- Es principiante con Claude Code y con la creación de mods.
- Responder siempre en español y explicar cada paso con detalle (qué se hace y por qué).

## Entorno
- Windows 10, PowerShell.
- Java 25 instalado (`java -version`).
- Launcher: Modrinth App.

## Modrinth API
- Base: `https://api.modrinth.com/v2` (documentación: https://docs.modrinth.com/api/)
- Leer datos (buscar mods, versiones, etc.) NO necesita clave.
- Hay que enviar siempre un `User-Agent` identificativo.
- Para publicar mods más adelante se necesitará un Personal Access Token (PAT) guardado en la
  variable de entorno `MODRINTH_TOKEN`. Nunca escribir el token en archivos del proyecto.
- Funciones de ayuda en `herramientas/modrinth.ps1`.

## Estructura
- `herramientas/` — scripts de ayuda.
- Cada mod irá en su propia subcarpeta.
