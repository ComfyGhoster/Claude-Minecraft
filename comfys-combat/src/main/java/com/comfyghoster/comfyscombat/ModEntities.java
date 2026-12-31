package com.comfyghoster.comfyscombat;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Entidades nuevas del mod: el MAZO LANZADO (lanzamiento libre, ThrownMace)
public final class ModEntities {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ComfysCombat.MODID);

    // (se ve desde lejos y su posición se manda cada tick: vuela rápido y rebota)
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownMace>> THROWN_MACE = ENTITIES.register("thrown_mace",
            () -> EntityType.Builder.<ThrownMace>of(ThrownMace::new, MobCategory.MISC).sized(0.5f, 0.5f).eyeHeight(0.25f).fireImmune()
                    .clientTrackingRange(10).updateInterval(1).build("thrown_mace"));

    private ModEntities() {
    }

    public static void register(IEventBus modEventBus) {
        ENTITIES.register(modEventBus);
    }
}
