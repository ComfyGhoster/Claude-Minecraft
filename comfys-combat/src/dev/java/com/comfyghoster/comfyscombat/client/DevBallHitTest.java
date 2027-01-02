package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscore.api.client.GroundWave;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-bolita.txt, con Comfy's Movements en run/mods), con teclas y clics de verdad: la BOLA (esquivar y saltar) sin golpear
// (cuánto corre, sube y se desplaza), golpeando en plena bola a puño y con espada, y el TRASERO AL SUELO (los bloques que saltan)
public final class DevBallHitTest {
    private static final int EACH = 70;
    private static final String[] NAMES = { "sin golpear", "punos", "espada", "trasero al suelo" };
    private static int ticks = -1;
    private static Vec3 from;
    private static Vec3 last;
    private static double top;
    private static double fastest;
    private static int ballTicks;
    private static int firstHit;
    private static int hits;
    private static int clickAt;
    private static long lastStep;
    private static int blocks;
    private static boolean landed;

    private DevBallHitTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-bolita.txt").exists()) {
                ticks = 0;
                DevFastTest.openWorld(mc, "comfyscombat-bolita");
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
        int run = s / EACH;
        int in = s % EACH;
        if (run >= NAMES.length) {
            mc.stop();
            return;
        }
        boolean slam = run == 3;
        if (in == 0) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            ItemStack held = run == 2 ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY;
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            mc.getSingleplayerServer().execute(() -> {
                var p = mc.getSingleplayerServer().getPlayerList().getPlayer(player.getUUID());
                p.setItemInHand(InteractionHand.MAIN_HAND, held.copy());
                p.setInvulnerable(true);
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 10.0f);
            });
            from = null;
            top = fastest = 0.0;
            ballTicks = hits = blocks = 0;
            firstHit = clickAt = -1;
            landed = false;
        }
        if (slam) {
            if (in == 20) {
                mc.getSingleplayerServer().execute(() -> {
                    var p = mc.getSingleplayerServer().getPlayerList().getPlayer(player.getUUID());
                    p.teleportTo(p.serverLevel(), 0.5, -52.0, 0.5, 0.0f, 25.0f);
                });
            }
            mc.options.keyShift.setDown(in >= 24 && in < 28);
            blocks = Math.max(blocks, GroundWave.count());
            if (GroundWave.count() > 0 && !landed) {
                landed = true;
                clickAt = in;
            }
            if (landed && (in == clickAt + 2 || in == clickAt + 4)) {
                shot(mc, "trasero-" + (in - clickAt));
            }
        } else {
            mc.options.keyUp.setDown(in >= 20 && in < 32);
            KeyMapping dodge = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals("key.comfysmovements.dodge")).findFirst().orElseThrow();
            dodge.setDown(in == 22);
            if (in == 22) {
                KeyMapping.click(dodge.getKey());
            }
            mc.options.keyJump.setDown(in >= 26 && in < 28);
            boolean ball = MovementsCompat.isBall(player);
            if (ball && from == null) {
                from = player.position();
            }
            if (from != null && last != null) {
                top = Math.max(top, player.getY() - from.y);
                fastest = Math.max(fastest, Math.hypot(player.getX() - last.x, player.getZ() - last.z));
            }
            if (ball) {
                ballTicks++;
            }
            last = player.position();
            if (run > 0 && ballTicks == 4 && clickAt < 0 || clickAt >= 0 && in > clickAt && in < clickAt + 30 && (in - clickAt) % 5 == 0) {
                if (clickAt < 0) {
                    clickAt = in;
                    shot(mc, NAMES[run] + "-0");
                }
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            if (clickAt >= 0 && in == clickAt + 4) {
                shot(mc, NAMES[run] + "-4");
            }
            if (FistController.state == FistController.State.STRIKING && FistController.stepStartedAt != lastStep) {
                lastStep = FistController.stepStartedAt;
                hits++;
                if (firstHit < 0) {
                    firstHit = in - clickAt;
                }
            }
        }
        if (in == EACH - 1) {
            ComfysCombat.LOGGER.info("[DevBallHitTest] {}: {} ticks de bola, recorre {} bloques, sube {}, lo mas rapido {} bloques/s; {} golpes, el primero a los {} ticks; bloques alzados {}",
                    NAMES[run], ballTicks, from == null ? "-" : String.format("%.2f", Math.hypot(player.getX() - from.x, player.getZ() - from.z)),
                    String.format("%.2f", top), String.format("%.1f", fastest * 20.0), hits, firstHit, blocks);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "bolita-" + name.replace(' ', '-') + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
