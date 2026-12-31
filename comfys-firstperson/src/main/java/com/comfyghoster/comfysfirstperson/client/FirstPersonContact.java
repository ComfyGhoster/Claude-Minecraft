package com.comfyghoster.comfysfirstperson.client;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// LAS MANOS NO ATRAVIESAN LA PARED (primera persona). Con la cámara pegada a un muro, las manos (y lo que llevan) se meterían dentro.
// Cada tick se lanzan dos rayos cortos desde los ojos, hacia donde se ven la mano derecha y la izquierda, contra las formas de choque reales
// de los bloques. Con la pose final del fotograma anterior (la que dejó FirstPersonLayer) se calcula hasta dónde llega cada mano hacia
// delante; si pasaría de la pared, esa mano se lleva a la superficie: el codo se dobla (cinemática inversa) y la mano queda apoyada en el
// muro, a la vista y un poco más abajo del centro. Entra y sale suave; si no hay pared cerca no hace nada.
// Espacio del modelo en primera persona: píxeles, ojos en (0, -4, 0), +y abajo, -z delante, +x a la izquierda
final class FirstPersonContact {
    private static final double PX = 0.9375 / 16.0;
    private static final double UPPER = 4.0;
    private static final double LOWER = 6.0;
    private static final float EYE = -4.0f;
    // Hasta dónde se echa atrás el hombro con la mano apoyada (píxeles, +z = atrás)
    private static final float SHOULDER_BACK = 1.5f;

    // Pose final del fotograma anterior por brazo (0 derecho, 1 izquierdo): posición, giro y doblez
    private static final float[][] pos = { { -5.0f, 2.0f, 0.0f }, { 5.0f, 2.0f, 0.0f } };
    private static final float[][] rot = new float[2][3];
    private static final float[][] bend = new float[2][2];
    // Distancia a la pared por cada mano (píxeles desde los ojos, a lo largo de la mirada) y peso de la corrección
    private static final float[] wall = { 99.0f, 99.0f };
    private static final float[] weight = new float[2];
    private static final float[] weightO = new float[2];
    private static final boolean[] holding = new boolean[2];

    private FirstPersonContact() {
    }

    static void reset() {
        for (int a = 0; a < 2; a++) {
            wall[a] = 99.0f;
            weight[a] = 0.0f;
            weightO[a] = 0.0f;
        }
    }

    // (para las pruebas: el estado de cada mano en texto)
    static String debug() {
        StringBuilder b = new StringBuilder();
        for (int a = 0; a < 2; a++) {
            b.append(a == 0 ? "der" : "izq").append(String.format(java.util.Locale.ROOT, " peso=%.2f pared=%.1f pos=(%.1f,%.1f,%.1f) giro=(%.2f,%.2f,%.2f) codo=%.2f; ",
                    weight[a], wall[a], pos[a][0], pos[a][1], pos[a][2], rot[a][0], rot[a][1], rot[a][2], bend[a][1]));
        }
        return b.toString();
    }

    // Lo que la otra animación (FoliageSweep) o quien sea puede consultar: ¿esa mano está apoyada en la pared?
    static float weight(boolean right) {
        return weight[right ? 0 : 1];
    }

    static void tick(AbstractClientPlayer player) {
        float look = player.getXRot() * Mth.DEG_TO_RAD;
        Vec3 eye = player.getEyePosition();
        for (int a = 0; a < 2; a++) {
            weightO[a] = weight[a];
            boolean right = a == 0;
            boolean mainRight = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            holding[a] = !(right == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
            // (el rayo de cada mano: algo hacia su lado y algo hacia abajo de la mirada)
            Vec3 dir = Vec3.directionFromRotation(player.getXRot() + 12.0f, player.getYHeadRot() + (right ? 16.0f : -16.0f));
            BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(dir.scale(1.2)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            float d = 99.0f;
            if (hit.getType() == HitResult.Type.BLOCK) {
                // (a lo largo de la mirada, en píxeles del modelo)
                Vec3 view = Vec3.directionFromRotation(player.getXRot(), player.getYHeadRot());
                d = (float) (hit.getLocation().subtract(eye).dot(view) / PX);
            }
            wall[a] = d;
            float want = 0.0f;
            if (d < 40.0f) {
                double reach = handDepth(a, look) + (holding[a] ? 3.0 : 1.0);
                want = reach > d - 1.0 ? 1.0f : 0.0f;
                // (si ya está apoyada, se queda mientras la pared siga cerca de la mano: no tiembla al entrar y salir)
                if (weight[a] > 0.5f && reach > d - 4.0) {
                    want = 1.0f;
                }
            }
            float k = want > weight[a] ? 0.45f : 0.25f;
            weight[a] += (want - weight[a]) * k;
            if (Math.abs(weight[a] - want) < 0.005f) {
                weight[a] = want;
            }
        }
    }

    // Hasta dónde llega la mano hacia delante (píxeles a lo largo de la mirada, desde los ojos) con la pose del fotograma anterior
    private static double handDepth(int a, float look) {
        double b = bend[a][1];
        double[] h = rotate(rot[a][0], rot[a][1], rot[a][2], 0.0, UPPER + LOWER * Math.cos(b), LOWER * Math.sin(b));
        double hx = pos[a][0] + h[0];
        double hy = pos[a][1] + h[1] - EYE;
        double hz = pos[a][2] + h[2];
        // (mirada en el modelo: (0, sin look, -cos look))
        return hy * Math.sin(look) - hz * Math.cos(look) + 0.0 * hx;
    }

    // Se llama con la pose final de cada brazo, justo antes de devolverla
    static Vec3f arm(boolean right, TransformType type, Vec3f out, float tickDelta, float look) {
        if (out == null) {
            return null;
        }
        int a = right ? 0 : 1;
        switch (type) {
            case POSITION -> {
                pos[a][0] = out.getX();
                pos[a][1] = out.getY();
                pos[a][2] = out.getZ();
                // (el hombro se echa un poco atrás DESDE DONDE ESTÁ: así el brazo cabe entre los ojos y la pared y la mano llega de frente.
                // Antes se llevaba a una profundidad fija, 1,5 px por DETRÁS de los ojos: mirando hacia arriba el hombro ya va subido con la
                // mirada casi a la altura de los ojos, y al echarlo hasta ahí el brazo salía pegado a la cámara: mangas enormes junto a la
                // lente y la mano gigante delante)
                float wp = Mth.lerp(tickDelta, weightO[a], weight[a]);
                return wp <= 0.001f ? out : new Vec3f(out.getX(), out.getY(), out.getZ() + SHOULDER_BACK * wp);
            }
            case ROTATION -> {
                rot[a][0] = out.getX();
                rot[a][1] = out.getY();
                rot[a][2] = out.getZ();
            }
            case BEND -> {
                bend[a][0] = out.getX();
                bend[a][1] = out.getY();
            }
            default -> {
                return out;
            }
        }
        float w = Mth.lerp(tickDelta, weightO[a], weight[a]);
        if (w <= 0.001f) {
            return out;
        }
        float[] fix = solve(a, right, look);
        if (fix == null) {
            return out;
        }
        if (type == TransformType.ROTATION) {
            return new Vec3f(Mth.lerp(w, out.getX(), fix[0]), Mth.lerp(w, out.getY(), fix[1]), Mth.lerp(w, out.getZ(), 0.0f));
        }
        return new Vec3f(Mth.lerp(w, out.getX(), 0.0f), Mth.lerp(w, out.getY(), fix[2]), out.getZ());
    }

    // La mano en la pared: delante de los ojos a la distancia del muro (menos media mano), algo abajo y hacia su lado.
    // Si el muro está TAN cerca que la mano quedaría pegada a los ojos (mirando arriba a una rama o un techo justo encima de la cabeza, con la
    // cara contra un tronco...), antes se ponía igual a 3 px de la cámara: un bloque de mano gigante tapando la vista, con el codo doblado al
    // máximo (el antebrazo se veía despegado del brazo). Ahora, por debajo de una distancia cómoda, la mano se aparta hacia ABAJO, fuera de la
    // vista, como se aparta una mano de verdad cuando no cabe entre la cara y la pared
    private static final double COMFORT = 8.0;

    private static float[] solve(int a, boolean right, float look) {
        double want = wall[a] - (holding[a] ? 2.5 : 1.3);
        double d = Math.max(3.0, want);
        // (0 = cabe apoyada, 1 = no cabe: fuera de la vista)
        double tuck = Mth.clamp((COMFORT - want) / 3.0, 0.0, 1.0);
        double s = Math.sin(look);
        double c = Math.cos(look);
        // (delante: (0, s, -c); abajo en la vista: (0, c, s))
        double down = (holding[a] ? 3.0 : 0.8) + tuck * (d * 1.6 + 6.0);
        double tx = (right ? -1.0 : 1.0) * (holding[a] ? 3.0 : 2.2);
        double ty = EYE + s * d + c * down;
        double tz = -c * d + s * down;
        double mx = tx - pos[a][0];
        double my = ty - pos[a][1];
        double mz = tz - (pos[a][2] + SHOULDER_BACK);
        double dist = Math.sqrt(mx * mx + my * my + mz * mz);
        if (dist < 1.0e-3) {
            return null;
        }
        double reach = Math.min(dist, (UPPER + LOWER) * 0.999);
        double cosB = (reach * reach - UPPER * UPPER - LOWER * LOWER) / (2.0 * UPPER * LOWER);
        double b = -Math.acos(Mth.clamp(cosB, -1.0, 1.0));
        double wy = UPPER + LOWER * Math.cos(b);
        double wz = LOWER * Math.sin(b);
        double horiz = Math.sqrt(mx * mx + mz * mz);
        double ry = Math.atan2(-mx, -mz);
        double rx = Math.atan2(-horiz, my) - Math.atan2(wz, wy);
        return new float[] { (float) rx, (float) ry, (float) b };
    }

    // El giro de una pieza (Minecraft gira Z·Y·X) aplicado a un vector
    private static double[] rotate(double rx, double ry, double rz, double x, double y, double z) {
        double c = Math.cos(rx);
        double s = Math.sin(rx);
        double y1 = y * c - z * s;
        double z1 = y * s + z * c;
        c = Math.cos(ry);
        s = Math.sin(ry);
        double x2 = x * c + z1 * s;
        double z2 = -x * s + z1 * c;
        c = Math.cos(rz);
        s = Math.sin(rz);
        return new double[] { x2 * c - y1 * s, x2 * s + y1 * c, z2 };
    }
}
