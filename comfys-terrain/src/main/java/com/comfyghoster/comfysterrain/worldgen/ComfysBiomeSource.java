package com.comfyghoster.comfysterrain.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

// "Envoltorio" de la fuente de biomas normal (la de Minecraft, o la de TerraBlender/Terralith si están): reparte los biomas
// EXACTAMENTE igual (todo se lo pregunta a la de dentro), pero además AVISA a Minecraft de que existen nuestros biomas propios
// (valle de lava, isla volcánica, cima volcánica, meseta de sabana).
// ¿Por qué hace falta? Al decorar un chunk (árboles, hierba, flores...), Minecraft SOLO usa los biomas de esa lista de
// "biomas posibles". Nuestros biomas los pone el generador después (no salen de la fuente de biomas), así que sin este aviso
// sus decoraciones se saltaban en silencio: la meseta de sabana salía pelada, sin acacias ni hierba.
public class ComfysBiomeSource extends BiomeSource {
    public static final MapCodec<ComfysBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("inner").forGetter(s -> s.inner),
            RegistryOps.retrieveGetter(Registries.BIOME))
            .apply(i, ComfysBiomeSource::new));

    // Los biomas que el generador puede poner por su cuenta
    private static final List<ResourceKey<Biome>> EXTRAS = List.of(ComfysChunkGenerator.LAVA_VALLEY, ComfysChunkGenerator.VOLCANIC_ISLAND,
            ComfysChunkGenerator.VOLCANIC_PEAK, ComfysChunkGenerator.SAVANNA_MESA);

    final BiomeSource inner;
    private final List<Holder<Biome>> extras = new ArrayList<>();

    public ComfysBiomeSource(BiomeSource inner, HolderGetter<Biome> biomes) {
        // (si ya viene envuelta, no se envuelve dos veces)
        this.inner = inner instanceof ComfysBiomeSource c ? c.inner : inner;
        for (ResourceKey<Biome> k : EXTRAS) {
            biomes.get(k).ifPresent(extras::add);
        }
    }

    public BiomeSource inner() {
        return inner;
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Stream.concat(inner.possibleBiomes().stream(), extras.stream()).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return inner.getNoiseBiome(x, y, z, sampler);
    }

    @Override
    public void addDebugInfo(List<String> info, BlockPos pos, Climate.Sampler sampler) {
        inner.addDebugInfo(info, pos, sampler);
    }
}
