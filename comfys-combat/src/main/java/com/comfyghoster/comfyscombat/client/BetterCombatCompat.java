package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// Compatibilidad con Better Combat, sin depender de él para funcionar (se le llama "por reflexión": se buscan sus métodos
// por nombre al arrancar; si no está instalado, todo esto simplemente no hace nada).
// Better Combat, al mantener el botón de atacar, encadena golpes solo. Su API trae una marca "ataques desactivados" para
// cada jugador (CombatFlags): mientras se carga el giro se activa y Better Combat deja de atacar; al soltar se quita
public final class BetterCombatCompat {
    // El bit de esa marca que reserva Better Combat para otros mods (CombatFlags.API_DISABLED)
    private static final int API_DISABLED = 2;

    private static Method getFlags;
    private static Method setFlags;
    private static Method swingInProgress;
    private static boolean available;

    static {
        if (ModList.get().isLoaded("bettercombat")) {
            try {
                Class<?> playerApi = Class.forName("net.bettercombat.api.EntityPlayer_BetterCombat");
                getFlags = playerApi.getMethod("getCombatFlags");
                setFlags = playerApi.getMethod("setCombatFlags", byte.class);
                Class<?> clientApi = Class.forName("net.bettercombat.api.MinecraftClient_BetterCombat");
                swingInProgress = clientApi.getMethod("isWeaponSwingInProgress");
                available = true;
            } catch (ReflectiveOperationException | LinkageError e) {
                ComfysCombat.LOGGER.warn("Better Combat is installed but its API could not be found; the spin attack will work without it", e);
            }
        }
    }

    private BetterCombatCompat() {
    }

    // Activa o quita la marca "ataques desactivados" de Better Combat en este jugador
    public static void setAttacksDisabled(Player player, boolean disabled) {
        if (!available) {
            return;
        }
        try {
            byte flags = (byte) getFlags.invoke(player);
            byte updated = (byte) (disabled ? flags | API_DISABLED : flags & ~API_DISABLED);
            if (updated != flags) {
                setFlags.invoke(player, updated);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = false;
            ComfysCombat.LOGGER.warn("Could not talk to Better Combat; the spin attack will keep working without it", e);
        }
    }

    // Al acabar un ataque cargado: Better Combat recupera el control solo si lo que se lleva no pelea con los golpes de este mod (con ellos
    // lo tiene apagado FistInput.updateBetterCombat, y encenderlo aquí hacía que cada clic diera los dos ataques)
    static void restore(net.minecraft.client.player.LocalPlayer player) {
        setAttacksDisabled(player, ComboPicker.currentKind(player) != null);
    }

    // ¿Better Combat está en mitad de un golpe? (se espera a que termine para empezar a cargar)
    public static boolean isSwinging(Minecraft mc) {
        if (!available) {
            return false;
        }
        try {
            return (boolean) swingInProgress.invoke(mc);
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = false;
            ComfysCombat.LOGGER.warn("Could not talk to Better Combat; the spin attack will keep working without it", e);
            return false;
        }
    }
}
