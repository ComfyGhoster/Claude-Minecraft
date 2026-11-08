package com.comfyghoster.comfysmelodies;

import java.util.EnumSet;
import java.util.List;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

// Una canción del tracks.json.
// - sound: el evento de sonido (definido en sounds.json) que reproduce el .ogg
// - title: el nombre que sale en el aviso "Ahora suena"
// - situations: en qué situaciones puede sonar
// - biomes: filtro opcional. Vacío = vale en cualquier bioma. Si no, lista de biomas ("minecraft:forest")
//   o etiquetas de bioma con # ("#minecraft:is_forest"). Las canciones con filtro que encaja tienen preferencia
// - volume: ajuste fino por si una pista suena más fuerte que las demás
public record Track(String id, ResourceLocation sound, String title, EnumSet<Situation> situations,
        List<TagKey<Biome>> biomeTags, List<ResourceLocation> biomeIds, float volume) {

    public boolean isGeneric() {
        return biomeTags.isEmpty() && biomeIds.isEmpty();
    }

    public boolean matchesBiome(Holder<Biome> biome) {
        for (TagKey<Biome> tag : biomeTags) {
            if (biome.is(tag)) {
                return true;
            }
        }
        for (ResourceLocation id : biomeIds) {
            if (biome.is(id)) {
                return true;
            }
        }
        return false;
    }

    static TagKey<Biome> biomeTag(ResourceLocation id) {
        return TagKey.create(Registries.BIOME, id);
    }
}
