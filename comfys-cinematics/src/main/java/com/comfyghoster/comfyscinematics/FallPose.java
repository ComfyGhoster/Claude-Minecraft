package com.comfyghoster.comfyscinematics;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Las poses de la caída de la primera cinemática (capas de Player Animator por encima de las demás):
// - 1, cayendo: boca abajo, en "estrella" (brazos abiertos a los lados y piernas abiertas hacia atrás), moviendo brazos y piernas
//   en pequeños círculos, como al lanzarse en paracaídas
// - 2, tumbado en el suelo boca abajo, con los brazos y las piernas abiertos
// - 3, levantándose: se apoya en los brazos, sube sobre las rodillas y se pone de pie, todo seguido
// Ángulo visto = pieza - inclinación del cuerpo; pitch negativo = hacia delante; roll positivo en el brazo derecho = abrirlo hacia
// fuera (y en el izquierdo, negativo); body.y negativo = el cuerpo baja. Los signos están puestos a mano
final class FallPose {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "fall");
    private static final int LAYER_PRIORITY = 2000;
    // Lo que dura cada vuelta del círculo de la caída (ticks) y la animación de levantarse
    private static final int LOOP_TICKS = 24;
    static final int GET_UP_TICKS = 32;
    private static KeyframeAnimation fall;
    private static KeyframeAnimation lie;
    private static KeyframeAnimation getUp;

    private FallPose() {
    }

    static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<IAnimation>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Las actuaciones de las demás cinemáticas (ActorPose), para que las vean los demás: el número que viaja por la red (0 = no se cuenta)
    private static final ActorPose.Act[] SHARED = { ActorPose.Act.JOIN, ActorPose.Act.RESPAWN, ActorPose.Act.WAKE, ActorPose.Act.ARRIVE };
    static final int FIRST_SHARED = 4;
    static final int LAST_SHARED = 7;

    // (en primera persona haces lo mismo: los demás ven la versión de fuera)
    static int modeFor(ActorPose.Act act) {
        ActorPose.Act seen = act == ActorPose.Act.JOIN_EYES ? ActorPose.Act.JOIN : act == ActorPose.Act.RESPAWN_EYES ? ActorPose.Act.RESPAWN : act;
        int i = java.util.Arrays.asList(SHARED).indexOf(seen);
        return i < 0 ? 0 : FIRST_SHARED + i;
    }

    // 0 = quitar la pose; 1 = cayendo; 2 = tumbado; 3 = levantándose; 4 a 7 = SHARED
    static void apply(AbstractClientPlayer player, int mode) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        switch (mode) {
            case 1 -> layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(8, Ease.OUTQUAD), new KeyframeAnimationPlayer(fall()));
            case 2 -> layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.OUTCUBIC), new KeyframeAnimationPlayer(lie()));
            case 3 -> layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(3, Ease.INOUTSINE), new KeyframeAnimationPlayer(getUp()));
            case FIRST_SHARED, 5, 6, LAST_SHARED -> layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(4, Ease.INOUTSINE),
                    new KeyframeAnimationPlayer(ActorPose.of(SHARED[mode - FIRST_SHARED])));
            default -> {
                if (layer.getAnimation() != null) {
                    layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(6, Ease.INOUTSINE), null);
                }
            }
        }
    }

    private static KeyframeAnimation.AnimationBuilder builder(String name, int end, boolean loop) {
        KeyframeAnimation.AnimationBuilder b = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        b.setName(name);
        b.setAuthor("ComfyGhoster");
        b.beginTick = 0;
        b.endTick = end;
        b.stopTick = end;
        b.isLooped = loop;
        b.returnTick = 0;
        return b;
    }

    private static void key(State axis, int tick, double degrees, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick, (float) degrees, ease, 0, true);
    }

    // Un eje que oscila alrededor de "center" con una amplitud, completando una vuelta en LOOP_TICKS, empezando "offset" ticks
    // desplazado (dos ejes con un cuarto de vuelta de diferencia dibujan un círculo)
    private static void circle(State axis, double center, double amplitude, int offset) {
        axis.setEnabled(true);
        for (int tick = 0; tick <= LOOP_TICKS; tick += 3) {
            double angle = Math.PI * 2.0 * (tick + offset) / LOOP_TICKS;
            axis.addKeyFrame(tick, (float) (center + amplitude * Math.sin(angle)), Ease.INOUTSINE, 0, true);
        }
    }

    private static KeyframeAnimation fall() {
        if (fall == null) {
            KeyframeAnimation.AnimationBuilder b = builder("first_fall", LOOP_TICKS, true);
            // El cuerpo, casi horizontal y boca abajo
            circle(b.body.pitch, -82, 0, 0);
            // Brazos: abiertos del todo a los lados, en horizontal (con el cuerpo horizontal, el brazo recto abierto 88 grados queda a un
            // lado, perpendicular al cuerpo), cada uno con su pequeño círculo
            circle(b.rightArm.pitch, -6, 9, 0);
            circle(b.rightArm.roll, 88, 5, 6);
            circle(b.leftArm.pitch, -6, 9, 12);
            circle(b.leftArm.roll, -88, 5, 18);
            // Piernas: hacia atrás y abiertas
            circle(b.rightLeg.pitch, 6, 9, 12);
            circle(b.rightLeg.roll, 28, 8, 18);
            circle(b.leftLeg.pitch, 6, 9, 0);
            circle(b.leftLeg.roll, -28, 8, 6);
            // Codos y rodillas sueltos, cediendo al viento
            circle(b.rightArm.bend, -22, 12, 3);
            circle(b.leftArm.bend, -22, 12, 15);
            circle(b.rightLeg.bend, 30, 14, 9);
            circle(b.leftLeg.bend, 30, 14, 21);
            circle(b.head.pitch, -38, 6, 4);
            fall = b.build();
        }
        return fall;
    }

    // Tumbado boca abajo con todo abierto, que se queda quieto (un bucle entre dos fotogramas iguales)
    private static KeyframeAnimation lie() {
        if (lie == null) {
            KeyframeAnimation.AnimationBuilder b = builder("first_fall_lie", 2, true);
            for (int tick : new int[] { 0, 2 }) {
                key(b.body.pitch, tick, -88, Ease.LINEAR);
                key(b.body.y, tick, -0.5, Ease.LINEAR);
                key(b.rightArm.pitch, tick, -6, Ease.LINEAR);
                key(b.rightArm.roll, tick, 86, Ease.LINEAR);
                key(b.leftArm.pitch, tick, -6, Ease.LINEAR);
                key(b.leftArm.roll, tick, -86, Ease.LINEAR);
                key(b.rightLeg.pitch, tick, 0, Ease.LINEAR);
                key(b.rightLeg.roll, tick, 16, Ease.LINEAR);
                key(b.leftLeg.pitch, tick, 0, Ease.LINEAR);
                key(b.leftLeg.roll, tick, -16, Ease.LINEAR);
                // (hecho polvo: un brazo y una pierna recogidos, la cara a un lado)
                key(b.rightArm.bend, tick, -62, Ease.LINEAR);
                key(b.leftArm.bend, tick, -16, Ease.LINEAR);
                key(b.leftLeg.bend, tick, 34, Ease.LINEAR);
                key(b.rightLeg.bend, tick, 4, Ease.LINEAR);
                key(b.head.yaw, tick, 52, Ease.LINEAR);
            }
            lie = b.build();
        }
        return lie;
    }

    // Levantarse: tumbado -> se apoya en las manos (brazos hacia abajo, el cuerpo sube) -> sube sobre las rodillas (el torso se endereza)
    // -> de pie. Cada paso se funde con el siguiente
    private static KeyframeAnimation getUp() {
        if (getUp == null) {
            int end = GET_UP_TICKS;
            KeyframeAnimation.AnimationBuilder b = builder("first_fall_get_up", end, false);
            // inclinación del cuerpo: horizontal -> casi horizontal -> medio erguido -> de pie
            key(b.body.pitch, 0, -88, Ease.LINEAR);
            key(b.body.pitch, 9, -76, Ease.INOUTSINE);
            key(b.body.pitch, 18, -42, Ease.INOUTSINE);
            key(b.body.pitch, 26, -14, Ease.INOUTSINE);
            key(b.body.pitch, end, 0, Ease.OUTSINE);
            // altura del cuerpo (negativo = más bajo)
            key(b.body.y, 0, -0.5, Ease.LINEAR);
            key(b.body.y, 9, -0.3, Ease.INOUTSINE);
            key(b.body.y, 18, -0.15, Ease.INOUTSINE);
            key(b.body.y, 26, -0.05, Ease.INOUTSINE);
            key(b.body.y, end, 0, Ease.OUTSINE);
            // brazos: en cruz -> apoyados hacia abajo (empujando) -> sueltos -> a los lados
            key(b.rightArm.pitch, 0, -6, Ease.LINEAR);
            key(b.rightArm.pitch, 9, -80, Ease.INOUTSINE);
            key(b.rightArm.pitch, 18, -50, Ease.INOUTSINE);
            key(b.rightArm.pitch, 26, -20, Ease.INOUTSINE);
            key(b.rightArm.pitch, end, 0, Ease.OUTSINE);
            key(b.rightArm.roll, 0, 86, Ease.LINEAR);
            key(b.rightArm.roll, 9, 14, Ease.INOUTSINE);
            key(b.rightArm.roll, 18, 12, Ease.INOUTSINE);
            key(b.rightArm.roll, 26, 8, Ease.INOUTSINE);
            key(b.rightArm.roll, end, 0, Ease.OUTSINE);
            key(b.leftArm.pitch, 0, -6, Ease.LINEAR);
            key(b.leftArm.pitch, 9, -80, Ease.INOUTSINE);
            key(b.leftArm.pitch, 18, -50, Ease.INOUTSINE);
            key(b.leftArm.pitch, 26, -20, Ease.INOUTSINE);
            key(b.leftArm.pitch, end, 0, Ease.OUTSINE);
            key(b.leftArm.roll, 0, -86, Ease.LINEAR);
            key(b.leftArm.roll, 9, -14, Ease.INOUTSINE);
            key(b.leftArm.roll, 18, -12, Ease.INOUTSINE);
            key(b.leftArm.roll, 26, -8, Ease.INOUTSINE);
            key(b.leftArm.roll, end, 0, Ease.OUTSINE);
            // piernas: del cuerpo hacia atrás -> recogidas hacia abajo (rodillas) -> rectas
            key(b.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(b.rightLeg.pitch, 9, -30, Ease.INOUTSINE);
            key(b.rightLeg.pitch, 18, -60, Ease.INOUTSINE);
            key(b.rightLeg.pitch, 26, -18, Ease.INOUTSINE);
            key(b.rightLeg.pitch, end, 0, Ease.OUTSINE);
            key(b.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(b.leftLeg.pitch, 9, -22, Ease.INOUTSINE);
            key(b.leftLeg.pitch, 18, -44, Ease.INOUTSINE);
            key(b.leftLeg.pitch, 26, -14, Ease.INOUTSINE);
            key(b.leftLeg.pitch, end, 0, Ease.OUTSINE);
            key(b.rightLeg.roll, 0, 16, Ease.LINEAR);
            key(b.rightLeg.roll, 14, 6, Ease.INOUTSINE);
            key(b.rightLeg.roll, end, 0, Ease.OUTSINE);
            key(b.leftLeg.roll, 0, -16, Ease.LINEAR);
            key(b.leftLeg.roll, 14, -6, Ease.INOUTSINE);
            key(b.leftLeg.roll, end, 0, Ease.OUTSINE);
            // codos: doblados bajo el pecho -> empujan y se estiran -> sueltos
            for (boolean right : new boolean[] { true, false }) {
                var arm = right ? b.rightArm : b.leftArm;
                var leg = right ? b.rightLeg : b.leftLeg;
                key(arm.bend, 0, right ? -62 : -16, Ease.LINEAR);
                key(arm.bend, 5, -78, Ease.INOUTSINE);
                key(arm.bend, 12, -10, Ease.INOUTSINE);
                key(arm.bend, 20, -38, Ease.INOUTSINE);
                key(arm.bend, end, 0, Ease.OUTSINE);
                // rodillas: se recogen bajo el cuerpo, una antes que la otra, y se estiran al ponerse de pie
                key(leg.bend, 0, right ? 4 : 34, Ease.LINEAR);
                key(leg.bend, 9, right ? 66 : 40, Ease.INOUTSINE);
                key(leg.bend, 18, right ? 92 : 78, Ease.INOUTSINE);
                key(leg.bend, 26, right ? 30 : 38, Ease.INOUTSINE);
                key(leg.bend, end, 0, Ease.OUTSINE);
            }
            key(b.head.yaw, 0, 52, Ease.LINEAR);
            key(b.head.yaw, 10, 0, Ease.INOUTSINE);
            key(b.head.yaw, 23, 16, Ease.INOUTSINE);
            key(b.head.yaw, 27, -14, Ease.INOUTSINE);
            key(b.head.yaw, end, 0, Ease.OUTSINE);
            key(b.head.pitch, 0, 0, Ease.LINEAR);
            key(b.head.pitch, 12, 22, Ease.INOUTSINE);
            key(b.head.pitch, end, 0, Ease.OUTSINE);
            getUp = b.build();
        }
        return getUp;
    }
}