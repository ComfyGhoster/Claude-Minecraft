package com.comfyghoster.comfysscarymonsters;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

// Sonidos propios del mod. Qué archivo suena en cada uno lo dice assets/comfysscarymonsters/sounds.json: de momento son
// sonidos de Minecraft cambiados de tono (el rugido es el del devastador, más agudo). Cuando haya audios propios, basta con
// poner los .ogg en assets/comfysscarymonsters/sounds/ y cambiar sounds.json; el código no cambia
public final class ModSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ComfysScaryMonsters.MODID);

    // El zombi te descubre y ruge
    public static final Supplier<SoundEvent> ZOMBIE_ROAR = register("zombie.roar");
    // Un zombi lejano contesta al rugido
    public static final Supplier<SoundEvent> ZOMBIE_ANSWER = register("zombie.answer");
    // Gruñidos mientras te persigue
    public static final Supplier<SoundEvent> ZOMBIE_GROWL = register("zombie.growl");
    // Chillido al abalanzarse
    public static final Supplier<SoundEvent> ZOMBIE_SCREECH = register("zombie.screech");
    // Mordisco mientras te tiene agarrado
    public static final Supplier<SoundEvent> ZOMBIE_BITE = register("zombie.bite");
    // Alguien llama a la puerta
    public static final Supplier<SoundEvent> DOOR_KNOCK = register("door.knock");

    private ModSounds() {
    }

    private static Supplier<SoundEvent> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, name);
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
