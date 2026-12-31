package com.comfyghoster.comfysatmosphere.clouds;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

// LOS COMANDOS DE LOS EVENTOS DE NUBES (del CLIENTE: el efecto es solo visual y cada jugador ve su cielo, así que no hace falta el
// servidor ni permisos de operador; funcionan también en los servidores sin el mod):
//   /atmosphere clouds event <clear_circle|clear_sky|clear_path> [segundos]   empieza uno (4 minutos si no se dice)
//   /atmosphere clouds event stop                                              lo termina (se va suave)
//   /atmosphere clouds event status                                            cuál hay, su fuerza y lo que le queda
public final class CloudEventCommands {
    private static final int DEFAULT_SECONDS = 240;

    private CloudEventCommands() {
    }

    public static void register(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> ev = Commands.literal("event");
        for (CloudEvents.Type t : CloudEvents.Type.values()) {
            ev.then(Commands.literal(t.id)
                    .executes(c -> start(c.getSource(), t, DEFAULT_SECONDS))
                    .then(Commands.argument("seconds", IntegerArgumentType.integer(70, 7200))
                            .executes(c -> start(c.getSource(), t, IntegerArgumentType.getInteger(c, "seconds")))));
        }
        ev.then(Commands.literal("stop").executes(c -> stop(c.getSource())));
        ev.then(Commands.literal("status").executes(c -> status(c.getSource())));
        event.getDispatcher().register(Commands.literal("atmosphere").then(Commands.literal("clouds").then(ev)));
    }

    private static Component name(CloudEvents.Type t) {
        return Component.translatable("comfysatmosphere.cloudevent." + t.id);
    }

    private static int start(CommandSourceStack source, CloudEvents.Type t, int seconds) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            return 0;
        }
        CloudEvents.start(level, t, mc.player.getX(), mc.player.getZ(), seconds, false);
        source.sendSuccess(() -> Component.translatable("comfysatmosphere.cloudevent.started", name(t), seconds), false);
        if (!Clouds.replacesVanilla()) {
            source.sendSuccess(() -> Component.translatable("comfysatmosphere.cloudevent.vanilla"), false);
        }
        return 1;
    }

    private static int stop(CommandSourceStack source) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !CloudEvents.stop(level)) {
            source.sendFailure(Component.translatable("comfysatmosphere.cloudevent.none"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("comfysatmosphere.cloudevent.stopped"), false);
        return 1;
    }

    private static int status(CommandSourceStack source) {
        ClientLevel level = Minecraft.getInstance().level;
        CloudEvents.Type t = CloudEvents.active();
        if (level == null || t == null) {
            source.sendSuccess(() -> Component.translatable("comfysatmosphere.cloudevent.none"), false);
            return 0;
        }
        CloudEvents.frame(level, 1.0f);
        int percent = Math.round(CloudEvents.strength() * 100.0f);
        int left = CloudEvents.secondsLeft(level);
        Component how = Component.translatable(CloudEvents.isRandom() ? "comfysatmosphere.cloudevent.random" : "comfysatmosphere.cloudevent.command");
        source.sendSuccess(() -> Component.translatable("comfysatmosphere.cloudevent.status", name(t), percent, left, how), false);
        return 1;
    }
}
