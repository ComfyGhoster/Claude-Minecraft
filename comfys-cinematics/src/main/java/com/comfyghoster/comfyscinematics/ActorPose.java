package com.comfyghoster.comfyscinematics;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// TU PERSONAJE ACTÚA en las cinemáticas. Cada escena tiene dos versiones (Scenes):
// - en TERCERA persona la cámara lo mira: se mira la mano, respira hondo, se levanta de rodillas, se estira al despertar...
// - en PRIMERA persona (las _EYES) lo ves desde sus ojos: solo se dibujan los brazos, colocados para esa vista
// No usa los ticks del jugador sino el reloj de la cinemática: en un mundo de un jugador el juego está en pausa y el personaje se quedaba congelado.
// Encima de todas las demás capas. Los demás jugadores ven la versión de tercera persona (FallPose, modos 4 a 7)
final class ActorPose implements IAnimation {
    enum Act {
        JOIN(90), JOIN_EYES(92), RESPAWN(50), RESPAWN_EYES(56), WAKE(34), ARRIVE(66), FALL_EYES(24), RISE_EYES(FallPose.GET_UP_TICKS);

        final int ticks;

        Act(int ticks) {
            this.ticks = ticks;
        }

        boolean eyes() {
            return this == JOIN_EYES || this == RESPAWN_EYES || this == FALL_EYES || this == RISE_EYES;
        }
    }

    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "actor");
    private static final int LAYER_PRIORITY = 6000;
    // Al final se funde con la postura normal
    private static final double FADE_OUT = 8.0;
    private static final Map<Act, KeyframeAnimation> ANIMATIONS = new EnumMap<>(Act.class);

    private static Act act;
    private static DoubleSupplier clock;
    // Lo que dura la escena (la pose se estira o se encoge para durar lo mismo)
    private static double length;

    private final AbstractClientPlayer player;
    private KeyframeAnimationPlayer frame;
    private Act frameAct;
    private int frameTick = -1;

    private ActorPose(AbstractClientPlayer player) {
        this.player = player;
    }

    static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, ActorPose::new);
    }

    // Empieza a actuar (null = nada). clock = por dónde va la escena, en ticks con su fracción
    static void begin(Act next, double lengthTicks, DoubleSupplier time) {
        act = next;
        clock = time;
        length = Math.max(1.0, lengthTicks);
    }

    static void end() {
        act = null;
        clock = null;
    }

    // ¿Se ven ahora los brazos desde los ojos?
    static boolean showsArms() {
        return act != null && act.eyes();
    }

    private static double time() {
        double t = Math.max(0.0, clock.getAsDouble());
        return act == Act.FALL_EYES ? t % act.ticks : Mth.clamp(t / length, 0.0, 1.0) * act.ticks;
    }

    @Override
    public boolean isActive() {
        return act != null && player == Minecraft.getInstance().player;
    }

    @Override
    public void setupAnim(float tickDelta) {
    }

    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        return showsArms() ? FirstPersonMode.THIRD_PERSON_MODEL : FirstPersonMode.NONE;
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        return new FirstPersonConfiguration(true, true, false, false);
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        if (!isActive()) {
            return value0;
        }
        double t = Math.min(time(), act.ticks - 0.01);
        int tick = (int) t;
        if (frame == null || frameAct != act || frameTick != tick) {
            frame = new KeyframeAnimationPlayer(of(act), tick);
            frameAct = act;
            frameTick = tick;
        }
        Vec3f posed = frame.get3DTransform(modelName, type, (float) (t - tick), value0);
        float w = act.eyes() ? 1.0f : (float) HordeShot.smooth((act.ticks - t) / FADE_OUT);
        return new Vec3f(Mth.lerp(w, value0.getX(), posed.getX()), Mth.lerp(w, value0.getY(), posed.getY()), Mth.lerp(w, value0.getZ(), posed.getZ()));
    }

    // ---- Las animaciones. Grados: brazo, pitch negativo = hacia delante y arriba; codo, negativo; rodilla, positivo; cuerpo, pitch negativo = se
    // inclina hacia delante; cabeza, pitch positivo = mira abajo. body.y en bloques

    static KeyframeAnimation of(Act act) {
        return ANIMATIONS.computeIfAbsent(act, a -> switch (a) {
            case JOIN -> build(a, ActorPose::join);
            case JOIN_EYES -> build(a, ActorPose::joinEyes);
            case RESPAWN -> build(a, ActorPose::respawn);
            case RESPAWN_EYES -> build(a, ActorPose::respawnEyes);
            case WAKE -> build(a, ActorPose::wake);
            case ARRIVE -> build(a, ActorPose::arrive);
            case FALL_EYES -> build(a, ActorPose::fallEyes);
            case RISE_EYES -> build(a, ActorPose::riseEyes);
        });
    }

    private static KeyframeAnimation build(Act act, Consumer<AnimationBuilder> pose) {
        AnimationBuilder b = new AnimationBuilder(AnimationFormat.UNKNOWN);
        b.setName("cinematic_" + act.name().toLowerCase(java.util.Locale.ROOT));
        b.setAuthor("ComfyGhoster");
        b.beginTick = 0;
        b.endTick = act.ticks;
        b.stopTick = act.ticks + 1;
        b.isLooped = false;
        pose.accept(b);
        return b.build();
    }

    // {tick, valor}...: todo suave
    private static void track(State axis, double... keys) {
        axis.setEnabled(true);
        for (int i = 0; i + 1 < keys.length; i += 2) {
            axis.addKeyFrame((int) keys[i], (float) keys[i + 1], Ease.INOUTSINE, 0, true);
        }
    }

    // ENTRAR AL MUNDO, visto desde fuera: cabizbajo, levanta una mano y la mira por los dos lados (¿de verdad estoy aquí?), respira hondo, mira a un
    // lado y al otro y, cuando la cámara ya está detrás, cierra los puños y se planta
    private static void join(AnimationBuilder a) {
        track(a.head.pitch, 0, 34, 12, 30, 30, 26, 42, -6, 52, -2, 90, 0);
        track(a.head.yaw, 0, 0, 14, -14, 34, -14, 44, 0, 54, 34, 66, -28, 76, 0, 90, 0);
        track(a.rightArm.pitch, 0, 4, 8, 4, 20, -66, 34, -62, 46, 2, 72, -6, 80, -10, 90, 0);
        track(a.rightArm.yaw, 0, 0, 20, -24, 34, -20, 46, 0, 90, 0);
        track(a.rightArm.roll, 0, 4, 18, 0, 26, 42, 35, -12, 46, 6, 90, 0);
        track(a.rightArm.bend, 0, -12, 20, -72, 34, -66, 46, -10, 70, -12, 80, -46, 90, -8);
        track(a.leftArm.pitch, 0, 4, 46, 2, 72, -4, 80, -8, 90, 0);
        track(a.leftArm.roll, 0, -4, 46, -6, 90, 0);
        track(a.leftArm.bend, 0, -12, 46, -10, 70, -12, 80, -44, 90, -8);
        // (el pecho: encogido, y se hincha al respirar)
        track(a.body.pitch, 0, -7, 30, -5, 44, 5, 56, 0, 78, -3, 90, 0);
        track(a.body.y, 0, -0.04, 30, -0.03, 44, 0.02, 56, 0, 78, -0.05, 90, 0);
        track(a.rightLeg.pitch, 0, 0, 64, 0, 78, 14, 90, 0);
        track(a.rightLeg.bend, 0, 6, 64, 4, 78, 18, 90, 0);
        track(a.leftLeg.pitch, 0, 0, 64, 0, 78, -16, 90, 0);
        track(a.leftLeg.bend, 0, 6, 64, 4, 78, 22, 90, 0);
    }

    // Lo mismo, desde los ojos: te miras las dos manos, las giras, las bajas y levantas la vista
    private static void joinEyes(AnimationBuilder a) {
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            int late = right ? 0 : 3;
            track(arm.pitch, 0, -10, 8 + late, -14, 20 + late, -74, 36 + late, -70, 50, -4, 92, 0);
            track(arm.yaw, 0, 0, 20 + late, -16 * m, 36 + late, -12 * m, 50, 0, 92, 0);
            track(arm.roll, 0, 0, 20 + late, 0, 27 + late, 46 * m, 35 + late, -14 * m, 50, 0, 92, 0);
            track(arm.bend, 0, -10, 20 + late, -40, 28 + late, -52, 36 + late, -36, 50, -8, 92, 0);
        }
    }

    // REAPARECER, desde fuera: con una rodilla y una mano en el suelo, recupera el aliento, se levanta apoyándose en la rodilla y sacude la cabeza
    private static void respawn(AnimationBuilder a) {
        track(a.body.y, 0, -0.5, 8, -0.48, 14, -0.5, 22, -0.46, 31, -0.2, 40, 0, 50, 0);
        track(a.body.pitch, 0, -26, 8, -22, 14, -26, 22, -34, 31, -18, 40, 4, 50, 0);
        track(a.head.pitch, 0, 30, 20, 26, 30, 8, 40, 0, 50, 0);
        track(a.head.yaw, 0, 0, 35, 0, 38, 14, 41, -14, 44, 8, 47, 0, 50, 0);
        track(a.leftLeg.pitch, 0, -72, 22, -66, 31, -40, 40, 0, 50, 0);
        track(a.leftLeg.bend, 0, 96, 22, 94, 31, 56, 40, 4, 50, 0);
        track(a.rightLeg.pitch, 0, 22, 22, 24, 31, 14, 40, 0, 50, 0);
        track(a.rightLeg.bend, 0, 88, 22, 84, 31, 42, 40, 4, 50, 0);
        track(a.rightArm.pitch, 0, -24, 22, -30, 31, -12, 40, 0, 50, 0);
        track(a.rightArm.roll, 0, 12, 22, 12, 40, 6, 50, 0);
        track(a.rightArm.bend, 0, -6, 22, -20, 31, -26, 40, -10, 50, 0);
        track(a.leftArm.pitch, 0, -62, 22, -66, 31, -40, 40, 0, 50, 0);
        track(a.leftArm.yaw, 0, 10, 31, 6, 40, 0, 50, 0);
        track(a.leftArm.bend, 0, -58, 22, -50, 31, -34, 40, -10, 50, 0);
    }

    // Desde los ojos: tumbado mirando al cielo; se incorpora apoyando las manos y se las mira un momento. body.y sigue a la cámara (Scenes.respawnEyes)
    private static void respawnEyes(AnimationBuilder a) {
        track(a.body.y, 0, -1.24, 20, -1.2, 30, -0.72, 40, -0.2, 50, 0, 56, 0);
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            int late = right ? 0 : 2;
            track(arm.pitch, 0, 20, 18, 10, 28 + late, -30, 36 + late, -72, 45, -66, 56, 0);
            track(arm.yaw, 0, 0, 28, 10 * m, 36 + late, -14 * m, 45, -12 * m, 56, 0);
            track(arm.roll, 0, 10 * m, 28, 16 * m, 36, 0, 41, 34 * m, 46, 0, 56, 0);
            track(arm.bend, 0, -6, 28 + late, -16, 36 + late, -46, 45, -36, 56, 0);
        }
    }

    // DESPERTAR, desde fuera: se estira con los brazos arriba, arqueando la espalda, y los deja caer
    private static void wake(AnimationBuilder a) {
        track(a.body.pitch, 0, -8, 11, 11, 17, 12, 25, -4, 34, 0);
        track(a.body.y, 0, -0.06, 11, 0.03, 17, 0.03, 25, -0.05, 34, 0);
        track(a.head.pitch, 0, 24, 11, -24, 17, -22, 25, 10, 34, 0);
        track(a.head.roll, 0, 0, 11, 8, 17, 8, 25, 0, 34, 0);
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            var leg = right ? a.rightLeg : a.leftLeg;
            track(arm.pitch, 0, -8, 6, -90, 11, -168, 17, -172, 25, -24, 34, 0);
            track(arm.roll, 0, 4 * m, 11, right ? 16 : -6, 17, right ? 18 : -8, 25, 12 * m, 34, 0);
            track(arm.bend, 0, -16, 6, -64, 11, right ? -14 : -34, 17, right ? -10 : -30, 25, -16, 34, 0);
            track(leg.bend, 0, 14, 11, 0, 17, 0, 25, 12, 34, 0);
            track(leg.pitch, 0, -6, 11, 2, 17, 2, 25, -6, 34, 0);
        }
    }

    // LLEGAR CON EL VIENTO (teletransporte), desde fuera: encogido, cubriéndose la cara del remolino; cuando amaina abre los brazos y se yergue
    private static void arrive(AnimationBuilder a) {
        track(a.body.y, 0, -0.3, 20, -0.26, 40, -0.3, 52, 0.02, 66, 0);
        track(a.body.pitch, 0, -24, 20, -20, 40, -26, 52, 7, 60, 0, 66, 0);
        track(a.head.pitch, 0, 24, 40, 26, 52, -16, 62, 0, 66, 0);
        track(a.rightLeg.pitch, 0, 12, 40, 14, 52, 4, 66, 0);
        track(a.rightLeg.bend, 0, 58, 20, 52, 40, 60, 52, 4, 66, 0);
        track(a.leftLeg.pitch, 0, -48, 40, -50, 52, -8, 66, 0);
        track(a.leftLeg.bend, 0, 66, 20, 60, 40, 70, 52, 8, 66, 0);
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            track(arm.pitch, 0, -96, 20, -102, 40, -98, 52, -30, 66, 0);
            track(arm.yaw, 0, -26 * m, 40, -28 * m, 52, 0, 66, 0);
            track(arm.roll, 0, 0, 40, 0, 52, 46 * m, 66, 0);
            track(arm.bend, 0, -92, 20, -84, 40, -96, 52, -14, 66, 0);
        }
    }

    // CAER DEL CIELO, desde los ojos (en bucle): los brazos abiertos a los lados de la vista, sacudidos por el viento
    private static void fallEyes(AnimationBuilder a) {
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            double shift = right ? 1.0 : -1.0;
            track(arm.pitch, 0, -58 + 4 * shift, 6, -64, 12, -58 - 4 * shift, 18, -53, 24, -58 + 4 * shift);
            track(arm.yaw, 0, 30 * m, 6, 34 * m, 12, 30 * m, 18, 26 * m, 24, 30 * m);
            track(arm.roll, 0, 10 * m, 12, 16 * m, 24, 10 * m);
            track(arm.bend, 0, -16, 6, -26, 12, -18, 18, -10, 24, -16);
        }
    }

    // LEVANTARSE del golpe, desde los ojos: las manos empujan el suelo y luego se sacuden. body.y sigue a la cámara (Scenes.RISE)
    private static void riseEyes(AnimationBuilder a) {
        track(a.body.y, 0, -1.38, 9, -1.07, 18, -0.67, 26, -0.2, 32, 0);
        for (boolean right : new boolean[] { true, false }) {
            double m = right ? 1.0 : -1.0;
            var arm = right ? a.rightArm : a.leftArm;
            track(arm.pitch, 0, -84, 9, -76, 18, -56, 25, -40, 32, 0);
            track(arm.yaw, 0, 16 * m, 9, 6 * m, 18, -6 * m, 32, 0);
            track(arm.bend, 0, -40, 9, -14, 18, -20, 25, -26, 32, 0);
        }
    }
}
