package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Qué estilo de combate a mano lleva cada jugador (Strike.Style: el normal, a puñetazos, o el ágil, con las piernas). Se decide así:
// 1) si otro mod se lo asigna (Comfy's Tales, según la raza: el elfo es ágil) con CombatApi.setFightingStyle, ese manda
// 2) si no, el que el jugador eligió en su config (fightingStyle, en comfyscombat-client.toml): su ordenador se lo cuenta al servidor al
//    entrar y cada vez que lo cambia (StylePreferencePayload)
// 3) si no, el normal
// Nada se guarda en disco: al entrar se vuelve a mandar todo. El servidor le cuenta a cada jugador el estilo que le toca (StylePayload) y
// su ordenador elige los combos con él. Los demás jugadores no necesitan saberlo: sus golpes llegan ya con el número de combo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Styles {
    // Servidor: el que asignó otro mod y el que eligió el propio jugador
    private static final Map<UUID, Strike.Style> ASSIGNED = new ConcurrentHashMap<>();
    private static final Map<UUID, Strike.Style> CHOSEN = new ConcurrentHashMap<>();
    private static volatile Strike.Style local = Strike.Style.DEFAULT;

    private Styles() {
    }

    // Servidor: el estilo de este jugador
    public static Strike.Style of(Player player) {
        Strike.Style assigned = ASSIGNED.get(player.getUUID());
        return assigned != null ? assigned : CHOSEN.getOrDefault(player.getUUID(), Strike.Style.DEFAULT);
    }

    // Servidor: otro mod le asigna un estilo (CombatApi.setFightingStyle)
    public static void set(ServerPlayer player, Strike.Style style) {
        Strike.Style before = of(player);
        ASSIGNED.put(player.getUUID(), style);
        syncIfChanged(player, before);
    }

    // Servidor: el jugador cuenta qué estilo eligió en su config
    static void choose(ServerPlayer player, Strike.Style style) {
        Strike.Style before = of(player);
        CHOSEN.put(player.getUUID(), style);
        syncIfChanged(player, before);
    }

    private static void syncIfChanged(ServerPlayer player, Strike.Style before) {
        Strike.Style now = of(player);
        if (now != before) {
            PacketDistributor.sendToPlayer(player, new StylePayload(now.ordinal()));
        }
    }

    // Cliente: tu estilo (el que te dijo el servidor)
    public static Strike.Style local() {
        return local;
    }

    // (lo usan el aviso del servidor y las pruebas de desarrollo, también las de Comfy's First Person por reflexión: NO renombrar)
    public static void setLocal(Strike.Style style) {
        local = style;
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ASSIGNED.remove(player.getUUID());
            CHOSEN.remove(player.getUUID());
        }
    }

    // Cliente: al entrar se cuenta al servidor el estilo elegido (y otra vez si se cambia la opción); al salir del mundo se olvida
    @EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
    static final class ClientSide {
        private ClientSide() {
        }

        @SubscribeEvent
        static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
            sendChoice();
        }

        @SubscribeEvent
        static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            local = Strike.Style.DEFAULT;
        }

        // (lo registra ComfysCombatClient en el bus del mod: los cambios de config llegan por ahí)
        static void onConfigReload(ModConfigEvent.Reloading event) {
            if (event.getConfig().getSpec() == Config.CLIENT_SPEC && Minecraft.getInstance().getConnection() != null) {
                sendChoice();
            }
        }

        private static void sendChoice() {
            PacketDistributor.sendToServer(new StylePreferencePayload(Config.FIGHTING_STYLE.get().ordinal()));
        }
    }

}
