package com.comfyghoster.comfyshud.client;

import java.io.File;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyshud-dano.txt): un zombi recibe golpes de 1, 4.5, 8, 14 y 25 (con su armadura, lo que de verdad le quitan), y luego seis muy seguidos
public final class DevDamageTest {
    private static final float[] HITS = { 1.0f, 4.5f, 8.0f, 14.0f, 25.0f };
    private static int ticks = -1;
    private static net.minecraft.world.entity.LivingEntity zombie;

    private DevDamageTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfyshud-dano.txt").exists()) {
                ticks = 0;
                DevEffectsShot.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 60;
        var server = mc.getSingleplayerServer();
        if (s == 0) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(mc.player.getUUID());
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 0.0f, 5.0f);
                zombie = EntityType.IRON_GOLEM.create(p.level());
                zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
                zombie.setHealth(1000.0f);
                zombie.moveTo(p.getX(), p.getY(), p.getZ() + 3.4, 180.0f, 0.0f);
                ((net.minecraft.world.entity.Mob) zombie).setNoAi(true);
                p.level().addFreshEntity(zombie);
            });
        }
        if (s >= 20 && s < 120 && (s - 20) % 20 == 0) {
            hit(mc, HITS[(s - 20) / 20]);
        }
        if (s >= 130 && s < 148 && (s - 130) % 3 == 0) {
            hit(mc, 3.0f + (s - 130));
        }
        if (s >= 20 && s < 120 && (s - 20) % 20 == 7 || s == 150) {
            Screenshot.grab(mc.gameDirectory, "dano-" + s + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
        if (s > 165) {
            mc.stop();
        }
    }

    private static void hit(Minecraft mc, float amount) {
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(mc.player.getUUID());
            zombie.invulnerableTime = 0;
            zombie.hurt(p.damageSources().playerAttack(p), amount);
        });
    }
}
