package com.comfyghoster.comfyscinematics;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Las cinemáticas del mod: aquí se define qué hace la cámara. Los números son ticks (20 = 1 segundo) y bloques
public final class Cinematics {
    private static final double EYE = 1.62;

    private Cinematics() {
    }

    // ENTRAR AL MUNDO (tipo 1, con franjas, 5,4 s): arranca en un plano bajo y abierto de frente al personaje, se acerca a su
    // cara, da la vuelta por un lado hasta ponerse detrás y por encima del hombro y avanza hasta meterse en su cabeza: termina
    // exactamente donde está la vista normal, así que al acabar no hay ningún salto. Mira siempre al personaje hasta el último
    // tramo, donde la mirada pasa a lo que tiene delante
    // handoff = está Comfy's Camera: la cinemática acaba detrás del personaje (sin lanzarse a la cabeza) y Camera vuela desde ahí,
    // suave, hasta la vista que tenía la última vez (sus ojos o el hombro)
    public static Cinematic joinWorld(Vec3 feet, float yaw, float pitch, boolean handoff) {
        List<Keyframe> keys = new ArrayList<>();
        // (tick, ángulo alrededor del personaje, radio, altura): el ángulo 0 es delante de él y crece hacia su derecha
        double[][] orbit = { { 0, -35, 6.0, 1.4 }, { 24, -8, 3.8, 1.7 }, { 40, 25, 3.0, 1.9 }, { 58, 80, 3.2, 2.1 },
                { 74, 135, 3.4, 2.4 }, { 90, 178, 2.7, 2.3 } };
        for (double[] o : orbit) {
            double a = Math.toRadians(o[1]);
            keys.add(new Keyframe(o[0], Math.cos(a) * o[2], Math.sin(a) * o[2], o[3], 0, 0, 1.55, 0.85));
        }
        if (handoff) {
            return new Cinematic("join_world", keys, true, 10, 0, true, feet, yaw);
        }
        // el lanzamiento final: desde la espalda hasta la cabeza ACELERANDO (arranca despacio y termina muy rápido); la mirada se
        // va hacia delante por el camino, en pasos pequeños para que la curva no exagere el giro, y la vista se abre un poco
        // al final, como un tirón de velocidad
        double far = 40.0;
        double[][] rush = { { 95, -2.45, 2.2, 0.0 }, { 99, -2.0, 2.05, 3.0 }, { 102, -1.35, 1.9, 8.0 }, { 105, -0.55, 1.75, 16.0 },
                { 107, 0.0, EYE, far } };
        for (double[] r : rush) {
            double fov = r[0] >= 105 ? 1.08 : 0.9;
            keys.add(new Keyframe(r[0], r[1], 0, r[2], r[3], 0, EYE - Math.tan(Math.toRadians(pitch)) * r[3], r[3] == 0.0 ? 0.85 : fov));
        }
        keys.set(keys.size() - 1, new Keyframe(107, 0, 0, EYE, far, 0, EYE - Math.tan(Math.toRadians(pitch)) * far, 1.0));        return new Cinematic("join_world", keys, true, 10, 0, true, feet, yaw);
    }

    // ENTRAR AL MUNDO DESPUÉS DE COMFY'S TALES: Tales acaba su entrada con el destello del portal y, en ese corte, la cámara ya es un
    // dron alto y lejos (ya NO empieza en primera persona: se respeta la vista que tenga el jugador) que gira hasta encontrar al
    // personaje, baja rodeándolo inclinándose en las curvas y se pone detrás de él.
    // - Con Comfy's Camera (handoff): acaba ahí y Camera vuela suave hasta la vista que tenía la última vez (sus ojos o el hombro)
    // - Sin ella: se lanza a su cabeza, como siempre, y termina en su vista
    public static Cinematic joinWorldAfterTales(Vec3 feet, float yaw, float pitch, boolean handoff) {
        double far = 40.0;
        double tan = Math.tan(Math.toRadians(Mth.clamp(pitch, -60.0f, 60.0f)));
        List<Keyframe> keys = new ArrayList<>();
        // El dron. (tick, ángulo alrededor del personaje, radio, altura, fov, inclinación); el ángulo 0 es delante de él
        double[][] drone = { { 0, 55, 13.0, 9.0, 1.14, 9 }, { 10, 72, 11.5, 8.0, 1.08, 5 }, { 34, 118, 9.5, 6.2, 1.0, 4 },
                { 58, 158, 6.2, 4.0, 0.94, 2 }, { 76, 178, 2.8, 2.35, 0.88, 0 } };
        for (int i = 0; i < drone.length; i++) {
            double[] d = drone[i];
            double a = Math.toRadians(d[1]);
            double f = Math.cos(a) * d[2];
            double r = Math.sin(a) * d[2];
            if (i == 0) {
                // Al empezar, el dron aún mira a la izquierda del personaje y el giro sigue hasta encontrarlo
                // (mirando hacia el personaje, su "izquierda" en el suelo es (-r, f) / distancia)
                double len = Math.sqrt(f * f + r * r);
                keys.add(new Keyframe(d[0], f, r, d[3], -r / len * 7.0, f / len * 7.0, 1.2, d[4], d[5]));
            } else {
                keys.add(new Keyframe(d[0], f, r, d[3], 0, 0, 1.3 + i * 0.06, d[4], d[5]));
            }
        }
        if (handoff) {
            return new Cinematic("join_world", keys, true, 0, 0, true, feet, yaw);
        }
        // El lanzamiento final a la cabeza (como en la entrada normal)
        double[][] rush = { { 82, -2.45, 2.2, 0.0, 0.88 }, { 86, -2.0, 2.05, 3.0, 0.9 }, { 89, -1.35, 1.9, 8.0, 0.9 },
                { 92, -0.55, 1.75, 16.0, 1.08 } };
        for (double[] r : rush) {
            keys.add(new Keyframe(r[0], r[1], 0, r[2], r[3], 0, EYE - tan * r[3], r[4]));
        }
        keys.add(new Keyframe(94, 0, 0, EYE, far, 0, EYE - tan * far, 1.0));
        return new Cinematic("join_world", keys, true, 0, 0, true, feet, yaw);
    }

    // HORDA (tipo 2, sin franjas, 6 s): la cámara sale de la vista del jugador, pasa por encima de su hombro y se acerca a la
    // horda, mantiene un instante el plano cerrado y vuelve a su vista. Su marco mira hacia el centro de la horda
    public static Cinematic horde(Vec3 feet, Vec3 hordeCenter, float playerYaw, float playerPitch) {
        double dx = hordeCenter.x - feet.x;
        double dz = hordeCenter.z - feet.z;
        // en Minecraft, "adelante" con yaw es (-sen, cos)
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        double distance = Math.max(4.0, Math.sqrt(dx * dx + dz * dz));
        double lookUp = hordeCenter.y - feet.y + 1.1;
        // hacia dónde mira el jugador, en ese marco (para volver a su vista al final)
        double rel = Math.toRadians(playerYaw - yaw);
        double endLookF = Math.cos(rel) * 40.0;
        double endLookR = -Math.sin(rel) * 40.0;
        double endLookUp = EYE - Math.tan(Math.toRadians(playerPitch)) * 40.0;
        List<Keyframe> keys = new ArrayList<>();
        keys.add(new Keyframe(0, 0, 0, EYE, distance, 0, lookUp, 1.0));
        keys.add(new Keyframe(28, -2.3, 1.2, 2.5, distance, 0, lookUp, 0.9));
        keys.add(new Keyframe(72, Math.min(distance * 0.35, 4.0), 1.7, 2.1, distance, 0, lookUp, 0.72));
        keys.add(new Keyframe(98, Math.min(distance * 0.35, 4.0) + 0.6, 1.7, 2.1, distance, 0, lookUp, 0.68));
        keys.add(new Keyframe(124, 0, 0, EYE, endLookF, endLookR, endLookUp, 1.0));
        return new Cinematic("horde", keys, false, 0, 0, true, feet, yaw);
    }

    // MORIR (con franjas, 2,5 s): la cámara sale de los ojos del personaje, se eleva y se aleja mirando su cuerpo caído, y se
    // funde a negro. Después el director reaparece solo (sin la ventana de "Reaparecer / salir al menú")
    public static Cinematic death(Vec3 feet, float yaw, float pitch) {
        double far = 40.0;
        List<Keyframe> keys = new ArrayList<>();
        keys.add(new Keyframe(0, 0, 0, EYE, far, 0, EYE - Math.tan(Math.toRadians(pitch)) * far, 1.0));
        keys.add(new Keyframe(6, -0.2, 0.1, 1.9, 6.0, 0, 1.2, 0.97));
        keys.add(new Keyframe(20, -1.6, 0.9, 2.8, 0, 0, 0.4, 0.92));
        keys.add(new Keyframe(50, -3.2, 1.6, 6.8, 0, 0, 0.2, 0.82));
        return new Cinematic("death", keys, true, 0, 18, true, feet, yaw);
    }

    // REAPARECER (con franjas, 2,2 s, rápida): desde negro, la cámara baja desde lo alto detrás del personaje y se mete en su
    // cabeza acelerando, como la de entrar al mundo. Termina en la vista normal
    public static Cinematic respawn(Vec3 feet, float yaw, float pitch) {
        double far = 40.0;
        List<Keyframe> keys = new ArrayList<>();
        double[][] path = { { 0, -3.2, 7.5, 0.0 }, { 16, -2.8, 5.2, 0.0 }, { 30, -2.4, 3.0, 0.0 }, { 36, -1.6, 2.3, 5.0 },
                { 40, -0.7, 1.9, 14.0 }, { 43, 0.0, EYE, far } };
        for (double[] p : path) {
            double look = p[3];
            keys.add(new Keyframe(p[0], p[1], 0, p[2], look, 0, look == 0.0 ? 1.1 : EYE - Math.tan(Math.toRadians(pitch)) * look,
                    p[0] >= 40 ? 1.06 : 0.88));
        }
        keys.set(keys.size() - 1, new Keyframe(43, 0, 0, EYE, far, 0, EYE - Math.tan(Math.toRadians(pitch)) * far, 1.0));
        return new Cinematic("respawn", keys, true, 12, 0, true, feet, yaw);
    }

    // ---- TELETRANSPORTE (los dirige TeleportFx). Son dos: primero el VELO (la cámara quieta en tus ojos, tapada por la luz, mientras
    // llega el terreno del destino) y después el VUELO
    public static final String TELEPORT_VEIL = "teleport_veil";
    public static final String TELEPORT_FLIGHT = "teleport_flight";
    // Lo más que espera el velo (si el terreno no llega, se acaba igual)
    public static final int TELEPORT_VEIL_TICKS = 160;
    // Cuándo baja la cámara (para que TeleportFx ponga el sonido y las hojas de cada ráfaga): {empieza, termina}
    public static final int[][] TELEPORT_GUSTS = { { 12, 24 }, { 31, 44 } };
    // Cuándo acaba la bajada y empieza el acercamiento final a la cabeza
    public static final int TELEPORT_DESCENT_TICKS = 54;
    // Altura desde la que llega (bloques sobre los pies)
    public static final double TELEPORT_HEIGHT = 50.0;

    public static boolean isTeleport(Cinematic c) {
        return c != null && (c.id().equals(TELEPORT_VEIL) || c.id().equals(TELEPORT_FLIGHT));
    }

    // EL VELO (sin franjas): la cámara se queda en tu vista normal, sin moverse. La luz la pinta TeleportFx encima
    public static Cinematic teleportVeil(Vec3 feet, float yaw, float pitch) {
        double far = 40.0;
        double lookUp = EYE - Math.tan(Math.toRadians(pitch)) * far;
        List<Keyframe> keys = new ArrayList<>();
        keys.add(new Keyframe(0, 0, 0, EYE, far, 0, lookUp, 1.0));
        keys.add(new Keyframe(TELEPORT_VEIL_TICKS, 0, 0, EYE, far, 0, lookUp, 1.0));
        return new Cinematic(TELEPORT_VEIL, keys, false, 0, 0, true, feet, yaw);
    }

    // EL VUELO (con franjas, 3,5 s): el viento te trae desde el cielo. La cámara empieza casi encima de ti a 50 bloques, mirando
    // abajo, y baja en espiral alrededor en dos RÁFAGAS (arranca, cae deprisa y frena; un respiro; otra ráfaga), así que se ve el
    // sitio al que llegas desde lo alto y se va cerrando sobre ti. Acaba por detrás de tu hombro y se mete en tu cabeza como la
    // de entrar al mundo: termina en tu vista normal, sin saltos
    public static Cinematic teleportFlight(Vec3 feet, float yaw, float pitch) {
        List<Keyframe> keys = new ArrayList<>();
        for (int t = 0; t <= TELEPORT_DESCENT_TICKS; t += 2) {
            double[] c = teleportCamera(t);
            keys.add(new Keyframe(t, c[0], c[1], c[2], 0, 0, c[3], c[4]));
        }
        // el acercamiento final: desde la espalda hasta la cabeza, acelerando, y la mirada se va hacia delante
        double far = 40.0;
        double[][] rush = { { 58, -2.6, 0.45, 2.35, 0.0 }, { 61, -2.0, 0.12, 2.12, 3.0 }, { 64, -1.3, 0.0, 1.93, 8.0 },
                { 67, -0.55, 0.0, 1.76, 16.0 }, { 69, 0.0, 0.0, EYE, far } };
        for (double[] r : rush) {
            double lookUp = r[4] == 0.0 ? EYE : EYE - Math.tan(Math.toRadians(pitch)) * r[4];
            keys.add(new Keyframe(r[0], r[1], r[2], r[3], r[4], 0, lookUp, r[0] >= 64 ? 1.06 : 0.9));
        }
        keys.set(keys.size() - 1, new Keyframe(69, 0, 0, EYE, far, 0, EYE - Math.tan(Math.toRadians(pitch)) * far, 1.0));
        return new Cinematic(TELEPORT_FLIGHT, keys, true, 0, 0, true, feet, yaw);
    }

    // Dónde está la cámara del vuelo en el tick t de la bajada: {adelante, derecha, arriba, altura a la que mira, fov}. El ángulo 0
    // es delante de ti y crece hacia tu derecha (160 = casi detrás)
    static double[] teleportCamera(double t) {
        double p = teleportProgress(t);
        double angle = Math.toRadians(-30.0 + 190.0 * p);
        double radius = 4.0 + (3.3 - 4.0) * p + 6.0 * Math.sin(Math.PI * p);
        double height = 2.8 + (TELEPORT_HEIGHT - 2.8) * Math.pow(1.0 - p, 1.6);
        double lookUp = 0.3 + (1.3 - 0.3) * p * p;
        double fov = 0.95 + (0.88 - 0.95) * p;
        return new double[] { Math.cos(angle) * radius, Math.sin(angle) * radius, height, lookUp, fov };
    }

    // Cuánto ha bajado (0 = arriba, 1 = abajo) en el tick t: tramos suaves que arrancan y frenan, como ráfagas de viento
    private static double teleportProgress(double t) {
        // {tick de inicio, tick de fin, progreso al empezar, progreso al acabar}
        double[][] parts = { { 0, 12, 0.0, 0.06 }, { 12, 24, 0.06, 0.45 }, { 24, 31, 0.45, 0.52 }, { 31, 44, 0.52, 0.88 },
                { 44, TELEPORT_DESCENT_TICKS, 0.88, 1.0 } };
        for (double[] part : parts) {
            if (t <= part[1]) {
                double s = Math.max(0.0, (t - part[0]) / (part[1] - part[0]));
                double smooth = s * s * (3.0 - 2.0 * s);
                return part[2] + (part[3] - part[2]) * smooth;
            }
        }
        return 1.0;
    }
}