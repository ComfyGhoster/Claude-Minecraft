package com.comfyghoster.comfysclimate;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

// El daño del frío (hipotermia) y del calor (golpe de calor): tipos de daño propios (data/comfysclimate/damage_type) para que el mensaje
// de muerte diga de qué murió; la armadura no lo para y no empuja (data/minecraft/tags/damage_type)
public final class ClimateDamage {
    public static final ResourceKey<DamageType> HYPOTHERMIA = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "hypothermia"));
    public static final ResourceKey<DamageType> HEATSTROKE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(ComfysClimate.MODID, "heatstroke"));

    private ClimateDamage() {
    }

    static DamageSource source(ServerLevel level, boolean cold) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(cold ? HYPOTHERMIA : HEATSTROKE));
    }
}
