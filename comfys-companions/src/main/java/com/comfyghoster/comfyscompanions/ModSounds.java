package com.comfyghoster.comfyscompanions;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registra un "evento de sonido" por cada variante de cada frase (voice.come_on.1, asha.hurt.3...).
// Qué archivo .ogg suena en cada uno se decide en assets/comfyscompanions/sounds.json
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ComfysCompanions.MODID);

    private static final Map<Voice, List<DeferredHolder<SoundEvent, SoundEvent>>> BY_VOICE = new EnumMap<>(Voice.class);
    private static final Map<AshaLine, List<DeferredHolder<SoundEvent, SoundEvent>>> BY_ASHA = new EnumMap<>(AshaLine.class);

    static {
        for (Voice voice : Voice.values()) {
            List<DeferredHolder<SoundEvent, SoundEvent>> variants = new ArrayList<>();
            for (int i = 1; i <= voice.variants(); i++) {
                variants.add(register(voice.soundName(i)));
            }
            BY_VOICE.put(voice, variants);
        }
        for (AshaLine line : AshaLine.values()) {
            List<DeferredHolder<SoundEvent, SoundEvent>> variants = new ArrayList<>();
            for (int i = 1; i <= line.variants(); i++) {
                variants.add(register(line.soundName(i)));
            }
            BY_ASHA.put(line, variants);
        }
    }

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    // Devuelve la variante número "index" (empezando en 0)
    public static SoundEvent get(Voice voice, int index) {
        return BY_VOICE.get(voice).get(index).get();
    }

    // Lo mismo para las frases de Asha (variante "index", empezando en 0)
    public static SoundEvent get(AshaLine line, int index) {
        return BY_ASHA.get(line).get(index).get();
    }

    // --- Duración de cada audio (durations.json, que mide el script generar-asha.ps1). Se lee del propio mod, así que sirve
    // igual en el cliente y en un servidor dedicado ---
    private static Map<String, Float> durations;

    // Segundos que dura el audio con esa clave ("asha.hurt.3", "come_on.1"...), o -1 si ese audio no existe (frase sin voz)
    public static synchronized float duration(String key) {
        if (durations == null) {
            durations = new HashMap<>();
            try (InputStream in = ModSounds.class.getResourceAsStream("/assets/" + ComfysCompanions.MODID + "/durations.json")) {
                if (in != null) {
                    JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                        durations.put(entry.getKey(), entry.getValue().getAsFloat());
                    }
                }
            } catch (Exception e) {
                ComfysCompanions.LOGGER.warn("No se pudo leer durations.json: {}", e.toString());
            }
        }
        return durations.getOrDefault(key, -1.0f);
    }
}
