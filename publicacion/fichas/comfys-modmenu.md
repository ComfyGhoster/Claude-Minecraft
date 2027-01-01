# Comfy's Mod Menu

## Para el formulario de CurseForge

| Campo | Qué poner |
|---|---|
| Name | Comfy's Mod Menu |
| Summary | A cleaner mod list with search, filters and on/off switches, plus a shop to find and install Modrinth content in game. |
| Avatar | `publicacion/iconos/comfys-modmenu.png` |
| Main category | Utility & QoL |
| Additional categories | (ninguna) |
| License | All Rights Reserved |
| Archivo | `comfys-modmenu/build/libs/comfysmodmenu-0.1.0.jar` |
| Release type | Beta |
| Game version | 1.21.1, NeoForge, Java 21 |
| Environment | Client |

**Relations (dependencias)**

| Mod | Tipo |
|---|---|
| (ninguna) | |

## Descripción (copiar desde aquí)

**Comfy's Mod Menu** replaces the Mods screen with one that is easier to use, and adds a shop to find new mods without leaving the game.

### Mod list
- Search, filters and categories, with icons, versions, authors and descriptions.
- Edit the settings of every mod that uses NeoForge config files, or open its own settings screen.
- See the Modrinth page and pictures of each mod, and which ones have a new version.
- **Update a mod or switch to any of its versions**, newer or older, and read what changed in each one. Mods that must match, such as Iris and Sodium, change together, and you see the full list before you accept.
- **Crash notice:** if the game crashes after you changed mods, a window lists what you changed, marks the ones named in the crash report, and can put your previous versions back.
- Turn mods off and on. A mod that another one needs can't be turned off by mistake.

### Shop
- **Explore:** hidden gems with few downloads, new mods on the rise, picks based on the mods you already have, and a random category. It changes every time you start the game, and you can shuffle it.
- Search Modrinth for mods, data packs, resource packs, shaders and modpacks.
- Filter by loader, game version, category, client or server side, and open source. Right click a tag to exclude it.
- It starts with what works in your game. You can browse everything else, but only compatible files can be installed. Modpacks are installed from your launcher.
- Before installing, you see the files, their size and the other mods it needs. Nothing is downloaded until you accept.
- Every download is checked, and it isn't installed if the game would be missing something to start.
- **New mods load after you restart the game.** Until then you can undo the install.
- Resource packs and shaders are ready without a restart. For a data pack, you choose the world.

Light and night mode included.

### What it does outside the game
- **Internet:** it connects only to Modrinth (api.modrinth.com and cdn.modrinth.com). To find pages, updates and picks for you it sends the fingerprints (hashes) of your mod files and the pages they belong to. It sends nothing about you, and you can turn it all off with the "Connect to Modrinth" option.
- **Files:** what you install goes to the game folder it belongs to: mods, resourcepacks, shaderpacks, or the datapacks folder of the world you choose. Turning a mod off adds ".disabled" to its file name when the game closes. New versions of a mod are also swapped in when the game closes, and the old file is kept in comfysmodmenu/old-versions. On Windows, a small Java helper from this same mod does it, because the files are in use until then. After you change mods, another small helper waits for the game to close, so it can show the crash notice. Neither one uses the internet.

### Requirements
- NeoForge 21.1 or newer for 1.21.1. Client only: the server does not need it.
- Shaders need a shader mod such as Iris.
- Everything in the shop is made by other people. Install only what you trust.

Not affiliated with Modrinth.

---

## Español

**Comfy's Mod Menu** cambia la pantalla de Mods por otra más cómoda y añade una tienda para encontrar mods sin salir del juego.

- Buscador, filtros y categorías, con iconos, versiones y descripciones.
- Ajustes de cada mod, su página de Modrinth, sus fotos y avisos de versión nueva.
- **Actualiza un mod o cambia a cualquiera de sus versiones**, más nueva o más vieja, y lee qué cambió en cada una. Los que tienen que ir a juego, como Iris y Sodium, cambian juntos, y ves la lista completa antes de aceptar.
- **Aviso de fallo:** si el juego falla después de cambiar mods, una ventana dice cuáles cambiaste, marca los que salen en el informe y permite volver a las versiones de antes.
- Apaga y enciende mods. Uno que otro necesita no se puede apagar por error.
- **Explorar:** joyas ocultas con pocas descargas, mods nuevos que despegan, otros según los que ya tienes y una categoría al azar. Cambia cada vez que abres el juego y puedes barajar.
- **Tienda:** busca en Modrinth mods, paquetes de datos, paquetes de recursos, shaders y modpacks.
- **Filtros:** cargador, versión del juego, categorías, cliente o servidor y código abierto. Con el clic derecho excluyes una etiqueta. Puedes mirar todo, pero solo instalar lo que funciona en tu juego. Los modpacks se instalan desde tu launcher.
- Antes de instalar ves los archivos, su tamaño y los otros mods que necesita. Cada descarga se comprueba.
- **Los mods nuevos se cargan al reiniciar el juego.** Hasta entonces puedes quitarlos.
- Los paquetes de recursos y los shaders no piden reiniciar. Para un paquete de datos eliges el mundo.
- Modo claro y modo noche.

**Internet:** solo se conecta a Modrinth. Para encontrar las páginas y las versiones envía la huella de los archivos de tus mods, nada sobre ti, y se puede apagar.

**Archivos:** guarda cada cosa en su carpeta del juego: mods, resourcepacks, shaderpacks, o los datapacks del mundo que elijas. Al apagar uno, añade ".disabled" a su nombre cuando se cierra el juego; las versiones nuevas también se ponen al cerrar, y la vieja se guarda en comfysmodmenu/old-versions. En Windows lo hace un pequeño programa Java de este mismo mod; otro espera a que el juego se cierre para dar el aviso de fallo. Ninguno usa internet.

Solo va en el cliente. Los mods de la tienda los hacen otras personas: instala solo los que te den confianza. Sin relación con Modrinth.
