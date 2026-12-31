const fs=require('fs');
const F=(o)=>{const r=o.rel.map(x=>`| ${x[0]} | ${x[1]} |`).join('\n');
fs.writeFileSync(`publicacion/fichas/${o.f}.md`,`# ${o.n}

## Para el formulario de CurseForge

| Campo | Qué poner |
|---|---|
| Name | ${o.n} |
| Summary | ${o.s} |
| Avatar | \`publicacion/iconos/${o.f}.png\` |
| Main category | ${o.c} |
| Additional categories | ${o.c2} |
| License | All Rights Reserved |
| Archivo | \`${o.f}/build/libs/${o.jar}\` |
| Release type | Beta |
| Game version | 1.21.1, NeoForge, Java 21 |
| Environment | ${o.env} |

**Relations (dependencias)**

| Mod | Tipo |
|---|---|
${r||'| (ninguna) | |'}

## Descripción (copiar desde aquí)

${o.en.trim()}

---

## Español

${o.es.trim()}
`)};
const CORE=["Comfy's Core","Required Dependency"],PA=["playerAnimator","Required Dependency"];
F({f:'comfys-core',n:"Comfy's Core",jar:'comfyscore-1.0.2.jar',s:"Shared library that lets the Comfy's mods bend elbows and knees and share first-person arms.",c:'API and Library',c2:'(ninguna)',env:'Client and Server',rel:[PA],
en:`**Comfy's Core** is the shared library used by Comfy's Combat, Comfy's Movements, Comfy's Animations and Comfy's Scary Monsters. It adds no content by itself: install it only because another mod asks for it.

### What it does
- Bent elbows and knees for player animations, with a cheaper path for far away players and an option to turn the bends off.
- First-person arms during the moves and attacks of the other Comfy's mods.
- Compatibility with Entity Model Features / Fresh Animations.
- With Sodium installed, it turns off Sodium's fast path for entity models, because that path hides the bends.

### Requirements
- NeoForge 21.1 or newer for 1.21.1.
- playerAnimator (on the client).

### Credits
Includes **bendy-lib** by KosmX (MIT License). The license text is inside the file.`,
es:`**Comfy's Core** es la librería que comparten Comfy's Combat, Comfy's Movements, Comfy's Animations y Comfy's Scary Monsters. Por sí sola no añade nada: instálala solo si otro mod la pide.

- Codos y rodillas que se doblan en las animaciones, con opción para apagarlo.
- Brazos en primera persona durante los movimientos y ataques.
- Compatible con Entity Model Features / Fresh Animations.
- Necesita playerAnimator en el cliente. Incluye **bendy-lib**, de KosmX (licencia MIT).`});
F({f:'comfys-animations',n:"Comfy's Animations",jar:'comfysanimations-0.1.0.jar',s:"A livelier player body: careful footsteps, breathing, gestures, and hands that touch the world around you.",c:'Cosmetic',c2:'Adventure and RPG',env:'Client',rel:[CORE,PA],
en:`Your character stops being a stiff puppet. **Comfy's Animations** blends every pose smoothly and makes the body react to the world, in third person and on the other players you see.

### Features
- Feet that find where they step, on slopes, stairs and slabs.
- Weight and inertia: limbs follow the body with springs instead of snapping.
- Breathing, idle gestures and a head that follows nearby creatures.
- Hands that rest on walls, reach for buttons and chests, push plants aside and hold the torch up.
- Poses for eating, climbing, riding, sneaking, balancing, wading, swimming and creative flight.
- Limping when hungry, and reactions to explosions, thunder, hard falls and sudden monsters.
- Livelier animals and villagers.

Purely visual and client-side: the server does not need it. Almost everything can be turned off in the settings.

### Requirements
- Comfy's Core and playerAnimator.`,
es:`Tu personaje deja de ser un muñeco rígido. **Comfy's Animations** suaviza todas las posturas y hace que el cuerpo reaccione al mundo.

- Pies que buscan dónde pisar en cuestas, escaleras y losas.
- Peso e inercia en brazos y piernas.
- Respiración, gestos en reposo y una cabeza que sigue a las criaturas cercanas.
- Manos que se apoyan en paredes, tocan botones y cofres, apartan plantas y alzan la antorcha.
- Posturas al comer, escalar, montar, agacharse, hacer equilibrio y nadar.
- Cojera con hambre y reacciones a explosiones, truenos, caídas y monstruos.

Solo es visual y va en el cliente: el servidor no lo necesita. Casi todo se puede apagar. Necesita Comfy's Core y playerAnimator.`});
F({f:'comfys-combat',n:"Comfy's Combat",jar:'comfyscombat-0.1.0.jar',s:"Punch, kick and slash in combos that follow your camera, with parries, juggles, spin attacks and sword duels.",c:'Adventure and RPG',c2:'Armor, Tools, and Weapons; Mobs',env:'Client and Server',rel:[CORE,PA,['Better Combat','Optional Dependency']],
en:`**Comfy's Combat** turns every fight into a string of fully animated moves.

> **Photosensitivity warning:** strong hits can show very short high-contrast flashes ("impact frames"). They can be turned off in the settings.

### Features
- Punch and kick combos with an empty hand, with two styles: default (punches) and agile (kicks).
- Combos of their own for swords, axes, tools, shields and the mace.
- Attacks follow your camera: look up, look down or flick to the side to change the move.
- Guards, parries, counters, knockdowns and a charged spin attack.
- Air juggles, plunges, hammer bounces and underwater combat.
- A mace you can throw and catch again.
- Zombies can duel you with the same moves.
- Downed players can be revived by their friends.
- Lock on to a target (Tab by default).

Almost everything can be changed or turned off in the config.

### Requirements
- **Must be installed on both the client and the server.**
- Comfy's Core and playerAnimator.`,
es:`**Comfy's Combat** convierte cada pelea en una cadena de golpes animados.

> **Aviso de fotosensibilidad:** los golpes fuertes pueden mostrar destellos muy cortos y de mucho contraste. Se pueden apagar en los ajustes.

- Combos de puñetazos y patadas a mano vacía, con dos estilos.
- Combos propios para espadas, hachas, herramientas, escudos y el mazo.
- Los ataques siguen tu cámara: mira arriba, abajo o gira a un lado para cambiar el golpe.
- Guardias, desvíos, contraataques, derribos y un giro cargado.
- Combos en el aire, caídas en picado, rebotes con el mazo y pelea bajo el agua.
- Zombis que se baten en duelo contigo y jugadores caídos a los que puedes reanimar.
- Fijar un objetivo (Tab de fábrica).

> **Q y E son a propósito:** dejan la mano en WASD. El juego también las usa para tirar objetos y abrir el inventario; cambia unas u otras en *Opciones > Controles* si lo prefieres.

**Tiene que estar en el cliente y en el servidor.** Necesita Comfy's Core y playerAnimator.`});
F({f:'comfys-movements',n:"Comfy's Movements",jar:'comfysmovements-0.1.0.jar',s:"Dash, dodge, slide, wall run and hang from ledges, with an animation for every move.",c:'Adventure and RPG',c2:'Utility & QoL',env:'Client and Server',rel:[CORE,PA],
en:`**Comfy's Movements** is a full movement system where every move has its own animation.

### Moves
| Move | Default key |
|---|---|
| Dash (also while swimming) | Q |
| Dodge, and landing roll when falling | E |
| Crawl through one block high gaps | V |
| Slow walk (on/off) | Caps Lock |
| Slide | Sneak while running |
| Double jump | Jump in the air |
| Wall run | Sprint next to a wall in the air |
| Slide down a wall | Right click next to a wall |

There are also long jumps, dives, wall jumps, hanging from walls and ledges, a fast sprint, faster rowing and better ladders. Every move can be tuned or turned off.

> **Q and E are on purpose:** they keep your hand on WASD. The game also uses them to drop items and open the inventory, so change either one in *Options > Controls* if you prefer.

Sprinting into a closed wooden door bashes it open, and glass in the way shatters. This can be turned off in the config.

### Requirements
- **Must be installed on both the client and the server.**
- Comfy's Core and playerAnimator.`,
es:`**Comfy's Movements** es un sistema de movimiento completo, con una animación para cada acción.

| Movimiento | Tecla de fábrica |
|---|---|
| Dash (también nadando) | Q |
| Esquivar, y rodar al caer | E |
| Gatear por huecos de un bloque | V |
| Andar despacio (encender/apagar) | Bloq Mayús |
| Deslizarse | Agacharse corriendo |
| Doble salto | Saltar en el aire |
| Correr por la pared | Correr junto a una pared en el aire |
| Resbalar por la pared | Clic derecho junto a una pared |

Al correr contra una puerta de madera la abres de un empujón, y el cristal que esté en medio se rompe (se puede apagar).

También hay saltos largos, zambullidas, saltos de pared, colgarse de bordes, carrera rápida, remo rápido y mejores escaleras. Todo se puede ajustar o apagar.

**Tiene que estar en el cliente y en el servidor.** Necesita Comfy's Core y playerAnimator.`});
F({f:'comfys-atmosphere',n:"Comfy's Atmosphere",jar:'comfysatmosphere-0.1.0.jar',s:"Pixel-art shadows, living water, cube clouds and warm light without a shader pack.",c:'Cosmetic',c2:'(ninguna)',env:'Client',rel:[['Sodium','Required Dependency'],['Iris Shaders','Optional Dependency']],
en:`**Comfy's Atmosphere** brings shader-like effects without a shader pack, and was made to run on integrated graphics.

### Features
- Pixel-art sun and moon shadows on the terrain and on entities.
- Water with foam, caustics, waves and reflections.
- Three cloud styles: cubes, pixel art and realistic, with their own shadows.
- A night sky with the Milky Way, auroras and planets.
- Biome fog, wind that moves plants and leaves, and fire with smoke and burn marks.
- Dynamic lights from held items, creatures and things that burn.
- Sun rays, volumetric light, bloom, colored light, ambient occlusion, depth of field, motion blur and edge smoothing.
- Graphics presets from Performance to Maximum, and several visual styles.

### Good to know
- Client-side only.
- Needs **Sodium 0.8.x**.
- It steps aside while an Iris shader pack is in use.`,
es:`**Comfy's Atmosphere** trae efectos de shader sin usar un paquete de shaders, y está pensado para funcionar en gráficas integradas.

- Sombras de sol y luna en estilo pixel art.
- Agua con espuma, cáusticas, olas y reflejos.
- Tres estilos de nubes: cubos, pixel art y realistas.
- Cielo nocturno con Vía Láctea, auroras y planetas.
- Niebla por bioma, viento que mueve plantas y hojas, y fuego con humo.
- Luces dinámicas.
- Rayos de sol, luz volumétrica, resplandor, profundidad de campo y suavizado de bordes.
- Preajustes de Rendimiento a Máximo.

Solo va en el cliente, necesita **Sodium 0.8.x** y se aparta si usas un paquete de shaders con Iris.`});
F({f:'comfys-hud',n:"Comfy's HUD",jar:'comfyshud-0.1.0.jar',s:"A carved-wood fantasy HUD and inventory with a live editor, a hip pouch and an animated portrait.",c:'Adventure and RPG',c2:'Cosmetic; Utility & QoL; Map and Information',env:'Client (optional on the server)',rel:[['Curios API','Optional Dependency'],['playerAnimator','Optional Dependency']],
en:`**Comfy's HUD** replaces the interface with a fantasy one made of carved wood.

### HUD
- Health, hunger and armor in rows or glass orbs, a wooden hotbar and an animated portrait of your character.
- A compass bar with the cardinal points, nearby players and your last death point.
- A custom crosshair, and a vignette with heartbeats on low health.
- **Live editor:** move and resize every piece while you play.

### Inventory
- Your character next to a carved wooden panel, also in creative mode.
- An effects panel that explains what each effect does.
- **Hip pouch:** 9 extra slots that travel with you and drop on death like the rest of your items.
- A trash can that keeps the last item until you replace it.
- A free hand slot to put your held item away.

### Settings
Press **I** to open one settings screen for every installed Comfy's mod, with search and a dark mode. The retro button click can be turned off there.

### On servers
The HUD works on any server. The pouch, the trash can and the free hand also need the mod on the server.`,
es:`**Comfy's HUD** cambia la interfaz por una de fantasía hecha de madera tallada.

- Vida, hambre y armadura en filas o esferas de cristal, barra de objetos de madera y retrato animado.
- Brújula con puntos cardinales, jugadores cercanos y el lugar de tu última muerte.
- Mira propia y latidos con poca vida.
- **Editor en vivo:** mueve y cambia de tamaño cada pieza mientras juegas.
- Inventario con tu personaje y un panel que explica los efectos.
- **Mochila de cadera** con 9 casillas más, que caen al morir como el resto.
- Papelera que guarda lo último que tiras y casilla de mano libre.
- Con la tecla **I** se abren los ajustes de todos los mods Comfy's, con buscador y modo oscuro.

El HUD funciona en cualquier servidor. La mochila, la papelera y la mano libre necesitan el mod también en el servidor.`});
F({f:'comfys-melodies',n:"Comfy's Melodies",jar:'comfysmelodies-0.1.0.jar',s:"A medieval-fantasy soundtrack that changes with the time of day, the biome and the fight.",c:'Cosmetic',c2:'Adventure and RPG',env:'Client (optional on the server)',rel:[],
en:`**Comfy's Melodies** adds a soundtrack that follows what is happening to you.

### Features
- Music for the day, the night, caves, fights and bosses.
- Themes for biomes such as forests, swamps, deserts and savannas.
- Smooth crossfades, and silences between songs.
- A "Now playing" notice with the name of the song.
- The original music still plays where this mod has no songs (main menu, Nether, End).
- Resource packs can add or replace songs.

Works client-side only.

### Credits
Music generated with ElevenLabs.`,
es:`**Comfy's Melodies** añade una banda sonora que sigue lo que te pasa.

- Música de día, de noche, en cuevas, en peleas y con jefes.
- Temas para biomas como bosques, pantanos, desiertos y sabanas.
- Cambios suaves y silencios entre canciones.
- Un aviso con el nombre de la canción.
- Donde no hay canciones propias sigue sonando la música original.
- Los paquetes de recursos pueden añadir o cambiar canciones.

Funciona solo en el cliente. Música generada con ElevenLabs.`});
F({f:'comfys-scary-monsters',n:"Comfy's Scary Monsters",jar:'comfysscarymonsters-0.1.0.jar',s:"Zombies that grab, crawl and hunt in hordes, smarter skeletons and creepers, and stealth to escape them.",c:'Mobs',c2:'Adventure and RPG',env:'Client and Server',rel:[CORE,PA,['Entity Model Features','Optional Dependency']],
en:`**Comfy's Scary Monsters** makes zombies, skeletons and creepers a real threat, and gives you stealth to deal with them.

### Zombies
- Limp, roar to call others, leap at you and grab you (mash jump to break free).
- Crawl through one block high gaps.
- Follow you home, bash down wooden doors and knock on them at night.
- Roam by day, gather in hordes and take over the world on **Zombie Moon** nights.

### Skeletons and creepers
- Skeletons keep their distance, lead their shots and punch when cornered.
- Creepers run and leap at you.

### Stealth
- Monsters have vision cones and hearing.
- Crouch, hide in plants or in the dark, and sneak past them.
- Strike from behind, or lose them while they search for you.

Mobs also react to every hit and have new death animations. Everything can be configured, and door breaking respects the mobGriefing game rule.

### Requirements
- **Must be installed on both the client and the server.**
- Comfy's Core and playerAnimator (on the client).`,
es:`**Comfy's Scary Monsters** convierte a zombis, esqueletos y creepers en una amenaza de verdad, y te da sigilo para enfrentarte a ellos.

- Zombis que cojean, rugen para llamar a otros, saltan sobre ti y te agarran (pulsa saltar muchas veces para soltarte).
- Se arrastran por huecos de un bloque, te siguen a casa y echan abajo las puertas de madera.
- Hordas y noches de **Luna Zombi**.
- Esqueletos que guardan la distancia y apuntan por delante de ti. Creepers que corren y saltan.
- Conos de visión y oído: agáchate, escóndete en plantas o en la oscuridad y ataca por la espalda.

Todo se puede configurar. **Tiene que estar en el cliente y en el servidor.** Necesita Comfy's Core y playerAnimator en el cliente.`});

F({f:'comfys-modmenu',n:"Comfy's Mod Menu",jar:'comfysmodmenu-0.1.0.jar',s:"A cleaner mod list with search, filters and on/off switches, plus a shop to install mods from Modrinth in game.",c:'Utility & QoL',c2:'(ninguna)',env:'Client',rel:[],
en:`**Comfy's Mod Menu** replaces the Mods screen with one that is easier to use, and adds a shop to find new mods without leaving the game.

### Mod list
- Search, filters and categories, with icons, versions, authors and descriptions.
- Edit the settings of every mod that uses NeoForge config files, or open its own settings screen.
- See the Modrinth page, pictures and changelog of each mod, and which ones have a new version.
- Turn mods off and on. A mod that another one needs can't be turned off by mistake.

### Shop
- Search and explore the mods on Modrinth that work with your game version, by category, downloads or date.
- Before installing, you see the files, their size and the other mods it needs. Nothing is downloaded until you accept.
- Every download is checked, and it isn't installed if the game would be missing something to start.
- **New mods load after you restart the game.** Until then you can undo the install.

Light and night mode included.

### What it does outside the game
- **Internet:** it connects only to Modrinth (api.modrinth.com and cdn.modrinth.com). To find pages and updates it sends the fingerprints (hashes) of your mod files. It sends nothing about you, and you can turn it all off with the "Connect to Modrinth" option.
- **Files:** it adds the mods you install to your mods folder. Turning a mod off adds ".disabled" to its file name when the game closes. On Windows, a small Java helper from this same mod does it, because the files are in use until then.

### Requirements
- NeoForge 21.1 or newer for 1.21.1. Client only: the server does not need it.
- Mods in the shop are made by other people. Install only the ones you trust.

Not affiliated with Modrinth.`,
es:`**Comfy's Mod Menu** cambia la pantalla de Mods por otra más cómoda y añade una tienda para encontrar mods sin salir del juego.

- Buscador, filtros y categorías, con iconos, versiones y descripciones.
- Ajustes de cada mod, su página de Modrinth, sus fotos y avisos de versión nueva.
- Apaga y enciende mods. Uno que otro necesita no se puede apagar por error.
- **Tienda:** busca y explora los mods de Modrinth para tu versión del juego. Antes de instalar ves los archivos, su tamaño y los otros mods que necesita. Cada descarga se comprueba.
- **Los mods nuevos se cargan al reiniciar el juego.** Hasta entonces puedes quitarlos.
- Modo claro y modo noche.

**Internet:** solo se conecta a Modrinth. Para encontrar las páginas y las versiones envía la huella de los archivos de tus mods, nada sobre ti, y se puede apagar.

**Archivos:** guarda en tu carpeta de mods los que instalas. Al apagar uno, añade ".disabled" a su nombre cuando se cierra el juego; en Windows lo hace un pequeño programa Java de este mismo mod.

Solo va en el cliente. Los mods de la tienda los hacen otras personas: instala solo los que te den confianza. Sin relación con Modrinth.`});
