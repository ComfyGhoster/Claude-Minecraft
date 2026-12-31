package com.comfyghoster.comfyscinematics;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Vigila si hay una horda de zombis cerca (hordeSize o más a menos de 20 bloques) y, si es así, lanza la toma de la horda (HordeShot):
// un golpe de vista hacia ellos, y el jugador dice una frase. Hay un tiempo de espera entre una y otra
public final class HordeWatcher {
    private static final double RANGE = 20.0;
    private static long nextAllowed;
    private static long tick;

    private HordeWatcher() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        tick++;
        if (player == null || mc.level == null || tick % 10 != 0 || !Config.HORDE_CINEMATIC.get() || CinematicDirector.blocking()
                || mc.screen != null || tick < nextAllowed || player.isCreative() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        List<Zombie> zombies = mc.level.getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(RANGE),
                z -> z.isAlive() && !(z instanceof ZombifiedPiglin) && z.distanceTo(player) <= RANGE);
        if (zombies.size() < Config.HORDE_SIZE.get()) {
            return;
        }
        // La toma tiene que ENSEÑARLOS: se mira hacia los que tienes a la vista. Si todos están tras una pared (o en una cueva debajo de ti),
        // se espera a que asome alguno
        zombies.removeIf(z -> !player.hasLineOfSight(z));
        if (zombies.isEmpty()) {
            return;
        }
        double x = 0.0;
        double y = 0.0;
        double z = 0.0;
        for (Zombie zombie : zombies) {
            x += zombie.getX();
            y += zombie.getY();
            z += zombie.getZ();
        }
        Vec3 center = new Vec3(x / zombies.size(), y / zombies.size(), z / zombies.size());
        if (CinematicDirector.playHorde(center.add(0.0, 1.1, 0.0))) {
            nextAllowed = tick + Config.HORDE_COOLDOWN_SECONDS.get() * 20L;
            // la frase del jugador (de Comfy's Thoughts, si está)
            ThoughtsCompat.say(Component.translatable("comfyscinematics.horde.line"), 60);
        }
    }
}