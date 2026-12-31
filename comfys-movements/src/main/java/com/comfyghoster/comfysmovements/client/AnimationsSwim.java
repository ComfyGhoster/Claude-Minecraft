package com.comfyghoster.comfysmovements.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// El NADO DE TORTUGA de Comfy's Animations (por reflexión: Animations no es obligatorio). Su capa va justo encima del nado de aquí y lo
// tapa; para que las estelas de SwimFx sigan a las manos y los pies que se ven, se le preguntan sus ángulos (TurtleSwim.swimLimbs:
// pitch y apertura de cada brazo y pitch de cada pierna, en grados y con los convenios de SwimAnimator). null sin Animations o sin ese nado
final class AnimationsSwim {
    private static boolean tried;
    private static Method limbs;

    private AnimationsSwim() {
    }

    static float[] limbs(AbstractClientPlayer player) {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysanimations")) {
                try {
                    limbs = Class.forName("com.comfyghoster.comfysanimations.client.TurtleSwim").getMethod("swimLimbs", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    limbs = null;
                }
            }
        }
        if (limbs == null) {
            return null;
        }
        try {
            return (float[]) limbs.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // No se vuelve a intentar: se pregunta en cada tick
            limbs = null;
            return null;
        }
    }
}
