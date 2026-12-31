package com.comfyghoster.comfysatmosphere.post;

import java.util.Arrays;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// EL ENFOQUE AUTOMÁTICO del desenfoque de profundidad (como un ojo o una cámara con autofocus):
//  - Se lanzan 5 rayos desde la cámara (el centro de la mira y 4 alrededor, muy cerca) contra los BLOQUES y las CRIATURAS. La distancia
//    de enfoque es la MEDIANA de los 5 (un borde o una hoja suelta no hacen saltar el enfoque). Si un rayo no choca con nada (cielo,
//    horizonte), cuenta como el INFINITO: mirando lejos, nada lejano se emborrona.
//  - Se guarda como "dioptrías" (1 / distancia): así el infinito es 0 y el paso de cerca a lejos es suave, como el cristalino del ojo.
//  - Se adapta poco a poco: hacia cerca suave (~0,3 s); al DEJAR de mirar algo cercano, rápido (el borroso se quita en ~0,15 s).
//  - En tercera persona los rayos salen de la cámara y no chocan con el propio jugador: se enfoca lo que hay en la mira (no siempre a él)
public final class AutoFocus {
    private static final int RAYS = 5;
    // (las 4 desviaciones alrededor del centro, en radianes: algo más de 1 grado)
    private static final double SPREAD = 0.02;
    // Más allá de esto (o sin choque) = infinito
    private static final double MAX_ENTITY = 96.0;

    private static float diopters;
    private static boolean started;
    private static long lastNanos;
    private static float lastTarget;

    private AutoFocus() {
    }

    public static void reset() {
        started = false;
    }

    // La distancia de enfoque actual en dioptrías (1 / bloques; 0 = infinito). Se actualiza en cada fotograma
    public static float update(Minecraft mc) {
        float target = measure(mc);
        lastTarget = target;
        long now = System.nanoTime();
        float dt = started ? Math.min(0.25f, (now - lastNanos) / 1.0e9f) : 10.0f;
        lastNanos = now;
        started = true;
        float speed = Config.DEPTH_OF_FIELD_ADAPT.get().floatValue();
        // Hacia cerca (más dioptrías) suave; hacia lejos (soltar el enfoque cercano) muy rápido, para que el fondo no se quede borroso
        float tau = (target > diopters ? 0.12f : 0.05f) / Math.max(0.05f, speed);
        float k = 1.0f - (float) Math.exp(-dt / tau);
        diopters += (target - diopters) * k;
        return diopters;
    }

    public static String debug() {
        return String.format("foco=%.2f m (objetivo %.2f m)", diopters > 1.0e-4f ? 1.0f / diopters : Float.POSITIVE_INFINITY,
                lastTarget > 1.0e-4f ? 1.0f / lastTarget : Float.POSITIVE_INFINITY);
    }

    // Las dioptrías a las que apunta la mira ahora (la mediana de los 5 rayos)
    private static float measure(Minecraft mc) {
        if (mc.level == null) {
            return 0.0f;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 from = camera.getPosition();
        Vec3 look = new Vec3(camera.getLookVector());
        Vec3 up = new Vec3(camera.getUpVector());
        Vec3 left = new Vec3(camera.getLeftVector());
        double range = Math.max(32.0, mc.options.getEffectiveRenderDistance() * 16.0);
        Entity self = mc.getCameraEntity();
        float[] values = new float[RAYS];
        Vec3[] dirs = { look, look.add(up.scale(SPREAD)), look.subtract(up.scale(SPREAD)), look.add(left.scale(SPREAD)),
                look.subtract(left.scale(SPREAD)) };
        for (int i = 0; i < RAYS; i++) {
            Vec3 dir = dirs[i].normalize();
            double dist = cast(mc, self, from, dir, range);
            values[i] = dist <= 0.0 ? 0.0f : (float) (1.0 / Math.max(0.2, dist));
        }
        Arrays.sort(values);
        return values[RAYS / 2];
    }

    // Distancia hasta lo primero que toca el rayo (bloque o criatura); -1 si nada
    private static double cast(Minecraft mc, Entity self, Vec3 from, Vec3 dir, double range) {
        Vec3 to = from.add(dir.scale(range));
        ClipContext context = self != null ? new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, self)
                : new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty());
        BlockHitResult block = mc.level.clip(context);
        double best = block.getType() == HitResult.Type.BLOCK ? block.getLocation().distanceTo(from) : -1.0;
        // Criaturas (solo cerca: es lo que se mira a corta distancia)
        double entityRange = best > 0.0 ? Math.min(best, MAX_ENTITY) : MAX_ENTITY;
        Vec3 entityTo = from.add(dir.scale(entityRange));
        AABB box = new AABB(from, entityTo).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.level, self, from, entityTo, box,
                e -> e != self && !e.isSpectator() && e.isPickable() && !(self != null && e.isPassengerOfSameVehicle(self)), 0.0f);
        if (hit != null) {
            double d = hit.getLocation().distanceTo(from);
            if (best < 0.0 || d < best) {
                best = d;
            }
        }
        return best;
    }
}
