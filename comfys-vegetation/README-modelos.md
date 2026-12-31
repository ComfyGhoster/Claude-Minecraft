# Comfy's Vegetation: modelos y texturas

Todos los modelos son JSON normales de Minecraft. Se pueden abrir en Blockbench con "File > Open Model" ("Java Block/Item").
Para poner tu versión, haz tu modelo o tu textura y **sustituye el archivo con el mismo nombre**.

Texturas generadas por código con `herramientas/GenerarTexturas.java`. Si las sustituyes por las tuyas, no vuelvas a ejecutar el
generador, porque las pisaría.

| Qué es | Modelo (assets/comfysvegetation/models/...) | Textura (assets/comfysvegetation/textures/...) |
|---|---|---|
| Hoja grande (objeto) | `item/great_leaf.json` | `item/great_leaf.png` (16x16) |
| Planta de hoja grande | `block/great_leaf_plant.json` (en cruz) | `block/great_leaf_plant.png` |
| Flor lanzadora abierta | `block/launch_blossom.json` (en cruz) | `block/launch_blossom.png` |
| Flor lanzadora cerrada | `block/launch_blossom_closed.json` | `block/launch_blossom_closed.png` |
| Hoja abierta sobre la cabeza al planear | se dibuja con código (`client/LeafLayer.java`) | `entity/glider_leaf.png` (32x32; la punta arriba) |
| Pétalos al flotar | se dibujan con código (`client/LeafLayer.java`) | `entity/blossom_petal.png` |
| Icono del hueco "Planeador" (Curios) | — | `slot/glider.png` |

- **Hoja y pétalos al planear:** si haces un modelo 3D en Blockbench, la forma de dibujarlo está en `LeafLayer.renderLeaf`
  (dos mitades inclinadas). Con solo cambiar la textura ya cambia su aspecto.
- **Bloques con forma propia:** cambia `"parent": "minecraft:block/cross"` por tus `elements` de Blockbench y deja
  `"render_type": "minecraft:cutout"`.

## Frutos

Texturas generadas con `herramientas/GenerarFrutos.java` (solo escribe las de frutos; no toca las de la flor ni la hoja):
`java herramientas/GenerarFrutos.java src/main/resources/assets/comfysvegetation/textures`

| Qué es | Modelo (models/...) | Textura (textures/...) |
|---|---|---|
| Manzana colgante roja / verde | `block/hanging_apple_red.json`, `block/hanging_apple_green.json` | `block/apple_red.png`, `block/apple_green.png` (16x16: lado, tapa, rabito, hojita) |
| Manzana caída roja / verde | `block/fallen_apple_red.json`, `block/fallen_apple_green.json` | las mismas |
| Montón de manzanas | `block/apple_pile.json` | `apple_red` y `apple_green` |
| Arbustos de bayas (etapas 0-3) | `block/purple_berry_bush_stage0..3.json`, `block/blue_berry_bush_stage0..3.json` | `block/wild_berry_bush.png`, `block/wild_berry_bush_young.png`, `block/berry_purple.png`, `block/berry_blue.png` |
| Manzana verde, bayas (objetos) | `item/green_apple.json`, `item/purple_berries.json`, `item/blue_berries.json` | `item/green_apple.png`, `item/purple_berries.png`, `item/blue_berries.png` |
