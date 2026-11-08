package com.comfyghoster.comfyscombat;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Efectos nuevos del mod. "Aturdido": no se puede andar ni saltar (velocidad y salto a 0) y, mientras dura, sus golpes no
// hacen daño (ServerFists). Se ve con partículas amarillas, como cualquier efecto
public final class ModEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ComfysCombat.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> STUNNED = EFFECTS.register("stunned", () -> new Stunned()
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "stunned_speed"),
                    -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "stunned_jump"),
                    -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    private ModEffects() {
    }

    public static void register(IEventBus modEventBus) {
        EFFECTS.register(modEventBus);
    }

    // El constructor de MobEffect no es público: hace falta una clase propia, aunque no añada nada
    private static final class Stunned extends MobEffect {
        Stunned() {
            super(MobEffectCategory.HARMFUL, 0xFFE14D);
        }
    }
}
