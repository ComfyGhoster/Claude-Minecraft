package com.comfyghoster.comfyscompanions;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// Compatibilidad con Sable (el motor de física de "sub-niveles" que usa Tree Physics para tumbar los árboles).
// Esta clase NO toca ninguna clase de Sable: solo comprueba si el mod está y reenvía a SableImpl. Así Companions
// funciona igual si Sable no está instalado (SableImpl no llega a cargarse nunca).
public final class SableCompat {
    // Un tronco que ahora forma parte de un sub-nivel: "plotPos" es su posición dentro del sub-nivel (la que entiende
    // el nivel para romperlo) y "world" dónde está de verdad en el mundo ahora mismo
    public record FallenLog(BlockPos plotPos, Vec3 world, UUID subLevel) {
    }

    private static Boolean loaded;
    private static boolean failed;

    private SableCompat() {
    }

    public static boolean isLoaded() {
        if (loaded == null) {
            loaded = ModList.get().isLoaded("sable");
        }
        return loaded && !failed;
    }

    // Los sub-niveles que hay ahora cerca de "center". Se apuntan ANTES de romper el árbol para distinguir después el árbol
    // caído de cualquier otra cosa que ya fuera un sub-nivel (un barco, un mecanismo...), que Asha no debe tocar
    public static Set<UUID> subLevelIds(ServerLevel level, Vec3 center, double radius) {
        if (!isLoaded()) {
            return Set.of();
        }
        try {
            return SableImpl.subLevelIds(level, center, radius);
        } catch (Throwable error) {
            disable(error);
            return Set.of();
        }
    }

    // Los troncos que hay dentro de sub-niveles NUEVOS (no los de "ignore") cerca de "center": el árbol caído
    public static List<FallenLog> findFallenLogs(ServerLevel level, Vec3 center, double radius, Set<UUID> ignore) {
        if (!isLoaded()) {
            return List.of();
        }
        try {
            return SableImpl.findFallenLogs(level, center, radius, ignore);
        } catch (Throwable error) {
            disable(error);
            return List.of();
        }
    }

    // true si ningún sub-nivel nuevo cerca de "center" se sigue moviendo (el árbol ya ha terminado de caer)
    public static boolean isSettled(ServerLevel level, Vec3 center, double radius, Set<UUID> ignore) {
        if (!isLoaded()) {
            return true;
        }
        try {
            return SableImpl.isSettled(level, center, radius, ignore);
        } catch (Throwable error) {
            disable(error);
            return true;
        }
    }

    // Si algo de la API de Sable no es como se esperaba, se apaga la compatibilidad (con aviso) en vez de romper el juego
    private static void disable(Throwable error) {
        failed = true;
        ComfysCompanions.LOGGER.error("La compatibilidad con Sable ha fallado y se desactiva (Asha seguirá talando sin ella)", error);
    }
}
