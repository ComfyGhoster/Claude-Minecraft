package com.comfyghoster.comfysmovements.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

// El nado: brazadas de crol y patada de pies, el planeo tras el dash y el arco del salto de delfín. Como CrawlAnimator, NO usa
// fotogramas clave sino una animación "procedural" calculada con fórmulas en cada fotograma: el ritmo de las brazadas va con lo
// rápido que se nada (quieto, braceo suave; a toda velocidad, el ciclo más corto y amplio), y se funde con la postura de Minecraft.
// Se deduce del estado del jugador (¿está en el agua? ¿nada rápido?), así que se ve igual en los demás jugadores sin mandar nada por la
// red. Solo el dash y el salto de delfín llegan como un Move (MoveAnimator.play se los pasa a onMove), para saber cuándo empezaron.
//
// Dos casos, que se mezclan con la "cantidad de nado" de Minecraft (getSwimAmount, que va de 0 a 1 al empezar a nadar rápido):
// - nado normal: Minecraft deja al jugador de pie en el agua. Esta capa lo inclina hacia delante (más cuanto más rápido avanza)
// - nado rápido: Minecraft ya lo tumba mirando adonde mira la cámara (también hacia arriba y hacia abajo). Esta capa solo mueve
//   los brazos y las piernas, gira un poco el cuerpo con cada brazada y lo ondula
//
// Ángulos (en grados al calcular, en radianes al devolverlos, que es lo que usa Minecraft). Los de brazos y piernas son
// RELATIVOS AL CUERPO, vaya inclinado como vaya:
// - brazos: 0 = pegado al cuerpo hacia los pies, -90 = perpendicular (hacia abajo si va boca abajo), -180 = estirado hacia la cabeza
// - piernas: 0 = estiradas hacia atrás siguiendo el cuerpo, positivo = hacia la espalda (hacia arriba si va boca abajo)
// (sin plegar extremidades: el estilo del proyecto no usa bendy-lib, así que brazos y piernas van siempre rectos)
public final class SwimAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "swim");
    // Por encima de los movimientos (900) y de los gestos de Companions (800); por debajo de los bailes de Emotecraft (1000) y de los
    // ataques de Comfy's Combat (1050-1100): golpear nadando se sigue viendo. (Gatear, 950, nunca coincide: es en tierra)
    private static final int LAYER_PRIORITY = 945;

    // Agua mínima (bloques) para contar como "nadando" y no como chapotear en un charco o en agua hasta la cintura
    private static final double MIN_DEPTH = 1.2;
    // Ticks que dura el planeo (brazos estirados al frente) tras un dash, y los últimos que se funde con el nado
    private static final int GLIDE_TICKS = 16;
    private static final float GLIDE_FADE_TICKS = 6.0f;
    // Lo que tardan en entrar y salir la animación y la pose de delfín (ticks)
    private static final float BLEND_IN_TICKS = 4.0f;
    private static final float BLEND_OUT_TICKS = 5.0f;
    private static final float DOLPHIN_IN_TICKS = 3.0f;
    private static final float DOLPHIN_OUT_TICKS = 4.0f;
    // Seguridad: el vuelo de delfín no dura más de 10 s, y en los primeros ticks aún se sale del agua (no cuenta como "volver")
    private static final int DOLPHIN_MAX_TICKS = 200;
    private static final int DOLPHIN_MIN_TICKS = 6;

    // La cabeza no mira más arriba ni más abajo que esto (grados)
    private static final float HEAD_UP_LIMIT = 45.0f;
    private static final float HEAD_DOWN_LIMIT = 60.0f;

    private SwimAnimator() {
    }

    // Se llama una vez al arrancar: cada jugador que aparezca tendrá su propia capa de nado
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, SwimPose::new);
    }

    private static SwimPose poseOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof SwimPose pose ? pose : null;
    }

    // Cada tick (lo llama MovementController): actualiza a todos los jugadores que se ven, el tuyo y los demás
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        boolean enabled = Config.SWIM_ANIMATIONS.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            SwimPose pose = poseOf(player);
            if (pose != null) {
                pose.update(enabled);
            }
        }
    }

    // ¿Está en agua con la hondura de nadar (y no chapoteando en un charco)? Con la cabeza bajo el agua o ya nadando rápido, sí; si no,
    // hace falta agua de al menos MIN_DEPTH bloques. (Minecraft mide esa altura solo dentro de la caja del jugador, que nadando mide
    // 0,6: por eso, tumbado, no se puede fiar de ella)
    public static boolean isDeepEnough(net.minecraft.world.entity.player.Player player) {
        return player.isInWater() && (player.isSwimming() || player.isUnderWater() || player.getFluidHeight(FluidTags.WATER) >= MIN_DEPTH
                // (flotando con medio cuerpo fuera: el agua le llega a la barriga, pero debajo hay más)
                || !player.onGround() && player.getFluidHeight(FluidTags.WATER) > 0.0
                        && player.level().getFluidState(player.blockPosition().below()).is(FluidTags.WATER));
    }

    // ¿Se está sumergiendo a pico (agachado en el agua)? Vale para todos los jugadores: se ve cómo bajan. Su postura es la de bajar volando, de Comfy's
    // Animations (FlightPose): el nado se aparta
    public static boolean isSinking(net.minecraft.world.entity.player.Player player) {
        return Config.SWIM_SINK_SPEED.get() > 0.0 && player.isInWater() && player.isShiftKeyDown() && !player.isSwimming() && !player.onGround() && !player.isPassenger()
                && !player.getAbilities().flying && player.getY() - player.yo < -0.12;
    }

    // Un dash o un salto de delfín (lo llama MoveAnimator.play, para el tuyo y para los de los demás)
    public static void onMove(AbstractClientPlayer player, Move move) {
        SwimPose pose = poseOf(player);
        if (pose != null) {
            pose.onMove(move);
        }
    }

    // ¿Tiene ahora puesta la animación de nado (contando cuando se funde)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        SwimPose pose = poseOf(player);
        return pose != null && pose.isActive();
    }

    // Dónde tiene ahora las manos, los pies y la cadera (en el mundo), para que SwimFx les dibuje las estelas. Orden: mano derecha,
    // mano izquierda, pie derecho, pie izquierdo, cadera. Devuelve null si no se está nadando rápido (o planeando tras un dash)
    public static Vec3[] anchors(AbstractClientPlayer player) {
        SwimPose pose = poseOf(player);
        return pose == null ? null : pose.anchors();
    }

    // La capa de un jugador. Player Animator le pregunta en cada fotograma dónde va cada pieza ("get3DTransform"), dándole la
    // posición que ya tenía (la de Minecraft y las capas de debajo): aquí se mezcla con la pose de nado según "w"
    // (0 = nada, 1 = la pose entera)
    private static final class SwimPose implements IAnimation {
        private final AbstractClientPlayer player;
        // Cuánto nado hay (0 a 1) y cuánto salto de delfín; cada cosa guarda también su valor del tick anterior para suavizar
        private float weight;
        private float weightO;
        private float dolphin;
        private float dolphinO;
        private float glide;
        private float glideO;
        private double phase;
        private double phaseO;
        private float move;
        private float moveO;
        private float lean;
        private float leanO;
        private float dolphinLean;
        private float dolphinLeanO;
        // Cuánto cuenta cada brazo (el que golpea o usa un objeto se deja con la animación de Minecraft); 0 = derecho, 1 = izquierdo
        private final float[] armWeight = { 1.0f, 1.0f };
        private final float[] armWeightO = { 1.0f, 1.0f };
        private int age;
        private int glideTicks;
        private boolean dolphinFlight;
        private int dolphinTicks;
        private boolean swimmingFast;
        // Lo calculado para el fotograma actual (se rehace si cambia el instante entre ticks)
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float armBlend0;
        private float armBlend1;
        private float bodyPitch;
        private float bodyYaw;
        private float bodyRoll;
        private float dolphinAmount;
        private final float[] armPitch = new float[2];
        private final float[] armYaw = new float[2];
        private final float[] armRoll = new float[2];
        private final float[] legPitch = new float[2];
        private final float[] legRoll = new float[2];

        SwimPose(AbstractClientPlayer player) {
            this.player = player;
        }

        void onMove(Move move) {
            glideTicks = GLIDE_TICKS;
            if (move == Move.DOLPHIN_LEAP) {
                dolphinFlight = true;
                dolphinTicks = 0;
            }
        }

        void update(boolean enabled) {
            age++;
            weightO = weight;
            dolphinO = dolphin;
            glideO = glide;
            phaseO = phase;
            moveO = move;
            leanO = lean;
            dolphinLeanO = dolphinLean;
            armWeightO[0] = armWeight[0];
            armWeightO[1] = armWeight[1];

            boolean valid = enabled && !player.isPassenger() && !player.isSleeping() && !player.isFallFlying()
                    && !player.isAutoSpinAttack() && !player.isSpectator() && !player.getAbilities().flying && !player.isDeadOrDying();
            boolean inWater = player.isInWater();
            boolean fast = valid && inWater && player.isSwimming();
            boolean slow = valid && !fast && isDeepEnough(player) && !player.onGround() && !isSinking(player);
            swimmingFast = fast;

            // Lo que avanzó este tick (un teletransporte o un salto grande de posición no cuenta)
            double dx = player.getX() - player.xo;
            double dy = player.getY() - player.yo;
            double dz = player.getZ() - player.zo;
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            // (contra la corriente se sigue braceando igual, aunque se avance poco)
            if (player instanceof net.minecraft.client.player.LocalPlayer me && inWater && (Math.abs(me.input.forwardImpulse) > 0.01f || Math.abs(me.input.leftImpulse) > 0.01f)) {
                horizontal = Math.max(horizontal, 0.09);
            }
            double speed = Math.sqrt(horizontal * horizontal + dy * dy);
            if (speed > 1.5) {
                horizontal = 0.0;
                dy = 0.0;
                speed = 0.0;
            }

            weight += Mth.clamp((fast || slow ? 1.0f : 0.0f) - weight, -1.0f / BLEND_OUT_TICKS, 1.0f / BLEND_IN_TICKS);

            // Cuánto braceo hay: rápido, siempre a buen ritmo; despacio, de casi quieto (suave) a la velocidad normal
            float moveTarget = fast ? Mth.clamp((float) (speed / 0.25), 0.6f, 1.0f) : slow ? Mth.clamp((float) (speed / 0.08), 0.0f, 1.0f) : 0.0f;
            move += (moveTarget - move) * 0.3f;
            // El ritmo (radianes por tick): rápido, un ciclo cada 11 a 16 ticks; despacio, cada 21 a 35. Al planear casi se para
            float rate = fast ? Mth.lerp(Mth.clamp((float) (speed / 0.35), 0.0f, 1.0f), 0.40f, 0.58f)
                    : Mth.lerp(Mth.clamp((float) (speed / 0.1), 0.0f, 1.0f), 0.18f, 0.30f);
            phase += rate * (1.0f - 0.75f * glide);

            // Planeo tras un dash
            if (glideTicks > 0) {
                glideTicks--;
            }
            glide += (Math.min(1.0f, glideTicks / GLIDE_FADE_TICKS) - glide) * 0.5f;

            // Inclinación hacia delante del nado normal: casi vertical quieto, muy inclinado al avanzar; subiendo se incorpora y bajando se
            // tumba más. Se suaviza (cada tick se acerca a lo que toca)
            float leanTarget = Mth.lerp(Mth.clamp((float) (horizontal / 0.08), 0.0f, 1.0f), 20.0f, 72.0f);
            if (dy > 0.05) {
                leanTarget *= 0.65f;
            } else if (dy < -0.05) {
                leanTarget = Math.min(82.0f, leanTarget + 8.0f);
            }
            lean += (leanTarget - lean) * 0.25f;

            // Salto de delfín: dura hasta que cae al agua (o toca el suelo). Si hay otra animación de movimiento (un doble salto), esa manda
            if (dolphinFlight) {
                dolphinTicks++;
                if (!valid || player.onGround() || (inWater && dolphinTicks > DOLPHIN_MIN_TICKS) || dolphinTicks > DOLPHIN_MAX_TICKS) {
                    dolphinFlight = false;
                }
            }
            boolean dolphinOn = dolphinFlight && !MoveAnimator.isAnimating(player);
            dolphin += Mth.clamp((dolphinOn ? 1.0f : 0.0f) - dolphin, -1.0f / DOLPHIN_OUT_TICKS, 1.0f / DOLPHIN_IN_TICKS);
            // En el arco el cuerpo va de cabeza hacia donde se mueve: casi vertical al subir (0°), tumbado arriba del todo (90°) y de
            // cabeza hacia el agua al bajar (hasta 165°)
            if (speed > 0.05) {
                float angle = (float) Math.toDegrees(Math.atan2(dy, horizontal));
                float target = Mth.clamp(90.0f - angle, 0.0f, 165.0f);
                dolphinLean += (target - dolphinLean) * 0.3f;
            }

            // Un brazo que golpea o usa un objeto se queda como lo pone Minecraft (no se le pisa el golpe, el escudo, el arco...)
            for (int i = 0; i < 2; i++) {
                float target = armBusy(i == 0) ? 0.0f : 1.0f;
                armWeight[i] += Mth.clamp(target - armWeight[i], -0.34f, 0.34f);
            }
        }

        // ¿Este brazo está golpeando o usando un objeto?
        private boolean armBusy(boolean right) {
            HumanoidArm main = player.getMainArm();
            if (player.swinging && armOf(player.swingingArm, main) == (right ? HumanoidArm.RIGHT : HumanoidArm.LEFT)) {
                return true;
            }
            return player.isUsingItem() && armOf(player.getUsedItemHand(), main) == (right ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
        }

        private static HumanoidArm armOf(InteractionHand hand, HumanoidArm main) {
            return hand == InteractionHand.MAIN_HAND ? main : main.getOpposite();
        }

        boolean trailsActive() {
            return Config.SWIM_ANIMATIONS.get() && player.isInWater() && !player.isSpectator()
                    && ((swimmingFast && weight > 0.6f) || (glide > 0.3f && weight > 0.3f));
        }

        // Dónde están ahora las manos, los pies y la cadera (con las medidas del modelo: brazo 0,6, pierna 0,7 y el cuerpo
        // tumbado con la cadera a unos 0,45 del suelo)
        Vec3[] anchors() {
            if (!trailsActive()) {
                return null;
            }
            compute(1.0f);
            // Con el nado de tortuga de Comfy's Animations encima (su capa tapa esta), las estelas van con SUS brazos y piernas
            float[] pitchA = { armPitch[0], armPitch[1] };
            float[] sigmaA = { Math.max(Math.abs(armRoll[0]), Math.abs(armYaw[0])), Math.max(Math.abs(armRoll[1]), Math.abs(armYaw[1])) };
            float[] pitchL = { legPitch[0], legPitch[1] };
            float[] turtle = AnimationsSwim.limbs(player);
            if (turtle != null && turtle.length >= 6) {
                pitchA[0] = turtle[0];
                sigmaA[0] = turtle[1];
                pitchA[1] = turtle[2];
                sigmaA[1] = turtle[3];
                pitchL[0] = turtle[4];
                pitchL[1] = turtle[5];
            }
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            float pitch = player.getXRot() * Mth.DEG_TO_RAD;
            // Hacia dónde va el cuerpo (la cabeza), hacia su izquierda y "hacia abajo" (hacia donde mira el pecho)
            Vec3 along = new Vec3(-Mth.sin(yaw) * Mth.cos(pitch), -Mth.sin(pitch), Mth.cos(yaw) * Mth.cos(pitch));
            Vec3 left = new Vec3(Mth.cos(yaw), 0.0, Mth.sin(yaw));
            Vec3 down = left.cross(along).normalize();
            Vec3 center = player.position().add(0.0, 0.45, 0.0);
            Vec3 shoulders = center.add(along.scale(0.35));
            Vec3 hips = center.add(along.scale(-0.3));
            Vec3[] out = new Vec3[5];
            for (int i = 0; i < 2; i++) {
                // i = 0 es el lado derecho: el contrario de "izquierda"
                Vec3 outward = i == 0 ? left.scale(-1.0) : left;
                double th = Math.toRadians(pitchA[i]);
                double sigma = Math.toRadians(sigmaA[i]);
                out[i] = shoulders.add(outward.scale(0.3 + 0.6 * Math.sin(sigma))).add(along.scale(-Math.cos(th) * 0.6))
                        .add(down.scale(-Math.sin(th) * 0.6));
                double lh = Math.toRadians(pitchL[i]);
                out[2 + i] = hips.add(outward.scale(0.12)).add(along.scale(-Math.cos(lh) * 0.7)).add(down.scale(-Math.sin(lh) * 0.7));
            }
            out[4] = hips.add(along.scale(-0.2));
            return out;
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f || dolphin > 0.0f || dolphinO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private static float smooth(float x) {
            float c = Mth.clamp(x, 0.0f, 1.0f);
            return c * c * (3.0f - 2.0f * c);
        }

        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            float swim = smooth(Mth.lerp(delta, weightO, weight));
            float d = smooth(Mth.lerp(delta, dolphinO, dolphin));
            dolphinAmount = d;
            w = Math.max(swim, d);
            armBlend0 = Mth.lerp(delta, armWeightO[0], armWeight[0]);
            armBlend1 = Mth.lerp(delta, armWeightO[1], armWeight[1]);
            // f = cuánto está ya tumbado por Minecraft (nado rápido): 0 = de pie, 1 = horizontal
            float f = Mth.clamp(player.getSwimAmount(delta), 0.0f, 1.0f);
            double p = Mth.lerp(delta, phaseO, phase);
            float mv = Mth.lerp(delta, moveO, move);
            float g = Mth.lerp(delta, glideO, glide);
            // Quieto (braceando suave) mueve menos los brazos que a toda velocidad
            float act = Mth.lerp(mv, 0.55f, 1.0f);

            // Brazos: crol. Un brazo va 180° por detrás del otro. De 0 a 180°: la brazada, desde estirado hacia delante (-148 a -168 de
            // lejos) hasta la cadera, por debajo del cuerpo. De 180° a 360°: la recuperación, de vuelta hacia delante levantando el brazo
            // hacia fuera y por encima (recto, sin doblar el codo)
            for (int i = 0; i < 2; i++) {
                double ph = p + (i == 0 ? 0.0 : Math.PI);
                float cos = (float) Math.cos(ph);
                float sin = (float) Math.sin(ph);
                float amp = Mth.lerp(f, 58.0f, 78.0f) * act;
                float pitch = -90.0f - amp * cos;
                // Hacia fuera: mucho en la recuperación (el brazo pasa por el lado), apenas en la brazada
                float sigma = (Mth.lerp(f, 24.0f, 52.0f) * Math.max(0.0f, -sin) + 6.0f * Math.max(0.0f, sin)) * act;
                // Planeo (tras el dash) y delfín: los dos brazos estirados hacia delante, juntos
                pitch = Mth.lerp(g, pitch, -176.0f);
                sigma = Mth.lerp(g, sigma, 5.0f);
                pitch = Mth.lerp(d, pitch, -172.0f);
                sigma = Mth.lerp(d, sigma, 6.0f);
                // Separar el brazo del cuerpo según hacia dónde apunta: con el brazo colgando (0) se hace girando en "roll", y con
                // el brazo hacia delante (-90) girando en "yaw" (el mismo truco que al gatear); entre medias, un poco de cada
                float side = i == 0 ? 1.0f : -1.0f;
                double angle = Math.toRadians(pitch);
                armPitch[i] = pitch;
                armYaw[i] = side * (float) (-sigma * Math.sin(angle));
                armRoll[i] = side * (float) (sigma * Math.cos(angle));
            }

            // Piernas: patada alterna, el doble de rápida que las brazadas (seis golpes por ciclo, como en el crol de verdad)
            float amplitude = Mth.lerp(f, 26.0f, 16.0f) * Mth.lerp(mv, 0.6f, 1.0f) * (1.0f - g);
            float base = Mth.lerp(f, 5.0f, 8.0f);
            float kick = (float) Math.sin(2.0 * p);
            legPitch[0] = Mth.lerp(d, base + amplitude * kick, 10.0f);
            legPitch[1] = Mth.lerp(d, base - amplitude * kick, 10.0f);
            legRoll[0] = 3.0f;
            legRoll[1] = -3.0f;

            // Cuerpo: en el nado normal lo inclina hacia delante (Minecraft lo deja de pie; al tumbarlo Minecraft deja de hacer falta);
            // en el rápido ondula un poco (2,5°) con cada patada. Con cada brazada se gira alrededor del cuerpo: en el nado rápido, el
            // eje del cuerpo es el "yaw" de la pieza (Minecraft ya lo ha tumbado), y de pie, el "roll"
            float leanNow = Mth.lerp(delta, leanO, lean) * (1.0f - f);
            float undulation = 2.5f * (float) Math.sin(2.0 * p) * f * mv * (1.0f - g);
            float dolphinLeanNow = Mth.lerp(delta, dolphinLeanO, dolphinLean);
            bodyPitch = Mth.lerp(d, -leanNow + undulation, -dolphinLeanNow);
            float twist = Mth.lerp(f, 7.0f, 14.0f) * mv * (1.0f - g) * (1.0f - d) * (float) Math.sin(p);
            bodyYaw = twist * f;
            bodyRoll = twist * (1.0f - f);
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta,
                @NotNull Vec3f value0) {
            if (type == TransformType.BEND || type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.0f || type != TransformType.ROTATION) {
                return value0;
            }
            return switch (modelName) {
                case "body" -> mix(value0, w, rad(bodyPitch), rad(bodyYaw), rad(bodyRoll));
                case "rightArm" -> mix(value0, w * armBlend0, rad(armPitch[0]), rad(armYaw[0]), rad(armRoll[0]));
                case "leftArm" -> mix(value0, w * armBlend1, rad(armPitch[1]), rad(armYaw[1]), rad(armRoll[1]));
                case "rightLeg" -> mix(value0, w, rad(legPitch[0]), 0.0f, rad(legRoll[0]));
                case "leftLeg" -> mix(value0, w, rad(legPitch[1]), 0.0f, rad(legRoll[1]));
                case "head" -> head(value0);
                default -> value0;
            };
        }

        // Mezcla lo que ya había con la pose de nado, según cuánto cuenta (weight: 0 = lo de antes, 1 = la pose)
        private static Vec3f mix(Vec3f value0, float weight, float x, float y, float z) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y), Mth.lerp(weight, value0.getZ(), z));
        }

        // La cabeza sigue mirando adonde mira el jugador, pero hay que deshacer la inclinación del cuerpo (la de esta capa; la que pone
        // Minecraft al tumbar al nadar rápido ya la tiene en cuenta). Con los giros en cadena no basta con restar ángulos: se
        // calcula el giro final con un cuaternión y se vuelve a pasar a los tres ángulos que entiende Minecraft (ver CrawlAnimator)
        private Vec3f head(Vec3f value0) {
            float lookPitch = Mth.clamp(value0.getX(), rad(-HEAD_UP_LIMIT), rad(HEAD_DOWN_LIMIT));
            Quaternionf body = new Quaternionf().rotationZYX(rad(bodyRoll) * w, -rad(bodyYaw) * w, -rad(bodyPitch) * w);
            Quaternionf look = new Quaternionf().rotationZYX(value0.getZ(), value0.getY(), Mth.lerp(w, value0.getX(), lookPitch));
            Quaternionf local = body.conjugate().mul(look);
            Vector3f euler = local.getEulerAnglesZYX(new Vector3f());
            return new Vec3f(euler.x, euler.y, euler.z);
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }
    }
}
