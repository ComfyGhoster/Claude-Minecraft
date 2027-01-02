package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Field;

import com.comfyghoster.comfysfirstperson.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.Util;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// Las poses de los brazos (y las piernas) en primera persona. Unidades de Player Animator: giros en radianes (pitch negativo = brazo hacia
// delante y arriba), posiciones en píxeles del modelo (z negativo = hacia delante), doblez del codo en radianes (negativo = doblado)
final class Poses {
    // Hombros, desde los ojos: algo más abajo y adelante que en el modelo (si no, los brazos quedan enormes y pegados a la cámara)
    static final float ARM_DOWN = 3.0f;
    static final float ARM_FORWARD = -3.5f;

    // Dónde van los hombros en reposo según la opción de distancia (1 = normal: algo más atrás y abajo que en las acciones, cerca de los
    // bordes de abajo de la pantalla)
    static float restDown() {
        return 2.2f + 1.2f * (Config.HAND_DISTANCE.get().floatValue() - 1.0f);
    }

    static float restForward() {
        return -6.5f + 2.5f * (Config.HAND_DISTANCE.get().floatValue() - 1.0f);
    }

    // El tamaño aparente de los brazos (SCALE de Player Animator)
    static Vec3f size(Vec3f value0) {
        float s = Config.HAND_SIZE.get().floatValue();
        return new Vec3f(value0.getX() * s, value0.getY() * s, value0.getZ() * s);
    }

    private Poses() {
    }

    // ¿Es este brazo el de la mano principal? (el derecho; el izquierdo para los zurdos)
    static boolean mainArm(AbstractClientPlayer player, boolean right) {
        return (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == right;
    }

    private static Boolean combat;

    private static boolean hasCombat() {
        if (combat == null) {
            combat = ModList.get().isLoaded("comfyscombat");
        }
        return combat;
    }

    // Lo que sube y se aparta del centro la mano que lleva un arco (píxeles del modelo)
    private static final float BOW_UP = 2.4f;
    private static final float BOW_OUT = 2.0f;

    // ---- 1) REPOSO VIVO: las dos manos delante, la derecha más arriba
    static Vec3f idleArm(AbstractClientPlayer player, Motion motion, boolean right, TransformType type, Vec3f value0, float look,
            float tickDelta) {
        return idleArm(player, motion, right, type, value0, look, tickDelta, Config.SWAY.get().floatValue());
    }

    // LA MANO QUIETA DEL TODO: el reposo sin respirar, sin pasos y sin inercia, mirando al frente, ya separada del centro. Con ella se decide
    // cómo agarra la mano cada objeto (FirstPersonLayer.vanillaItem)
    static Vec3f stillArm(AbstractClientPlayer player, Motion motion, boolean right, TransformType type) {
        float x = type == TransformType.POSITION ? (right ? -5.0f : 5.0f) : 0.0f;
        Vec3f pose = idleArm(player, motion, right, type, new Vec3f(x, type == TransformType.POSITION ? 2.0f : 0.0f, 0.0f), 0.0f, 0.0f, 0.0f);
        return separate(pose, type, right, Config.ARM_SEPARATION.get().floatValue());
    }

    private static Vec3f idleArm(AbstractClientPlayer player, Motion motion, boolean right, TransformType type, Vec3f value0, float look,
            float tickDelta, float sway) {
        float height = Config.HAND_HEIGHT.get().floatValue();
        float spread = Config.HAND_SPREAD.get().floatValue();
        float t = motion.ticks + tickDelta;
        float walkPos = player.walkAnimation.position(tickDelta);
        float walkAmt = Math.min(1.0f, player.walkAnimation.speed(tickDelta));
        float run = player.isSprinting() ? 1.6f : 1.0f;
        // (la mano principal va algo más alta; para los zurdos es la izquierda: todo en espejo)
        boolean main = mainArm(player, right);
        float side = main ? 0.0f : Mth.PI;
        float step = Mth.sin(walkPos * 0.6662f + side);
        float land = motion.land(tickDelta) * sway;
        float crouch = Mth.lerp(tickDelta, motion.crouchO, motion.crouch);
        switch (type) {
            case ROTATION -> {
                float pitch = (main ? -1.62f : -1.5f) - (height - 1.0f) * 0.22f + look;
                // respiración
                pitch += Mth.sin(t * 0.09f + (main ? 0.0f : 0.6f)) * 0.025f * sway;
                // pasos (alternos; más al correr)
                pitch += step * 0.2f * walkAmt * run * sway;
                // inercia al girar la cámara (se quedan un poco atrás)
                float lagYaw = Mth.lerp(tickDelta, motion.lagYawO, motion.lagYaw);
                float lagPitch = Mth.lerp(tickDelta, motion.lagPitchO, motion.lagPitch);
                pitch += Mth.clamp(lagPitch * 0.012f, -0.25f, 0.25f) * sway;
                // saltar y caer (cayendo suben; al saltar bajan un poco) y el rebote al aterrizar
                float vy = Mth.lerp(tickDelta, motion.vyO, motion.vy);
                pitch += Mth.clamp(vy * 0.6f, -0.35f, 0.25f) * sway;
                pitch += land * 0.3f;
                pitch += sway > 0.0f ? crouch * 0.1f : 0.0f;
                float inward = 0.2f * (1.5f - 0.5f * spread);
                float yaw = (right ? -inward : inward) + Mth.clamp(lagYaw * 0.012f, -0.3f, 0.3f) * sway;
                float roll = (right ? 0.08f : -0.08f) + step * 0.04f * walkAmt * sway;
                // minar / golpear SIN Comfy's Combat: la derecha baja de golpe hacia delante (como un martillazo) y vuelve. Con Combat, el golpe
                // de minar es su animación de verdad (capa mining_swing), la misma que en tercera persona
                if (main && sway > 0.0f && !hasCombat()) {
                    float attack = player.getAttackAnim(tickDelta);
                    if (attack > 0.0f) {
                        float chop = Mth.sin(Mth.sqrt(attack) * Mth.PI);
                        pitch -= chop * 0.55f;
                        pitch += Mth.sin(attack * Mth.PI) * 0.35f;
                        yaw -= chop * (right ? 0.25f : -0.25f);
                    }
                }
                return new Vec3f(pitch, yaw, roll);
            }
            case POSITION -> {
                float x = value0.getX() * (0.78f + 0.15f * (spread - 1.0f)) + Config.offX(right);
                float y = value0.getY() + restDown() + (main ? -0.9f : 0.0f) - (height - 1.0f) * 1.2f;
                y += Config.offY(right);
                y += Math.abs(step) * 0.5f * walkAmt * run * sway;
                y += land * 1.6f;
                y += sway > 0.0f ? crouch * 0.8f : 0.0f;
                float z = value0.getZ() + restForward() + Config.offZ(right);
                // (el arco se coge por el CENTRO, no por abajo como una espada: con la mano a la altura de siempre, media parte quedaba
                // fuera de la pantalla y parecía tumbado. Más arriba y más a su lado se ve de pie, como en Minecraft)
                float bow = main ? Mth.lerp(tickDelta, motion.bowMainO, motion.bowMain) : Mth.lerp(tickDelta, motion.bowOffO, motion.bowOff);
                x += (right ? -BOW_OUT : BOW_OUT) * bow;
                y -= BOW_UP * bow;
                return new Vec3f(x, y, z);
            }
            case BEND -> {
                return new Vec3f(0.0f, main ? -0.55f : -0.62f, 0.0f);
            }
            default -> {
                return value0;
            }
        }
    }

    // ---- GATEANDO: las manos apoyadas en el suelo, abajo a los lados de la pantalla, adelantándose por turnos con el paso (la de delante
    // se levanta un poco y avanza; la otra empuja hacia atrás)
    static Vec3f crawlArm(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look) {
        float walkPos = player.walkAnimation.position(tickDelta);
        float walkAmt = Math.min(1.0f, player.walkAnimation.speed(tickDelta) * 2.0f);
        float step = Mth.sin(walkPos * 0.6662f + (right ? 0.0f : Mth.PI)) * walkAmt;
        float lift = Math.max(0.0f, step);
        switch (type) {
            case ROTATION -> {
                float pitch = -1.3f + look - step * 0.28f - lift * 0.12f;
                float yaw = right ? -0.32f : 0.32f;
                float roll = right ? 0.12f : -0.12f;
                return new Vec3f(pitch, yaw, roll);
            }
            case POSITION -> {
                float x = right ? -4.6f : 4.6f;
                // (el cuerpo ya se bajó a la altura de los ojos: PlayerRendererProneMixin)
                return new Vec3f(x, restDown() + 1.0f - lift * 1.2f, restForward() - step * 1.2f);
            }
            case BEND -> {
                return new Vec3f(0.0f, -0.25f - lift * 0.35f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- NADANDO en primera persona. Dos estilos:
    //  - CROL (en superficie o nadando rápido): brazadas alternas: cada mano entra por abajo, se estira hacia delante y arriba casi al centro
    //    de la vista y tira hacia abajo y atrás saliendo de la pantalla (la otra, a contratiempo)
    //  - BRAZA (buceando despacio): las dos manos juntas delante del pecho se estiran al frente y se abren a los lados a la vez, y vuelven
    // El ritmo va con lo que se avanza (y un vaivén lento parado: flotando)
    // Los HOMBROS, en su sitio de verdad: detrás de los ojos y pegados al cuerpo (antes iban 7 píxeles por delante y se veían brazos sueltos, sin cuerpo).
    // Como al tensar el arco
    static float SWIM_BACK = 5.5f;
    static float SWIM_UP = -1.0f;
    static float SWIM_RAISE = 0.05f;
    // (las del nado de tortuga, además, algo hacia dentro: con los hombros atrás se salían por los lados)
    static float SWIM_IN = 0.36f;

    private static Vec3f swimBody(TransformType type, Vec3f pose) {
        return pose == null ? null : switch (type) {
            case POSITION -> new Vec3f(pose.getX() * 1.12f, pose.getY() - SWIM_UP, pose.getZ() + SWIM_BACK);
            case ROTATION -> new Vec3f(pose.getX() - SWIM_RAISE, pose.getY(), pose.getZ());
            default -> pose;
        };
    }

    static Vec3f swimArm(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look, float time) {
        return swimBody(type, swimStroke(player, right, type, tickDelta, look, time));
    }

    private static Vec3f swimStroke(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, float look, float time) {
        float speed = Math.min(1.0f, player.walkAnimation.speed(tickDelta) * 1.6f + (float) player.getDeltaMovement().length() * 3.0f);
        boolean crawlStroke = player.isSprinting() || !player.isUnderWater();
        float side = right ? -1.0f : 1.0f;
        if (crawlStroke) {
            float phase = time * (0.16f + 0.22f * speed) + (right ? 0.0f : Mth.PI);
            float s = Mth.sin(phase);
            float reach = Math.max(0.0f, s);
            float pull = Math.max(0.0f, -s);
            switch (type) {
                case ROTATION -> {
                    float pitch = -1.45f + look * 0.6f - 0.75f * reach + 0.9f * pull;
                    return new Vec3f(pitch, side * (0.1f + 0.18f * reach), side * -0.08f);
                }
                case POSITION -> {
                    return new Vec3f(side * (4.2f - 1.2f * reach), restDown() + 1.5f - 2.0f * reach + 4.5f * pull,
                            restForward() - 1.5f * reach + 2.5f * pull);
                }
                case BEND -> {
                    return new Vec3f(0.0f, -0.15f - 0.55f * pull, 0.0f);
                }
                default -> {
                    return null;
                }
            }
        }
        float phase = time * (0.1f + 0.14f * speed);
        float open = 0.5f - 0.5f * Mth.cos(phase);
        switch (type) {
            case ROTATION -> {
                float pitch = -1.5f + look * 0.6f + 0.25f * open;
                return new Vec3f(pitch, side * (0.05f + 0.75f * open), side * (-0.05f - 0.25f * open));
            }
            case POSITION -> {
                return new Vec3f(side * (3.2f + 1.5f * open), restDown() + 1.0f + 1.0f * open, restForward() - 1.0f + 2.0f * open);
            }
            case BEND -> {
                return new Vec3f(0.0f, -0.6f + 0.45f * open, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- NADANDO COMO UNA TORTUGA (el nado de Comfy's Animations, al mismo ritmo que en tercera persona: u = dónde va la brazada). Las
    // manos nunca tapan el centro: estiradas al frente van a los lados de la vista (el planeo), se abren y barren hacia atrás saliendo por
    // los lados, y vuelven entrando por abajo a los lados con los codos doblados. A flote (tread), reman despacio abajo a los lados.
    // Tabla: {u, pitch (sobre la base; + = hacia abajo/atrás), giro hacia fuera, x (lejos del centro), y (+ = abajo), z (+ = atrás), codo}
    private static final float[][] TURTLE = {
            { 0.00f, -0.05f, 0.28f, 5.0f, 1.2f, -1.2f, -0.12f },
            { 0.22f, -0.05f, 0.30f, 5.1f, 1.2f, -1.2f, -0.12f },
            { 0.40f, 0.05f, 0.75f, 6.6f, 1.0f, -0.4f, -0.2f },
            { 0.57f, 0.70f, 1.15f, 7.8f, 3.5f, 2.0f, -0.35f },
            { 0.69f, 1.20f, 0.90f, 7.5f, 6.0f, 3.5f, -0.6f },
            { 0.84f, 0.35f, 0.10f, 4.0f, 3.0f, 0.8f, -1.35f },
            { 1.00f, -0.05f, 0.28f, 5.0f, 1.2f, -1.2f, -0.12f } };

    static Vec3f turtleArm(boolean right, TransformType type, float u, float tread, float move, float look) {
        Vec3f pose = swimBody(type, turtleStroke(right, type, u, tread, move, look));
        return type == TransformType.ROTATION && pose != null ? new Vec3f(pose.getX(), pose.getY() + (right ? -SWIM_IN : SWIM_IN), pose.getZ()) : pose;
    }

    // La fila de una tabla de brazadas en u (0 a 1), pasando suave de una a la siguiente
    private static float[] sampleStroke(float[][] table, float u) {
        for (int i = 0; i < table.length - 1; i++) {
            if (u <= table[i + 1][0]) {
                float t = (u - table[i][0]) / Math.max(1.0e-4f, table[i + 1][0] - table[i][0]);
                t = t * t * (3.0f - 2.0f * t);
                float[] s = new float[7];
                for (int j = 1; j < 7; j++) {
                    s[j] = Mth.lerp(t, table[i][j], table[i + 1][j]);
                }
                return s;
            }
        }
        return table[0];
    }

    // DE ESPALDAS (nadando hacia atrás): cada brazo, por turnos, sube estirado por su lado de la vista hasta perderse por arriba y vuelve abriéndose por fuera.
    // Las mismas columnas que TURTLE
    private static final float[][] BACKSTROKE = {
            { 0.00f, 0.45f, 0.05f, 4.6f, 3.6f, 0.2f, -0.25f },
            { 0.24f, -0.10f, 0.02f, 4.2f, 0.4f, -2.4f, -0.08f },
            { 0.48f, -0.62f, 0.10f, 4.4f, -2.6f, -2.6f, -0.1f },
            { 0.66f, -0.45f, 0.70f, 6.2f, -1.6f, -0.6f, -0.45f },
            { 0.84f, 0.30f, 0.80f, 6.6f, 2.6f, 1.4f, -0.5f },
            { 1.00f, 0.45f, 0.05f, 4.6f, 3.6f, 0.2f, -0.25f } };

    static Vec3f backstrokeArm(boolean right, TransformType type, float u, float look) {
        float side = right ? -1.0f : 1.0f;
        float turn = u + (right ? 0.0f : 0.5f);
        float[] s = sampleStroke(BACKSTROKE, turn - (float) Math.floor(turn));
        return swimBody(type, switch (type) {
            case ROTATION -> new Vec3f(-1.5f + look * 0.6f + s[1], -side * s[2], -side * 0.1f);
            case POSITION -> new Vec3f(side * s[3], restDown() + s[4], restForward() + s[5]);
            case BEND -> new Vec3f(0.0f, s[6], 0.0f);
            default -> null;
        });
    }

    private static Vec3f turtleStroke(boolean right, TransformType type, float u, float tread, float move, float look) {
        float side = right ? -1.0f : 1.0f;
        float out = -side;
        float[] k = TURTLE[0];
        float[] s = sampleStroke(TURTLE, u);
        // (sin avanzar las brazadas son más cortas, cerca del planeo)
        float act = Mth.lerp(move, 0.5f, 1.0f);
        float sc = Mth.sin(u * Mth.TWO_PI);
        float pitch = Mth.lerp(tread, Mth.lerp(act, k[1], s[1]), -0.25f + 0.06f * sc);
        float yaw = Mth.lerp(tread, Mth.lerp(act, k[2], s[2]), 0.45f + 0.3f * sc);
        float x = Mth.lerp(tread, Mth.lerp(act, k[3], s[3]), 5.2f + 0.9f * sc);
        float y = Mth.lerp(tread, Mth.lerp(act, k[4], s[4]), 2.4f);
        float z = Mth.lerp(tread, Mth.lerp(act, k[5], s[5]), 0.0f);
        float bend = Mth.lerp(tread, Mth.lerp(act, k[6], s[6]), -1.0f + 0.15f * sc);
        switch (type) {
            case ROTATION -> {
                return new Vec3f(-1.5f + look * 0.6f + pitch, out * yaw, -side * 0.1f);
            }
            case POSITION -> {
                return new Vec3f(side * x, restDown() + y, restForward() + z);
            }
            case BEND -> {
                return new Vec3f(0.0f, bend, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- VOLANDO COMO SUPERMAN (el vuelo de Comfy's Animations): el puño delantero estirado al frente, a un lado de la vista (sin tapar el
    // centro), con un temblor a toda velocidad; el otro brazo pegado al costado (fuera de la vista) o, a toda velocidad, también delante. Sin correr, los
    // dos brazos atrás y abiertos (las manos asoman por las esquinas de abajo); bajando, los dos en alto a los lados
    // flight = lo de Bridges.flight
    static Vec3f flyArm(boolean right, TransformType type, boolean lead, float[] flight, float time, float look) {
        if (type == TransformType.SCALE) {
            return null;
        }
        float speed = flight[1];
        float both = flight[2];
        float run = flight[5];
        float down = flight[6];
        float away = right ? -1.0f : 1.0f;
        float sway = Mth.sin(time * 0.22f + (right ? 0.0f : 1.7f));
        Vec3f loose = switch (type) {
            case ROTATION -> new Vec3f(-1.1f + 0.6f * look + 0.04f * sway, away * 0.3f, 0.0f);
            case POSITION -> new Vec3f(away * 5.6f, restDown() + 0.6f + 0.25f * sway, restForward() - 1.0f);
            default -> new Vec3f(0.0f, -0.35f, 0.0f);
        };
        Vec3f raised = switch (type) {
            case ROTATION -> new Vec3f(-2.2f + look + 0.05f * sway, -away * 0.1f, away * 0.12f);
            case POSITION -> new Vec3f(away * 6.2f, restDown() + 1.0f, restForward() - 2.0f);
            default -> new Vec3f(0.0f, -0.4f, 0.0f);
        };
        return blend(blend(loose, fistArm(right, type, lead, speed, both, time, look), run), raised, down);
    }

    private static Vec3f fistArm(boolean right, TransformType type, boolean lead, float speed, float both, float time, float look) {
        float side = right ? -1.0f : 1.0f;
        float jitter = (Mth.sin(time * 3.1f) + Mth.sin(time * 4.7f + 1.3f)) * 0.5f * 0.025f * speed;
        float k = lead ? 1.0f : both;
        switch (type) {
            case ROTATION -> {
                float fwdPitch = -1.74f + look + jitter;
                float fwdYaw = -side * -0.12f;
                return new Vec3f(Mth.lerp(k, 0.35f, fwdPitch), Mth.lerp(k, 0.0f, fwdYaw), Mth.lerp(k, -side * 0.1f, -side * 0.05f));
            }
            case POSITION -> {
                return new Vec3f(side * Mth.lerp(k, 5.0f, 3.8f), restDown() + Mth.lerp(k, 6.0f, 0.7f + jitter * 4.0f),
                        restForward() + Mth.lerp(k, 1.0f, -2.6f));
            }
            case BEND -> {
                return new Vec3f(0.0f, Mth.lerp(k, -0.3f, -0.06f), 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- CORRIENDO RÁPIDO (el sprint mantenido de Comfy's Movements): los brazos bombean alternos, con los codos doblados y una sacudida
    // con cada zancada. Los HOMBROS se quedan donde están al andar (la pose de reposo, "base"): el bombeo es solo de giro y de codo, así
    // los brazos no se adelantan ni se salen de la pantalla con la velocidad (antes subían 2 px y se iban 2 px hacia delante)
    static Vec3f fastArm(AbstractClientPlayer player, boolean right, TransformType type, float tickDelta, Vec3f base, float look) {
        float walkPos = player.walkAnimation.position(tickDelta);
        float pump = Mth.sin(walkPos * 0.6662f + (right ? 0.0f : Mth.PI));
        float bounce = Math.abs(Mth.cos(walkPos * 0.6662f));
        switch (type) {
            case ROTATION -> {
                // (alrededor de la pose de reposo, y siguiendo la mirada como ella)
                float pitch = -1.5f + look - pump * 0.38f;
                float yaw = (right ? -0.3f : 0.3f) + pump * (right ? -0.08f : 0.08f);
                float roll = right ? 0.1f : -0.1f;
                return new Vec3f(pitch, yaw, roll);
            }
            case POSITION -> {
                // el mismo sitio que al andar, con un bote pequeño de la zancada
                return base == null ? null : new Vec3f(base.getX(), base.getY() + bounce * 0.35f, base.getZ());
            }
            case BEND -> {
                return new Vec3f(0.0f, -1.35f + Math.max(0.0f, pump) * 0.35f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- CORRIENDO (el estilo de dibujo animado de Comfy's Animations): los brazos entran y salen en diagonal, por turnos. "back": 1 = lanzado
    // atrás y hacia fuera (casi sale de la pantalla por abajo, a su lado), -1 = delante, con el codo doblado y el puño hacia el centro
    static Vec3f cartoonArm(boolean right, TransformType type, float back, Vec3f base, float look) {
        float s = right ? -1.0f : 1.0f;
        float front = 0.5f - 0.5f * back;
        switch (type) {
            case ROTATION -> {
                return new Vec3f(Mth.lerp(front, -1.55f, -1.95f) + look, s * Mth.lerp(front, -0.3f, 0.42f), -s * Mth.lerp(front, 0.5f, 0.12f));
            }
            case POSITION -> {
                return base == null ? null : new Vec3f(base.getX() - s * -0.8f * (1.0f - front), base.getY() + Mth.lerp(front, -0.6f, -2.2f), base.getZ());
            }
            case BEND -> {
                return new Vec3f(0.0f, Mth.lerp(front, -0.25f, -0.7f), 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- CON HAMBRE: la mano en la tripa, asomando abajo en el centro de la pantalla, con un temblor leve
    static Vec3f bellyArm(boolean right, TransformType type, float t, float look) {
        float tremble = Mth.sin(t * 0.9f) * 0.02f + Mth.sin(t * 2.3f) * 0.01f;
        switch (type) {
            case ROTATION -> {
                // (como en tercera persona, la mano en la TRIPA y no en el pecho: algo más baja y el brazo menos levantado que antes, -1,2)
                return new Vec3f(-1.05f + look + tremble, right ? -0.8f : 0.8f, right ? -0.15f : 0.15f);
            }
            case POSITION -> {
                return new Vec3f(right ? -3.0f : 3.0f, restDown() + 2.0f + tremble * 10.0f, restForward() + 1.0f);
            }
            case BEND -> {
                return new Vec3f(0.0f, -1.1f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- REACCIONES DEL ENTORNO, encuadradas desde los ojos (HandReach de Comfy's Movements: "mode"):
    //  3 cofre abierto: las dos manos sobre la tapa; 4 mirando un cofre de cerca: las dos se acercan; 5 botón o puerta: la derecha hacia él;
    //  6 visera al sol: el antebrazo derecho de lado por la franja de arriba de la vista (visorArm). null = ese brazo no reacciona
    static Vec3f reactArm(int mode, boolean right, TransformType type, float look) {
        boolean both = mode == 3 || mode == 4;
        if (!both && !right) {
            return null;
        }
        float s = right ? -1.0f : 1.0f;
        float pitch;
        float yaw;
        float roll = 0.0f;
        float bend;
        float x = 4.5f * s;
        float y = restDown();
        float z = restForward();
        switch (mode) {
            case 3 -> {
                pitch = -1.75f;
                yaw = 0.35f * s;
                bend = -0.5f;
            }
            case 4 -> {
                pitch = -1.45f;
                yaw = 0.25f * s;
                bend = -0.35f;
                x = 4.6f * s;
            }
            case 5 -> {
                pitch = -1.5f;
                yaw = -0.12f;
                bend = -0.25f;
            }
            case 6 -> {
                return visorArm(type, look);
            }
            default -> {
                return null;
            }
        }
        return switch (type) {
            case ROTATION -> new Vec3f(pitch + look, yaw, roll);
            case POSITION -> new Vec3f(x, y, z);
            case BEND -> new Vec3f(0.0f, bend, 0.0f);
            default -> null;
        };
    }

    // ---- VISERA AL SOL desde los ojos. Antes se usaba la pose de tercera persona encuadrada: el brazo salía casi vertical por el CENTRO de
    // la pantalla (el antebrazo enorme tapando justo lo que miras). Ahora es como una visera de verdad vista desde dentro: el ANTEBRAZO va
    // de lado, en horizontal, por la franja de ARRIBA de la vista (por encima de los ojos), con la mano llegando hasta el centro de la frente;
    // el brazo entra por el borde derecho. Así tapa el cielo de arriba (el brillo) y deja libre el centro.
    // Se calcula con cinemática inversa en el espacio de la cámara: se eligen el hombro, el codo y la punta de la mano (en píxeles del
    // modelo, con los ojos en (0, -4, 0), -z delante, +y abajo, +x a la izquierda) y de ahí salen el giro del brazo (con su "roll") y el
    // doblez del codo. Luego se gira todo con la mirada (el hombro lo gira followView; el giro, aquí)
    private static final float EYE_Y = -4.0f;

    static Vec3f visorArm(TransformType type, float look) {
        float s = Config.HAND_SIZE.get().floatValue();
        float upper = 4.0f * s;
        float lower = 6.0f * s;
        // (un vaivén muy leve, como si sujetara la mano en alto)
        float t = (Util.getMillis() % 100000L) / 1000.0f;
        float bob = Mth.sin(t * 1.4f) * 0.15f;
        // La punta de la mano: casi en el centro, por encima de los ojos (~19°: se ve el antebrazo entero cruzando la parte de arriba, sin tapar lo
        // que miras) y a 12 px delante (más cerca se vería enorme)
        float hz = -12.0f;
        float hx = 0.5f;
        float hy = EYE_Y + hz * VISOR_HEIGHT + bob;
        // El codo: a la derecha, algo más bajo y un poco más cerca
        float ex = hx - lower * 0.95f;
        float ey = hy + lower * 0.16f;
        float ez = hz + lower * 0.26f;
        // El hombro: abajo, a la derecha y algo atrás del codo (el brazo sube hacia la frente desde el borde de la pantalla)
        double[] up = norm(-0.45, 0.75, 0.48);
        return framed(type, new double[] { ex + up[0] * upper, ey + up[1] * upper, ez + up[2] * upper }, new double[] { ex, ey, ez }, new double[] { hx, hy, hz }, look);
    }

    static float VISOR_HEIGHT = 0.34f;

    // ---- COMIENDO Y BEBIENDO desde los ojos: el brazo sale de abajo, de su lado, y la mano trae la comida al centro, justo debajo de la vista (donde
    // está la boca). Con cada mordisco se acerca; la botella se va empinando. time = ticks que lleva comiendo
    static Vec3f eatArm(TransformType type, boolean right, boolean drink, float time, float look) {
        float s = Config.HAND_SIZE.get().floatValue();
        float side = right ? -1.0f : 1.0f;
        float bite = drink ? 0.0f : Math.max(0.0f, Mth.sin(time / 8.0f * Mth.TWO_PI));
        float tilt = drink ? Mth.clamp(time / 20.0f, 0.0f, 1.0f) : 0.0f;
        // (la comida va tumbada hacia dentro: la mano, más a su lado, para que lo que quede en el centro sea ella)
        double hx = side * ((drink ? EAT_X : FOOD_X) - 0.3f * bite);
        double hy = EYE_Y + (drink ? EAT_Y : FOOD_Y) - 0.9f * bite - 0.8f * tilt;
        double hz = EAT_Z + 1.4f * bite + 0.8f * tilt;
        // El antebrazo sube hacia dentro y hacia delante; el brazo viene de detrás y de abajo
        double[] l = norm(-side * 0.5, -0.5 - 0.2 * tilt, -0.7);
        double[] e = { hx - l[0] * 6.0 * s, hy - l[1] * 6.0 * s, hz - l[2] * 6.0 * s };
        double[] u = norm(-side * 0.25, 0.7, -0.65);
        return framed(type, new double[] { e[0] - u[0] * 4.0 * s, e[1] - u[1] * 4.0 * s, e[2] - u[2] * 4.0 * s }, e, new double[] { hx, hy, hz }, look);
    }

    static float EAT_X = -1.2f;
    static float EAT_Y = 5.8f;
    static float FOOD_X = -1.4f;
    static float FOOD_Y = 7.4f;
    static float EAT_Z = -13.0f;

    // Cómo va la comida vista desde los ojos: de cara, algo tumbada; la botella se empina hacia la boca. Es su giro en el espacio del modelo
    static org.joml.Quaternionf eatItem(boolean right, boolean drink, float time, float look) {
        float tilt = drink ? 0.15f + 0.4f * Mth.clamp(time / 20.0f, 0.0f, 1.0f) : -0.45f - 0.2f * Math.max(0.0f, Mth.sin(time / 8.0f * Mth.TWO_PI));
        return new org.joml.Quaternionf().rotationX(look).rotateX(-tilt).rotateY(right ? -0.25f : 0.25f).rotateZ(Mth.PI + (right ? 0.2f : -0.2f));
    }

    // Un brazo dicho con tres puntos vistos desde los ojos (hombro, codo y punta de la mano): su giro y el doblez del codo, girados con la mirada (la
    // posición la gira followView)
    private static Vec3f framed(TransformType type, double[] shoulder, double[] elbow, double[] hand, float look) {
        switch (type) {
            case POSITION -> {
                return new Vec3f((float) shoulder[0], (float) shoulder[1], (float) shoulder[2]);
            }
            case ROTATION, BEND -> {
                // Ejes del brazo: Y = del hombro al codo; el codo se dobla hacia -Z local (doblez negativo = hacia delante)
                double[] u = norm(elbow[0] - shoulder[0], elbow[1] - shoulder[1], elbow[2] - shoulder[2]);
                double[] l = norm(hand[0] - elbow[0], hand[1] - elbow[1], hand[2] - elbow[2]);
                double dot = u[0] * l[0] + u[1] * l[1] + u[2] * l[2];
                float bend = -(float) Math.acos(Mth.clamp(dot, -1.0, 1.0));
                if (type == TransformType.BEND) {
                    return new Vec3f(0.0f, bend, 0.0f);
                }
                double[] zl = norm(-(l[0] - dot * u[0]), -(l[1] - dot * u[1]), -(l[2] - dot * u[2]));
                // X = Y × Z
                double[] xl = { u[1] * zl[2] - u[2] * zl[1], u[2] * zl[0] - u[0] * zl[2], u[0] * zl[1] - u[1] * zl[0] };
                // La matriz (columnas X, Y, Z) girada con la mirada: Rx(look) · R
                double c = Math.cos(look);
                double sn = Math.sin(look);
                double[][] m = new double[3][3];
                double[][] cols = { xl, u, zl };
                for (int k = 0; k < 3; k++) {
                    double[] v = cols[k];
                    m[0][k] = v[0];
                    m[1][k] = v[1] * c - v[2] * sn;
                    m[2][k] = v[1] * sn + v[2] * c;
                }
                // De la matriz a los giros de Minecraft (R = Rz · Ry · Rx)
                float ry = (float) Math.asin(Mth.clamp(-m[2][0], -1.0, 1.0));
                float rx = (float) Math.atan2(m[2][1], m[2][2]);
                float rz = (float) Math.atan2(m[1][0], m[0][0]);
                return new Vec3f(rx, ry, rz);
            }
            default -> {
                return null;
            }
        }
    }

    private static double[] norm(double x, double y, double z) {
        double len = Math.sqrt(x * x + y * y + z * z);
        return len < 1.0e-9 ? new double[] { 0.0, 1.0, 0.0 } : new double[] { x / len, y / len, z / len };
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    // ---- AGACHADO EN SIGILO: las manos bajan en alerta. Vacías: los antebrazos delante del pecho, abajo y al centro, algo abiertos, con la
    // respiración contenida; andando agachado, un vaivén lento y cuidadoso. Con algo en la mano: esa mano baja y lista (codo poco doblado)
    // Los hombros giran con la mirada alrededor de los ojos, como en el reposo, y van algo más abajo y atrás: al agacharse la cámara baja más
    // que el cuerpo. (Antes se quedaban fijos delante: al mirar abajo, los brazos salían enteros en medio de la pantalla, sueltos)
    private static final float CROUCH_DOWN = 2.0f;
    private static final float CROUCH_BACK = 4.0f;

    static Vec3f crouchArm(AbstractClientPlayer player, boolean right, TransformType type, boolean holding, float tickDelta, float time,
            float look) {
        float walkPos = player.walkAnimation.position(tickDelta);
        float walkAmt = Math.min(1.0f, player.walkAnimation.speed(tickDelta) * 2.0f);
        float sway = Mth.sin(walkPos * 0.45f + (right ? 0.0f : Mth.PI)) * walkAmt;
        float breathe = Mth.sin(time * 0.07f + (right ? 0.0f : 0.8f)) * 0.018f;
        float s = right ? -1.0f : 1.0f;
        switch (type) {
            case ROTATION -> {
                if (holding) {
                    return new Vec3f(-1.42f + look * 0.85f + breathe + sway * 0.05f, s * 0.22f, s * -0.08f);
                }
                return new Vec3f(-1.3f + look * 0.85f + breathe + sway * 0.05f, s * 0.42f, s * -0.12f);
            }
            case POSITION -> {
                if (holding) {
                    return followView(new Vec3f(s * 4.3f, restDown() + 1.4f + CROUCH_DOWN + Math.abs(sway) * 0.25f, restForward() + 0.8f + CROUCH_BACK), look);
                }
                return followView(new Vec3f(s * 3.8f, restDown() + 2.6f + CROUCH_DOWN + Math.abs(sway) * 0.25f, restForward() - 0.8f + CROUCH_BACK), look);
            }
            case BEND -> {
                return new Vec3f(0.0f, holding ? -0.55f : -1.25f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- PICAR CON HERRAMIENTA (pico, hacha, pala...): golpe claro y repetido. "a" = la fase del golpe de Minecraft (0 a 1, se repite
    // mientras se mina, a su ritmo): sube la herramienta (0-0,35), baja en arco hacia el bloque de la mira (0,35-0,55), rebota un poco al
    // impactar (0,55-0,7) y vuelve a la posición de partida
    static Vec3f mineToolArm(boolean right, TransformType type, float a, float look) {
        // (para los zurdos, en espejo)
        float m = right ? 1.0f : -1.0f;
        float up;
        if (a < 0.35f) {
            up = smooth(a / 0.35f);
        } else if (a < 0.55f) {
            up = 1.0f - 1.25f * smooth((a - 0.35f) / 0.2f);
        } else if (a < 0.7f) {
            up = -0.25f + 0.12f * Mth.sin((a - 0.55f) / 0.15f * Mth.PI);
        } else {
            up = -0.25f + 0.25f * smooth((a - 0.7f) / 0.3f);
        }
        switch (type) {
            case ROTATION -> {
                // (más bajo y más a la derecha que antes: con la otra mano agarrando el mango, las dos manos y los antebrazos tapaban el
                // bloque y el centro de la pantalla)
                return new Vec3f(-1.15f + look - up * 0.35f, m * (-0.22f - up * 0.06f), m * (0.08f + up * 0.15f));
            }
            case POSITION -> {
                return new Vec3f(m * -6.2f, restDown() + 2.4f - up * 0.4f, restForward() - 1.8f - Math.max(0.0f, up) * 1.2f - Math.max(0.0f, -up) * 1.6f);
            }
            case BEND -> {
                return new Vec3f(0.0f, -0.3f - Math.max(0.0f, up) * 0.6f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- USAR HERRAMIENTAS (picar, cavar, arar... y los combos de pico, pala y azada): LA MISMA animación que en tercera persona, sin recortar
    // nada (pedido el 2026-12-28: no importa que los brazos tapen la pantalla). El hombro va en su sitio de verdad y el brazo hace los giros y
    // el codo de la animación tal cual. Lo único que se añade es el giro del TORSO (en primera persona el cuerpo no se inclina ni gira): se
    // gira el brazo entero, hombro incluido, alrededor del cuello (los ojos van con la cabeza): queda igual que si el torso se moviera.
    // "bodyRot" = el giro del torso que trae la animación (radianes); "follow" = cuánto gira todo con la mirada (los combos; al picar, 0: esa
    // animación ya apunta sola adonde miras)
    static Vec3f realArm(TransformType type, Vec3f value0, Vec3f bodyRot, float look, float follow) {
        // (Player Animator gira el cuerpo con Z, Y, X en el mundo; en el modelo, que va boca abajo, X e Y cambian de signo)
        org.joml.Quaternionf body = new org.joml.Quaternionf().rotationZYX(bodyRot.getZ(), -bodyRot.getY(), -bodyRot.getX());
        switch (type) {
            case ROTATION -> {
                org.joml.Quaternionf q = new org.joml.Quaternionf().rotationX(follow).mul(body)
                        .mul(new org.joml.Quaternionf().rotationZYX(value0.getZ(), value0.getY(), value0.getX()));
                org.joml.Matrix3f m = q.get(new org.joml.Matrix3f());
                float y = (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f));
                // (la vuelta más cercana al ángulo de la animación: con el brazo muy alzado no salta de -180° a 180° al mezclar)
                float x = near((float) Math.atan2(m.m12, m.m22), value0.getX() - bodyRot.getX() + follow);
                float z = near((float) Math.atan2(m.m01, m.m00), value0.getZ() + bodyRot.getZ());
                return new Vec3f(x, y, z);
            }
            case POSITION -> {
                // (mirando muy abajo se ve el pecho, que va algo atrás: los hombros van con él, sin despegarse)
                org.joml.Vector3f p = body.transform(new org.joml.Vector3f(value0.getX(), value0.getY(), value0.getZ()));
                return followView(new Vec3f(p.x, p.y, p.z + BODY_BACK * hang(look)), follow);
            }
            case BEND -> {
                return value0;
            }
            default -> {
                return null;
            }
        }
    }

    // AL PICAR CON PICO, HACHA O PALA (no en los combos): el mismo movimiento exacto, pero con los dos brazos ENTEROS más abajo y recogidos
    // hacia el cuerpo, para que no tapen lo que se está picando (pedido el 2026-12-28). Se mueven los dos hombros lo mismo, así las dos
    // manos siguen agarrando el mango. En píxeles del modelo, medidos desde la vista (abajo es abajo en la pantalla, mires adonde mires)
    static float TOOL_DOWN = 4.0f;
    static float TOOL_BACK = 1.5f;
    static float SHOVEL_DOWN = 2.0f;

    static Vec3f lowerTool(Vec3f pos, net.minecraft.world.item.ItemStack tool, float look, float weight) {
        boolean heavy = tool.is(net.minecraft.tags.ItemTags.PICKAXES) || tool.is(net.minecraft.tags.ItemTags.AXES);
        float down = weight * (heavy ? TOOL_DOWN : tool.is(net.minecraft.tags.ItemTags.SHOVELS) ? SHOVEL_DOWN : 0.0f);
        float back = weight * (heavy ? TOOL_BACK : 0.0f);
        float c = Mth.cos(look);
        float s = Mth.sin(look);
        return new Vec3f(pos.getX(), pos.getY() + down * c - back * s, pos.getZ() + down * s + back * c);
    }

    private static float near(float angle, float reference) {
        return reference + Mth.wrapDegrees((angle - reference) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    // ---- ROMPER CON LAS MANOS: puñetazo corto contra el bloque (la mano sale al centro, choca, rebota y vuelve). Distinto del pico
    static Vec3f minePunchArm(boolean right, TransformType type, float a, float look) {
        float ext;
        if (a < 0.3f) {
            ext = smooth(a / 0.3f);
        } else if (a < 0.45f) {
            ext = 1.0f - 0.18f * Mth.sin((a - 0.3f) / 0.15f * Mth.PI);
        } else {
            ext = 1.0f - smooth((a - 0.45f) / 0.55f);
        }
        float s = right ? -1.0f : 1.0f;
        switch (type) {
            case ROTATION -> {
                return new Vec3f(-1.5f + look - ext * 0.12f, s * (0.12f + 0.3f * ext), s * -0.05f);
            }
            case POSITION -> {
                return new Vec3f(s * (4.6f - 1.8f * ext), restDown() + 0.6f - 0.7f * ext, restForward() - 3.2f * ext);
            }
            case BEND -> {
                return new Vec3f(0.0f, -1.2f * (1.0f - ext) - 0.08f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- DASH EN EL AGUA: "p" = el tiempo desde el dash (0 a 1). Brazada potente: las dos manos tiran con fuerza hacia atrás y abajo
    // (0-0,25), vuelven y se quedan estiradas delante, juntas, deslizándose
    static Vec3f swimDashArm(boolean right, TransformType type, float p, float look) {
        return swimBody(type, swimDash(right, type, p, look));
    }

    private static Vec3f swimDash(boolean right, TransformType type, float p, float look) {
        float s = right ? -1.0f : 1.0f;
        float pull = p < 0.25f ? smooth(p / 0.25f) : 1.0f - smooth((p - 0.25f) / 0.18f);
        float glide = smooth((p - 0.25f) / 0.18f);
        switch (type) {
            case ROTATION -> {
                float pitch = Mth.lerp(glide, -1.6f + look * 0.5f + 1.3f * pull, -1.68f + look * 0.5f);
                return new Vec3f(pitch, s * Mth.lerp(glide, 0.05f + 0.35f * pull, 0.12f), s * -0.06f);
            }
            case POSITION -> {
                float x = s * Mth.lerp(glide, 3.0f + 1.5f * pull, 2.4f);
                float y = Mth.lerp(glide, restDown() + 1.0f + 2.8f * pull, restDown() - 0.2f);
                float z = Mth.lerp(glide, restForward() - 2.0f + 1.5f * pull, restForward() - 3.5f);
                return new Vec3f(x, y, z);
            }
            case BEND -> {
                return new Vec3f(0.0f, Mth.lerp(glide, -0.15f - 0.6f * pull, -0.05f), 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- CON ZOOM (Comfy's Zoom): los brazos bajan para no estorbar mientras miras de lejos
    static Vec3f zoomDown(Vec3f pose, TransformType type, float z) {
        if (z <= 0.001f) {
            return pose;
        }
        float k = z * z * (3.0f - 2.0f * z);
        if (type == TransformType.ROTATION) {
            return new Vec3f(pose.getX() + 0.55f * k, pose.getY(), pose.getZ());
        }
        if (type == TransformType.POSITION) {
            return new Vec3f(pose.getX(), pose.getY() + 7.0f * k, pose.getZ() + 1.5f * k);
        }
        return pose;
    }

    // ---- PATADA GIRATORIA del elfo (barrido giratorio y patada giratoria en el aire): en primera persona el cuerpo no gira, así que la
    // pierna que patea (la levantada) BARRE la pantalla de derecha a izquierda pasando por el CENTRO, alta (casi a la altura de los ojos) y
    // estirada delante, para que se vea grande y clara. "phase" = de 0 a 1 a lo largo de la vuelta (a mitad, en el centro). La otra pierna
    // se queda recogida abajo, fuera de la vista
    static Vec3f spinLeg(TransformType type, Vec3f framed, Vec3f value0, float w, float phase, float look) {
        boolean kicking = value0.getX() < -0.3f;
        // (curva suave: entra, pasa por el centro y sale; la pierna va de +1,15 rad (derecha) a -1,15 (izquierda))
        float t = phase * phase * (3.0f - 2.0f * phase);
        float yaw = Mth.lerp(t, 1.15f, -1.15f);
        switch (type) {
            case POSITION -> {
                if (!kicking) {
                    return framed;
                }
                // (la cadera en el centro, algo más alta y adelantada: el pie gira alrededor del centro de la pantalla)
                return blend(framed, new Vec3f(0.0f, 6.0f, -5.0f), w);
            }
            case ROTATION -> {
                if (!kicking) {
                    // (recogida hacia atrás: no tapa el barrido)
                    return blend(framed, new Vec3f(0.35f, 0.0f, 0.0f), w);
                }
                // Inclinada hacia arriba para que el pie llegue casi a la altura de los ojos; mirando abajo o arriba sigue a la mirada
                return blend(framed, new Vec3f(-2.25f + look, yaw, 0.0f), w);
            }
            case BEND -> {
                // (la que patea, estirada: se ve entera)
                return blend(framed, new Vec3f(0.0f, kicking ? 0.0f : -0.6f, 0.0f), w);
            }
            default -> {
                return framed;
            }
        }
    }

    // Mezcla una pose sobre otra (w de 0 a 1); "over" null = esa parte no se toca
    // Separa el brazo del centro de la pantalla: el hombro "amount" píxeles hacia fuera (en el modelo x+ = izquierda) y un poco de giro
    // hacia fuera (el brazo derecho se cierra hacia el centro con giro negativo: hacia fuera es positivo)
    static Vec3f separate(Vec3f pose, TransformType type, boolean right, float amount) {
        if (pose == null || amount <= 0.0f) {
            return pose;
        }
        float side = right ? -1.0f : 1.0f;
        if (type == TransformType.POSITION) {
            return new Vec3f(pose.getX() + side * amount, pose.getY(), pose.getZ());
        }
        if (type == TransformType.ROTATION) {
            return new Vec3f(pose.getX(), pose.getY() - side * 0.05f * amount, pose.getZ());
        }
        return pose;
    }

    static Vec3f blend(Vec3f base, Vec3f over, float w) {
        if (over == null || w <= 0.0f) {
            return base;
        }
        return new Vec3f(Mth.lerp(w, base.getX(), over.getX()), Mth.lerp(w, base.getY(), over.getY()), Mth.lerp(w, base.getZ(), over.getZ()));
    }

    // La mano secundaria (la izquierda; la derecha para los zurdos) fuera de pantalla: baja (colgando) y se aparta; "shown" = lo que se ve (0 fuera, 1 dentro), con curva suave
    static Vec3f leftOut(Vec3f pose, TransformType type, boolean right, float shown) {
        if (shown >= 0.999f) {
            return pose;
        }
        float k = shown * shown * (3.0f - 2.0f * shown);
        if (type == TransformType.ROTATION) {
            return new Vec3f(Mth.lerp(k, 0.35f, pose.getX()), Mth.lerp(k, right ? -0.1f : 0.1f, pose.getY()),
                    Mth.lerp(k, right ? 0.15f : -0.15f, pose.getZ()));
        }
        if (type == TransformType.POSITION) {
            return new Vec3f(pose.getX(), Mth.lerp(k, pose.getY() + 5.0f, pose.getY()), pose.getZ());
        }
        return pose;
    }

    // ---- 2) ACCIONES (puñetazos, espada, dash...): la animación de verdad, encuadrada
    static Vec3f actionArm(TransformType type, Vec3f value0, float look) {
        return actionArm(type, value0, look, false);
    }

    // "longItem" = el brazo lleva un objeto largo (espada, hacha, pico, pala, azada, tridente, maza): la hoja sobresale mucho de la mano, así que
    // en los tajos muy abiertos (el brazo girado muy a un lado tras el impacto) la mano se queda más cerca del centro y la hoja no se sale del
    // encuadre por abajo. Con la mano vacía (puños) no cambia nada
    static Vec3f actionArm(TransformType type, Vec3f value0, float look, boolean longItem) {
        if (type == TransformType.POSITION) {
            // (con objeto largo, el hombro algo más arriba y hacia el centro: la mano, y con ella la hoja, entra más en la pantalla)
            float x = value0.getX() * (longItem ? LONG_SHOULDER_X : 0.85f);
            float y = value0.getY() + ARM_DOWN + (longItem ? LONG_SHOULDER_UP : 0.0f);
            return new Vec3f(x, y, value0.getZ() + ARM_FORWARD + (restForward() - ARM_FORWARD) * 0.5f);
        }
        if (type != TransformType.ROTATION) {
            return value0;
        }
        if (longItem && !FirstPersonLayer.devOldArm) {
            return longActionArm(value0, look);
        }
        // Adelantados y algo más arriba (colgando no se verían), comprimidos a la franja que se ve, menos abiertos a los lados
        float pitch = value0.getX() * 0.85f - 0.55f;
        if (pitch > -0.8f) {
            pitch = -0.8f + (pitch + 0.8f) * 0.35f;
        } else if (pitch < -2.0f) {
            pitch = -2.0f + (pitch + 2.0f) * 0.25f;
        }
        pitch += look;
        float yaw = value0.getY() * 0.7f;
        float roll = Mth.clamp(value0.getZ() * 0.5f, -0.7f, 0.7f);
        if (longItem) {
            // (más allá de LONG_YAW el giro a un lado se comprime mucho; y el brazo no baja de LONG_PITCH, que la hoja se vea entera)
            float over = Math.abs(yaw) - LONG_YAW;
            if (over > 0.0f) {
                yaw = Math.copySign(LONG_YAW + over * 0.2f, yaw);
            }
            pitch = Math.min(pitch, LONG_PITCH + look);
            roll *= 0.7f;
        }
        return new Vec3f(pitch, yaw, roll);
    }

    // ¿Es un objeto largo, de los que se blanden (espadas, hachas, picos, palas, azadas, tridente, maza)? Por etiquetas: vale también para
    // los de otros mods que las usen
    static boolean longItem(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(net.minecraft.tags.ItemTags.SWORDS) || stack.is(net.minecraft.tags.ItemTags.AXES)
                || stack.is(net.minecraft.tags.ItemTags.PICKAXES) || stack.is(net.minecraft.tags.ItemTags.SHOVELS)
                || stack.is(net.minecraft.tags.ItemTags.HOES) || stack.getItem() instanceof net.minecraft.world.item.TieredItem
                || stack.getItem() instanceof net.minecraft.world.item.TridentItem || stack.getItem() instanceof net.minecraft.world.item.MaceItem;
    }

    // EL BRAZO SIGUE AL ARMA (espada, hacha... en los golpes). Antes el brazo con objeto largo se comprimía tanto (la subida y bajada a un
    // 25-35 %, el giro a un lado a un 20 % pasados 23°, y nunca por debajo de 97° de alzado) que en primera persona se quedaba casi quieto
    // y solo giraba la hoja. Ahora sigue casi entero el brazo de la animación de Combat (lo mismo que se ve en tercera persona): se alza en
    // el tajo de arriba abajo, cruza en el barrido y se estira en la estocada. Solo se suavizan los extremos, para que la mano no salga
    // de la pantalla por abajo ni se quede tapando el centro (lo cruza, pero de paso)
    private static Vec3f longActionArm(Vec3f value0, float look) {
        float pitch = value0.getX() * 0.95f - 0.35f;
        // (muy alzado, por encima de la cabeza: se comprime a la mitad, que la mano no se vaya del todo arriba)
        if (pitch < LONG_PITCH_HIGH) {
            pitch = LONG_PITCH_HIGH + (pitch - LONG_PITCH_HIGH) * 0.5f;
        }
        // (bajando: por debajo de este alzado la mano se saldría por abajo y se vería solo la hoja; se frena poco a poco)
        if (pitch > LONG_PITCH_LOW) {
            pitch = LONG_PITCH_LOW + (pitch - LONG_PITCH_LOW) * 0.3f;
        }
        pitch += look;
        // (a los lados, casi entero hasta LONG_YAW_SOFT; más allá, a menos de la mitad)
        float yaw = value0.getY() * 0.9f;
        float over = Math.abs(yaw) - LONG_YAW_SOFT;
        if (over > 0.0f) {
            yaw = Math.copySign(LONG_YAW_SOFT + over * 0.4f, yaw);
        }
        float roll = Mth.clamp(value0.getZ() * 0.75f, -0.9f, 0.9f);
        return new Vec3f(pitch, yaw, roll);
    }

    // ---- COMBOS DE ESCUDO Y MAZO (los de Combat; pico, pala y azada van en realArm): en tercera persona suben la herramienta por
    // encima de la cabeza con el codo muy doblado, y encuadrados tal cual el antebrazo pasaba pegado a la cámara y llenaba media pantalla. Aquí
    // el brazo no sube más allá de TOOL_PITCH_HIGH (se comprime mucho), el codo se dobla a un tercio y el hombro va más abajo y hacia fuera:
    // el arco se sigue viendo entero, con las manos separadas del centro
    static Vec3f toolStrikeArm(TransformType type, Vec3f act, float look, boolean right) {
        if (act == null) {
            return null;
        }
        switch (type) {
            case ROTATION -> {
                float pitch = act.getX() - look;
                if (pitch < TOOL_PITCH_HIGH) {
                    pitch = TOOL_PITCH_HIGH + (pitch - TOOL_PITCH_HIGH) * 0.2f;
                }
                // (y al golpear hacia abajo no baja tanto que la herramienta se salga por debajo de la pantalla)
                if (pitch > TOOL_PITCH_LOW) {
                    pitch = TOOL_PITCH_LOW + (pitch - TOOL_PITCH_LOW) * 0.3f;
                }
                // (los barridos de lado: el brazo no cruza por delante de la cara; pasado TOOL_YAW el giro casi no avanza)
                float yaw = act.getY() * 0.8f;
                float over = Math.abs(yaw) - TOOL_YAW;
                if (over > 0.0f) {
                    yaw = Math.copySign(TOOL_YAW + over * 0.15f, yaw);
                }
                return new Vec3f(pitch + look, yaw, act.getZ());
            }
            case BEND -> {
                return new Vec3f(act.getX(), act.getY() * 0.35f, act.getZ());
            }
            case POSITION -> {
                float side = right ? -1.0f : 1.0f;
                return new Vec3f(act.getX() + side * 1.5f, act.getY(), act.getZ() - 2.5f);
            }
            default -> {
                return act;
            }
        }
    }

    // El giro del MAZO en la mano, según el brazo encuadrado (arm): con el brazo arriba va echado hacia atrás; al bajar, la cabeza del mazo se adelanta
    // hasta caer al frente; y a los lados se inclina hacia donde va el brazo. Así brazo y mazo hacen siempre el mismo golpe
    static Vec3f maceItem(Vec3f arm, float look) {
        float down = Mth.clamp((arm.getX() - look - TOOL_PITCH_HIGH) / (TOOL_PITCH_LOW - TOOL_PITCH_HIGH), -0.2f, 1.2f);
        return new Vec3f(Mth.lerp(down, MACE_BACK, MACE_FRONT), arm.getY() * MACE_SIDE, 0.0f);
    }

    private static final float MACE_BACK = 0.15f;
    private static final float MACE_FRONT = -1.15f;
    private static final float MACE_SIDE = 1.2f;

    private static final float TOOL_PITCH_HIGH = -2.05f;
    private static final float TOOL_PITCH_LOW = -1.4f;
    private static final float TOOL_YAW = 0.5f;

    private static final float LONG_PITCH_HIGH = -2.6f;
    private static final float LONG_PITCH_LOW = -1.45f;
    private static final float LONG_YAW_SOFT = 0.9f;

    private static final float LONG_YAW = 0.4f;
    private static final float LONG_PITCH = -1.7f;
    private static final float LONG_SHOULDER_X = 0.6f;
    private static final float LONG_SHOULDER_UP = -1.5f;

    // ---- GANCHOS DE LADO (derechazo con la derecha, gancho de izquierda con la izquierda): el brazo a la altura de los hombros, con su giro
    // horizontal ENTERO (sin comprimir: así el puño entra desde un lado y cruza la pantalla en arco), y siguiendo el giro de la cámara
    static Vec3f hookArm(Vec3f act, TransformType type, Vec3f value0, float look, float w, float lagYaw) {
        if (type == TransformType.ROTATION) {
            float pitch = -1.55f + look;
            float yaw = value0.getY() * 1.1f + Mth.clamp(lagYaw * 0.015f, -0.35f, 0.35f);
            float roll = Mth.clamp(value0.getZ() * 0.6f, -0.8f, 0.8f);
            return new Vec3f(Mth.lerp(w, act.getX(), pitch), Mth.lerp(w, act.getY(), yaw), Mth.lerp(w, act.getZ(), roll));
        }
        return act;
    }

    // ---- EN LA PARED (deslizarse, engancharse, colgarse de la orilla): desde los ojos la pared está pegada a la cara y los brazos de verdad
    // quedarían dentro del muro. Se ponen arriba en V, a los lados de la pantalla, más cerca de la cámara: así se ven apoyados en la superficie
    static Vec3f wallArm(Vec3f pose, TransformType type, boolean right, float w, float look) {
        if (type == TransformType.ROTATION) {
            float pitch = -2.15f + look * 0.6f;
            float yaw = right ? 0.22f : -0.22f;
            float roll = right ? 0.45f : -0.45f;
            return new Vec3f(Mth.lerp(w, pose.getX(), pitch), Mth.lerp(w, pose.getY(), yaw), Mth.lerp(w, pose.getZ(), roll));
        }
        if (type == TransformType.POSITION) {
            return new Vec3f(pose.getX(), Mth.lerp(w, pose.getY(), 2.5f), Mth.lerp(w, pose.getZ(), -1.0f));
        }
        if (type == TransformType.BEND) {
            return new Vec3f(pose.getX(), Mth.lerp(w, pose.getY(), -0.35f), 0.0f);
        }
        return pose;
    }

    // La posición del hombro girada con la mirada alrededor de los ojos (4 píxeles por encima del cuello). look > 0 = mirando abajo
    static Vec3f followView(Vec3f pos, float look) {
        float eye = -4.0f;
        float dy = pos.getY() - eye;
        float dz = pos.getZ();
        float c = Mth.cos(look);
        float s = Mth.sin(look);
        return new Vec3f(pos.getX(), eye + dy * c - dz * s, dy * s + dz * c);
    }

    // ---- 3) ENTORNO (manos que tocan, equilibrio, cojera, comer): la animación casi tal cual (apunta al sitio real del mundo), con la mano
    // de arriba (agarrado a la pared) bajada lo justo para que se vea apoyada
    static Vec3f envArm(TransformType type, Vec3f value0) {
        if (type == TransformType.POSITION) {
            return new Vec3f(value0.getX() * 0.9f, value0.getY() + 2.0f, value0.getZ() - 2.5f);
        }
        if (type != TransformType.ROTATION) {
            return value0;
        }
        float pitch = value0.getX();
        if (pitch < -2.3f) {
            pitch = -2.3f + (pitch + 2.3f) * 0.2f;
        }
        return new Vec3f(pitch, value0.getY(), value0.getZ() * 0.85f);
    }

    // ---- Usando un objeto (arco, ballesta, escudo, comer sin Movements): la pose de Minecraft, que ya apunta hacia delante, encuadrada
    static Vec3f useArm(TransformType type, Vec3f value0, float look) {
        if (type == TransformType.POSITION) {
            return new Vec3f(value0.getX() * 0.85f, value0.getY() + ARM_DOWN, value0.getZ() + ARM_FORWARD);
        }
        if (type != TransformType.ROTATION) {
            return value0;
        }
        // (si el brazo cuelga, se sube a la vista)
        float pitch = Math.min(value0.getX(), -0.95f + look);
        return new Vec3f(pitch, value0.getY() * 0.8f, Mth.clamp(value0.getZ() * 0.6f, -0.5f, 0.5f));
    }

    // ---- Cargando la ballesta: en Minecraft las manos quedan a la altura de la tripa y desde los ojos no se veían. Aquí, abajo pero a la vista:
    // la de la ballesta la sostiene delante y la otra tira de la cuerda hacia atrás. loaded: cuánto lleva cargada (0 a 1)
    static Vec3f loadArm(TransformType type, boolean right, boolean holds, float loaded, float look) {
        float side = right ? -1.0f : 1.0f;
        return switch (type) {
            case POSITION -> new Vec3f(side * (holds ? 4.6f : 5.2f), ARM_DOWN - (holds ? 1.4f : 1.2f), ARM_FORWARD - (holds ? 2.0f : 2.6f - 2.8f * loaded));
            case ROTATION -> new Vec3f(look - (holds ? 1.15f : 1.22f), side * (holds ? 0.42f : 0.62f), 0.0f);
            case BEND -> new Vec3f(0.0f, holds ? -0.35f : -0.25f - 0.35f * loaded, 0.0f);
            default -> null;
        };
    }

    // ---- Las piernas en las patadas: la animación de la patada, adelantada para que entre desde abajo de la pantalla
    static Vec3f leg(TransformType type, Vec3f value0, float kick, float axe, float look) {
        if (kick <= 0.0f) {
            return value0;
        }
        if (type == TransformType.POSITION) {
            // (la cadera en su sitio: algunas patadas mueven las piernas de lugar y se saldrían de la vista)
            float y = Mth.clamp(value0.getY(), 9.0f, 13.0f);
            float z = Mth.clamp(value0.getZ(), -3.0f, 3.0f);
            return new Vec3f(Mth.clamp(value0.getX(), -3.0f, 3.0f), y - 5.0f * kick, z - 4.0f * kick);
        }
        if (type == TransformType.ROTATION) {
            // (la pierna que patea sube más para entrar desde abajo de la pantalla)
            float pitch = value0.getX() < -0.3f ? value0.getX() * (1.0f + 0.45f * kick) - 0.25f * kick : value0.getX();
            // Patada martillo: el pie siempre en la mitad de abajo de la vista (sube por arriba y baja al centro con el golpe)
            if (axe > 0.0f) {
                pitch = Mth.lerp(axe, pitch, Mth.clamp(value0.getX() < 0.0f ? value0.getX() * 1.2f : -1.25f, -1.9f, -1.25f));
            }
            // Mirando hacia ARRIBA (la patada alta), la pierna que patea sube con la mirada para seguir entrando en la pantalla
            float up = value0.getX() < -0.3f ? Math.min(0.0f, look) * 0.9f * kick : 0.0f;
            pitch += up;
            // (dentro de la vista: ni muy arriba ni muy a un lado)
            return new Vec3f(Mth.clamp(pitch, -1.95f + up, 0.6f), Mth.clamp(value0.getY(), -0.3f, 0.3f), Mth.clamp(value0.getZ() * 0.6f, -0.35f, 0.35f));
        }
        return value0;
    }

    // ---- CUERPO ENTERO (opción fullBody). Trucos de "punto ciego", como en animación, solo en tu primera persona:
    //  - TODO el cuerpo (pecho, piernas y, al mirar abajo, los brazos) se echa hacia atrás lo MISMO (BODY_BACK, en píxeles del modelo):
    //    así va alineado y el pecho no queda pegado a los ojos. Mirando bien abajo se ven la barriga, las piernas y los pies
    //  - al mirar abajo, los brazos dejan el encuadre de delante de la cámara y cuelgan de los hombros como en tercera persona (hang)
    //  - en las patadas la pierna se ESTIRA (hasta un 30 % más larga) para llegar bien al centro de la pantalla
    static final float BODY_BACK = 4.0f;

    static float bodyBack(float look) {
        return BODY_BACK;
    }

    static float bodyDown(float look) {
        return 0.0f;
    }

    // Cuánto cuelgan los brazos de los hombros (0 = encuadrados delante, 1 = como en tercera persona): de 45 a 65 grados mirando abajo
    static float hang(float look) {
        return hang(look, 0.0f);
    }

    // AGACHADO (crouch, de 0 a 1) cuelgan antes, de 20 a 37 grados: el torso va inclinado hacia delante y los hombros entran en la vista
    // enseguida; con los brazos todavía encuadrados delante se veían flotando sueltos, despegados del cuerpo
    static float hang(float look, float crouch) {
        float t = Mth.clamp((look - Mth.lerp(crouch, 0.78f, 0.35f)) / Mth.lerp(crouch, 0.35f, 0.3f), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    // El brazo colgando del hombro: la pose de tercera persona (value0) con el mismo desplazamiento que el pecho y a tamaño real
    static Vec3f hangArm(TransformType type, Vec3f value0) {
        if (type == TransformType.POSITION) {
            return new Vec3f(value0.getX(), value0.getY(), value0.getZ() + BODY_BACK);
        }
        return value0;
    }

    static Vec3f bodyLeg(TransformType type, Vec3f value, float kick, float look) {
        if (type == TransformType.POSITION) {
            // (la cadera, lo mismo que el pecho: alineados. En las patadas manda el encuadre de la patada)
            float back = BODY_BACK * (1.0f - kick);
            return new Vec3f(value.getX(), value.getY(), value.getZ() + back);
        }
        if (type == TransformType.ROTATION) {
            // (mirando abajo, las piernas se inclinan un poco hacia delante DESDE LA CADERA: la unión con el pecho no se mueve y los pies
            // salen de debajo de la cámara, a la vista)
            return new Vec3f(value.getX() - 0.32f * hang(look) * (1.0f - kick), value.getY(), value.getZ());
        }
        if (type == TransformType.SCALE && kick > 0.0f) {
            float s = 1.0f + 0.3f * kick;
            return new Vec3f(value.getX(), value.getY() * s, value.getZ());
        }
        return value;
    }

    // ---- EQUILIBRIO EN LAS PATADAS (el elfo, estilo ágil): mientras una pierna patea, los brazos equilibran el cuerpo. El brazo del MISMO
    // lado que la pierna se abre hacia fuera y atrás (contrapeso, casi fuera de la pantalla), y el del lado CONTRARIO se queda delante en
    // guardia, cruzando un poco hacia el centro. "lift" = cuánto sube la pierna (0 a 1): cuanto más alta, más se abren. Siempre vivos: un
    // pequeño temblor de equilibrio
    static Vec3f kickBalanceArm(boolean right, TransformType type, boolean kickRight, float lift, float time, float look) {
        float s = right ? -1.0f : 1.0f;
        boolean wide = right == kickRight;
        float wobble = Mth.sin(time * 0.55f + (right ? 0.0f : 1.7f)) * 0.04f;
        switch (type) {
            case ROTATION -> {
                if (wide) {
                    // (abierto: pitch menos adelantado, yaw y roll hacia fuera)
                    return new Vec3f(-1.05f - 0.25f * lift + look + wobble, -s * (0.35f + 0.25f * lift), -s * (0.45f + 0.3f * lift));
                }
                return new Vec3f(-1.65f + look + wobble, s * (0.32f + 0.1f * lift), s * -0.12f);
            }
            case POSITION -> {
                if (wide) {
                    return new Vec3f(s * (5.2f + 1.0f * lift), restDown() + 1.6f - 0.8f * lift, restForward() + 0.6f);
                }
                return new Vec3f(s * 3.0f, restDown() + 0.4f, restForward() - 2.2f);
            }
            case BEND -> {
                // (codo de guardia muy doblado; el abierto casi estirado)
                return new Vec3f(0.0f, wide ? -0.3f : -1.15f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- A CABALLO (y mula, burro, camello): las dos manos delante, juntas y bajas, sujetando las riendas (puños cerrados, codos doblados).
    // "phase" = el paso del caballo (su walkAnimation), "gait" = lo rápido que va (0 quieto, ~0,4 al trote, 1 al galope). Al trote las manos
    // suben y bajan suaves al ritmo de las patas; al galope, botan más fuerte, se van un poco adelante y atrás (como acompañando el cuello)
    // y se balancean de lado. Quieto: en reposo sobre las riendas, solo la respiración
    static Vec3f reinArm(boolean right, TransformType type, float phase, float gait, float time, float look) {
        float s = right ? -1.0f : 1.0f;
        float g = Mth.clamp(gait, 0.0f, 1.0f);
        // (amplitud: suave al trote, marcada al galope)
        float amp = g < 0.45f ? g / 0.45f * 0.4f : 0.4f + (g - 0.45f) / 0.55f * 0.6f;
        // (dos botes por cada zancada; el galope lleva un pequeño retraso entre manos, como si tiraran por turnos)
        float bob = Mth.sin(phase * 0.6662f * 2.0f + (right ? 0.0f : 0.35f * g)) * amp;
        float push = Mth.cos(phase * 0.6662f) * amp * g;
        float rock = Mth.sin(phase * 0.6662f) * amp;
        float breathe = Mth.sin(time * 0.08f + (right ? 0.0f : 0.7f)) * 0.02f;
        switch (type) {
            case ROTATION -> {
                return new Vec3f(-1.2f + look * 0.6f + breathe - bob * 0.1f, s * 0.3f + rock * 0.05f, s * -0.06f + rock * 0.06f);
            }
            case POSITION -> {
                return new Vec3f(s * 3.1f + rock * 0.4f, restDown() + 2.3f - bob * 1.3f, restForward() - 0.8f - push * 1.4f);
            }
            case BEND -> {
                // (codos doblados, que se abren un poco con cada bote)
                return new Vec3f(0.0f, -1.0f + bob * 0.18f, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // ---- EL ATLAS A DOS MANOS (Comfy's Atlas): el libro abierto delante, centrado y bajo, como quien lee; cada mano agarra una tapa. Es la
    // postura HOLD_BOOK de tercera persona vista desde los ojos (y como el mapa a dos manos de Minecraft: al mirar abajo, el libro sube un
    // poco hacia el centro de la vista para leerlo). Las posiciones son fijas (no siguen la opción de distancia de las manos): así el libro
    // queda siempre en el mismo sitio, legible y sin tapar media pantalla
    // fov: cuánto se ha abierto el campo de visión (FovLock; 1 = nada). Al abrirse todo se ve más pequeño: el libro se acerca lo mismo
    static Vec3f bookArm(boolean right, TransformType type, float look, float fov) {
        float s = right ? -1.0f : 1.0f;
        // (mirando abajo, los brazos no bajan del todo con la mirada: el libro sube hacia el centro)
        float down = Math.max(0.0f, look);
        switch (type) {
            case ROTATION -> {
                return new Vec3f(BOOK_PITCH + look - down * BOOK_LIFT, s * BOOK_YAW, 0.0f);
            }
            case POSITION -> {
                // (se mezcla después del followView general: aquí el hombro gira él mismo con la mirada, así el libro sigue en pantalla)
                return followView(new Vec3f(s * BOOK_X, BOOK_Y, BOOK_Z + BOOK_DISTANCE * (1.0f - 1.0f / fov)), look);
            }
            case BEND -> {
                return new Vec3f(0.0f, BOOK_BEND, 0.0f);
            }
            default -> {
                return null;
            }
        }
    }

    // La mano izquierda al abrir el libro. opening = { cuánto está abierto, cuánto ha llegado la mano a la tapa, ... } (BookHold de Comfy's Atlas), o null
    static Vec3f openBook(Vec3f hold, float[] opening, float look) {
        if (opening == null || opening[0] >= 1.0f && opening[1] >= 1.0f) {
            return hold;
        }
        // (la tapa da media vuelta: su borde va de la derecha del todo a la izquierda, pasando por arriba)
        float turn = Mth.clamp(opening[0], 0.0f, 1.0f) * Mth.PI;
        float across = -(1.0f + Mth.cos(turn)) * 0.5f * BOOK_WIDE;
        float up = Mth.sin(turn) * BOOK_WIDE * 0.5f;
        float missing = 1.0f - opening[1];
        return new Vec3f(hold.getX() + across + missing * 7.0f, hold.getY() - up * 0.55f * Mth.cos(look) + missing * 11.0f, hold.getZ() + up * 0.5f);
    }

    // Lo ancho que es el libro abierto (píxeles del modelo)
    private static final float BOOK_WIDE = 13.5f;

    // (medidas sacadas de capturas; no son final para poder ajustarlas en vivo con la prueba DevAtlasTest)
    // El brazo casi recto al frente (algo hacia arriba), cuánto sube el libro al mirar abajo, un poco hacia dentro y el codo apenas doblado
    static float BOOK_PITCH = -1.62f;
    static float BOOK_LIFT = 0.35f;
    static float BOOK_YAW = 0.08f;
    static float BOOK_BEND = -0.45f;
    // Los hombros: a los lados (para que las manos lleguen a las dos tapas), algo bajos y adelantados
    static float BOOK_X = 6.0f;
    static float BOOK_Y = 4.2f;
    static float BOOK_Z = -3.5f;
    // De los ojos al libro (píxeles del modelo)
    static float BOOK_DISTANCE = 14.0f;

    // Pegado a una pared el libro se metería en ella. Se encoge todo (manos y libro) HACIA LOS OJOS: en pantalla se ve exactamente igual
    // (el doble de cerca y la mitad de grande), pero ya cabe. k = 1 sin pared
    static Vec3f towardEyes(Vec3f pos, float k) {
        return new Vec3f(pos.getX() * k, -4.0f + (pos.getY() + 4.0f) * k, pos.getZ() * k);
    }

    // Al andar y correr, Minecraft balancea la cámara ("View Bobbing"): lo lejano casi no se nota, pero el libro, tan cerca, subía y bajaba
    // media página. Las manos hacen el mismo recorrido que la cámara (la cuenta de GameRenderer.bobView) y el mapa queda quieto en pantalla
    static Vec3f againstBob(Vec3f pos, net.minecraft.client.player.AbstractClientPlayer player, float tickDelta, float look) {
        if (!net.minecraft.client.Minecraft.getInstance().options.bobView().get()) {
            return pos;
        }
        float walk = -(player.walkDist + (player.walkDist - player.walkDistO) * tickDelta);
        float bob = Mth.lerp(tickDelta, player.oBob, player.bob) * 16.0f / 0.9375f;
        float side = Mth.sin(walk * Mth.PI) * bob * 0.5f;
        float up = Math.abs(Mth.cos(walk * Mth.PI) * bob);
        return new Vec3f(pos.getX() + side, pos.getY() - up * Mth.cos(look), pos.getZ() - up * Mth.sin(look));
    }

    // ---- Sacudida con los IMPACT FRAMES de Combat: al acertar un golpe, las manos tiemblan y retroceden un instante
    private static Field lastHitMs;
    private static Field lastHitLevel;
    private static boolean triedCombat;

    static Vec3f shake(Vec3f value, TransformType type, boolean right, Motion motion) {
        float strength = Config.IMPACT_SHAKE.get().floatValue();
        if (strength <= 0.0f || (type != TransformType.POSITION && type != TransformType.ROTATION)) {
            return value;
        }
        long hit = lastHit();
        if (hit < 0L) {
            return value;
        }
        float elapsed = Util.getMillis() - hit;
        if (elapsed < 0.0f || elapsed > 220.0f) {
            return value;
        }
        float t = elapsed / 220.0f;
        float amp = (1.0f + hitLevel()) * 0.45f * strength * (1.0f - t) * (1.0f - t);
        float n1 = noise(elapsed * 0.09f + (right ? 0.0f : 7.3f));
        float n2 = noise(elapsed * 0.11f + (right ? 3.1f : 11.7f));
        if (type == TransformType.POSITION) {
            // (retroceso hacia la cámara en el primer tercio)
            float recoil = t < 0.35f ? (1.0f - t / 0.35f) * amp * 1.4f : 0.0f;
            return new Vec3f(value.getX() + n1 * amp, value.getY() + n2 * amp, value.getZ() + recoil);
        }
        return new Vec3f(value.getX() + n2 * amp * 0.04f, value.getY() + n1 * amp * 0.04f, value.getZ());
    }

    private static float noise(float x) {
        return Mth.sin(x * 12.9898f) * 0.6f + Mth.sin(x * 4.1f + 1.7f) * 0.4f;
    }

    private static void loadCombat() {
        if (triedCombat) {
            return;
        }
        triedCombat = true;
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfyscombat.client.HitImpactFrame");
            lastHitMs = type.getField("lastHitMs");
            lastHitLevel = type.getField("lastHitLevel");
        } catch (ReflectiveOperationException | LinkageError e) {
            lastHitMs = null;
        }
    }

    private static long lastHit() {
        loadCombat();
        try {
            return lastHitMs == null ? -1L : lastHitMs.getLong(null);
        } catch (IllegalAccessException e) {
            return -1L;
        }
    }

    private static int hitLevel() {
        try {
            return lastHitLevel == null ? 0 : lastHitLevel.getInt(null);
        } catch (IllegalAccessException e) {
            return 0;
        }
    }
}
