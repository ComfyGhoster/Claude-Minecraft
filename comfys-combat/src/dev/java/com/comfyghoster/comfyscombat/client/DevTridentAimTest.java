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
import net.minecraft.world.entity.decoration.ArmorStand;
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

// PRUEBA (run/comfyscombat-apuntar.txt): apuntar con el tridente quieto, andando, corriendo, saltando y lanzándolo, de lado y en primera persona. Mide la
// velocidad con y sin apuntar ([DevTridentAimTest]) y hace capturas apuntar-<vista>-<acto>-<n>.png
public final class DevTridentAimTest {
    private static final String[] ACTS = { "quieto", "andando", "corriendo", "arriba", "lanzar" };
    private static final int EACH = 44;
    private static int ticks = -1;
    private static ArmorStand camera;
    private static double startZ;
    private static int landings;
    private static int air;
    private static double highest;

    private DevTridentAimTest() {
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
                    && new File(mc.gameDirectory, "comfyscombat-apuntar.txt").exists()) {
                ticks = 0;
                String world = "comfyscombat-apuntar";
                for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
                    world = "comfyscombat-apuntar-" + n;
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
        // Primero, sin apuntar (andando y corriendo), para comparar; luego de lado; luego desde los ojos
        int run = t / EACH;
        int in = t % EACH;
        boolean plain = run < 2;
        boolean side = !plain && run < 2 + ACTS.length;
        int jumping = run - 2 - ACTS.length * 2;
        if (jumping == 0 || jumping == 1) {
            // Espacio mantenido 40 ticks, sin nada y con el tridente: cuántos saltos salen
            if (in == 0) {
                mc.options.keyUse.setDown(false);
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                landings = 0;
                air = 0;
                highest = 0.0;
                server.execute(() -> server.getPlayerList().getPlayer(player.getUUID()).setItemInHand(InteractionHand.MAIN_HAND,
                        jumping == 0 ? ItemStack.EMPTY : new ItemStack(Items.TRIDENT)));
            }
            mc.options.keyJump.setDown(in >= 14);
            if (!player.onGround()) {
                air++;
                highest = Math.max(highest, player.getY() + 60.0);
            } else if (air > 0) {
                landings++;
                ComfysCombat.LOGGER.info("[DevTridentAimTest] salto {} {}: {} ticks en el aire, {} bloques", jumping == 0 ? "sin nada" : "con tridente", landings, air,
                        String.format("%.2f", highest));
                air = 0;
                highest = 0.0;
            }
            return;
        }
        if (run >= 4 + ACTS.length * 2) {
            mc.setCameraEntity(player);
            mc.stop();
            return;
        }
        String act = plain ? ACTS[1 + run] : ACTS[(run - 2) % ACTS.length];
        if (in == 0) {
            startZ = Double.NaN;
            mc.options.keyUse.setDown(false);
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(player.getUUID());
                p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT));
            });
        }
        player.setYRot(0.0f);
        player.setXRot(act.equals("arriba") ? -40.0f : 0.0f);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.hideGui = side;
        if (camera == null || camera.level() != mc.level) {
            camera = new ArmorStand(mc.level, 0, 0, 0);
        }
        // (algo por delante y de lado)
        camera.setPos(player.getX() + 3.0, player.getY() + 1.3 - camera.getEyeHeight(), player.getZ() + 1.6);
        camera.setYRot(118.0f);
        camera.setXRot(0.0f);
        camera.setYHeadRot(118.0f);
        camera.setOldPosAndRot();
        camera.yHeadRotO = 118.0f;
        mc.setCameraEntity(side ? camera : player);
        // (con la cámara fuera, Minecraft no hace caso a las teclas de andar: se le empuja)
        if (side && in >= 6 && (act.equals("andando") || act.equals("corriendo"))) {
            player.setSprinting(act.equals("corriendo"));
            player.setDeltaMovement(0.0, player.getDeltaMovement().y, act.equals("corriendo") ? 0.153 : 0.118);
        }
        if (in == 4) {
            mc.options.keyUse.setDown(!plain);
        }
        if (in == 6) {
            mc.options.keyUp.setDown(act.equals("andando") || act.equals("corriendo"));
            mc.options.keySprint.setDown(act.equals("corriendo"));
        }
        if (in == 24) {
            startZ = player.getZ();
        }
        if (act.equals("lanzar") && in == 26) {
            KeyMapping.click(mc.options.keyAttack.getKey());
        }
        if (!plain && (in == 22 || in == 28 || in == 31 || in == 34)) {
            Screenshot.grab(mc.gameDirectory, "apuntar-" + (side ? "lado-" : "ojos-") + act + "-" + in + ".png", mc.getMainRenderTarget(), m -> {
            });
        }
        if (in == 40 && !side && (act.equals("andando") || act.equals("corriendo"))) {
            ComfysCombat.LOGGER.info("[DevTridentAimTest] {} {}: {} bloques/s, corre={}, apunta={}", plain ? "SIN apuntar" : "apuntando", act,
                    String.format("%.2f", (player.getZ() - startZ) / 16.0 * 20.0), player.isSprinting(), player.isUsingItem());
        }
    }
}
