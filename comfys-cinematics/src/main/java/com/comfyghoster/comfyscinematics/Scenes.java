package com.comfyghoster.comfyscinematics;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LA MISMA ESCENA SEGÚN CÓMO JUEGAS. En PRIMERA persona la vives desde tus ojos: los párpados se abren y se cierran, te miras las manos, caes y te
// levantas (las de aquí terminadas en Eyes). En TERCERA, la cámara sale de donde la tenías y vuelve ahí, y tu personaje actúa (ActorPose).
// Lo que no cambia con la vista sigue en Cinematics
final class Scenes {
    private static final double EYE = 1.62;
    // Cuánto sube la cámara al levantarse del golpe de la caída (tick, altura, inclinación de la vista, de lado)
    private static final double[][] RISE = { { 0, 0.24, 12, 62 }, { 9, 0.55, 58, 22 }, { 18, 0.95, 44, -8 }, { 26, 1.42, 18, 4 }, { FallPose.GET_UP_TICKS, EYE, 0, 0 } };

    private Scenes() {
    }

    // Una clave vista desde los ojos: dónde están y hacia dónde miran (grados: a la derecha y hacia abajo)
    private static Keyframe eye(double tick, double forward, double right, double up, double yaw, double pitch, double fov, double roll) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        double reach = 10.0;
        return new Keyframe(tick, forward, right, up, forward + Math.cos(p) * Math.cos(y) * reach, right + Math.cos(p) * Math.sin(y) * reach,
                up - Math.sin(p) * reach, fov, roll);
    }

    // ENTRAR AL MUNDO (4,6 s): abres los ojos, te miras las manos, levantas la vista y miras alrededor. Acaba en tu vista de verdad
    static Cinematic joinEyes(Vec3 feet, float yaw, float pitch) {
        List<Keyframe> keys = new ArrayList<>();
        keys.add(eye(0, 0.0, 0.0, EYE - 0.05, 2, 40, 0.94, 3));
        keys.add(eye(20, 0.02, 0.0, EYE - 0.05, -2, 38, 0.92, 1));
        keys.add(eye(36, 0.02, 0.01, EYE - 0.04, 3, 36, 0.92, -1));
        keys.add(eye(50, 0.0, 0.0, EYE + 0.02, -6, 0, 0.98, 0));
        keys.add(eye(62, 0.0, -0.02, EYE, -34, -5, 1.0, -2));
        keys.add(eye(78, 0.0, 0.02, EYE, 26, -3, 1.0, 2));
        keys.add(eye(92, 0.0, 0.0, EYE, 0, pitch, 1.0, 0));
        return new Cinematic("join_world", keys, true, 0, 0, true, feet, yaw, true);
    }

    // MORIR (2,5 s): el golpe te echa atrás, las rodillas ceden y caes de lado; los párpados pesan y se cierran
    static Cinematic deathEyes(Vec3 feet, float yaw, float pitch) {
        List<Keyframe> keys = new ArrayList<>();
        keys.add(eye(0, 0.0, 0.0, EYE, 0, pitch, 1.0, 0));
        keys.add(eye(4, -0.12, 0.0, EYE + 0.02, 3, -14, 1.03, -4));
        keys.add(eye(11, 0.02, 0.06, 1.05, 6, 22, 1.0, 10));
        keys.add(eye(18, 0.16, 0.3, 0.3, 14, 8, 0.96, 72));
        keys.add(eye(21, 0.16, 0.32, 0.36, 15, 5, 0.96, 66));
        keys.add(eye(25, 0.17, 0.33, 0.27, 16, 7, 0.95, 78));
        keys.add(eye(50, 0.17, 0.33, 0.26, 20, 4, 0.9, 81));
        return new Cinematic("death", keys, true, 0, 5, true, feet, yaw, true);
    }

    // En tercera: la cámara sale de donde la tenías, rodea despacio a tu personaje mientras cae y se eleva
    static Cinematic deathOutside(Vec3 feet, float yaw, HordeShot.View from) {
        double[] start = local(feet, yaw, from.pos());
        double angle = Math.atan2(start[1], start[0]);
        List<Keyframe> keys = new ArrayList<>();
        keys.add(lookingFrom(0, feet, yaw, from));
        double[][] path = { { 9, 0.18, 2.9, 1.5, 0.9, 0.95 }, { 24, 0.55, 2.7, 0.9, 0.35, 0.86 }, { 50, 1.1, 3.6, 6.4, 0.2, 0.84 } };
        for (double[] p : path) {
            double a = angle + p[1];
            keys.add(new Keyframe(p[0], Math.cos(a) * p[2], Math.sin(a) * p[2], p[3], 0, 0, p[4], p[5]));
        }
        return new Cinematic("death", keys, true, 0, 18, true, feet, yaw);
    }

    // REAPARECER (2,8 s): despiertas tumbado mirando al cielo, te incorporas, te miras las manos y te pones en pie
    static Cinematic respawnEyes(Vec3 feet, float yaw, float pitch) {
        List<Keyframe> keys = new ArrayList<>();
        keys.add(eye(0, -0.35, 0.0, 0.38, 8, -72, 0.92, 14));
        keys.add(eye(20, -0.33, 0.0, 0.42, -4, -66, 0.94, 6));
        keys.add(eye(30, -0.1, 0.05, 0.9, 4, -4, 1.0, -7));
        keys.add(eye(40, 0.02, 0.0, 1.42, -3, 36, 0.96, 3));
        keys.add(eye(47, 0.0, 0.0, 1.56, 0, 30, 0.98, 0));
        keys.add(eye(56, 0.0, 0.0, EYE, 0, pitch, 1.0, 0));
        return new Cinematic("respawn", keys, true, 0, 0, true, feet, yaw, true);
    }

    // En tercera (2,5 s): baja girando hasta tu espalda mientras te levantas, y acaba donde queda la cámara
    static Cinematic respawnOutside(Vec3 feet, float yaw, float pitch, boolean handoff) {
        List<Keyframe> keys = new ArrayList<>();
        double[][] path = { { 0, 48, 2.9, 0.7, 0.75, 0.84 }, { 16, 78, 2.9, 0.95, 0.8, 0.86 }, { 32, 132, 3.1, 1.7, 1.15, 0.92 }, { 46, 176, 2.8, 2.2, 1.4, 0.98 } };
        for (double[] p : path) {
            double a = Math.toRadians(p[1]);
            keys.add(new Keyframe(p[0], Math.cos(a) * p[2], Math.sin(a) * p[2], p[3], 0, 0, p[4], p[5]));
        }
        behind(keys, 52, pitch, handoff);
        return new Cinematic("respawn", keys, true, 12, 0, true, feet, yaw);
    }

    // El final de las de tercera persona. Con Comfy's Camera se quedan detrás del personaje y ella vuela hasta el hombro (no hace falta nada más);
    // sin ella, acaban justo en la cámara de detrás de Minecraft (4 bloques), para que no haya salto
    static void behind(List<Keyframe> keys, double tick, float pitch, boolean handoff) {
        if (handoff) {
            return;
        }
        double p = Math.toRadians(pitch);
        keys.add(new Keyframe(tick, -Math.cos(p) * 4.0, 0, EYE + Math.sin(p) * 4.0, Math.cos(p) * 12.0, 0, EYE - Math.sin(p) * 12.0, 1.0));
    }

    // EL TELETRANSPORTE en tercera: el velo, quieto en la vista que tenías; y el vuelo, que acaba a tu espalda en vez de meterse en tu cabeza
    static Cinematic teleportVeilOutside(Vec3 feet, float yaw, float pitch, HordeShot.View from) {
        List<Keyframe> keys = new ArrayList<>();
        if (from != null) {
            keys.add(lookingFrom(0, feet, yaw, from));
        } else {
            behind(keys, 0, pitch, false);
        }
        Keyframe k = keys.get(0);
        keys.add(new Keyframe(Cinematics.TELEPORT_VEIL_TICKS, k.forward(), k.right(), k.up(), k.lookForward(), k.lookRight(), k.lookUp(), k.fov()));
        return new Cinematic(Cinematics.TELEPORT_VEIL, keys, false, 0, 0, true, feet, yaw);
    }

    static Cinematic teleportFlightOutside(Vec3 feet, float yaw, float pitch, boolean handoff) {
        List<Keyframe> keys = new ArrayList<>();
        for (int t = 0; t <= Cinematics.TELEPORT_DESCENT_TICKS; t += 2) {
            double[] c = Cinematics.teleportCamera(t);
            keys.add(new Keyframe(t, c[0], c[1], c[2], 0, 0, c[3], c[4]));
        }
        keys.add(new Keyframe(62, -2.9, 0.3, 2.35, 0, 0, 1.45, 0.94));
        keys.add(new Keyframe(66, -2.9, 0.0, 2.3, 0, 0, 1.5, 0.97));
        behind(keys, 72, pitch, handoff);
        return new Cinematic(Cinematics.TELEPORT_FLIGHT, keys, true, 0, 0, true, feet, yaw);
    }

    // ---- LA CAÍDA DEL CIELO desde los ojos. {adelante, derecha, arriba (sobre los pies), giro, inclinación, fov, de lado}

    // Cayendo: sales dando una vuelta sobre ti, miras el suelo que se acerca y, a ratos, el horizonte. lean = hacia dónde te mueves (-1 a 1)
    static double[] falling(double t, double lean, double speed) {
        double in = HordeShot.smooth(t / 26.0);
        double glance = Math.max(0.0, Math.sin((t - 30.0) * 0.055));
        double shake = 0.5 + 1.3 * speed;
        return new double[] { 0.0, 0.0, EYE, Math.sin(t * 0.045) * 10.0 + Math.sin(t * 1.9) * 0.35 * shake,
                Mth.lerp(in, -40.0, 62.0 - 40.0 * glance * glance) + Math.sin(t * 2.3) * 0.4 * shake, Mth.lerp(in, 1.0, 1.12 + 0.05 * speed),
                Mth.lerp(in, -360.0, 0.0) + lean * 14.0 + Math.sin(t * 0.07) * 5.0 };
    }

    // En el suelo: la cara contra la hierba, de lado, respirando
    static double[] lying(double t) {
        double bounce = Math.exp(-t * 0.35) * Math.abs(Math.cos(t * 0.6)) * 0.35;
        return new double[] { 0.25, 0.0, 0.24 + bounce + Math.sin(t * 0.14) * 0.01, 10.0, 12.0 - bounce * 30.0, 0.94, 62.0 + Math.sin(t * 0.14) * 1.5 };
    }

    // Levantándose, hasta la vista de verdad (pitch)
    static double[] rising(double t, float pitch) {
        int i = 0;
        while (i < RISE.length - 2 && t > RISE[i + 1][0]) {
            i++;
        }
        double[] a = RISE[i];
        double[] b = RISE[i + 1];
        double s = HordeShot.smooth((t - a[0]) / (b[0] - a[0]));
        double end = HordeShot.smooth(t / FallPose.GET_UP_TICKS);
        return new double[] { Mth.lerp(end, 0.25, 0.0), 0.0, Mth.lerp(s, a[1], b[1]), Mth.lerp(end, 10.0, 0.0), Mth.lerp(s, a[2], b[2]) + pitch * end,
                Mth.lerp(end, 0.94, 1.0), Mth.lerp(s, a[3], b[3]) };
    }

    // ---- LOS PÁRPADOS: cuánto están cerrados (0 = abiertos, 1 = del todo) en el tick t

    private static final double[][] JOIN_LIDS = { { 0, 1 }, { 4, 1 }, { 11, 0.62 }, { 15, 0.95 }, { 21, 0.3 }, { 25, 0.42 }, { 30, 0 }, { 55, 0 }, { 57, 1 }, { 60, 0 } };
    private static final double[][] RESPAWN_LIDS = { { 0, 1 }, { 5, 1 }, { 11, 0.55 }, { 15, 1 }, { 21, 0.2 }, { 25, 0 }, { 35, 0 }, { 37, 1 }, { 40, 0 } };
    private static final double[][] DEATH_LIDS = { { 0, 0 }, { 3, 0.35 }, { 6, 0 }, { 24, 0.1 }, { 30, 0.72 }, { 34, 0.4 }, { 40, 0.8 }, { 43, 0.66 }, { 48, 1 }, { 50, 1 } };
    private static final double[][] LYING_LIDS = { { 0, 1 }, { 12, 1 }, { 19, 0.6 }, { 24, 1 }, { 32, 0.35 }, { 37, 0.55 }, { 44, 0.1 }, { 46, 0 } };

    static double lids(Cinematic c, double t) {
        if (!c.eyes()) {
            return 0.0;
        }
        return switch (c.id()) {
            case "join_world" -> along(JOIN_LIDS, t);
            case "respawn" -> along(RESPAWN_LIDS, t);
            case "death" -> along(DEATH_LIDS, t);
            default -> 0.0;
        };
    }

    static double lyingLids(double t) {
        return along(LYING_LIDS, t);
    }

    private static double along(double[][] keys, double t) {
        for (int i = 1; i < keys.length; i++) {
            if (t < keys[i][0]) {
                return Mth.lerp(HordeShot.smooth((t - keys[i - 1][0]) / (keys[i][0] - keys[i - 1][0])), keys[i - 1][1], keys[i][1]);
            }
        }
        return keys[keys.length - 1][1];
    }

    // Lo que hace tu personaje en cada una (null = nada)
    static ActorPose.Act act(Cinematic c) {
        return switch (c.id()) {
            case "join_world" -> c.eyes() ? ActorPose.Act.JOIN_EYES : ActorPose.Act.JOIN;
            case "respawn" -> c.eyes() ? ActorPose.Act.RESPAWN_EYES : ActorPose.Act.RESPAWN;
            case Cinematics.TELEPORT_FLIGHT -> ActorPose.Act.ARRIVE;
            default -> null;
        };
    }

    // ---- Del mundo al marco de la cinemática: {adelante, derecha, arriba}
    private static double[] local(Vec3 feet, float yaw, Vec3 at) {
        double y = yaw * Mth.DEG_TO_RAD;
        double dx = at.x - feet.x;
        double dz = at.z - feet.z;
        return new double[] { -Math.sin(y) * dx + Math.cos(y) * dz, -Math.cos(y) * dx - Math.sin(y) * dz, at.y - feet.y };
    }

    private static Keyframe lookingFrom(double tick, Vec3 feet, float yaw, HordeShot.View view) {
        double[] p = local(feet, yaw, view.pos());
        double[] l = local(feet, yaw, view.pos().add(Vec3.directionFromRotation(view.pitch(), view.yaw()).scale(5.0)));
        return new Keyframe(tick, p[0], p[1], p[2], l[0], l[1], l[2], view.fov());
    }
}
