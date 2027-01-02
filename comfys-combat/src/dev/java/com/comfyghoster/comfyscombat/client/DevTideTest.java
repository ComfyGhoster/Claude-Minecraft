package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Tide;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-marea.txt, con Comfy's Movements en run/mods), con teclas y clics de verdad: el TRIDENTE. Un combo entero contra tres zombis (la
// marea que sube y la ola), el giro cargado, el clic derecho con y sin enemigo, y el salto y el doble salto (en tercera y en primera persona)
public final class DevTideTest {
    // (con nombres dentro del archivo, solo esas partes)
    private static String[] parts = {};
    private static final String[] NAMES = { "combo", "giro", "guardia", "lanzar", "salto", "salto-escalon", "salto-primera", "salto-corriendo", "combo-primera", "salto-pilar", "salto-borde" };
    private static final int EACH = 100;
    private static int ticks = -1;
    private static long lastStep;
    private static String seen = "";
    private static int highest;
    private static int jumpAt;
    private static boolean sawWave;

    private DevTideTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null
                    && new File(mc.gameDirectory, "comfyscombat-marea.txt").exists()) {
                ticks = 0;
                try {
                    String text = java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyscombat-marea.txt").toPath()).trim();
                    parts = text.isEmpty() ? NAMES : text.split("\\s+");
                } catch (java.io.IOException e) {
                    parts = NAMES;
                }
                DevFastTest.openWorld(mc, "comfyscombat-marea");
            }
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        int s = ticks - 60;
        if (s < 0) {
            return;
        }
        int in = s % EACH;
        if (s / EACH >= parts.length) {
            mc.stop();
            return;
        }
        int run = java.util.Arrays.asList(NAMES).indexOf(parts[s / EACH]);
        String name = NAMES[run];
        if (in == 0) {
            mc.options.setCameraType(run == 6 || run == 8 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
            seen = "";
            highest = 0;
            jumpAt = -1;
            sawWave = false;
            Tide.STATS[0] = Tide.STATS[1] = 0;
            boolean enemies = run <= 2 || run == 8;
            boolean step = run == 5;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                var level = p.serverLevel();
                level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(60), e -> e != p).forEach(e -> e.discard());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
                p.setInvulnerable(true);
                boolean pillar = run == 9 || run == 10;
                p.teleportTo(level, run == 10 ? 0.5 : run == 9 ? 0.5 : 0.5, pillar ? -56.0 : -60.0, run == 10 ? 1.2 : 0.5, 0.0f, pillar ? 25.0f : 8.0f);
                BlockPos.betweenClosed(-2, -60, -2, 2, -60, 3).forEach(b -> level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState()));
                BlockPos.betweenClosed(0, -60, 0, 0, -57, 0).forEach(b -> level.setBlockAndUpdate(b, (pillar ? Blocks.STONE : Blocks.AIR).defaultBlockState()));
                if (step) {
                    level.setBlockAndUpdate(new BlockPos(0, -60, 1), Blocks.STONE.defaultBlockState());
                }
                if (enemies) {
                    for (int i = 0; i < 3; i++) {
                        Zombie z = EntityType.ZOMBIE.create(level);
                        z.moveTo(0.5 + (i - 1) * 1.1, -60.0, 2.7 + i % 2 * 0.4, 180.0f, 0.0f);
                        z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
                        z.setHealth(400.0f);
                        z.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(run == 0 ? 0.2 : 0.0);
                        level.addFreshEntity(z);
                    }
                }
            });
        }
        if (in < 20) {
            return;
        }
        highest = Math.max(highest, TideFx.level(player.getId()));
        if (TideFx.waves() > 0 && !sawWave) {
            sawWave = true;
            jumpAt = in;
        }
        if ((run <= 1 || run == 8) && sawWave && (in - jumpAt == 2 || in - jumpAt == 5 || in - jumpAt == 9)) {
            shot(mc, name + "-ola-" + (in - jumpAt));
        }
        if (in == 24) {
            shot(mc, name + "-quieto");
        }
        switch (run) {
            case 0, 8 -> {
                if (in % 4 == 0 && !sawWave) {
                    KeyMapping.click(mc.options.keyAttack.getKey());
                }
                if (FistController.state == FistController.State.STRIKING && FistController.stepStartedAt != lastStep) {
                    lastStep = FistController.stepStartedAt;
                    seen += FistController.combo + "-" + FistController.step + ":" + TideFx.level(player.getId()) + " ";
                }
                if (in % 7 == 0 && !sawWave) {
                    shot(mc, name + "-" + in);
                }
            }
            case 1 -> {
                mc.options.keyAttack.setDown(in >= 25 && in < 84);
                if (in == 25) {
                    KeyMapping.click(mc.options.keyAttack.getKey());
                }
                if (in == 70 || in == 87 || in == 90) {
                    shot(mc, name + "-" + in);
                }
            }
            case 2, 3 -> {
                mc.options.keyUse.setDown(in >= 30 && in < 60);
                if (in == 30) {
                    KeyMapping.click(mc.options.keyUse.getKey());
                }
                if (in == 50) {
                    seen = "usando=" + player.isUsingItem() + " guardia=" + (FistController.state == FistController.State.GUARDING);
                    shot(mc, name);
                }
            }
            default -> {
                boolean side = run == 4 || run == 5 || run >= 9;
                if (in == 45) {
                    try {
                        var field = Class.forName("com.comfyghoster.comfysmovements.client.TridentJump").getDeclaredField("PLANTS");
                        field.setAccessible(true);
                        seen = "de " + player.position() + " clavado en " + field.get(null);
                    } catch (ReflectiveOperationException e) {
                        seen = e.toString();
                    }
                }
                if (side) {
                    player.yBodyRot = player.yBodyRotO = -55.0f;
                    player.yHeadRot = player.yHeadRotO = -55.0f;
                }
                if (run == 5) {
                    player.yBodyRot = player.yBodyRotO = -20.0f;
                }
                mc.options.keyUp.setDown(run == 7 && in >= 22 && in < 70);
                mc.options.keySprint.setDown(run == 7 && in < 70);
                mc.options.keyJump.setDown(in == 40 || in == 41 || in == 48 || in == 49);
                for (int t : new int[] { 42, 44, 46, 48, 50, 52, 54, 58 }) {
                    if (in == t) {
                        shot(mc, name + "-" + (t - 40));
                    }
                }
            }
        }
        if (in == EACH - 1) {
            ComfysCombat.LOGGER.info("[DevTideTest] {}: {} | marea mas alta {} | olas {} arrastrados {}", name, seen, highest, Tide.STATS[0], Tide.STATS[1]);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "marea-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
