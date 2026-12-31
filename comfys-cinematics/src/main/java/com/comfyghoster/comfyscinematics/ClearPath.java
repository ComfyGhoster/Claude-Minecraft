package com.comfyghoster.comfyscinematics;

import java.util.Arrays;
import java.util.function.DoubleFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Que la cámara no se meta en los bloques (al entrar al mundo dentro de una casa, en una cueva o junto a una montaña se veía el terreno por
// dentro). Antes de empezar se recorre el camino entero y se mira, en cada tick, hasta dónde puede alejarse la cámara de la cabeza del personaje
// sin cruzar un bloque opaco. Con eso sale una parte (1 = el camino tal cual, 0,5 = a la mitad de distancia) que cambia SUAVE: primero
// el mínimo de los ticks de alrededor y luego la media, que nunca supera lo que de verdad cabe. En campo abierto es siempre 1
final class ClearPath {
    // Ticks a cada lado con los que se suaviza
    private static final int SMOOTH = 8;
    private static final double STEP = 0.2;
    // Aire que se deja entre la cámara y el bloque
    private static final double GAP = 0.45;
    private final double[] part;

    ClearPath(Level level, Vec3 head, double lengthTicks, DoubleFunction<Vec3> path) {
        int n = (int) Math.ceil(lengthTicks) + 1;
        double[] free = new double[n];
        for (int i = 0; i < n; i++) {
            free[i] = free(level, head, path.apply(Math.min(i, lengthTicks)));
        }
        double[] low = new double[n];
        for (int i = 0; i < n; i++) {
            low[i] = Arrays.stream(free, Math.max(0, i - SMOOTH), Math.min(n, i + SMOOTH + 1)).min().orElse(1.0);
        }
        part = new double[n];
        for (int i = 0; i < n; i++) {
            part[i] = Arrays.stream(low, Math.max(0, i - SMOOTH), Math.min(n, i + SMOOTH + 1)).average().orElse(1.0);
        }
    }

    // Qué parte del trecho de la cabeza a la cámara está libre
    private static double free(Level level, Vec3 head, Vec3 camera) {
        Vec3 way = camera.subtract(head);
        double length = way.length();
        // (con la cabeza dentro de un bloque no hay nada que calcular)
        if (length < STEP || solid(level, head)) {
            return 1.0;
        }
        for (double d = STEP; d < length + GAP; d += STEP) {
            if (solid(level, head.add(way.scale(d / length)))) {
                return Mth.clamp((d - GAP) / length, 0.0, 1.0);
            }
        }
        return 1.0;
    }

    private static boolean solid(Level level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return level.getBlockState(pos).isSolidRender(level, pos);
    }

    double at(double t) {
        double c = Mth.clamp(t, 0.0, part.length - 1.0);
        int i = Math.min((int) c, part.length - 2);
        return i < 0 ? part[0] : Mth.lerp(c - i, part[i], part[i + 1]);
    }
}
