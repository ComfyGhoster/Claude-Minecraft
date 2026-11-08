package com.comfyghoster.comfysthoughts;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Registra un "evento de sonido" por cada variante de cada pensamiento (thought.night.1, thought.night.2...).
// Qué archivo .ogg suena en cada uno se decide en assets/comfysthoughts/sounds.json
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ComfysThoughts.MODID);

    private static final Map<Thought, List<DeferredHolder<SoundEvent, SoundEvent>>> BY_THOUGHT = new EnumMap<>(Thought.class);

    static {
        for (Thought thought : Thought.values()) {
            List<DeferredHolder<SoundEvent, SoundEvent>> variants = new ArrayList<>();
            for (int i = 1; i <= thought.variants(); i++) {
                variants.add(SOUNDS.register("thought." + thought.id() + "." + i, SoundEvent::createVariableRangeEvent));
            }
            BY_THOUGHT.put(thought, variants);
        }
    }

    private ModSounds() {
    }

    // Devuelve la variante número "index" (empezando en 0)
    public static SoundEvent get(Thought thought, int index) {
        return BY_THOUGHT.get(thought).get(index).get();
    }
}
