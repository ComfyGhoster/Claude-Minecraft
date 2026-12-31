package com.comfyghoster.comfystales;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Las habilidades activas en el servidor: quién puede usar cuál, sus recargas y avisar a los clientes (la recarga al
// propio jugador; la animación de lanzarla a todos los que le ven)
public final class ServerAbilities {
    // Lo que hace cada habilidad activa, por su id (el mismo que en Races)
    private static final Map<String, ActiveAbility> ABILITIES = Map.of(ElfRoots.ID, new ElfRoots());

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
        int left = remaining(player, id, ability, now);
        if (left > 0) {
            // Aún en recarga (su ordenador se habrá desincronizado): se le recuerda cuánto falta
            PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(index, left, ability.cooldownTicks()));
            return;
        }
        ability.cast(player);
        Map<String, Long> cooldowns = new HashMap<>(player.getData(ModAttachments.COOLDOWNS));
        cooldowns.put(id, now + ability.cooldownTicks());
        player.setData(ModAttachments.COOLDOWNS, Map.copyOf(cooldowns));
        PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(index, ability.cooldownTicks(), ability.cooldownTicks()));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new RacePayloads.Cast(player.getId(), id));
    }

    // Los ticks de recarga que le quedan. Nunca más que la recarga entera: si el jugador viene de otro mundo (o a este se le ha cambiado el
    // reloj), lo guardado no vale y se ignora
    private static int remaining(ServerPlayer player, String id, ActiveAbility ability, long now) {
        long left = player.getData(ModAttachments.COOLDOWNS).getOrDefault(id, 0L) - now;
        return left > 0 && left <= ability.cooldownTicks() ? (int) left : 0;
    }

    // Al volver a entrar, se le recuerda la recarga que le quede (no se borra al salir: así no se la salta saliendo y
    // entrando del mundo)
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Race race = PlayerRaces.raceOf(player);
        if (race == null) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        List<Race.Ability> actives = race.actives();
        for (int i = 0; i < actives.size(); i++) {
            ActiveAbility ability = ABILITIES.get(actives.get(i).id());
            int left = ability == null ? 0 : remaining(player, actives.get(i).id(), ability, now);
            if (left > 0) {
                PacketDistributor.sendToPlayer(player, new RacePayloads.Cooldown(i, left, ability.cooldownTicks()));
            }
        }
    }
}
