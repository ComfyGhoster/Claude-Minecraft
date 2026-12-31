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
                .then(Commands.literal("horde").executes(ctx -> horde(ctx.getSource())))
                .then(Commands.literal("greathorde").executes(ctx -> greatHorde(ctx.getSource())))
                .then(Commands.literal("zombiemoon")
                        .executes(ctx -> zombieMoonStatus(ctx.getSource()))
                        .then(Commands.literal("on").executes(ctx -> zombieMoonForce(ctx.getSource(), Boolean.TRUE)))
                        .then(Commands.literal("off").executes(ctx -> zombieMoonForce(ctx.getSource(), Boolean.FALSE)))
                        .then(Commands.literal("auto").executes(ctx -> zombieMoonForce(ctx.getSource(), null)))
                        .then(Commands.literal("horde").executes(ctx -> zombieMoonHorde(ctx.getSource())))));
    }

    // /scarymonsters zombiemoon [on|off|auto|horde]: ver si esta noche hay luna zombie, forzarla (on/off, hasta cerrar el mundo),
    // volver a lo normal (auto) o hacer aparecer ya una horda de la luna zombie
    private static int zombieMoonStatus(CommandSourceStack source) {
        var level = source.getServer().overworld();
        long night = com.comfyghoster.comfysscarymonsters.moon.MoonRules.nightIndex(level.getDayTime());
        boolean zombie = com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.isZombieMoon(level);
        boolean blood = com.comfyghoster.comfysscarymonsters.moon.MoonRules.bloodMoon(night);
        String mode = com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.forced == null ? "auto"
                : com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.forced ? "on" : "off";
        source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.zombie_moon.status", night,
                Component.translatable(zombie ? "gui.yes" : "gui.no"), Component.translatable(blood ? "gui.yes" : "gui.no"), mode), false);
        return zombie ? 1 : 0;
    }

    private static int zombieMoonForce(CommandSourceStack source, Boolean value) {
        com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.forced = value;
        com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.resync(source.getServer());
        String mode = value == null ? "auto" : value ? "on" : "off";
        source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.zombie_moon.forced", mode), true);
        return 1;
    }

    private static int zombieMoonHorde(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        int count = com.comfyghoster.comfysscarymonsters.moon.ZombieMoon.spawnHorde(player.serverLevel(), player);
        if (count > 0) {
            source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.zombie_moon.horde", count), false);
        } else {
            source.sendFailure(Component.translatable("commands.comfysscarymonsters.horde.none"));
        }
        return count;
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

    // /scarymonsters greathorde: la gran horda YA (sus tres oleadas, desde tres lados)
    private static int greatHorde(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = source.getPlayerOrException();
        int count = com.comfyghoster.comfysscarymonsters.horde.GreatHorde.start(player.serverLevel(), player);
        if (count > 0) {
            source.sendSuccess(() -> Component.translatable("commands.comfysscarymonsters.great_horde", count), false);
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
