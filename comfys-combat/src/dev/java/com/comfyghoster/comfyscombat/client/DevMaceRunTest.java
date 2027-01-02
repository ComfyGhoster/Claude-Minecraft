package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-mazocorre.txt): corriendo RÁPIDO (tecla de correr mantenida), alzar el mazo con el derecho y lanzarlo con el izquierdo: clic corto,
// clic mantenido y en el aire. El último caso no lo alza: manteniendo el izquierdo debe seguir saliendo la embestida
public final class DevMaceRunTest {
    private static final String[] CASES = { "clic corto", "clic mantenido", "saltando", "embestida (sin alzar)" };
    private static final int EACH = 75;
    private static int ticks = -1;
    private static boolean thrown;
    private static boolean rushed;
    private static boolean fast;
    private static boolean raised;

    private DevMaceRunTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.level == null && mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-mazocorre.txt").exists()) {
                ticks = 0;
                String world = "comfyscombat-mazocorre";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscombat-mazocorre-" + n;
                }
                GameRules rules = new GameRules();
                rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
                mc.createWorldOpenFlows().createFreshLevel(world, new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                        WorldDataConfiguration.DEFAULT), new WorldOptions(5L, false, false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), new TitleScreen());
            }
            return;
        }
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks - 40;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t < 0) {
            return;
        }
        int run = t / EACH;
        int in = t % EACH;
        if (run >= CASES.length) {
            mc.stop();
            return;
        }
        boolean raise = run < 3;
        if (in == 0) {
            thrown = rushed = fast = raised = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            player.setYRot(0.0f);
            player.setXRot(0.0f);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.getInventory().clearContent();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MACE));
            });
        }
        // Corre, suelta la tecla un momento y la mantiene: así empieza la carrera rápida
        mc.options.keyUp.setDown(in >= 5 && in < 68);
        boolean held = in >= 5 && in < 12 || in >= 16 && in < 68;
        mc.options.keySprint.setDown(held);
        DevRushTest.setFast(held);
        mc.options.keyUse.setDown(raise && in >= 32 && in < 60);
        mc.options.keyJump.setDown(run == 2 && in >= 43 && in < 45);
        mc.options.keyAttack.setDown(in >= 46 && in < (run == 0 || run == 2 ? 48 : 60));
        if (in == 46) {
            fast = MovementsCompat.isFastSprinting(player);
            raised = MaceThrowClient.isRaised();
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        rushed |= in >= 46 && RushController.isBusy();
        thrown |= in >= 46 && player.getMainHandItem().isEmpty();
        if (in == 49) {
            Screenshot.grab(mc.gameDirectory, "mazocorre-" + run + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
        if (in == EACH - 1) {
            ComfysCombat.LOGGER.info("[DevMaceRunTest] {}: corriendo rápido={} alzado={} LANZADO={} embestida={}", CASES[run], fast, raised, thrown, rushed);
        }
    }
}
