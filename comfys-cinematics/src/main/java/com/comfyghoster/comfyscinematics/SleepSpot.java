package com.comfyghoster.comfyscinematics;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

// Desde dónde se ve pasar la noche. Siempre mirando más o menos al ESTE (+X): por ahí sale la luna al anochecer y por ahí sale el sol.
// 1. LA CAMA: si duermes al raso y se ve el horizonte, la cámara se queda cerca, contigo dormido en primer plano
// 2. EL PAISAJE: si duermes bajo techo o en una cueva, una toma por fuera, al oeste de tu casa (o del suelo que tienes encima) y por
//    encima del terreno. Se prueban muchos sitios y gana el que mejor enseña el horizonte y la casa. Solo mira el mapa de alturas, y solo
//    donde el terreno está cargado: ni atraviesa bloques ni enseña huecos
// 3. Si nada sirve (un bosque cerradísimo, una sima), por encima de todo lo que hay alrededor, que siempre existe
// from y to = principio y final del recorrido de la cámara; low y high = lo más bajo y lo más alto que mira (como en Minecraft: negativo = hacia arriba)
record SleepSpot(Vec3 from, Vec3 to, float yaw, float low, float high, boolean nearBed) {
    static final float EAST = -90.0f;
    // El sol acaba unos 12 grados por encima del horizonte: lo que tape más que esto, tapa el amanecer
    private static final double MAX_HORIZON = 9.0;
    private static final double LOOK_DISTANCE = 96.0;

    static SleepSpot find(Level level, Vec3 bed) {
        SleepSpot near = besideBed(level, bed);
        return near != null ? near : landscape(level, bed);
    }

    // ---- 1. Junto a la cama
    private static SleepSpot besideBed(Level level, Vec3 bed) {
        if (!level.canSeeSky(BlockPos.containing(bed.add(0.0, 0.6, 0.0)))) {
            return null;
        }
        SleepSpot best = null;
        double bestScore = Double.MAX_VALUE;
        for (double distance : new double[] { 4.6, 5.4, 3.8 }) {
            for (int turn = -40; turn <= 40; turn += 10) {
                for (double up : new double[] { 1.25, 1.7 }) {
                    double a = Math.toRadians(turn);
                    Vec3 from = bed.add(-Math.cos(a) * distance, up, Math.sin(a) * distance);
                    Vec3 to = from.add((bed.x - from.x) * 0.16, 0.2, (bed.z - from.z) * 0.16);
                    if (!clear(level, from, bed.add(0.0, 0.25, 0.0)) || !clear(level, from, to) || !roomy(level, from) || !roomy(level, to)
                            || !level.canSeeSky(BlockPos.containing(from))) {
                        continue;
                    }
                    double horizon = horizon(level, from, 24);
                    if (horizon > MAX_HORIZON) {
                        continue;
                    }
                    double score = Math.max(0.0, horizon) * 1.5 + Math.abs(Math.abs(turn) - 20) * 0.08 + Math.abs(distance - 4.6) + (up - 1.25);
                    if (score < bestScore) {
                        bestScore = score;
                        // (la vista se reparte entre la cama y el este: la cama queda a un lado y el sol al otro)
                        best = new SleepSpot(from, to, EAST - turn * 0.35f, 2.0f, -34.0f, true);
                    }
                }
            }
        }
        return best;
    }

    // ---- 2. El paisaje
    private static SleepSpot landscape(Level level, Vec3 bed) {
        double top = ground(level, bed.x, bed.z);
        SleepSpot best = null;
        double bestScore = Double.MAX_VALUE;
        for (double distance : new double[] { 11.0, 15.0, 20.0, 26.0 }) {
            for (int turn = -50; turn <= 50; turn += 10) {
                double a = Math.toRadians(turn);
                double x = bed.x - Math.cos(a) * distance;
                double z = bed.z + Math.sin(a) * distance;
                double floor = highest(level, x, z, 2);
                double ahead = Math.max(highest(level, x + 1.5, z, 2), highest(level, x + 3.0, z, 2));
                if (floor == Double.MAX_VALUE || ahead == Double.MAX_VALUE) {
                    continue;
                }
                for (double up : new double[] { 2.5, 4.5, 7.0, 10.0, 14.0, 19.0 }) {
                    Vec3 from = new Vec3(x, floor + up, z);
                    if (ahead > from.y - 1.5) {
                        continue;
                    }
                    double horizon = horizon(level, from, 24);
                    if (horizon > MAX_HORIZON) {
                        continue;
                    }
                    // La casa (o el suelo de encima de la cueva), un poco por debajo del centro
                    double down = Math.toDegrees(Math.atan2(from.y - top, distance));
                    double score = Math.max(0.0, horizon) + clutter(level, from) + Math.abs(down - 9.0) * 0.45 + up * 0.25 + Math.abs(turn) * 0.05 + distance * 0.05;
                    if (score < bestScore) {
                        bestScore = score;
                        best = new SleepSpot(from, from.add(3.0, 0.9, 0.0), EAST - turn * 0.3f, -4.0f, -34.0f, false);
                    }
                }
            }
        }
        if (best != null) {
            return best;
        }
        // ---- 3. Por encima de todo
        double y = top;
        for (int dx = -32; dx <= 64; dx += 4) {
            for (int dz = -32; dz <= 32; dz += 4) {
                y = Math.max(y, ground(level, bed.x + dx, bed.z + dz));
            }
        }
        Vec3 from = new Vec3(bed.x - 6.0, y + 6.0, bed.z);
        return new SleepSpot(from, from.add(3.0, 0.9, 0.0), EAST, -3.0f, -34.0f, false);
    }

    // Cuántos grados sube el terreno sobre el horizonte mirando al este, "side" grados a cada lado (negativo = queda por debajo)
    private static double horizon(Level level, Vec3 eye, int side) {
        double highest = -90.0;
        for (int turn = -side; turn <= side; turn += 6) {
            double a = Math.toRadians(turn);
            // (hacia los lados se perdona algo: ahí no sale el sol)
            double pardon = Math.abs(turn) > 12 ? 5.0 : 0.0;
            for (double d = 1.5; d < LOOK_DISTANCE; d += d < 24.0 ? 1.0 : 3.0) {
                double x = eye.x + Math.cos(a) * d;
                double z = eye.z + Math.sin(a) * d;
                if (level.hasChunkAt(BlockPos.containing(x, eye.y, z))) {
                    highest = Math.max(highest, Math.toDegrees(Math.atan2(ground(level, x, z) - eye.y, d)) - pardon);
                }
            }
        }
        return highest;
    }

    // Lo que estorba CERCA, también por los lados: un árbol pegado a la cámara tapa media toma
    private static double clutter(Level level, Vec3 eye) {
        double sum = 0.0;
        for (int turn = -56; turn <= 56; turn += 8) {
            double a = Math.toRadians(turn);
            for (double d = 1.5; d < 14.0; d += 1.5) {
                double x = eye.x + Math.cos(a) * d;
                double z = eye.z + Math.sin(a) * d;
                if (level.hasChunkAt(BlockPos.containing(x, eye.y, z)) && ground(level, x, z) > eye.y - 0.5) {
                    sum += 1.2;
                    break;
                }
            }
        }
        return sum;
    }

    // La altura de lo más alto en ese punto (con hojas y agua)
    private static double ground(Level level, double x, double z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
    }

    // Lo más alto en un cuadrado alrededor (MAX_VALUE = hay terreno sin cargar)
    private static double highest(Level level, double x, double z, int r) {
        double y = -Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (!level.hasChunkAt(BlockPos.containing(x + dx, 0.0, z + dz))) {
                    return Double.MAX_VALUE;
                }
                y = Math.max(y, ground(level, x + dx, z + dz));
            }
        }
        return y;
    }

    private static boolean clear(Level level, Vec3 a, Vec3 b) {
        return level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, CollisionContext.empty()))
                .getType() == HitResult.Type.MISS;
    }

    // Aire de sobra alrededor de la cámara (si no, un bloque al lado se vería cortado)
    private static boolean roomy(Level level, Vec3 at) {
        for (double dx = -0.4; dx <= 0.4; dx += 0.4) {
            for (double dy = -0.4; dy <= 0.4; dy += 0.4) {
                for (double dz = -0.4; dz <= 0.4; dz += 0.4) {
                    if (!level.getBlockState(BlockPos.containing(at.add(dx, dy, dz))).isAir()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
