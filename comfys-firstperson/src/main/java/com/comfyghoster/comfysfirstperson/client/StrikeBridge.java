package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Comfy's Combat, por reflexión (no es obligatorio): qué golpe está haciendo ahora (para enseñar las piernas en las patadas y encuadrar
// los ganchos de lado)
final class StrikeBridge {
    private static boolean tried;
    private static Method current;
    // FistAnimator.usesLegs: ¿el ataque de ahora golpea con la pierna? (patadas, giros con patada, golpes a bloques con los pies)
    private static Method usesLegs;

    private StrikeBridge() {
    }

    private static void init() {
        if (tried) {
            return;
        }
        tried = true;
        if (ModList.get().isLoaded("comfyscombat")) {
            try {
                Class<?> animator = Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator");
                current = animator.getMethod("currentStrike", AbstractClientPlayer.class);
                try {
                    usesLegs = animator.getMethod("usesLegs", AbstractClientPlayer.class);
                } catch (NoSuchMethodException e) {
                    // (versión vieja de Combat: se decide por el nombre del golpe)
                    usesLegs = null;
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                current = null;
                usesLegs = null;
            }
        }
    }

    static String current(AbstractClientPlayer player) {
        init();
        if (current == null) {
            return null;
        }
        try {
            return (String) current.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    // ¿Golpea ahora con la pierna? Lo dice Combat; si es una versión sin ese método, por el nombre del golpe (strike)
    static boolean usesLegs(AbstractClientPlayer player, String strike) {
        init();
        if (usesLegs != null) {
            try {
                return (Boolean) usesLegs.invoke(null, player);
            } catch (ReflectiveOperationException e) {
                return isKick(strike);
            }
        }
        return isKick(strike);
    }

    private static boolean triedFall;
    private static Method cameraDown;

    // ¿Te han derribado y la cámara está caída mirando al cielo? (TumbleCamera de Combat)
    static boolean cameraDown() {
        if (!triedFall) {
            triedFall = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    cameraDown = Class.forName("com.comfyghoster.comfyscombat.client.TumbleCamera").getMethod("isDown");
                } catch (ReflectiveOperationException | LinkageError e) {
                    cameraDown = null;
                }
            }
        }
        if (cameraDown == null) {
            return false;
        }
        try {
            return (Boolean) cameraDown.invoke(null);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static boolean triedHunger;
    private static Method hungerHand;

    // Atacando con hambre, la mano que no suelta la tripa (HungerHand.weight de Combat): cuánto, y negativo = la izquierda, positivo = la
    // derecha (0 sin Combat o con una versión sin el método)
    static float hungerHand(AbstractClientPlayer player, float tickDelta) {
        if (!triedHunger) {
            triedHunger = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    hungerHand = Class.forName("com.comfyghoster.comfyscombat.client.HungerHand").getMethod("weight", AbstractClientPlayer.class,
                            float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    hungerHand = null;
                }
            }
        }
        if (hungerHand == null) {
            return 0.0f;
        }
        try {
            return (Float) hungerHand.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException e) {
            return 0.0f;
        }
    }

    private static boolean triedCrawl;
    private static Method crawlArms;

    // Gateando, los brazos que Combat levanta del suelo para golpear o cubrirse (LowStance.crawlArms): 1 = el derecho, 2 = el izquierdo, sumados
    static int crawlArms(AbstractClientPlayer player) {
        if (!triedCrawl) {
            triedCrawl = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    crawlArms = Class.forName("com.comfyghoster.comfyscombat.client.LowStance").getMethod("crawlArms", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    crawlArms = null;
                }
            }
        }
        if (crawlArms == null) {
            return 0;
        }
        try {
            return (Integer) crawlArms.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private static boolean triedPlacing;
    private static Method placing;

    // Colocando un bloque (PlaceSwing.placingArm de Combat): 1 = con el brazo derecho, -1 = con el izquierdo, 0 = no (o sin ese método)
    static int placingArm(AbstractClientPlayer player) {
        if (!triedPlacing) {
            triedPlacing = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    placing = Class.forName("com.comfyghoster.comfyscombat.client.PlaceSwing").getMethod("placingArm", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    placing = null;
                }
            }
        }
        if (placing == null) {
            return 0;
        }
        try {
            return (Integer) placing.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    private static boolean triedStance;
    private static Method stanceTwo;

    // La postura con espada de Combat (SwordStance.isTwoHanded): ¿la lleva a DOS MANOS? (false sin Combat o con una versión sin el método)
    static boolean stanceTwoHanded(AbstractClientPlayer player) {
        if (!triedStance) {
            triedStance = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    stanceTwo = Class.forName("com.comfyghoster.comfyscombat.client.SwordStance").getMethod("isTwoHanded", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    stanceTwo = null;
                }
            }
        }
        if (stanceTwo == null) {
            return false;
        }
        try {
            return (Boolean) stanceTwo.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    static boolean isKick(String strike) {
        return strike != null && (strike.contains("KICK") || strike.contains("SWEEP") || strike.contains("STOMP"));
    }
}
