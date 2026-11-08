package com.comfyghoster.comfysmelodies;

import java.io.Reader;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.biome.Biome;

// Lista de canciones. Se lee de "assets/<cualquier_namespace>/comfysmelodies/tracks.json", así un resource pack
// puede añadir canciones (o cambiar una existente usando el mismo "id") sin tocar el mod
public final class TrackLibrary implements ResourceManagerReloadListener {
    public static final TrackLibrary INSTANCE = new TrackLibrary();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String FILE = "comfysmelodies/tracks.json";

    private Map<String, Track> tracks = Map.of();

    private TrackLibrary() {
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Map<String, Track> loaded = new LinkedHashMap<>();
        for (String namespace : manager.getNamespaces()) {
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(namespace, FILE);
            // Un archivo por cada pack que lo tenga, de menor a mayor prioridad: el último gana si repite un id
            for (Resource resource : manager.getResourceStack(location)) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    for (JsonElement element : GsonHelper.getAsJsonArray(root, "tracks")) {
                        Track track = parse(element.getAsJsonObject());
                        if (track != null) {
                            loaded.put(track.id(), track);
                        }
                    }
                } catch (Exception e) {
                    LOGGER.error("[Comfy's Melodies] Could not read {} from pack {}", location, resource.sourcePackId(), e);
                }
            }
        }
        tracks = loaded;
        LOGGER.info("[Comfy's Melodies] Loaded {} tracks", loaded.size());
    }

    @Nullable
    private static Track parse(JsonObject json) {
        String id = GsonHelper.getAsString(json, "id");
        EnumSet<Situation> situations = EnumSet.noneOf(Situation.class);
        for (JsonElement s : GsonHelper.getAsJsonArray(json, "situations")) {
            Situation situation = Situation.byName(s.getAsString());
            if (situation == null) {
                LOGGER.warn("[Comfy's Melodies] Track '{}': unknown situation '{}'", id, s.getAsString());
            } else {
                situations.add(situation);
            }
        }
        if (situations.isEmpty()) {
            LOGGER.warn("[Comfy's Melodies] Track '{}' has no valid situation, ignored", id);
            return null;
        }
        List<TagKey<Biome>> tags = new ArrayList<>();
        List<ResourceLocation> ids = new ArrayList<>();
        JsonArray biomes = GsonHelper.getAsJsonArray(json, "biomes", new JsonArray());
        for (JsonElement b : biomes) {
            String text = b.getAsString();
            if (text.startsWith("#")) {
                tags.add(Track.biomeTag(ResourceLocation.parse(text.substring(1))));
            } else {
                ids.add(ResourceLocation.parse(text));
            }
        }
        return new Track(id, ResourceLocation.parse(GsonHelper.getAsString(json, "sound")),
                GsonHelper.getAsString(json, "title", id), situations, List.copyOf(tags), List.copyOf(ids),
                GsonHelper.getAsFloat(json, "volume", 1.0f));
    }

    public boolean hasAny(Situation situation) {
        for (Track track : tracks.values()) {
            if (track.situations().contains(situation)) {
                return true;
            }
        }
        return false;
    }

    // Canciones válidas para una situación en un bioma: si hay alguna específica de ese bioma, solo esas;
    // si no, las genéricas (sin filtro). Las de otros biomas nunca
    public List<Track> candidates(Situation situation, @Nullable Holder<Biome> biome) {
        List<Track> specific = new ArrayList<>();
        List<Track> generic = new ArrayList<>();
        for (Track track : tracks.values()) {
            if (!track.situations().contains(situation)) {
                continue;
            }
            if (track.isGeneric()) {
                generic.add(track);
            } else if (biome != null && track.matchesBiome(biome)) {
                specific.add(track);
            }
        }
        return specific.isEmpty() ? generic : specific;
    }

    public int size() {
        return tracks.size();
    }
}
