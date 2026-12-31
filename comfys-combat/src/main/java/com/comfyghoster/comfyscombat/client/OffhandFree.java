package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;

// El BRAZO DE LA OTRA MANO cuando lleva algo (una antorcha, comida, un bloque...): los golpes de espada no lo mueven, así se queda con lo
// que pongan las capas de debajo (p. ej. la antorcha alzada de Comfy's Animations, alumbrando el camino). El escudo no cuenta: tiene sus
// propios golpes y su pose
final class OffhandFree {
    // (cada golpe sin ese brazo se hace una vez y se guarda; la clave es la animación entera, que ya va guardada en su caché)
    private static final Map<KeyframeAnimation, KeyframeAnimation> CACHE = new HashMap<>();

    private OffhandFree() {
    }

    // ¿Lleva algo en la otra mano que no sea un escudo?
    static boolean holdsSomething(LivingEntity entity) {
        ItemStack other = entity.getOffhandItem();
        return !other.isEmpty() && !(other.getItem() instanceof ShieldItem);
    }

    // La animación sin el brazo de la otra mano (ni lo que lleva en ella). leftHanded = la espada en la izquierda (el libre es el derecho)
    static KeyframeAnimation withoutOtherArm(KeyframeAnimation animation, boolean leftHanded) {
        if (animation == null) {
            return null;
        }
        return CACHE.computeIfAbsent(animation, a -> {
            KeyframeAnimation.AnimationBuilder b = a.mutableCopy();
            if (leftHanded) {
                b.rightArm.setEnabled(false);
                b.rightItem.setEnabled(false);
            } else {
                b.leftArm.setEnabled(false);
                b.leftItem.setEnabled(false);
            }
            return b.build();
        });
    }
}
