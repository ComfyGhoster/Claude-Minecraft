package com.comfyghoster.comfysvoice;

import java.util.Collection;
import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

// Comandos:
//   /voice select <male|female|none>             -> cambia tu propia voz (cualquier jugador)
//   /voice select <male|female|none> <jugadores> -> cambia la voz de otros (solo operadores)
//   /voice get                                   -> muestra tu voz actual
public final class VoiceCommand {
    private VoiceCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> select = Commands.literal("select");
        for (VoiceType voice : VoiceType.values()) {
            select.then(Commands.literal(voice.getSerializedName())
                    .executes(ctx -> setVoice(ctx.getSource(), List.of(ctx.getSource().getPlayerOrException()), voice))
                    .then(Commands.argument("targets", EntityArgument.players())
                            // Nivel 2 = operador (o trucos activados en un mundo de un jugador)
                            .requires(source -> source.hasPermission(2))
                            .executes(ctx -> setVoice(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), voice))));
        }

        dispatcher.register(Commands.literal("voice")
                .then(select)
                .then(Commands.literal("get")
                        .executes(ctx -> getVoice(ctx.getSource(), ctx.getSource().getPlayerOrException()))));
    }

    private static int setVoice(CommandSourceStack source, Collection<ServerPlayer> players, VoiceType voice) {
        for (ServerPlayer player : players) {
            player.setData(ModAttachments.VOICE, voice);
        }

        if (players.size() == 1) {
            ServerPlayer player = players.iterator().next();
            source.sendSuccess(() -> Component.translatable("commands.comfysvoice.set.single", player.getDisplayName(), voice.displayName()), true);
        } else {
            source.sendSuccess(() -> Component.translatable("commands.comfysvoice.set.multiple", players.size(), voice.displayName()), true);
        }
        return players.size();
    }

    private static int getVoice(CommandSourceStack source, ServerPlayer player) {
        VoiceType voice = player.getData(ModAttachments.VOICE);
        source.sendSuccess(() -> Component.translatable("commands.comfysvoice.get", voice.displayName()), false);
        return 1;
    }
}
