package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Lo que el mod "apunta" en los registros de Minecraft (un registro es la lista oficial de cosas del juego: bloques, biomas,
// generadores...). Aquí: el tipo de generador de mundo, el tipo de función de densidad y la "característica" que llena de agua
// los ríos que van por encima del nivel del mar
public final class ComfysWorldgen {
    public static final ResourceKey<WorldPreset> PRESET = ResourceKey.create(Registries.WORLD_PRESET, id("comfys_terrain"));
    public static final ResourceKey<NormalNoise.NoiseParameters> SEED_PROBE = ResourceKey.create(Registries.NOISE, id("seed_probe"));

    private static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR,
            ComfysTerrain.MODID);
    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE,
            ComfysTerrain.MODID);
    private static final DeferredRegister<MapCodec<? extends net.minecraft.world.level.biome.BiomeSource>> BIOME_SOURCES = DeferredRegister.create(
            Registries.BIOME_SOURCE, ComfysTerrain.MODID);
    static {
        BIOME_SOURCES.register("with_extras", () -> ComfysBiomeSource.CODEC);
    }
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, ComfysTerrain.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ComfysTerrain.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ComfysTerrain.MODID);

    // Fumarola: grieta de basalto que echa humo (para las formaciones volcánicas)
    public static final net.neoforged.neoforge.registries.DeferredBlock<FumaroleBlock> FUMAROLE = BLOCKS.register("fumarole",
            () -> new FumaroleBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.BASALT)));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> FUMAROLE_ITEM = ITEMS.registerSimpleBlockItem(FUMAROLE);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<ComfysChunkGenerator>> TERRAIN_GENERATOR = GENERATORS
            .register("terrain", () -> ComfysChunkGenerator.CODEC);
    public static final DeferredHolder<MapCodec<? extends DensityFunction>, MapCodec<TerrainDensity>> TERRAIN_DENSITY = DENSITY
            .register("terrain", () -> TerrainDensity.MAP_CODEC);
    public static final DeferredHolder<Feature<?>, RiverWaterFeature> RIVER_WATER = FEATURES
            .register("river_water", () -> new RiverWaterFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, PondFeature> POND = FEATURES
            .register("pond", () -> new PondFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, CraterFeature> CRATER = FEATURES
            .register("crater_surface", () -> new CraterFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, VolcanicFeature> VOLCANIC = FEATURES
            .register("volcanic_surface", () -> new VolcanicFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, FirebreakFeature> FIREBREAK = FEATURES
            .register("firebreak", () -> new FirebreakFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, LavaPoolFeature> LAVA_POOL = FEATURES
            .register("lava_pool", () -> new LavaPoolFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, PalmFeature> PALM = FEATURES
            .register("palm", () -> new PalmFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, RockFeature> ROCKS = FEATURES
            .register("rock_formation", () -> new RockFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, SavannaMesaFeature> SAVANNA_MESA = FEATURES
            .register("savanna_mesa_terrain", () -> new SavannaMesaFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, SavannaVegFeature> SAVANNA_VEG = FEATURES
            .register("savanna_vegetation", () -> new SavannaVegFeature(NoneFeatureConfiguration.CODEC));
    public static final DeferredHolder<Feature<?>, SnowFeature> SNOW = FEATURES
            .register("natural_snow", () -> new SnowFeature(NoneFeatureConfiguration.CODEC));

    private ComfysWorldgen() {
    }

    public static void register(IEventBus modBus) {
        GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
        DENSITY.register(modBus);
        FEATURES.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == net.minecraft.world.item.CreativeModeTabs.NATURAL_BLOCKS) {
                e.accept(FUMAROLE_ITEM.get());
            }
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysTerrain.MODID, path);
    }
}
