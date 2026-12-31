package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.worldgen.TerrainDensity.Output;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

// Arma el "noise router" del mundo: la receta con la que Minecraft decide piedra/aire, agua, biomas, cuevas y menas. Es casi la
// receta del Overworld vanilla (NoiseRouterData.overworld) pero:
//   - el terreno y los parámetros de bioma salen de nuestro motor (TerrainDensity),
//   - las cuevas vanilla (queso, espagueti, fideos, cavernas, entradas) llevan un ajuste de cantidad o se apagan,
//   - la temperatura/humedad tienen tamaño y desplazamiento ajustables.
// Las piezas vanilla se usan por referencia al registro (minecraft:overworld/caves/...), así otros mods que las cambien se respetan.
public final class TerrainRouter {
    private TerrainRouter() {
    }

    private static ResourceKey<DensityFunction> vanilla(String path) {
        return ResourceKey.create(Registries.DENSITY_FUNCTION, ResourceLocation.withDefaultNamespace(path));
    }

    private static DensityFunction ref(HolderGetter<DensityFunction> fns, String path) {
        return new DensityFunctions.HolderHolder(fns.getOrThrow(vanilla(path)));
    }

    public static NoiseRouter build(TerrainSettings s, HolderGetter<DensityFunction> fns, HolderGetter<NormalNoise.NoiseParameters> noises) {
        Holder<NormalNoise.NoiseParameters> probe = noises.getOrThrow(ComfysWorldgen.SEED_PROBE);
        DensityFunction rough = ref(fns, "overworld/base_3d_noise");

        DensityFunction barrier = DensityFunctions.noise(noises.getOrThrow(Noises.AQUIFER_BARRIER), 0.5);
        DensityFunction flood = DensityFunctions.noise(noises.getOrThrow(Noises.AQUIFER_FLUID_LEVEL_FLOODEDNESS), 0.67);
        DensityFunction spread = DensityFunctions.noise(noises.getOrThrow(Noises.AQUIFER_FLUID_LEVEL_SPREAD), 0.7142857142857143);
        DensityFunction lava = DensityFunctions.noise(noises.getOrThrow(Noises.AQUIFER_LAVA));

        // Temperatura y humedad: el ruido vanilla, con el tamaño de bioma elegido (más grande = ruido más lento) y un empujón
        DensityFunction shiftX = ref(fns, "shift_x");
        DensityFunction shiftZ = ref(fns, "shift_z");
        double xz = 0.25 / s.get(Param.BIOME_SIZE);
        DensityFunction temperature = DensityFunctions.add(
                DensityFunctions.shiftedNoise2d(shiftX, shiftZ, xz, noises.getOrThrow(Noises.TEMPERATURE)),
                DensityFunctions.constant(s.get(Param.TEMPERATURE)));
        DensityFunction vegetation = DensityFunctions.add(
                DensityFunctions.shiftedNoise2d(shiftX, shiftZ, xz, noises.getOrThrow(Noises.VEGETATION)),
                DensityFunctions.constant(s.get(Param.HUMIDITY)));

        DensityFunction continents = DensityFunctions.flatCache(TerrainDensity.of(s, Output.CONTINENTS, probe, DensityFunctions.zero()));
        DensityFunction erosion = DensityFunctions.flatCache(TerrainDensity.of(s, Output.EROSION, probe, DensityFunctions.zero()));
        DensityFunction ridges = DensityFunctions.flatCache(TerrainDensity.of(s, Output.RIDGES, probe, DensityFunctions.zero()));
        DensityFunction depth = TerrainDensity.of(s, Output.DEPTH, probe, DensityFunctions.zero());
        DensityFunction surface = TerrainDensity.of(s, Output.SURFACE, probe, rough);
        DensityFunction surfacePlain = TerrainDensity.of(s, Output.SURFACE, probe, DensityFunctions.zero());

        // --- Cuevas (como vanilla, con cantidades) ---
        double all = s.get(Param.CAVES);
        double cheeseA = all * s.get(Param.CHEESE);
        double spaghettiA = all * s.get(Param.SPAGHETTI);
        double noodleA = all * s.get(Param.NOODLES);
        double cavernA = s.get(Param.CAVERNS);
        double entranceA = all * s.get(Param.ENTRANCES);
        final double OFF = 64.0;

        DensityFunction entrances = entranceA <= 0.001 ? DensityFunctions.constant(OFF)
                : DensityFunctions.add(ref(fns, "overworld/caves/entrances"), DensityFunctions.constant((1.0 - entranceA) * 0.28));
        DensityFunction spaghetti = spaghettiA <= 0.001 ? DensityFunctions.constant(OFF)
                : DensityFunctions.add(DensityFunctions.add(ref(fns, "overworld/caves/spaghetti_2d"), ref(fns, "overworld/caves/spaghetti_roughness_function")),
                        DensityFunctions.constant((1.0 - spaghettiA) * 0.3));
        DensityFunction cheeseCaves;
        if (cheeseA <= 0.001) {
            cheeseCaves = DensityFunctions.constant(OFF);
        } else {
            DensityFunction caveLayer = DensityFunctions.noise(noises.getOrThrow(Noises.CAVE_LAYER), 8.0);
            // "Cavernas": menos castigo fuera de las capas = cuevas queso más altas y grandes
            double layerWeight = 4.0 / Math.max(0.25, cavernA);
            DensityFunction layerized = DensityFunctions.mul(DensityFunctions.constant(layerWeight), caveLayer.square());
            DensityFunction caveCheese = DensityFunctions.noise(noises.getOrThrow(Noises.CAVE_CHEESE), 0.6666666666666666);
            DensityFunction cheese = DensityFunctions.add(
                    DensityFunctions.add(DensityFunctions.constant(0.27 + (1.0 - cheeseA) * 0.35), caveCheese).clamp(-1.0, 1.0),
                    DensityFunctions.add(DensityFunctions.constant(1.5), DensityFunctions.mul(DensityFunctions.constant(-0.64), surface)).clamp(0.0, 0.5));
            cheeseCaves = DensityFunctions.add(layerized, cheese);
        }
        DensityFunction caves = DensityFunctions.min(DensityFunctions.min(cheeseCaves, entrances), spaghetti);
        DensityFunction pillars = ref(fns, "overworld/caves/pillars");
        DensityFunction pillarsChoice = DensityFunctions.rangeChoice(pillars, -1000000.0, 0.03, DensityFunctions.constant(-1000000.0), pillars);
        DensityFunction underground = DensityFunctions.max(caves, pillarsChoice);

        DensityFunction nearSurface = DensityFunctions.min(surface, DensityFunctions.mul(DensityFunctions.constant(5.0), entrances));
        DensityFunction withCaves = DensityFunctions.rangeChoice(surface, -1000000.0, 1.5625, nearSurface, underground);
        DensityFunction noodle = noodleA <= 0.001 ? DensityFunctions.constant(OFF)
                : DensityFunctions.add(ref(fns, "overworld/caves/noodle"), DensityFunctions.constant((1.0 - noodleA) * 0.12));
        DensityFunction finalDensity = DensityFunctions.min(postProcess(slide(withCaves)), noodle);

        DensityFunction initial = slide(DensityFunctions.add(surfacePlain, DensityFunctions.constant(-0.703125)).clamp(-64.0, 64.0));

        // --- Vetas de mena (igual que vanilla) ---
        DensityFunction y = ref(fns, "y");
        int minY = -60;
        int maxY = 50;
        DensityFunction veinToggle = yLimited(y, DensityFunctions.noise(noises.getOrThrow(Noises.ORE_VEININESS), 1.5, 1.5), minY, maxY, 0);
        DensityFunction veinA = yLimited(y, DensityFunctions.noise(noises.getOrThrow(Noises.ORE_VEIN_A), 4.0, 4.0), minY, maxY, 0).abs();
        DensityFunction veinB = yLimited(y, DensityFunctions.noise(noises.getOrThrow(Noises.ORE_VEIN_B), 4.0, 4.0), minY, maxY, 0).abs();
        DensityFunction veinRidged = DensityFunctions.add(DensityFunctions.constant(-0.08F), DensityFunctions.max(veinA, veinB));
        DensityFunction veinGap = DensityFunctions.noise(noises.getOrThrow(Noises.ORE_GAP));

        return new NoiseRouter(barrier, flood, spread, lava, temperature, vegetation, continents, erosion, depth, ridges, initial,
                finalDensity, veinToggle, veinRidged, veinGap);
    }

    private static DensityFunction postProcess(DensityFunction f) {
        return DensityFunctions.mul(DensityFunctions.interpolated(DensityFunctions.blendDensity(f)), DensityFunctions.constant(0.64)).squeeze();
    }

    // Arriba (desde y=292) el terreno se desvanece en aire; abajo del todo (y -64..-40) se vuelve piedra, como en vanilla
    private static DensityFunction slide(DensityFunction f) {
        DensityFunction top = DensityFunctions.yClampedGradient(292, 314, 1.0, 0.0);
        DensityFunction a = DensityFunctions.lerp(top, -0.078125, f);
        DensityFunction bottom = DensityFunctions.yClampedGradient(-64, -40, 0.0, 1.0);
        return DensityFunctions.lerp(bottom, 0.1171875, a);
    }

    private static DensityFunction yLimited(DensityFunction y, DensityFunction f, int min, int max, int outside) {
        return DensityFunctions.interpolated(DensityFunctions.rangeChoice(y, min, max + 1, f, DensityFunctions.constant(outside)));
    }
}
