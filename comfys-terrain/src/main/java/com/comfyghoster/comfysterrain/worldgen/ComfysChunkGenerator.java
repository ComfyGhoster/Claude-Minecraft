package com.comfyghoster.comfysterrain.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

// El generador del tipo de mundo "Comfy's Terrain". Es el generador NORMAL de Minecraft (NoiseBasedChunkGenerator: cuevas,
// acuíferos, estructuras, superficie...) con una sola diferencia: su "receta" de terreno (el noise router) se arma con nuestros
// ajustes. Por eso es una subclase: todo lo demás (y los mods que se enganchan al generador normal, como TerraBlender, C2ME o
// Noisium) sigue igual.
//   - "settings": los ajustes base de Minecraft (por defecto minecraft:overworld). De ahí se copian las reglas de superficie (hierba,
//     arena, nieve...), las alturas del mundo y el nivel del mar: si un mod como Terralith los cambia, se respetan.
//   - "terrain": NUESTROS ajustes (TerrainSettings). Se guardan dentro del mundo (level.dat), así el mundo siempre se genera igual.
public class ComfysChunkGenerator extends NoiseBasedChunkGenerator {
    public static final MapCodec<ComfysChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.getBiomeSource() instanceof ComfysBiomeSource c ? c.inner() : g.getBiomeSource()),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g -> g.base),
            TerrainSettings.CODEC.optionalFieldOf("terrain", TerrainSettings.DEFAULT).forGetter(g -> g.terrain),
            RegistryOps.retrieveGetter(Registries.DENSITY_FUNCTION),
            RegistryOps.retrieveGetter(Registries.NOISE),
            RegistryOps.retrieveGetter(Registries.BIOME))
            .apply(i, ComfysChunkGenerator::new));

    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> LAVA_VALLEY = net.minecraft.resources.ResourceKey
            .create(Registries.BIOME, ComfysWorldgen.id("lava_valley"));
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> VOLCANIC_ISLAND = net.minecraft.resources.ResourceKey
            .create(Registries.BIOME, ComfysWorldgen.id("volcanic_island"));
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> VOLCANIC_PEAK = net.minecraft.resources.ResourceKey
            .create(Registries.BIOME, ComfysWorldgen.id("volcanic_peak"));
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> SAVANNA_MESA = net.minecraft.resources.ResourceKey
            .create(Registries.BIOME, ComfysWorldgen.id("savanna_mesa"));

    // Las badlands ("Meseta") de Minecraft o de otros mods: en Comfy's Terrain se cambian por la meseta de sabana
    public static boolean isBadlands(Holder<net.minecraft.world.level.biome.Biome> h) {
        if (h.is(SAVANNA_MESA)) {
            return false;
        }
        try {
            if (h.is(net.minecraft.tags.BiomeTags.IS_BADLANDS)) {
                return true;
            }
        } catch (RuntimeException e) {
            // (etiquetas sin cargar)
        }
        return h.unwrapKey().map(k -> k.location().getPath().contains("badlands")).orElse(false);
    }

    private final Holder<NoiseGeneratorSettings> base;
    private final TerrainSettings terrain;
    private final HolderGetter<DensityFunction> functions;
    private final HolderGetter<NormalNoise.NoiseParameters> noises;
    private final HolderGetter<net.minecraft.world.level.biome.Biome> biomes;
    // Biomas propios que pone el motor de terreno (0 nada, 1 valle de lava, 2 isla volcánica, 3 cima volcánica); null si faltan
    private final Holder<net.minecraft.world.level.biome.Biome>[] forced;
    // Biomas de cumbre para los PICOS AISLADOS (nevada si el clima es frío, de piedra si no): sin ellos al pico le crecen
    // árboles hasta la punta y deja de parecer una montaña
    private final Holder<net.minecraft.world.level.biome.Biome> peakCold;
    private final Holder<net.minecraft.world.level.biome.Biome> peakWarm;
    private final Holder<net.minecraft.world.level.biome.Biome> slopeCold;
    private final Holder<net.minecraft.world.level.biome.Biome> slopeWarm;

    public ComfysChunkGenerator(BiomeSource biomes, Holder<NoiseGeneratorSettings> base, TerrainSettings terrain,
            HolderGetter<DensityFunction> functions, HolderGetter<NormalNoise.NoiseParameters> noises,
            HolderGetter<net.minecraft.world.level.biome.Biome> biomeGetter) {
        super(new ComfysBiomeSource(biomes, biomeGetter), Holder.direct(build(base.value(), terrain, functions, noises)));
        this.base = base;
        this.terrain = terrain;
        this.functions = functions;
        this.noises = noises;
        this.biomes = biomeGetter;
        @SuppressWarnings("unchecked")
        Holder<net.minecraft.world.level.biome.Biome>[] f = new Holder[5];
        f[1] = biomeGetter.get(LAVA_VALLEY).orElse(null);
        f[2] = biomeGetter.get(VOLCANIC_ISLAND).orElse(null);
        f[3] = biomeGetter.get(VOLCANIC_PEAK).orElse(null);
        f[4] = biomeGetter.get(SAVANNA_MESA).orElse(null);
        this.forced = f;
        this.peakCold = biomeGetter.get(net.minecraft.world.level.biome.Biomes.JAGGED_PEAKS).orElse(null);
        this.peakWarm = biomeGetter.get(net.minecraft.world.level.biome.Biomes.STONY_PEAKS).orElse(null);
        this.slopeCold = biomeGetter.get(net.minecraft.world.level.biome.Biomes.SNOWY_SLOPES).orElse(null);
        this.slopeWarm = biomeGetter.get(net.minecraft.world.level.biome.Biomes.MEADOW).orElse(null);
    }

    // Bioma propio forzado en (x, z) a la altura y, o null si ahí manda el bioma normal
    public Holder<net.minecraft.world.level.biome.Biome> forcedBiome(TerrainEngine.Column c, int y) {
        int k = c.forcedBiome;
        if (k == 0 || y < c.height - 28.0) {
            return null;
        }
        return forced[k];
    }

    // Tras calcular los biomas normales, pone los biomas propios donde el motor de terreno lo dice (valles de lava e islas
    // volcánicas). Así se respeta todo lo demás (TerraBlender, Terralith...) y el resto de mods leen el bioma del chunk normalmente
    @Override
    public java.util.concurrent.CompletableFuture<net.minecraft.world.level.chunk.ChunkAccess> createBiomes(net.minecraft.world.level.levelgen.RandomState rs,
            net.minecraft.world.level.levelgen.blending.Blender blender, net.minecraft.world.level.StructureManager sm,
            net.minecraft.world.level.chunk.ChunkAccess chunk) {
        return super.createBiomes(rs, blender, sm, chunk).thenApply(c -> {
            TerrainEngine engine = TerrainEngine.fromRouter(rs.router());
            if (engine == null) {
                return c;
            }
            int x0 = c.getPos().getMinBlockX();
            int z0 = c.getPos().getMinBlockZ();
            boolean any = false;
            for (int a = 0; a <= 16 && !any; a += 8) {
                for (int b = 0; b <= 16 && !any; b += 8) {
                    TerrainEngine.Column cc = engine.column(x0 + Math.min(a, 15), z0 + Math.min(b, 15));
                    any = cc.forcedBiome != 0 || cc.volc == Volcanics.PEAK;
                }
            }
            boolean mesa = false;
            if (forced[4] != null) {
                for (net.minecraft.world.level.chunk.LevelChunkSection sec : c.getSections()) {
                    if (sec.getBiomes().maybeHas(ComfysChunkGenerator::isBadlands)) {
                        mesa = true;
                        break;
                    }
                }
            }
            if (!any && !mesa) {
                return c;
            }
            final boolean fAny = any;
            final boolean fMesa = mesa;
            // (se lee el bioma original de la sección: el chunk todavía no deja preguntar por biomas en este paso)
            c.fillBiomesFromNoise((qx, qy, qz, s) -> {
                Holder<net.minecraft.world.level.biome.Biome> orig = c.getSection(c.getSectionIndex(qy << 2)).getNoiseBiome(qx & 3, qy & 3, qz & 3);
                if (fAny) {
                    Holder<net.minecraft.world.level.biome.Biome> h = forcedBiome(engine.column((qx << 2) + 2, (qz << 2) + 2), qy << 2);
                    if (h != null) {
                        return h;
                    }
                    TerrainEngine.Column pc = engine.column((qx << 2) + 2, (qz << 2) + 2);
                    if (pc.volc == Volcanics.PEAK && pc.height > pc.volcTop - pc.volcH * 0.9 && (qy << 2) > pc.height - 28.0) {
                        // cumbre (55 % de arriba): pico nevado o de piedra; laderas: pendiente nevada o pradera alpina (casi sin árboles:
                        // los abetos sueltos los pone la nieve propia)
                        boolean cold = orig.value().coldEnoughToSnow(new net.minecraft.core.BlockPos(qx << 2, (int) pc.height, qz << 2));
                        boolean top = pc.height > pc.volcTop - pc.volcH * 0.55;
                        Holder<net.minecraft.world.level.biome.Biome> pk = top ? (cold ? peakCold : peakWarm) : (cold ? slopeCold : slopeWarm);
                        if (pk != null) {
                            return pk;
                        }
                    }
                }
                return fMesa && isBadlands(orig) ? forced[4] : orig;
            }, rs.sampler());
            return c;
        });
    }

    public Holder<net.minecraft.world.level.biome.Biome> forcedHolder(int k) {
        return forced[k];
    }

    // Copia los ajustes base cambiando solo el router
    private static NoiseGeneratorSettings build(NoiseGeneratorSettings b, TerrainSettings terrain, HolderGetter<DensityFunction> functions,
            HolderGetter<NormalNoise.NoiseParameters> noises) {
        return new NoiseGeneratorSettings(b.noiseSettings(), b.defaultBlock(), b.defaultFluid(), TerrainRouter.build(terrain, functions, noises),
                b.surfaceRule(), b.spawnTarget(), b.seaLevel(), b.disableMobGeneration(), b.aquifersEnabled(), b.oreVeinsEnabled(),
                b.useLegacyRandomSource());
    }

    public TerrainSettings terrain() {
        return terrain;
    }

    public Holder<NoiseGeneratorSettings> baseSettings() {
        return base;
    }

    // El mismo generador con otros ajustes (lo usa el editor al pulsar "Hecho")
    public ComfysChunkGenerator withTerrain(TerrainSettings t) {
        return new ComfysChunkGenerator(getBiomeSource(), base, t, functions, noises, biomes);
    }

    public HolderGetter<NormalNoise.NoiseParameters> noises() {
        return noises;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }
}
