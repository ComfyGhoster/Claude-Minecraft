package com.comfyghoster.comfysscarymonsters.crawl;

import java.util.List;

import com.comfyghoster.comfysscarymonsters.door.KnockDirector;
import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Comandos para probar (necesitan trucos activados, nivel de permiso 2, como /give):
// /scarymonsters crawl (los zombis cercanos caen y gatean), /scarymonsters stand (se levantan) y
// /scarymonsters knock (alguien llama ya a la puerta de madera más cercana: un zombi si hay alguno libre, si no, fantasma)
public final class CrawlCommand {
    private static final double RADIUS = 24.0;

    private CrawlCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("scarymonsters")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("crawl").executes(ctx -> apply(ctx.getSource(), true)))
                .then(Commands.literal("stand").executes(ctx -> apply(ctx.getSource(), false)))
                .then(Commands.literal("knock").executes(ctx -> knock(ctx.getSource())))
                .then(Commands.literal("horde").executes(ctx -> horde(ctx.getSource()))));
    }

    // /scarymonsters horde: la horda nocturna YA (lejos, con rugido), sin esperar a que toque
    private static int horde(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int count = com.comfyghoster.comfysscarymonsters.horde.HordeEvents.forceNightHorde(source.getPlayerOrException());
        if (count > 0) {
            source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.horde", count), false);
        } else {
            source.sendFailure(Component.translatable("commands.comfysscarymonsters.horde.none"));
        }
        return count;
    }

    private static int knock(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        int result = KnockDirector.forceKnock(source.getPlayerOrException());
        switch (result) {
            case 2 -> source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.knock.zombie"), false);
            case 1 -> source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.knock.phantom"), false);
            default -> source.sendFailure(Component.translatable("commands.comfysscarymonsters.knock.no_door"));
        }
        return result;
    }

    private static int apply(CommandSourceStack source, boolean crawl) {
        Vec3 pos = source.getPosition();
        List<Mob> mobs = source.getLevel().getEntitiesOfClass(Mob.class, new AABB(pos, pos).inflate(RADIUS),
                mob -> mob.isAlive() && CrawlLogic.canCrawl(mob));
        if (mobs.isEmpty()) {
            source.sendFailure(Component.translatable("commands.comfysscarymonsters.none", (int) RADIUS));
            return 0;
        }
        for (Mob mob : mobs) {
            if (crawl) {
                CrawlLogic.makeLegless(mob);
            } else {
                CrawlLogic.forceStand(mob);
            }
        }
        int count = mobs.size();
        source.sendSuccess(() -> Component.translatable(crawl ? "commands.comfysscarymonsters.crawl" : "commands.comfysscarymonsters.stand", count), true);
        return count;
    }
}
