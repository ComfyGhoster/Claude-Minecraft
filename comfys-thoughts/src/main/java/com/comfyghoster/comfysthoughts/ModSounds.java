package com.comfyghoster.comfysthoughts;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

// Prepara un "evento de sonido" por cada variante de cada pensamiento (thought.night.1, thought.night.2...).
// Qué archivo .ogg suena en cada uno se decide en assets/comfysthoughts/sounds.json.
// NO se apuntan en el registro del juego: NeoForge compara ese registro al entrar a un servidor y echa a quien no tenga los mismos sonidos.
// No hace falta: los pensamientos solo suenan en el juego de cada uno, el servidor nunca los manda
public final class ModSounds {
    private static final Map<Thought, List<SoundEvent>> BY_THOUGHT = new EnumMap<>(Thought.class);

    static {
        for (Thought thought : Thought.values()) {
            List<SoundEvent> variants = new ArrayList<>();
            for (int i = 1; i <= thought.variants(); i++) {
                variants.add(SoundEvent.createVariableRangeEvent(
                        ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "thought." + thought.id() + "." + i)));
            }
            BY_THOUGHT.put(thought, variants);
        }
    }

    private ModSounds() {
    }

    // Devuelve la variante número "index" (empezando en 0)
    public static SoundEvent get(Thought thought, int index) {
        return BY_THOUGHT.get(thought).get(index);
    }
}
