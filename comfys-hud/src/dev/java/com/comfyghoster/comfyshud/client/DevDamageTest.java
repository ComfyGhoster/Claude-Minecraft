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
        // (con "luz" dentro del archivo: el daño y la comida al sol, bajo un techo, de noche y de noche junto a una antorcha)
        if (new File(mc.gameDirectory, "comfyshud-dano.txt").length() > 2) {
            light(mc, s);
            return;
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

    private static final String[] PLACES = { "sol", "techo", "noche", "antorcha" };

    private static void light(Minecraft mc, int s) {
        if (s < 20) {
            return;
        }
        int place = (s - 20) / 30;
        int in = (s - 20) % 30;
        if (place >= PLACES.length) {
            mc.stop();
            return;
        }
        if (in == 0) {
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var level = server.overworld();
                var at = zombie.blockPosition();
                net.minecraft.core.BlockPos.betweenClosed(at.offset(-6, 5, -8), at.offset(6, 5, 6)).forEach(b -> level.setBlockAndUpdate(b,
                        (place == 1 ? net.minecraft.world.level.block.Blocks.STONE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState()));
                level.setDayTime(place >= 2 ? 18000L : 6000L);
                if (place == 3) {
                    level.setBlockAndUpdate(at.offset(1, 0, -2), net.minecraft.world.level.block.Blocks.TORCH.defaultBlockState());
                }
            });
        } else if (in == 18) {
            hit(mc, 8.0f);
            FoodGain.devShow(mc.player);
        } else if (in == 25) {
            Screenshot.grab(mc.gameDirectory, "dano-luz-" + PLACES[place] + ".png", mc.getMainRenderTarget(), message -> {
            });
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
