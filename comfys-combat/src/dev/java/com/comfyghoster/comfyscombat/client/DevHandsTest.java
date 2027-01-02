package com.comfyghoster.comfyscombat.client;

import java.io.File;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-manos.txt, con los casos: «0 1 2...», 0-8 desde los ojos y 9-17 desde fuera; 18-20 y 21-23, solo llevarlo; 24, cogerlo; 25 y 26, giro y gran giro): ¿tiemblan las manos con el tridente? En cada fotograma mira dónde quedan los dos brazos al dibujarlos y cuenta los
// vaivenes bruscos (un salto y, enseguida, otro al revés): cargando el giro, apuntando y saltando; quieto, andando y corriendo; desde los ojos y desde fuera
public final class DevHandsTest {
    private static final String[] ACTS = { "cargar", "apuntar", "saltar", "llevar", "coger", "giro" };
    private static final String[] MOVES = { "quieto", "andando", "corriendo" };
    private static final int EACH = 58;
    private static int ticks = -1;
    private static String[] runs;
    private static String name = "";
    private static boolean measuring;
    private static final Vector3f[] last = new Vector3f[2];
    private static final Vector3f[] step = new Vector3f[2];
    private static int frames;
    private static int shakes;
    private static float worst;
    private static float travel;

    private DevHandsTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame());
        }
    }

    // La punta de la mano, en píxeles del modelo
    private static Vector3f hand(ModelPart arm) {
        return new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot).transform(new Vector3f(0.0f, 10.0f, 0.0f)).add(arm.x, arm.y, arm.z);
    }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (!measuring || mc.player == null || !(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer renderer)) {
            return;
        }
        PlayerModel<?> model = renderer.getModel();
        frames++;
        if (frames <= 14 && new File(mc.gameDirectory, "comfyscombat-manos-detalle.txt").exists()) {
            var layer = SpinAnimator.spinLayer(mc.player);
            float delta = mc.getTimer().getGameTimeDeltaPartialTick(true);
            StringBuilder line = new StringBuilder();
            for (String part : new String[] { "rightArm", "leftArm", "rightItem" }) {
                for (var type : new dev.kosmx.playerAnim.api.TransformType[] { dev.kosmx.playerAnim.api.TransformType.ROTATION, dev.kosmx.playerAnim.api.TransformType.POSITION, dev.kosmx.playerAnim.api.TransformType.BEND }) {
                    var v = layer.get3DTransform(part, type, delta, dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
                    line.append(String.format(" %.2f/%.2f/%.2f", v.getX(), v.getY(), v.getZ()));
                }
                line.append(" |");
            }
            Vector3f r = hand(model.rightArm), l = hand(model.leftArm);
            ComfysCombat.LOGGER.info("[DevHandsTest] d {} {} t{} {} capa{} dibujado der {} izq {} giro {}/{}/{}", name, frames, ticks, String.format("%.2f", delta), line,
                    String.format("%.1f/%.1f/%.1f", r.x, r.y, r.z), String.format("%.1f/%.1f/%.1f", l.x, l.y, l.z), String.format("%.2f", model.rightArm.xRot), String.format("%.2f", model.rightArm.yRot), String.format("%.2f", model.rightArm.zRot));
        }
        for (int i = 0; i < 2; i++) {
            Vector3f now = hand(i == 0 ? model.rightArm : model.leftArm);
            if (last[i] != null) {
                Vector3f moved = new Vector3f(now).sub(last[i]);
                float length = moved.length();
                travel += length;
                worst = Math.max(worst, length);
                if (step[i] != null && length > 0.6f && step[i].length() > 0.6f && moved.dot(step[i]) < -0.3f * length * step[i].length()) {
                    shakes++;
                }
                step[i] = moved;
            }
            last[i] = now;
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-manos.txt").exists()) {
                ticks = 0;
                try {
                    runs = java.nio.file.Files.readString(new File(mc.gameDirectory, "comfyscombat-manos.txt").toPath()).trim().split("\\s+");
                } catch (java.io.IOException e) {
                    runs = new String[] { "0" };
                }
                DevFastTest.openWorld(mc, "comfyscombat-manos");
            }
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (++ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        int t = ticks - 50;
        if (t < 0) {
            return;
        }
        int in = t % EACH;
        if (t / EACH >= runs.length) {
            mc.stop();
            return;
        }
        int run = Integer.parseInt(runs[t / EACH]);
        int act = run >= 25 ? 5 : run == 24 ? 4 : run >= 18 ? 3 : run % 9 / 3, move = run >= 24 ? 0 : run % 3;
        boolean eyes = run < 9 || run >= 18 && run < 21 || run >= 24;
        if (in == 0) {
            name = (eyes ? "ojos-" : "fuera-") + ACTS[act] + (act == 5 ? run : "") + "-" + MOVES[move];
            mc.options.setCameraType(eyes ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            player.setXRot(8.0f);
            var server = mc.getSingleplayerServer();
            server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND, act == 4 ? ItemStack.EMPTY : new ItemStack(Items.TRIDENT)));
        }
        if (act == 5) {
            // (el gran giro, sin esperar tanto)
            com.comfyghoster.comfyscombat.Config.GREAT_SPIN_CHARGE_SECONDS.set(run == 26 ? 1.1 : 2.5);
            if (in >= 37 && in <= 56) {
                float partial = 0.5f;
                float yaw = SpinAnimator.cameraYawOffset(player, partial);
                float[] lean = SpinAnimator.cameraLean(player, yaw, partial);
                ComfysCombat.LOGGER.info("[DevHandsTest] {} {}: {} vuelta {} baja {} ladea {}", name, in, SpinAnimator.currentAction(player), Math.round(yaw), Math.round(lean[0]), Math.round(lean[1]));
            }
        }
        if (act == 4 && in == 14) {
            mc.getSingleplayerServer().execute(() -> mc.getSingleplayerServer().getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND,
                    new ItemStack(Items.TRIDENT)));
        }
        mc.options.keyUp.setDown(move > 0 && in >= 4 && in < 42);
        mc.options.keySprint.setDown(move == 2 && in >= 4 && in < 42);
        mc.options.keyAttack.setDown(act == 0 && in >= 8 && in < 42 || act == 5 && in >= 3 && in < 38);
        mc.options.keyUse.setDown(act == 1 && in >= 8 && in < 42);
        mc.options.keyJump.setDown(act == 2 && (in >= 16 && in < 18 || in >= 26 && in < 28));
        if (act == 0 && in == 8 || act == 5 && in == 3) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        // (soltar la carga lanzaría el giro: se mide solo mientras carga, ya asentado)
        if (in == (act == 2 ? 15 : 22)) {
            frames = shakes = 0;
            worst = travel = 0.0f;
            last[0] = last[1] = step[0] = step[1] = null;
            measuring = true;
        }
        if (in == 40) {
            measuring = false;
            ComfysCombat.LOGGER.info("[DevHandsTest] {}: {} fotogramas, {} vaivenes, salto mayor {}, recorrido {} (acción {}, usa {})", name, frames, shakes,
                    String.format("%.2f", worst), String.format("%.0f", travel), SpinAnimator.currentAction(player), player.isUsingItem());
        }
        if (act == 2 ? in >= 17 && in <= 39 && in % 2 == 1 : act == 4 ? in >= 14 && in <= 36 && in % 2 == 0 : act == 5 ? in >= 37 && in <= 56 : in >= 26 && in <= 35 && in % 3 == 2) {
            String file = "manos-" + name + "-" + in + ".png";
            Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), m -> {
            });
        }
    }
}
