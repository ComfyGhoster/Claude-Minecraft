package com.comfyghoster.comfysmelodies;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

// Comandos de prueba (solo en tu cliente, no necesitan trucos activados):
//   /melodies info               -> qué detecta el mod, qué situación suena, bioma, canción...
//   /melodies skip               -> pasa a otra canción
//   /melodies force <situación>  -> fuerza una situación (combat, boss, night...) para escucharla sin buscarla
//   /melodies force off          -> vuelve a la detección automática
@EventBusSubscriber(modid = ComfysMelodies.MODID, value = Dist.CLIENT)
public final class MelodiesCommand {
    private MelodiesCommand() {
    }

    @SubscribeEvent
    static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("melodies")
                .then(Commands.literal("info").executes(ctx -> {
                    for (String line : MusicDirector.describe().split("\n")) {
                        send(ctx, Component.literal(line));
                    }
                    return 1;
                }))
                .then(Commands.literal("skip").executes(ctx -> {
                    MusicDirector.skip();
                    send(ctx, Component.translatable("comfysmelodies.command.skip"));
                    return 1;
                }))
                .then(Commands.literal("force")
                        .then(Commands.argument("situation", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    builder.suggest("off");
                                    for (Situation s : Situation.values()) {
                                        builder.suggest(s.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(MelodiesCommand::force))));
    }

    private static int force(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "situation");
        if (name.equals("off")) {
            MusicDirector.force(null);
            send(ctx, Component.translatable("comfysmelodies.command.force_off"));
            return 1;
        }
        Situation situation = Situation.byName(name);
        if (situation == null) {
            ctx.getSource().sendFailure(Component.translatable("comfysmelodies.command.unknown", name));
            return 0;
        }
        MusicDirector.force(situation);
        if (TrackLibrary.INSTANCE.hasAny(situation)) {
            send(ctx, Component.translatable("comfysmelodies.command.forced", situation.id()));
        } else {
            send(ctx, Component.translatable("comfysmelodies.command.forced_empty", situation.id()));
        }
        return 1;
    }

    private static void send(CommandContext<CommandSourceStack> ctx, Component message) {
        ctx.getSource().sendSuccess(() -> message, false);
    }
}
