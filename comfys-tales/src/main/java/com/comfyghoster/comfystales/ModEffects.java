package com.comfyghoster.comfystales;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// Efectos nuevos del mod.
// "Enraizado" (Raíces del Elfo): las raíces le sujetan los pies. No puede andar, saltar ni volar (velocidades a 0), pero sí
// atacar a lo que tenga al lado. Las raíces que se ven alrededor de los pies las dibuja el cliente (client/RootsRenderer)
public final class ModEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ComfysTales.MODID);

    public static final DeferredHolder<MobEffect, MobEffect> ROOTED = EFFECTS.register("rooted", () -> new Rooted()
            .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("rooted_speed"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.FLYING_SPEED, id("rooted_flying"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
            .addAttributeModifier(Attributes.JUMP_STRENGTH, id("rooted_jump"), -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));

    private ModEffects() {
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, path);
    }

    public static void register(IEventBus modEventBus) {
        EFFECTS.register(modEventBus);
    }

    private static final class Rooted extends MobEffect {
        Rooted() {
            super(MobEffectCategory.HARMFUL, 0x5B3A1E);
        }

        // Cada tick: que los empujones no lo muevan y que los monstruos dejen de intentar caminar
        @Override
        public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
            return true;
        }

        @Override
        public boolean applyEffectTick(LivingEntity entity, int amplifier) {
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
            }
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, Math.min(motion.y, 0.0), 0.0);
            return true;
        }
    }
}
