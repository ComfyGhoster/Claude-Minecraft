package com.comfyghoster.comfysclimate;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

// /clima (o /climate): te dice tu temperatura y POR QUÉ: de qué se compone el ambiente (bioma, noche, sol, fuego cerca...) y cuánto te
// protegen la ropa y tu raza. Lo puede usar cualquiera
public final class ClimateCommand {
    private ClimateCommand() {
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("clima").executes(ClimateCommand::run));
        dispatcher.register(Commands.literal("climate").executes(ClimateCommand::run));
    }

    private static int run(CommandContext<CommandSourceStack> context) {
        ServerPlayer player = context.getSource().getPlayer();
        if (player == null) {
            return 0;
        }
        for (Component line : describe(player)) {
            context.getSource().sendSystemMessage(line);
        }
        return 1;
    }

    public static java.util.List<Component> describe(ServerPlayer player) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        String key = ComfysClimate.MODID + ".clima.";
        if (!Config.ENABLED.get()) {
            lines.add(Component.translatable(key + "off").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        Climate.Reading r = Climate.read(player);
        float body = Climate.body(player);
        ChatFormatting color = body <= -30 ? ChatFormatting.AQUA : body >= 30 ? ChatFormatting.GOLD : ChatFormatting.GREEN;
        lines.add(Component.translatable(key + "body", Component.literal(signed(body)).withStyle(color),
                Component.translatable(ComfysClimate.MODID + ".state." + stateOf(body)).withStyle(color)));
        // El ambiente y sus partes
        MutableComponent parts = Component.empty();
        boolean first = true;
        for (Climate.Part part : r.parts) {
            if (!first) {
                parts.append(Component.literal(", ").withStyle(ChatFormatting.DARK_GRAY));
            }
            first = false;
            MutableComponent name = Component.translatable(ComfysClimate.MODID + ".part." + part.key());
            if (part.key().equals("sources") && !r.strongestSource.isEmpty()) {
                name = Component.translatable(r.strongestSource);
            }
            parts.append(name.withStyle(ChatFormatting.GRAY)).append(Component.literal(" " + signed(part.value()))
                    .withStyle(part.value() < 0 ? ChatFormatting.AQUA : ChatFormatting.GOLD));
        }
        lines.add(Component.translatable(key + "ambient", Component.literal(signed(r.ambient)).withStyle(ChatFormatting.WHITE), parts));
        // La protección
        if (r.warmth > 0 || r.cooling > 0 || r.shade > 0) {
            lines.add(Component.translatable(key + "clothes", Math.round(r.warmth), Math.round(r.cooling), Math.round(r.shade * 100))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (r.raceCold > 0 || r.raceHeat > 0) {
            lines.add(Component.translatable(key + "race", Component.translatable("race.comfystales." + r.race), Math.round(r.raceCold),
                    Math.round(r.raceHeat)).withStyle(ChatFormatting.GRAY));
        }
        // Hacia dónde va
        lines.add(Component.translatable(key + (Math.abs(r.target) < 25 ? "comfortable" : r.target < 0 ? "toward_cold" : "toward_heat"),
                signed(r.target)).withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    static String stateOf(float body) {
        if (body <= -85) {
            return "freezing";
        }
        if (body <= -55) {
            return "cold";
        }
        if (body <= -25) {
            return "chilly";
        }
        if (body < 25) {
            return "comfortable";
        }
        if (body < 55) {
            return "warm";
        }
        if (body < 85) {
            return "hot";
        }
        return "burning";
    }

    private static String signed(float value) {
        int v = Math.round(value);
        return v > 0 ? "+" + v : String.valueOf(v);
    }
}
