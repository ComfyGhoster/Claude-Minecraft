package com.comfyghoster.comfysconnected;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;

// Al terminar de preparar los modelos (cada vez que se cargan los recursos): envuelve en un ConnectedModel el modelo de cada bloque cúbico
// completo que use alguna textura con marco y que los ajustes dejen conectar
public final class ModelWrapping {
    private ModelWrapping() {
    }

    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        if (Config.enabled() && !ConnectedSpriteSource.FRAMED.isEmpty()) {
            wrapConnected(event);
        }
        wrapTerrain(event);
    }

    // Las transiciones del terreno: los bloques con laderas de hierba y los que reciben franjas de hierba o arena
    private static void wrapTerrain(ModelEvent.ModifyBakingResult event) {
        Terrain.scanModBlocks();
        Function<Material, TextureAtlasSprite> textures = event.getTextureGetter();
        int n = Terrain.SPREADERS.size();
        TextureAtlasSprite[] edges = new TextureAtlasSprite[n];
        TextureAtlasSprite[] corners = new TextureAtlasSprite[n];
        java.util.Set<Block> receivers = new java.util.HashSet<>();
        for (int i = 0; i < n; i++) {
            TextureAtlasSprite edge = textures.apply(new Material(InventoryMenu.BLOCK_ATLAS, Terrain.edgeId(i, false)));
            TextureAtlasSprite corner = textures.apply(new Material(InventoryMenu.BLOCK_ATLAS, Terrain.edgeId(i, true)));
            if (valid(edge) && valid(corner)) {
                edges[i] = edge;
                corners[i] = corner;
                receivers.addAll(Terrain.SPREADERS.get(i).receivers());
                receivers.addAll(Terrain.MOD_GROUND);
            }
        }
        java.util.Set<Block> blocks = new java.util.HashSet<>(receivers);
        blocks.addAll(Terrain.GRASSY_SIDES);
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        int count = 0;
        for (Block block : blocks) {
            Map<BakedModel, BakedModel> wrapped = new IdentityHashMap<>();
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(location);
                if (model == null || model instanceof TerrainModel) {
                    continue;
                }
                BakedModel replacement = wrapped.computeIfAbsent(model, m -> new TerrainModel(m, Terrain.GRASSY_SIDES.contains(block),
                        receivers.contains(block), edges, corners));
                models.put(location, replacement);
                count++;
            }
        }
        ComfysConnected.LOGGER.info("Comfy's Connected: {} modelos del terreno con transiciones", count);
    }

    private static boolean valid(TextureAtlasSprite sprite) {
        return sprite != null && !sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    // Para la prueba: algunos bloques de OTROS mods que se conectan (para fotografiarlos)
    public static final java.util.List<Block> MOD_SAMPLES = new java.util.ArrayList<>();

    private static void wrapConnected(ModelEvent.ModifyBakingResult event) {
        MOD_SAMPLES.clear();
        // Las versiones sin marco de cada textura, ya colocadas en el atlas
        Function<Material, TextureAtlasSprite> textures = event.getTextureGetter();
        Map<ResourceLocation, TextureAtlasSprite[]> variants = new HashMap<>();
        for (ResourceLocation sprite : ConnectedSpriteSource.FRAMED.keySet()) {
            TextureAtlasSprite[] versions = new TextureAtlasSprite[FrameAnalyzer.SUFFIXES.length];
            boolean ok = true;
            for (int i = 0; i < versions.length; i++) {
                versions[i] = textures.apply(new Material(InventoryMenu.BLOCK_ATLAS, ConnectedSpriteSource.variantId(sprite, i)));
                ok &= versions[i] != null && !versions[i].contents().name().equals(MissingTextureAtlasSprite.getLocation());
            }
            if (ok) {
                variants.put(sprite, versions);
            }
        }
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        Map<BakedModel, BakedModel> wrapped = new IdentityHashMap<>();
        RandomSource random = RandomSource.create();
        int count = 0;
        StringBuilder sample = new StringBuilder();
        // Diagnóstico por mod: cuántos bloques cúbicos hay, cuántos se conectan y por qué no los demás
        Map<String, int[]> stats = new java.util.TreeMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            int[] st = stats.computeIfAbsent(id.getNamespace(), k -> new int[5]);
            BlockState def = block.defaultBlockState();
            if (!isFullCube(def)) {
                st[4]++;
                continue;
            }
            st[0]++;
            if (!Config.allows(id)) {
                st[2]++;
                continue;
            }
            BakedModel defModel = models.get(BlockModelShaper.stateToModelLocation(def));
            if (defModel != null && ownConnectedTextures(defModel)) {
                st[3]++;
                continue;
            }
            boolean any = false;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (!isFullCube(state)) {
                    continue;
                }
                ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = models.get(location);
                if (model == null || model instanceof ConnectedModel) {
                    continue;
                }
                BakedModel replacement = wrapped.get(model);
                if (replacement == null) {
                    replacement = usesFramed(model, state, variants, random) ? new ConnectedModel(model, variants) : model;
                    wrapped.put(model, replacement);
                    if (replacement != model) {
                        count++;
                        if (count <= 40) {
                            sample.append(id).append(' ');
                        }
                    }
                }
                if (replacement != model) {
                    models.put(location, replacement);
                    any = true;
                }
            }
            if (any) {
                st[1]++;
                if (!"minecraft".equals(id.getNamespace()) && MOD_SAMPLES.size() < 8 && !MOD_SAMPLES.contains(block)) {
                    MOD_SAMPLES.add(block);
                }
            }
        }
        ComfysConnected.LOGGER.info("Comfy's Connected: {} modelos de bloque conectables. Por ejemplo: {}", count, sample);
        StringBuilder report = new StringBuilder();
        stats.forEach((mod, st) -> {
            if (st[0] > 0) {
                report.append(String.format("%n  %-28s cubos %4d · conectados %4d · excluidos por nombre %3d · con conexión propia %3d", mod, st[0], st[1], st[2], st[3]));
            }
        });
        ComfysConnected.LOGGER.info("Comfy's Connected: por mod (bloques cúbicos; los demás no tienen marco en su textura):{}", report);
    }

    // ¿Es un cubo entero? (las losas, escaleras, paneles... no se conectan)
    private static boolean isFullCube(BlockState state) {
        try {
            return Block.isShapeFullBlock(state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO));
        } catch (RuntimeException e) {
            return false;
        }
    }

    // (también las caras "sin cara asignada" (side = null): muchos modelos de mods no marcan "cullface" y todas sus caras van ahí; antes solo se
    // miraban las de cada lado y esos bloques no se conectaban nunca)
    private static final Direction[] SIDES_AND_NULL = { Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST,
            Direction.EAST, null };

    // ¿El modelo ya trae SUS PROPIAS texturas conectadas (Fusion de Rechiseled, CTM, Continuity, Athena...)? Entonces no se toca: se
    // pelearían las dos conexiones
    private static boolean ownConnectedTextures(BakedModel model) {
        String name = model.getClass().getName().toLowerCase(java.util.Locale.ROOT);
        return name.contains("fusion") || name.contains(".ctm") || name.contains("connected") && !name.contains("comfysconnected")
                || name.contains("continuity") || name.contains("athena");
    }

    private static boolean usesFramed(BakedModel model, BlockState state, Map<ResourceLocation, TextureAtlasSprite[]> variants,
            RandomSource random) {
        for (Direction side : SIDES_AND_NULL) {
            random.setSeed(42L);
            for (BakedQuad quad : model.getQuads(state, side, random)) {
                if (variants.containsKey(quad.getSprite().contents().name())) {
                    return true;
                }
            }
        }
        return false;
    }
}
