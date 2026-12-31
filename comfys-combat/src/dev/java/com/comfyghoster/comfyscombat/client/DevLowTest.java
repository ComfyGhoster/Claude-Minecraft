package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.FencingFxPayload;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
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

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-bajo.txt. CUBRIRSE, BLOQUEAR, PARRY Y ATACAR agachado y gateando
// (LowStance), con las teclas de verdad. El archivo puede llevar los números de las rondas (vacío = todas):
//   ronda = pose (0 agachado, 1 gateando, 2 de pie para comparar) * 6 + arma (0 espada, 1 puños, 2 escudo) * 2 + vista (0 perfil, 1 primera persona)
// Fotos run/screenshots/comfyscombat-bajo-<ronda>-<tick>.png; en el registro, el punto más bajo de cada parte (DevFloor) y la vida del zombi
public final class DevLowTest {
    private static final String WORLD = "comfyscombat-bajo";
    private static final int ROUND = 92;
    private static int ticks = -1;
    private static int[] rounds;
    private static int groundY;
    private static UUID zombie;

    private DevLowTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        File marker = new File(mc.gameDirectory, "comfyscombat-bajo.txt");
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null && marker.exists()) {
                ticks = 0;
                try {
                    String text = java.nio.file.Files.readString(marker.toPath()).trim();
                    rounds = text.isEmpty() ? java.util.stream.IntStream.range(0, 12).toArray()
                            : java.util.Arrays.stream(text.split("\\s+")).mapToInt(Integer::parseInt).toArray();
                } catch (java.io.IOException e) {
                    rounds = new int[] { 0 };
                }
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        mc.particleEngine.setLevel(mc.level);
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t < 30) {
            return;
        }
        int index = (t - 30) / ROUND;
        if (index >= rounds.length) {
            mc.options.keyShift.setDown(false);
            mc.stop();
            return;
        }
        script(mc, player, server, rounds[index], (t - 30) % ROUND);
    }

    private static void script(Minecraft mc, LocalPlayer player, MinecraftServer server, int round, int s) {
        boolean crawl = round / 6 == 1;
        int weapon = round / 2 % 3;
        boolean first = round % 2 == 1;
        UUID id = player.getUUID();
        if (s == 0) {
            mc.options.keyUse.setDown(false);
            mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            mc.options.keyShift.setDown(round / 6 == 0);
            player.setForcedPose(crawl ? Pose.SWIMMING : null);
            onServer(server, id, p -> {
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                p.setInvulnerable(true);
                p.setForcedPose(crawl ? Pose.SWIMMING : null);
                groundY = (int) Math.floor(p.getY() + 0.01);
                p.setItemInHand(InteractionHand.MAIN_HAND, weapon == 1 ? ItemStack.EMPTY : new ItemStack(Items.IRON_SWORD));
                p.setItemInHand(InteractionHand.OFF_HAND, weapon == 2 ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
                p.teleportTo(p.serverLevel(), 0.5, groundY, 0.5, 0.0f, 0.0f);
                if (zombie != null && p.serverLevel().getEntity(zombie) != null) {
                    p.serverLevel().getEntity(zombie).discard();
                }
                var husk = EntityType.HUSK.create(p.serverLevel());
                // (a puños, más cerca: llegan menos que la espada)
                husk.moveTo(0.5, groundY, weapon == 1 ? 2.0 : 2.6, 180.0f, 0.0f);
                husk.setNoAi(true);
                husk.setSilent(true);
                husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400.0);
                husk.setHealth(400.0f);
                p.serverLevel().addFreshEntity(husk);
                zombie = husk.getUUID();
            });
        }
        player.setYRot(0.0f);
        player.setXRot(first ? 0.0f : 8.0f);
        if (!first) {
            // (gateando, desde el lado del brazo que golpea)
            float side = crawl ? 90.0f : -90.0f;
            player.yBodyRot = side;
            player.yBodyRotO = side;
            player.yHeadRot = side;
            player.yHeadRotO = side;
        }
        switch (s) {
            case 14 -> mc.options.keyUse.setDown(true);
            case 30 -> FencingClient.onPayload(new FencingFxPayload(FencingFxPayload.BLOCK, player.getId(), -1, 50));
            case 44 -> FencingClient.onPayload(new FencingFxPayload(FencingFxPayload.DEFLECT_GOOD, player.getId(), -1, 2));
            case 63 -> mc.options.keyUse.setDown(false);
            case 70, 78, 86 -> KeyMapping.click(mc.options.keyAttack.getKey());
            default -> {
            }
        }
        if (first && s >= 70) {
            ComfysCombat.LOGGER.info("[DevLowTest] r{} s{} golpe={} zombi={}", round, s, FistAnimator.currentStrike(player), health(server));
        }
        if (s >= 10 && !first) {
            float[] low = DevFloor.measure(player, 1.0f);
            ComfysCombat.LOGGER.info("[DevLowTest] r{} s{} {} golpe={} brazos={} zombi={}", round, s, DevFloor.text(low),
                    FistAnimator.currentStrike(player), LowStance.crawlArms(player), health(server));
        }
        if (s == 12 || s == 26 || s == 32 || s == 35 || s == 45 || s == 48 || s == 51 || s == 61 || s >= 71 && s <= 90) {
            Screenshot.grab(mc.gameDirectory, "comfyscombat-bajo-" + round + "-" + s + ".png", mc.getMainRenderTarget(), message -> {
            });
        }
    }

    private static String health(MinecraftServer server) {
        return zombie != null && server.overworld().getEntity(zombie) instanceof LivingEntity living ? String.format("%.1f", living.getHealth()) : "-";
    }

    private static void onServer(MinecraftServer server, UUID id, Consumer<ServerPlayer> action) {
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(56L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
