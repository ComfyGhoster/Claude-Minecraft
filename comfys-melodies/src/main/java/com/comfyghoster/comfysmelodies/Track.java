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
// - loop: se repite sin parar (sin silencio entre vueltas) mientras siga en su situación y bioma, como la música de los biomas de
//   Terraria. El .ogg debe estar preparado como bucle (el script de conversión funde su final con su principio)
// - uninterruptible: mientras suena, el combate, los asaltos y los jefes NO la cortan: su música espera a que termine
//   (para las canciones épicas que se estropean si se cortan a mitad)
// - weight: probabilidad relativa de salir elegida entre las que valen (1 = normal, 0.3 = mucho menos)
// - pauseAfterMin/pauseAfterMax: silencio (segundos) tras ella en lugar del normal (0 = el normal). Para las canciones de ánimo distinto:
//   un silencio largo antes de la siguiente evita un cambio brusco
// - invitesRest: canción para descansar. Mientras suena, otros mods (Comfy's Companions: Asha) pueden invitarte a sentarte
public record Track(String id, ResourceLocation sound, String title, EnumSet<Situation> situations,
        List<TagKey<Biome>> biomeTags, List<ResourceLocation> biomeIds, List<java.util.regex.Pattern> biomePatterns, float volume, boolean loop,
        boolean uninterruptible, float weight, int pauseAfterMin, int pauseAfterMax, boolean invitesRest) {

    public boolean isGeneric() {
        return biomeTags.isEmpty() && biomeIds.isEmpty() && biomePatterns.isEmpty();
    }

    // ¿Está ese bioma nombrado TAL CUAL en la lista (no por una etiqueta)? Esas canciones mandan sobre las que lo cogen por etiqueta
    public boolean namesBiome(Holder<Biome> biome) {
        for (ResourceLocation id : biomeIds) {
            if (biome.is(id)) {
                return true;
            }
        }
        return false;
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
        // Por el NOMBRE del bioma (patrones con *): para los biomas de mods que no llevan las etiquetas que deberían (el "Bosque primario"
        // de Biomes O' Plenty no está en ninguna etiqueta de bosque)
        if (!biomePatterns.isEmpty()) {
            String name = biome.unwrapKey().map(key -> key.location().toString()).orElse("");
            for (java.util.regex.Pattern pattern : biomePatterns) {
                if (pattern.matcher(name).matches()) {
                    return true;
                }
            }
        }
        return false;
    }

    static TagKey<Biome> biomeTag(ResourceLocation id) {
        return TagKey.create(Registries.BIOME, id);
    }
}
