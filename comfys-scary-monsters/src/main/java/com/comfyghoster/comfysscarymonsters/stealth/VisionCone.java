package com.comfyghoster.comfysscarymonsters.stealth;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// El CAMPO DE VISIÓN EN FORMA DE CONO ("V"): lo que un ser tiene delante de los ojos, hasta cierto ángulo a cada lado de hacia donde
// mira (la cabeza, no el cuerpo). Sirve para cualquiera: los monstruos lo usan para verte (Stealth) y el jugador lo podrá usar en
// mecánicas futuras (por ejemplo, animaciones que reaccionan a lo que tiene delante)
public final class VisionCone {
    private VisionCone() {
    }

    // Hacia dónde mira: la cabeza (en los seres vivos la cabeza puede girar distinto que el cuerpo)
    public static Vec3 lookDirection(Entity viewer) {
        float yaw = viewer instanceof LivingEntity living ? living.getYHeadRot() : viewer.getYRot();
        return Vec3.directionFromRotation(viewer.getXRot(), yaw);
    }

    // Ángulo (grados) entre hacia donde mira "viewer" y el punto: 0 = justo delante, 180 = justo detrás
    public static double angleTo(Entity viewer, Vec3 point) {
        Vec3 to = point.subtract(viewer.getEyePosition());
        double length = to.length();
        if (length < 1.0e-4) {
            return 0.0;
        }
        double cos = Mth.clamp(lookDirection(viewer).dot(to) / length, -1.0, 1.0);
        return Math.toDegrees(Math.acos(cos));
    }

    // ¿Está el punto dentro de su cono? halfAngle: la mitad de la apertura de la V (60 = un cono de 120 grados)
    public static boolean contains(Entity viewer, Vec3 point, double halfAngle) {
        return angleTo(viewer, point) <= halfAngle;
    }

    // ¿Tiene a "target" dentro del cono? (se mira a la altura del pecho)
    public static boolean contains(Entity viewer, Entity target, double halfAngle) {
        return contains(viewer, chest(target), halfAngle);
    }

    // El punto de un ser que se mira para saber si se le ve: a algo más de media altura (el pecho)
    public static Vec3 chest(Entity target) {
        return target.position().add(0.0, target.getBbHeight() * 0.6, 0.0);
    }
}
