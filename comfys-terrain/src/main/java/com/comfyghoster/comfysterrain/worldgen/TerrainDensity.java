package com.comfyghoster.comfysterrain.worldgen;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

// Una "función de densidad" nueva para el sistema de generación de Minecraft. Minecraft pregunta en cada punto (x, y, z) un número:
// positivo = piedra, negativo = aire. Las nuestras salen del motor (TerrainEngine):
//   SURFACE  → densidad del terreno: (altura del suelo - y), más un poco de rugosidad 3D (salientes) del ruido vanilla
//   DEPTH    → profundidad bajo la superficie (para los biomas de cueva)
//   CONTINENTS / EROSION / RIDGES → los parámetros de clima con los que se eligen los biomas
// Se usan dentro del "noise router" normal de Minecraft, así las cuevas, estructuras, acuíferos, menas y mods de optimización
// (C2ME, Noisium...) siguen funcionando.
// La semilla del mundo no llega directamente: se saca de un ruido "sonda" que Minecraft prepara con la semilla (seed_probe).
public record TerrainDensity(TerrainSettings settings, Output output, Holder<NormalNoise.NoiseParameters> probe, DensityFunction child,
        @Nullable TerrainEngine engine) implements DensityFunction {

    // La pendiente de la densidad: 0,128 por bloque, como la del terreno vanilla (así las cuevas respetan la superficie igual)
    public static final double K = 0.128;

    public enum Output implements StringRepresentable {
        SURFACE("surface"), DEPTH("depth"), CONTINENTS("continents"), EROSION("erosion"), RIDGES("ridges");

        public static final Codec<Output> CODEC = StringRepresentable.fromEnum(Output::values);
        private final String name;

        Output(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final MapCodec<TerrainDensity> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            TerrainSettings.CODEC.optionalFieldOf("settings", TerrainSettings.DEFAULT).forGetter(TerrainDensity::settings),
            Output.CODEC.fieldOf("output").forGetter(TerrainDensity::output),
            RegistryOps.retrieveElement(ComfysWorldgen.SEED_PROBE),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("roughness", DensityFunctions.zero()).forGetter(TerrainDensity::child))
            .apply(i, (s, o, p, c) -> new TerrainDensity(s, o, p, c, null)));
    public static final KeyDispatchDataCodec<TerrainDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    public static TerrainDensity of(TerrainSettings s, Output o, Holder<NormalNoise.NoiseParameters> probe, DensityFunction child) {
        return new TerrainDensity(s, o, probe, child, null);
    }

    @Override
    public double compute(FunctionContext ctx) {
        TerrainEngine e = engine;
        int y = ctx.blockY();
        if (e == null) {
            // (sin motor, p. ej. si alguien evalúa la función sin semilla: un suelo plano a nivel del mar)
            return switch (output) {
                case SURFACE -> (TerrainEngine.SEA - y) * K;
                case DEPTH -> (TerrainEngine.SEA - y) / 128.0;
                default -> 0.0;
            };
        }
        TerrainEngine.Column c = e.column(ctx.blockX(), ctx.blockZ());
        return switch (output) {
            case SURFACE -> {
                double d = (c.height - y) * K;
                // Rugosidad 3D solo cerca de la superficie (lejos no cambia nada y nos ahorramos el ruido)
                if (c.roughFactor > 0.0 && d > -2.5 && d < 2.5) {
                    // En laderas muy empinadas la rugosidad hacía agujas y paredes raras: se reduce según la pendiente
                    TerrainEngine.Column cx = e.column(ctx.blockX() + 4, ctx.blockZ());
                    TerrainEngine.Column cz = e.column(ctx.blockX(), ctx.blockZ() + 4);
                    double slope = (Math.abs(cx.height - c.height) + Math.abs(cz.height - c.height)) * 0.125;
                    d += child.compute(ctx) * c.roughFactor * 0.45 / (1.0 + slope * slope * 1.5);
                }
                yield d;
            }
            case DEPTH -> (c.height - y) / 128.0;
            case CONTINENTS -> c.continentalness;
            case EROSION -> c.erosionValue;
            case RIDGES -> c.weirdness;
        };
    }

    @Override
    public void fillArray(double[] values, ContextProvider provider) {
        provider.fillAllDirectly(values, this);
    }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        DensityFunction c = child.mapAll(visitor);
        TerrainEngine e = engine;
        if (e == null) {
            DensityFunction.NoiseHolder holder = visitor.visitNoise(new DensityFunction.NoiseHolder(probe));
            if (holder.noise() != null) {
                e = TerrainEngine.get(settings, seedFrom(holder.noise()));
            }
        }
        return visitor.apply(new TerrainDensity(settings, output, probe, c, e));
    }

    // Saca un número "semilla" del ruido sonda (que Minecraft ha creado con la semilla del mundo): siempre el mismo para el mismo
    // mundo, distinto entre mundos
    static long seedFrom(NormalNoise noise) {
        long h = 0x9E3779B97F4A7C15L;
        for (int k = 0; k < 6; k++) {
            double v = noise.getValue(k * 13.37 + 0.5, 7.1 * k + 0.25, -k * 3.3 + 0.75);
            h = (h ^ Double.doubleToLongBits(v)) * 0xBF58476D1CE4E5B9L;
            h ^= h >>> 29;
        }
        return h;
    }

    @Override
    public double minValue() {
        return switch (output) {
            case SURFACE -> -60.0;
            case DEPTH -> -4.0;
            default -> -1.2;
        };
    }

    @Override
    public double maxValue() {
        return switch (output) {
            case SURFACE -> 60.0;
            case DEPTH -> 4.0;
            default -> 1.2;
        };
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }
}
