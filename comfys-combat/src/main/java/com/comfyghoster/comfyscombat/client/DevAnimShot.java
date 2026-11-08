package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe el archivo
// run/comfyscombat-preview.txt. En el jar del modpack no hace nada. Abre un mundo plano de pruebas, pone la cámara en tercera
// persona, reproduce las animaciones de la estocada del salto (la pose del aire y la del aterrizaje), de perfil, de espaldas y de
// frente, hace capturas en run/screenshots/ (comfyscombat-*.png) y cierra el juego. Así se ven los ángulos de verdad
public final class DevAnimShot {
    private static final String WORLD = "comfyscombat-test";
    private static int ticks = -1;
    private static String mode = "";
    // Vista de perfil: el cuerpo del jugador se gira 90° respecto a la cámara en cada tick
    private static boolean sideView;

    private DevAnimShot() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File file = new File(mc.gameDirectory, "comfyscombat-preview.txt");
            if (mc.screen instanceof TitleScreen && file.exists()) {
                try {
                    mode = java.nio.file.Files.readString(file.toPath()).trim();
                } catch (java.io.IOException e) {
                    mode = "salto";
                }
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = mc.player.getUUID();
        if (t == 5 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) {
                    return;
                }
                var level = player.serverLevel();
                player.setGameMode(GameType.CREATIVE);
                level.setDayTime(6000L);
                // Un claro limpio: suelo de hierba y aire encima
                for (int dx = -8; dx <= 8; dx++) {
                    for (int dz = -8; dz <= 8; dz++) {
                        var pos = new net.minecraft.core.BlockPos(-40 + dx, -61, -40 + dz);
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        for (int up = 1; up <= 5; up++) {
                            level.setBlock(pos.above(up), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                player.teleportTo(level, -40.5, -60.0, -40.5, 180.0f, 5.0f);
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 12 && mc.player != null) {
            // Con una espada en la mano (la animación usa la espada del jugador y su mano principal)
            mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        }
        // Cada tick (también para el perfil): el cuerpo del personaje girado respecto a la cámara (la cámara va detrás de la mirada)
        if (sideView) {
            var p = mc.player;
            p.yBodyRot = p.getYRot() - 90.0f;
            p.yBodyRotO = p.yBodyRot;
            p.yHeadRot = p.yBodyRot;
            p.yHeadRotO = p.yBodyRot;
        }
        if (mode.startsWith("hoja")) {
            // Prueba de la rotación de la hoja: la pose del aire de perfil con distintos valores de item.pitch
            double[] values = { -110, -100, -90, -80, -70, -60, -50, -40 };
            for (int i = 0; i < values.length; i++) {
                int s = 30 + i * 24;
                if (t == s) {
                    sideView = true;
                    JumpStabAnimations.devItem = values[i];
                    JumpStabAnimations.clearCache();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else if (t == s + 2) {
                    FistAnimator.playJumpStabAir(mc.player);
                } else if (t == s + 16) {
                    shot(mc, "hoja" + (int) values[i]);
                }
            }
            if (t == 30 + values.length * 24 + 5) {
                mc.stop();
            }
            return;
        }
        // Tres vistas: de perfil (cuerpo girado 90°), de espaldas (la cámara está detrás) y de frente (cámara delante)
        int[] startTick = { 30, 110, 190 };
        boolean[] side = { true, false, false };
        CameraType[] camera = { CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT };
        String[] name = { "perfil", "espalda", "frente" };
        for (int v = 0; v < 3; v++) {
            int s = startTick[v];
            if (t == s) {
                sideView = side[v];
                JumpStabAnimations.clearCache();
                mc.options.setCameraType(camera[v]);
            } else if (t == s + 2) {
                FistAnimator.playJumpStabAir(mc.player);
            } else if (t == s + 16) {
                shot(mc, name[v] + "-aire");
            } else if (t == s + 18) {
                FistAnimator.playJumpStabLand(mc.player);
            } else if (t == s + 26) {
                shot(mc, name[v] + "-suelo");
            } else if (t == s + 34) {
                shot(mc, name[v] + "-suelo2");
            }
        }
        if (t == 275) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.stop();
        }
    }

    private static void openWorld(Minecraft mc) {
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevAnimShot] {}", message.getString()));
    }
}
