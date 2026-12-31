package com.comfyghoster.comfysatlas.quest;

import java.util.Collection;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

// El comando de pruebas: /atlas quest give|complete|reset <jugador> <misión>   y   /atlas quest list
// (hace falta permiso de operador, nivel 2: en un mundo de un jugador, con los trucos activados)
public final class QuestCommand {
    private static final SuggestionProvider<CommandSourceStack> QUESTS = (context, builder) -> SharedSuggestionProvider.suggestResource(
            QuestRegistry.all().stream().map(QuestDefinition::id), builder);

    private QuestCommand() {
    }

    private interface Action {
        boolean run(ServerPlayer player, ResourceLocation id);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("atlas").requires(source -> source.hasPermission(2))
                .then(Commands.literal("quest")
                        .then(action("give", QuestManager::give))
                        .then(action("complete", QuestManager::complete))
                        .then(action("reset", QuestManager::reset))
                        .then(Commands.literal("list").executes(QuestCommand::list))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> action(String name, Action action) {
        return Commands.literal(name).then(Commands.argument("player", EntityArgument.players())
                .then(Commands.argument("quest", ResourceLocationArgument.id()).suggests(QUESTS)
                        .executes(context -> run(context, name, action))));
    }

    private static int run(CommandContext<CommandSourceStack> context, String name, Action action) throws CommandSyntaxException {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "player");
        ResourceLocation id = ResourceLocationArgument.getId(context, "quest");
        if (QuestRegistry.get(id) == null) {
            context.getSource().sendFailure(Component.translatable("comfysatlas.command.unknown", id.toString()));
            return 0;
        }
        int done = 0;
        for (ServerPlayer player : players) {
            if (action.run(player, id)) {
                done++;
            }
        }
        int count = done;
        context.getSource().sendSuccess(() -> Component.translatable("comfysatlas.command." + name, id.toString(), count), true);
        return done;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        StringBuilder text = new StringBuilder();
        for (QuestDefinition quest : QuestRegistry.all()) {
            text.append("\n- ").append(quest.id()).append(" (").append(quest.title().getString()).append(")");
        }
        context.getSource().sendSuccess(() -> Component.translatable("comfysatlas.command.list", QuestRegistry.all().size())
                .append(text.toString()), false);
        return QuestRegistry.all().size();
    }
}
