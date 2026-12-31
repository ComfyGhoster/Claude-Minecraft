package com.comfyghoster.comfysscarymonsters.attack;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

// Sin gravedad mientras un zombi o un creeper vuela en su salto. Se hace con un modificador "transitorio" (no se guarda) y no con
// setNoGravity, que Minecraft SÍ guarda: si el mundo se cerraba en pleno salto, el mob se quedaba flotando para siempre
final class FlightGravity {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "leap");

    private FlightGravity() {
    }

    static void off(Mob mob) {
        AttributeInstance gravity = mob.getAttribute(Attributes.GRAVITY);
        if (gravity != null) {
            gravity.addOrUpdateTransientModifier(new AttributeModifier(ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    static void on(Mob mob) {
        AttributeInstance gravity = mob.getAttribute(Attributes.GRAVITY);
        if (gravity != null) {
            gravity.removeModifier(ID);
        }
    }
}
