package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

// Cómo es el personaje de cada jugador que ve tu ordenador (lo cuenta el servidor: RacePayloads.AppearanceSync). Y, mientras está abierta
// la pantalla de creación, el del maniquí de la vista previa (un jugador "de mentira" con su propio identificador)
@EventBusSubscriber(modid = ComfysTales.MODID, value = Dist.CLIENT)
public final class ClientAppearance {
    private static final Map<UUID, Appearance> KNOWN = new ConcurrentHashMap<>();

    private ClientAppearance() {
    }

    public static void onSync(UUID player, Appearance appearance) {
        KNOWN.put(player, appearance);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(player)) {
            // Tu personaje: si es de mujer, Comfy's Thoughts se queda sin voz (aún no hay voz femenina grabada)
            ThoughtsVoice.set(!(appearance.custom() && appearance.female()));
        }
    }

    // Su apariencia CREADA, o null si no tiene (jugadores de antes de esta pantalla, o aún sin crear: se ven como siempre)
    @Nullable
    public static Appearance of(Player player) {
        Appearance appearance = KNOWN.get(player.getUUID());
        return appearance != null && appearance.custom() ? appearance : null;
    }

    // El maniquí de la pantalla de creación (se quita al cerrarla)
    static void setPreview(UUID id, Appearance appearance) {
        KNOWN.put(id, appearance.withCustom(true));
    }

    static void clearPreview(UUID id) {
        KNOWN.remove(id);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        KNOWN.clear();
        ThoughtsVoice.set(true);
        clearPainted();
    }

    // Suelta todo lo pintado al vuelo para los personajes (al salir, al cerrar la creación y al recargar los recursos)
    public static void clearPainted() {
        NakedSkins.clear();
        CharacterTextures.clear();
        FaceSkins.clear();
    }

    // Comfy's Thoughts, por reflexión (si no está, no pasa nada)
    private static final class ThoughtsVoice {
        private static boolean resolved;
        private static Method setVoiced;

        static void set(boolean voiced) {
            if (!resolved) {
                resolved = true;
                if (ModList.get().isLoaded("comfysthoughts")) {
                    try {
                        setVoiced = Class.forName("com.comfyghoster.comfysthoughts.ThoughtsApi").getMethod("setVoiced", boolean.class);
                    } catch (ReflectiveOperationException | LinkageError e) {
                        setVoiced = null;
                    }
                }
            }
            if (setVoiced != null) {
                try {
                    setVoiced.invoke(null, voiced);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    setVoiced = null;
                }
            }
        }
    }
}
