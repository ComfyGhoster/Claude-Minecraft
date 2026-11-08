package com.comfyghoster.comfystales;

import java.util.Collection;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La parte del servidor: guardar la raza, avisar al cliente y el comando /raza
public final class ServerRaces {
    private ServerRaces() {
    }

    public static String raceOf(ServerPlayer player) {
        return player.getData(ModAttachments.RACE);
    }

    private static RacePayloads.Sync syncOf(ServerPlayer player) {
        return new RacePayloads.Sync(player.getUUID(), raceOf(player));
    }

    // Se lo cuenta a él y a todos los que le ven ahora mismo
    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
        // Y el estilo de combate de su raza, si Comfy's Combat está (el elfo pelea con las piernas)
        CombatCompat.apply(player);
    }

    // Cuando alguien empieza a ver a otro jugador (se acerca, entra al mundo, reaparece...), se le cuenta su raza
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, syncOf(target));
        }
    }

    // Deja elegir y abre la pantalla en su ordenador
    private static void openScreen(ServerPlayer player) {
        player.setData(ModAttachments.CAN_CHOOSE, true);
        PacketDistributor.sendToPlayer(player, new RacePayloads.OpenScreen(raceOf(player).isEmpty()));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
            // Primera vez en este mundo: elige raza (si cierra la pantalla, se le vuelve a preguntar al volver a entrar)
            if (raceOf(player).isEmpty()) {
                openScreen(player);
            }
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    // El cliente pide una raza: solo vale si puede elegir y si la raza existe
    public static void choose(ServerPlayer player, String raceId) {
        Race race = Races.byId(raceId);
        if (race == null || !player.getData(ModAttachments.CAN_CHOOSE)) {
            return;
        }
        player.setData(ModAttachments.CAN_CHOOSE, false);
        setRace(player, race);
    }

    // Pone la raza, se lo cuenta a todos y lo celebra con un título y un sonido
    private static void setRace(ServerPlayer player, Race race) {
        player.setData(ModAttachments.RACE, race.id());
        sync(player);
        // Y su voz, si Comfy's Voice está (el elfo tiene voz propia)
        VoiceCompat.onRaceChosen(player, race.id());
        ComfysTales.LOGGER.info("{} eligió la raza {}", player.getGameProfile().getName(), race.id());
        // Un título en pantalla y un sonido mágico
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(
                Component.translatable(race.nameKey()).withStyle(ChatFormatting.GREEN)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(
                Component.translatable("screen.comfystales.chosen_subtitle").withStyle(ChatFormatting.GRAY)));
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.2f);
    }

    // /raza -> abre la pantalla de elección (si aún no tienes raza, en creativo o siendo administrador). Todo se elige en
    // la pantalla (también "Humano", la raza sin dones)
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("raza").executes(context -> open(context.getSource())));
    }

    private static int open(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        boolean mayChange = source.hasPermission(2) || player.isCreative();
        if (!raceOf(player).isEmpty() && !mayChange) {
            source.sendFailure(Component.translatable("command.comfystales.already"));
            return 0;
        }
        openScreen(player);
        return 1;
    }
}
