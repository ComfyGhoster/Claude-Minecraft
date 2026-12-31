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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

    private static RacePayloads.AppearanceSync appearanceSyncOf(ServerPlayer player) {
        return new RacePayloads.AppearanceSync(player.getUUID(), player.getData(ModAttachments.APPEARANCE));
    }

    // Se lo cuenta a él y a todos los que le ven ahora mismo (su raza y cómo es su personaje)
    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, appearanceSyncOf(player));
        applyHeight(player);
        // Y el estilo de combate de su raza, si Comfy's Combat está (el elfo pelea con las piernas)
        CombatCompat.apply(player);
    }

    // Cuando alguien empieza a ver a otro jugador (se acerca, entra al mundo, reaparece...), se le cuenta su raza y su aspecto
    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, syncOf(target));
            PacketDistributor.sendToPlayer(watcher, appearanceSyncOf(target));
        }
    }

    // El tamaño REAL del personaje: un modificador del atributo "scale" de Minecraft (cambia lo que ocupa, lo que alcanza, la altura de
    // los ojos...). Se vuelve a poner al entrar y al reaparecer, por si algo lo quitó
    private static final ResourceLocation HEIGHT_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "character_height");

    private static void applyHeight(ServerPlayer player) {
        AttributeInstance scale = player.getAttribute(Attributes.SCALE);
        if (scale == null) {
            return;
        }
        Appearance appearance = player.getData(ModAttachments.APPEARANCE);
        double amount = appearance.custom() ? appearance.height() - 1.0 : 0.0;
        // Temporal (no se guarda en el mundo): si se quita el mod, el jugador vuelve a su tamaño normal. Se quita antes el que hubiera, porque
        // en los mundos de versiones anteriores se guardaba
        scale.removeModifier(HEIGHT_ID);
        if (Math.abs(amount) >= 1.0E-4) {
            scale.addTransientModifier(new AttributeModifier(HEIGHT_ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    // Llega el personaje creado: solo vale si puede elegir y si la raza existe. Raza y apariencia a la vez
    public static void create(ServerPlayer player, String raceId, Appearance appearance) {
        Race race = Races.byId(raceId);
        if (race == null || !player.getData(ModAttachments.CAN_CHOOSE)) {
            return;
        }
        player.setData(ModAttachments.CAN_CHOOSE, false);
        Appearance clean = appearance.sanitized().withCustom(true);
        // (la mujer, sin barba)
        if (clean.female() && clean.beardStyle() != 0) {
            clean = clean.withBeardStyle(0);
        }
        player.setData(ModAttachments.APPEARANCE, clean);
        ComfysTales.LOGGER.info("{} creó su personaje: {}", player.getGameProfile().getName(), clean);
        setRace(player, race, false);
    }

    // Deja elegir y abre la pantalla en su ordenador
    private static void openScreen(ServerPlayer player) {
        player.setData(ModAttachments.CAN_CHOOSE, true);
        player.setData(ModAttachments.CAN_SET_FACE, true);
        player.setData(ModAttachments.CAN_SET_TATTOOS, true);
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

    // Pone la raza, se lo cuenta a todos y lo celebra con un título y un sonido ("announce" = false desde el creador de personaje: su
    // introducción en pantalla negra ya lo ha contado)
    private static void setRace(ServerPlayer player, Race race) {
        setRace(player, race, true);
    }

    private static void setRace(ServerPlayer player, Race race, boolean announce) {
        player.setData(ModAttachments.RACE, race.id());
        sync(player);
        // Y su voz, si Comfy's Voice está (el elfo tiene voz propia)
        VoiceCompat.onRaceChosen(player, race.id(), player.getData(ModAttachments.APPEARANCE).female());
        // El elfo empieza con su arma: el Bastón élfico
        if (race == Races.ELF) {
            ElfStaff.giveIfMissing(player);
            // (ya no empieza con la capa: el Manto élfico es una prenda más, que se fabrica)
        }
        ComfysTales.LOGGER.info("{} eligió la raza {}", player.getGameProfile().getName(), race.id());
        if (!announce) {
            return;
        }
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
