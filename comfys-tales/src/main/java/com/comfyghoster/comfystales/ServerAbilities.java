package com.comfyghoster.comfystales;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Las habilidades activas en el servidor: quién puede usar cuál, sus recargas y avisar a los clientes (la recarga al
// propio jugador; la animación de lanzarla a todos los que le ven)
public final class ServerAbilities {
    // Lo que hace cada habilidad activa, por su id (el mismo que en Races)
    private static final Map<String, ActiveAbility> ABILITIES = Map.of(ElfRoots.ID, new ElfRoots());
    // Hasta qué tick del juego está en recarga cada habilidad de cada jugador
    private static final Map<UUID, Map<String, Long>> COOLDOWNS = new HashMap<>();

    private ServerAbilities() {
    }

    // El jugador pulsó Ctrl+F con la activa número "index" de su raza elegida
    public static void use(ServerPlayer player, int index) {
        Race race = PlayerRaces.raceOf(player);
        if (race == null || !player.isAlive() || player.isSpectator()) {
            return;
        }
        List<Race.Ability> actives = race.actives();
        if (index < 0 || index >= actives.size()) {
            return;
        }
        String id = actives.get(index).id();
        ActiveAbility ability = ABILITIES.get(id);
        if (ability == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        Map<String, Long> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), key -> new HashMap<>());
        long readyAt = cooldowns.getOrDefault(id, 0L);
        if (now < readyAt) {
            // Aún en recarga (su ordenador se habrá desincronizado): se le recuerda cuánto falta
            PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(index, (int) (readyAt - now), ability.cooldownTicks()));
            return;
        }
        ability.cast(player);
        cooldowns.put(id, now + ability.cooldownTicks());
        PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(index, ability.cooldownTicks(), ability.cooldownTicks()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new RacePayloads.Cast(player.getId(), id));
    }

    // Al volver a entrar, se le recuerda la recarga que le quede (no se borra al salir: así no se la salta saliendo y
    // entrando del mundo)
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Race race = PlayerRaces.raceOf(player);
        Map<String, Long> cooldowns = COOLDOWNS.get(player.getUUID());
        if (race == null || cooldowns == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        List<Race.Ability> actives = race.actives();
        for (int i = 0; i < actives.size(); i++) {
            ActiveAbility ability = ABILITIES.get(actives.get(i).id());
            long readyAt = cooldowns.getOrDefault(actives.get(i).id(), 0L);
            if (ability != null && readyAt > now) {
                PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(i, (int) (readyAt - now), ability.cooldownTicks()));
            }
        }
    }
}
