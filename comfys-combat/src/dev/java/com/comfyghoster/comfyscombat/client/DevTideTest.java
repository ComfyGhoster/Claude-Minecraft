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
    private static final String[] NAMES = { "combo", "giro", "guardia", "lanzar", "salto", "salto-escalon", "salto-primera", "salto-corriendo", "combo-primera", "salto-pilar", "salto-borde", "reposo", "andar", "parry", "parry-primera", "deslizar", "ola", "ola-andando", "ola-primera", "guardia-primera", "parry-real" };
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
            mc.options.setCameraType(run == 6 || run == 8 || name.endsWith("primera") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
            seen = "";
            highest = 0;
            jumpAt = -1;
            sawWave = false;
            Tide.STATS[0] = Tide.STATS[1] = 0;
            boolean enemies = run <= 2 || run == 8 || run >= 15;
            boolean step = run == 5;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer p = server.getPlayerList().getPlayer(player.getUUID());
                var level = p.serverLevel();
                level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(60), e -> e != p).forEach(e -> e.discard());
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
                p.setInvulnerable(run != 20);
                p.setHealth(20.0f);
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
                        z.moveTo(0.5 + (i - 1) * 1.1, -60.0, (run >= 15 && run <= 18 ? run == 15 ? 7.0 : 11.0 : run >= 19 ? 1.9 : 2.7) + i % 2 * 0.4, 180.0f, 0.0f);
                        z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
                        z.setHealth(400.0f);
                        z.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(run == 0 || run == 20 ? 0.2 : 0.0);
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
            case 11, 12 -> {
                player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = run == 11 ? 150.0f : player.yBodyRot;
                mc.options.keyUp.setDown(run == 12 && in < 80);
                if (in == 60 || in == 75) {
                    shot(mc, name + "-" + in);
                }
            }
            case 13, 14 -> {
                if (run == 13) {
                    player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = 140.0f;
                }
                if (in == 30) {
                    FistAnimator.playGuard(player);
                }
                if (in == 40) {
                    FistAnimator.playClash(player, BladeAnimations.deflect(), 1, 12);
                }
                if (in == 70) {
                    FistAnimator.playClash(player, BladeAnimations.block(), 1, 9);
                }
                for (int t : new int[] { 38, 42, 45, 48, 51, 54, 72, 74 }) {
                    if (in == t) {
                        shot(mc, name + "-" + t);
                    }
                }
            }
            case 15, 16, 17, 18 -> {
                mc.options.keyUp.setDown(in >= 22 && in < (run == 15 ? 50 : 99));
                mc.options.keySprint.setDown(run != 17 && in >= 22);
                if (run == 15) {
                    mc.options.keyShift.setDown(in >= 36 && in < 46);
                    if (in == 41) {
                        KeyMapping.click(mc.options.keyAttack.getKey());
                    }
                    for (int t : new int[] { 40, 43, 46, 49, 51, 53, 57 }) {
                        if (in == t) {
                            shot(mc, name + "-" + t);
                        }
                    }
                } else {
                    mc.options.keyAttack.setDown(in >= 24 && in < 66);
                    if (in == 24) {
                        player.teleportTo(0.5, -60.0, run == 17 ? 0.5 : -5.0);
                        KeyMapping.click(mc.options.keyAttack.getKey());
                    }
                    for (int t : new int[] { 50, 60, 69, 72, 76, 80, 84, 88 }) {
                        if (in == t) {
                            shot(mc, name + "-" + t);
                        }
                    }
                }
                seen = "ola=" + com.comfyghoster.comfyscombat.TideRide.STATS[0] + " alcanzados=" + com.comfyghoster.comfyscombat.TideRide.STATS[1] + " z=" + String.format("%.1f", player.getZ());
                if (FistController.state == FistController.State.STRIKING) {
                    lastStep = FistController.combo;
                }
                seen += " combo=" + lastStep;
            }
            case 20 -> {
                mc.options.keyUse.setDown(in % 14 < 9 && in < 95);
                if (in % 14 == 0) {
                    KeyMapping.click(mc.options.keyUse.getKey());
                }
                long[] last = tideClash(player);
                if (last != null && last[0] != lastStep) {
                    lastStep = last[0];
                    jumpAt = in;
                    seen += in + (last[1] == 1 ? ":PARRY " : ":bloqueo ");
                }
                if (jumpAt > 0 && in == jumpAt + 3) {
                    shot(mc, name + "-" + in);
                }
            }
            case 19 -> {
                mc.options.keyUse.setDown(in >= 30 && in < 80);
                if (in == 30) {
                    KeyMapping.click(mc.options.keyUse.getKey());
                }
                if (in == 45 || in == 75) {
                    shot(mc, name + "-" + in);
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

    @SuppressWarnings("unchecked")
    private static long[] tideClash(net.minecraft.client.player.AbstractClientPlayer player) {
        try {
            var field = FistAnimator.class.getDeclaredField("TIDE_CLASH");
            field.setAccessible(true);
            return ((java.util.Map<Object, long[]>) field.get(null)).get(player);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "marea-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
