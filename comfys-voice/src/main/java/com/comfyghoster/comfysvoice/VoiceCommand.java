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
//   /voice select <male|none>             -> cambia tu propia voz (cualquier jugador)
//   /voice select <male|none> <jugadores> -> cambia la voz de otros (solo operadores)
//   /voice get                            -> muestra tu voz actual
// Solo se ofrecen las voces con todos sus sonidos (ModSounds.isComplete): "female" y "elf" aún no los tienen y aparecerán aquí solas cuando
// se añadan. Comfy's Tales las puede seguir poniendo (VoiceApi.setVoice), y quien ya las tenga guardadas las conserva
public final class VoiceCommand {
    private VoiceCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> select = Commands.literal("select");
        for (VoiceType voice : VoiceType.values()) {
            if (!ModSounds.isComplete(voice)) {
                continue;
            }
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
            source.sendSuccess(() -> Component.translatableWithFallback("commands.comfysvoice.set.single", "Set the voice of %s to %s", player.getDisplayName(), voice.displayName()), true);
        } else {
            source.sendSuccess(() -> Component.translatableWithFallback("commands.comfysvoice.set.multiple", "Set the voice of %s players to %s", players.size(), voice.displayName()), true);
        }
        return players.size();
    }

    private static int getVoice(CommandSourceStack source, ServerPlayer player) {
        VoiceType voice = player.getData(ModAttachments.VOICE);
        source.sendSuccess(() -> Component.translatableWithFallback("commands.comfysvoice.get", "Your voice is: %s", voice.displayName()), false);
        return 1;
    }
}
