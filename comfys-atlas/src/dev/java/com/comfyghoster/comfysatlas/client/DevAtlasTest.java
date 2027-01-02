package com.comfyghoster.comfysatlas.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.client.map.MapScanner;
import com.comfyghoster.comfysatlas.client.screen.AtlasScreen;
import com.comfyghoster.comfysatlas.client.screen.QuestTab;
import com.comfyghoster.comfysatlas.quest.QuestManager;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysatlas-prueba.txt. Crea un mundo normal (semilla fija), te da el
// Atlas en la mano y unas misiones, espera a que se dibuje el mapa y hace capturas en run/screenshots/comfysatlas-*.png:
//  1) el libro en la mano en primera persona (mirando un poco abajo)   2) en tercera persona, de frente
//  3) la vista completa (M) con el mapa   4) la pestaña de misiones con una misión con objetivos y recompensas
//  5) el aviso de misión completada
public final class DevAtlasTest {
    private static final String WORLD = "comfysatlas-prueba";
    private static int ticks = -1;
    private static int step;
    private static int waitUntil;
    private static int variant;
    private static int cloudShot;
    private static int fpVariant;
    // spread, bookUp, bookFwd, bookScale
    private static final float[][] FP_VARIANTS = {
            { 0.3f, -0.05f, -0.02f, 0.16f } };

    private static void applyBestFp() {
    }
    // rotX, rotY, rotZ, offX, offY, offZ
    private static final float[][] VARIANTS = {
            { 45, 0, 0, 0.3f, 0.05f, 0 } };

    // La colocación elegida tras mirar las capturas
    private static void applyBest() {
        AtlasItemRenderer.rotX = 45;
        AtlasItemRenderer.rotY = 0;
        AtlasItemRenderer.rotZ = 0;
        AtlasItemRenderer.offX = 0.3f;
        AtlasItemRenderer.offY = 0.05f;
        AtlasItemRenderer.offZ = 0;
    }

    private DevAtlasTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        DevDeathTest.init();
    }

    // Con run/comfysatlas-logros.txt: la sección de logros con algunos conseguidos (comfysatlas-logros-*.png)
    private static void featTest(Minecraft mc, MinecraftServer server, UUID id, int t) {
        if (new File(mc.gameDirectory, "comfysatlas-quieto.txt").exists()) {
            // El mapa de la mano andando: ¿cambia el color de algún sitio del mundo entre repintados? Luego, un hueco en el suelo: ¿cuándo sale?
            if (t == 0) {
                onServer(server, id, p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(ComfysAtlas.ATLAS.get()));
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(p.getX(), 130.0, p.getZ());
                });
            }
            mc.options.keyUp.setDown(t >= 60 && t < 120);
            if (t >= 50 && t < 120 && t % 2 == 0) {
                int[] r = com.comfyghoster.comfysatlas.client.map.DevMapProbe.compare();
                ComfysAtlas.LOGGER.info("[DevAtlasTest] quieto {}: {} sitios comparados, {} han cambiado (sin el arreglo, {})", t, r[0], r[1], r[2]);
            }
            int hx = net.minecraft.util.Mth.floor(mc.player.getX()) + 6, hz = net.minecraft.util.Mth.floor(mc.player.getZ()) + 6;
            if (t == 130) {
                hole = new net.minecraft.core.BlockPos(hx, mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, hx, hz) - 1, hz);
                before = com.comfyghoster.comfysatlas.client.map.DevMapProbe.colors(hole);
                onServer(server, id, p -> net.minecraft.core.BlockPos.betweenClosed(hole.offset(-2, -3, -2), hole.offset(2, 1, 2))
                        .forEach(b -> p.level().setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState())));
            }
            if (t > 130 && t <= 150 || t == 175) {
                int[] now = com.comfyghoster.comfysatlas.client.map.DevMapProbe.colors(hole);
                ComfysAtlas.LOGGER.info("[DevAtlasTest] hueco {}: HUD {}, mano {}", t - 130, now[0] != before[0] ? "ya sale" : "aun no", now[1] != before[1] ? "ya sale" : "aun no");
            }
            if (t == 155) {
                mc.setScreen(new AtlasScreen(0));
            } else if (t == 165) {
                mc.screen.onClose();
            } else if (t == 176) {
                mc.stop();
            }
            return;
        }
        if (new File(mc.gameDirectory, "comfysatlas-otro.txt").exists()) {
            // En supervivencia: las misiones con el Atlas en la mochila y sin él; y otro jugador que abre y guarda su libro
            if (t == 0) {
                onServer(server, id, p -> {
                    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    p.getInventory().clearContent();
                    p.getInventory().setItem(20, new ItemStack(ComfysAtlas.ATLAS.get()));
                });
                mc.player.setXRot(5.0f);
                mc.player.setYRot(0.0f);
                other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(java.util.UUID.fromString("00000000-0000-0000-0000-000000000021"), "Alex9"));
                other.setId(987654);
                other.setPos(mc.player.position().add(0.0, 0.0, 2.6));
                other.setYRot(180.0f);
                other.yBodyRot = other.yBodyRotO = other.yHeadRot = other.yHeadRotO = 180.0f;
                other.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                mc.level.addEntity(other);
            } else if (t == 20 || t == 50) {
                BookReading.onPayload(new com.comfyghoster.comfysatlas.network.ReadingPayload(other.getUUID(), t == 20));
            } else if (t == 70) {
                onServer(server, id, p -> p.getInventory().clearContent());
            } else if (t == 95) {
                mc.stop();
            }
            if (t == 18 || t == 26 || t == 32 || t == 38 || t == 48 || t == 54 || t == 58 || t == 66 || t == 90) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] {}: el otro lleva {}, tengo Atlas: {}", t, other.getMainHandItem(), ComfysAtlasClient.hasAtlas(mc.player));
                shot(mc, "otro-" + t);
            }
            return;
        }
        if (new File(mc.gameDirectory, "comfysatlas-zoom.txt").exists()) {
            // ¿Se recuerda el zoom de la rueda? Abre, gira la rueda 5 veces hacia fuera, cierra y vuelve a abrir
            if (t == 20 || t == 52) {
                mc.setScreen(new AtlasScreen(0));
            } else if (t == 40) {
                AtlasScreen s = (AtlasScreen) mc.screen;
                float before = s.mapTab.zoom();
                for (int i = 0; i < 5; i++) {
                    s.mouseScrolled(s.width / 2.0, s.height / 2.0, 0.0, -1.0);
                }
                ComfysAtlas.LOGGER.info("[DevAtlasTest] zoom al abrir {}, tras la rueda {}", before, s.mapTab.zoom());
                mc.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
            } else if (t > 40 && t < 50) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] cerrando {}: {}", t - 40, mc.screen == null ? "cerrado" : ((AtlasScreen) mc.screen).openProgress(0.0f));
                if (mc.screen != null) {
                    shot(mc, "cerrar-" + (t - 40));
                }
            } else if (t == 65) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] zoom al volver a abrir {}", ((AtlasScreen) mc.screen).mapTab.zoom());
                mc.stop();
            }
            return;
        }
        switch (t) {
            case 0 -> onServer(server, id, p -> {
                for (String grant : new String[] { "@s only minecraft:story/smelt_iron", "@s until minecraft:story/mine_diamond", "@s only minecraft:story/root", "@s only minecraft:story/mine_stone",
                        "@s only minecraft:adventure/adventuring_time minecraft:plains", "@s only minecraft:adventure/adventuring_time minecraft:forest", "@s only minecraft:end/kill_dragon",
                        "@s only minecraft:husbandry/whole_pack minecraft:woods" }) {
                    server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), "advancement grant " + grant);
                }
            });
            case 20 -> {
                com.comfyghoster.comfysatlas.client.screen.FeatTab.devSelect("minecraft:story/root", "minecraft:story/cure_zombie_villager");
                mc.setScreen(new AtlasScreen(2));
            }
            case 60 -> shot(mc, "logros-1");
            case 61 -> com.comfyghoster.comfysatlas.client.screen.FeatTab.devSelect("minecraft:adventure/root", "minecraft:adventure/adventuring_time");
            case 70 -> shot(mc, "logros-2");
            case 71 -> com.comfyghoster.comfysatlas.client.screen.FeatTab.devSelect("minecraft:end/root", "minecraft:end/kill_dragon");
            case 80 -> shot(mc, "logros-3");
            case 81 -> com.comfyghoster.comfysatlas.client.screen.FeatTab.devSelect("minecraft:nether/root", "minecraft:nether/all_effects");
            case 90 -> shot(mc, "logros-4");
            // El mismo libro con cada escala de interfaz (1 a 4)
            case 91, 99, 107, 115 -> {
                mc.options.guiScale().set((t - 91) / 8 + 1);
                mc.resizeDisplay();
            }
            case 97, 105, 113, 121 -> {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] escala {}: interfaz {} x {}, libro {} x {}", mc.getWindow().getGuiScale(), mc.screen.width, mc.screen.height,
                        ((AtlasScreen) mc.screen).bw, ((AtlasScreen) mc.screen).bh);
                shot(mc, "escala-" + ((t - 97) / 8 + 1));
            }
            case 125 -> mc.stop();
            default -> {
            }
        }
    }

    private static net.minecraft.client.player.RemotePlayer other;
    private static net.minecraft.core.BlockPos hole;
    private static int[] before;
    private static long farSince;

    // Un mundo "explorado" enorme, de mentira: 22 x 14 regiones pintadas con ruido (en la carpeta del mundo de prueba)
    private static void fakeExplored(Minecraft mc) {
        try {
            var dir = mc.gameDirectory.toPath().resolve("lejos-prueba");
            java.nio.file.Files.createDirectories(dir);
            int cx = mc.player.getBlockX() >> 9, cz = mc.player.getBlockZ() >> 9;
            var noise = new net.minecraft.world.level.levelgen.synth.SimplexNoise(net.minecraft.util.RandomSource.create(7L));
            for (int z = -7; z < 7; z++) {
                for (int x = -11; x < 11; x++) {
                    if (x == 0 && z == 0 || x * x / 121.0 + z * z / 49.0 >= 1.0) {
                        continue;
                    }
                    try (var image = new com.mojang.blaze3d.platform.NativeImage(512, 512, false)) {
                        for (int j = 0; j < 512; j++) {
                            for (int i = 0; i < 512; i++) {
                                double h = noise.getValue((x * 512 + i) / 900.0, (z * 512 + j) / 900.0) + 0.4 * noise.getValue((x * 512 + i) / 190.0, (z * 512 + j) / 190.0);
                                // (al revés: azul, verde, rojo)
                                image.setPixelRGBA(i, j, h < -0.15 ? 0xFFA86438 : h < -0.05 ? 0xFF93C9DC : h < 0.5 ? 0xFF3F8A54 : h < 0.8 ? 0xFF34603A : 0xFF8A8A8A);
                            }
                        }
                        image.writeToFile(dir.resolve("r." + (cx + x) + "." + (cz + z) + ".png"));
                    }
                }
            }
            com.comfyghoster.comfysatlas.client.map.MapFar.open(dir, java.util.concurrent.Executors.newSingleThreadExecutor());
        } catch (java.io.IOException e) {
            ComfysAtlas.LOGGER.warn("[DevAtlasTest] sin mapa de mentira", e);
        }
    }

    // Con run/comfysatlas-mano.txt: el libro 3D. Lo saca del bolsillo en primera persona, en tercera por delante y por detrás (una captura cada 3 ticks:
    // comfysatlas-mano-<vista>-<tick>.png) y, ya abierto, se gira deprisa y echa a andar para ver moverse las hojas
    private static void handTest(Minecraft mc, LocalPlayer player, int t) {
        applyBest();
        applyBestFp();
        if (t < 0) {
            return;
        }
        int slot = 0;
        while (slot < 8 && !HandBook.isAtlas(player.getInventory().getItem(slot))) {
            slot++;
        }
        int view = t / 70;
        int in = t % 70;
        String[] names = { "ojos", "frente", "espalda" };
        if (view >= names.length) {
            // Y al final, el mapa grande
            if (in == 0) {
                AtlasScreen screen = new AtlasScreen(0);
                mc.setScreen(screen);
            } else if (in == 30) {
                shot(mc, "mano-grande");
                fakeExplored(mc);
                ((AtlasScreen) mc.screen).mapTab.setZoom(0.1f);
                farSince = System.nanoTime();
            } else if (in == 50) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] lejos 0.1: {} fps", mc.getFps());
                shot(mc, "mano-lejos-1");
                ((AtlasScreen) mc.screen).mapTab.setZoom(0.03f);
            } else if (in == 68) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] lejos 0.03: {} fps", mc.getFps());
                shot(mc, "mano-lejos-2");
            } else if (in == 69) {
                mc.stop();
            }
            return;
        }
        if (in == 0) {
            player.getInventory().selected = (slot + 4) % 9;
            mc.options.setCameraType(new CameraType[] { CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_FRONT, CameraType.THIRD_PERSON_BACK }[view]);
        }
        player.setXRot(view == 0 ? 42.0f : 8.0f);
        if (in == 10) {
            player.getInventory().selected = slot;
        }
        if (in >= 52 && in < 60) {
            player.setYRot(player.getYRot() + 14.0f);
        }
        boolean shot = in >= 12 && in <= 36 && (in - 12) % 3 == 0 || in == 48 || in == 56 || in == 60 || in == 64;
        if (shot) {
            shot(mc, "mano-" + names[view] + "-" + in);
        }
    }

    private static ResourceLocation quest(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "ejemplos/" + path);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)
                    && mc.level == null && mc.getOverlay() == null && (new File(mc.gameDirectory, "comfysatlas-prueba.txt").exists()
                            || new File(mc.gameDirectory, "comfysatlas-mano.txt").exists()
                            || new File(mc.gameDirectory, "comfysatlas-logros.txt").exists()
                            || new File(mc.gameDirectory, "comfysatlas-misiones.txt").exists())) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && t < 40 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            mc.options.renderDistance().set(4);
            com.comfyghoster.comfysatlas.Config.HUD_ZOOM.set(0.6);
            if (new File(mc.gameDirectory, "comfysatlas-mano.txt").exists()) {
                // (criaturas de todo tipo alrededor, quietas, para ver sus caras en el mapa)
                String[] mobs = { "zombie", "creeper", "cow", "sheep", "villager", "wolf", "spider", "chicken", "slime", "horse", "iron_golem", "pig", "enderman",
                        "skeleton", "cat", "fox", "goat", "bee", "pillager", "llama", "rabbit", "axolotl", "phantom", "ghast" };
                onServer(server, id, p -> {
                    server.setDifficulty(Difficulty.EASY, true);
                    for (int i = 0; i < mobs.length; i++) {
                        double a = i * Math.PI * 2 / mobs.length;
                        double r = 14 + i % 3 * 13;
                        server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(),
                                String.format(java.util.Locale.ROOT, "summon minecraft:%s ~%.1f ~6 ~%.1f {NoAI:1b,PersistenceRequired:1b,NoGravity:1b}", mobs[i], Math.cos(a) * r, Math.sin(a) * r * 0.55));
                    }
                });
            }
            onServer(server, id, p -> {
                // (en supervivencia para las misiones: así se ve la vida de Pack, y los avisos tienen que salir debajo)
                p.setGameMode(new File(mc.gameDirectory, "comfysatlas-misiones.txt").exists() ? GameType.SURVIVAL : GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ComfysAtlas.ATLAS.get()));
                // Sube un poco para ver más (y no estar metido en un árbol)
                p.teleportTo(p.getX(), p.getY() + 1, p.getZ());
                QuestManager.give(p, quest("mas_alla"));
                QuestManager.setProgress(p, quest("noches_peligrosas"), "zombis", 2);
                QuestManager.setProgress(p, quest("noches_peligrosas"), "esqueletos", 2);
            });
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t >= 10) {
            player.setXRot(step < 2 ? 38.0f : 20.0f);
        }
        if (new File(mc.gameDirectory, "comfysatlas-logros.txt").exists()) {
            featTest(mc, server, id, t - 40);
            return;
        }
        if (new File(mc.gameDirectory, "comfysatlas-mano.txt").exists()) {
            handTest(mc, player, t - 60);
            return;
        }
        // Con run/comfysatlas-misiones.txt: solo las misiones en la pantalla (QuestHud): recién salidas, avanzando, tachando un objetivo, una
        // misión completada, desvanecida y en reposo
        if (new File(mc.gameDirectory, "comfysatlas-misiones.txt").exists()) {
            if (t == 60) {
                onServer(server, id, p -> QuestManager.setProgress(p, quest("noches_peligrosas"), "zombis", 3));
            } else if (t == 100) {
                onServer(server, id, p -> com.comfyghoster.comfysatlas.api.AtlasQuests.complete(p, quest("primeros_pasos")));
            }
            if (t == 16 || t == 40 || t == 63 || t == 68 || t == 80 || t == 104 || t == 120 || t == 188 || t == 260 || t == 330) {
                shot(mc, "misiones-" + (1000 + t));
            }
            if (t == 340) {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] Done");
                mc.stop();
            }
            return;
        }
        // Espera a que se dibuje el mapa (y que no quede casi nada en la cola)
        if (t < 260 || t < waitUntil || (t < 900 && MapScanner.pending() > 20)) {
            return;
        }
        switch (step++) {
            case 0 -> {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] map queue left: {}", MapScanner.pending());
                if (fpVariant < FP_VARIANTS.length) {
                    if (fpVariant > 0) {
                        shot(mc, "1-fp-v" + (fpVariant - 1));
                    }
                    float[] v = FP_VARIANTS[fpVariant];
                                                                    fpVariant++;
                    step--;
                    waitUntil = t + 3;
                    return;
                }
                shot(mc, "1-fp-v" + (fpVariant - 1));
                applyBestFp();
                waitUntil = t + 3;
            }
            case 100 -> {
                shot(mc, "1-mano-primera-persona");
            }
            case 1 -> {
                player.setYRot(player.getYRot() + 90);
                waitUntil = t + 10;
            }
            case 2 -> {
                shot(mc, "1b-mano-girado");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                waitUntil = t + 10;
            }
            case 3 -> {
                // Variantes de colocación del libro en la mano (para elegir la buena)
                if (variant < VARIANTS.length) {
                    if (variant > 0) {
                        shot(mc, "2-tercera-v" + (variant - 1));
                    }
                    float[] v = VARIANTS[variant];
                    AtlasItemRenderer.rotX = v[0];
                    AtlasItemRenderer.rotY = v[1];
                    AtlasItemRenderer.rotZ = v[2];
                    AtlasItemRenderer.offX = v[3];
                    AtlasItemRenderer.offY = v[4];
                    AtlasItemRenderer.offZ = v[5];
                    variant++;
                    step--;
                    waitUntil = t + 3;
                    return;
                }
                shot(mc, "2-tercera-v" + (variant - 1));
                applyBest();
                waitUntil = t + 3;
            }
            case 4 -> {
                shot(mc, "2-tercera-persona");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                waitUntil = t + 10;
            }
            case 5 -> {
                shot(mc, "2b-tercera-espalda");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.setScreen(new AtlasScreen(0));
                waitUntil = t + 4;
            }
            case 6 -> {
                // A mitad de la animación de abrir
                shot(mc, "3a-abriendo");
                waitUntil = t + 25;
            }
            case 7 -> {
                shot(mc, "3-mapa-completo");
                if (mc.screen instanceof AtlasScreen screen) {
                    screen.mapTab.setZoom(0.5f);
                }
                waitUntil = t + 5;
            }
            case 8 -> {
                shot(mc, cloudShot == 0 ? "3b-mapa-lejos" : cloudShot == 1 ? "3c-mapa-cerca" : "3d-nubes-luego");
                // Lejos, cerca y lo mismo dos segundos después (las nubes se mueven)
                if (cloudShot++ < 2) {
                    if (mc.screen instanceof AtlasScreen screen) {
                        screen.mapTab.setZoom(1.0f);
                    }
                    waitUntil = t + 40;
                    step--;
                    return;
                }
                QuestTab.setShowCompleted(false);
                QuestTab.select(quest("noches_peligrosas"));
                if (mc.screen instanceof AtlasScreen screen) {
                    screen.switchTo(1);
                }
                waitUntil = t + 4;
            }
            case 9 -> {
                shot(mc, "4a-pasando-hoja");
                waitUntil = t + 20;
            }
            case 10 -> {
                shot(mc, "4-misiones");
                QuestTab.select(quest("mas_alla"));
                waitUntil = t + 5;
            }
            case 11 -> {
                shot(mc, "4b-mision-lugar");
                mc.setScreen(null);
                onServer(server, id, p -> QuestManager.complete(p, quest("primeros_pasos")));
                waitUntil = t + 12;
            }
            case 12 -> {
                shot(mc, "5-aviso-completada");
                QuestTab.setShowCompleted(true);
                mc.setScreen(new AtlasScreen(1));
                waitUntil = t + 30;
            }
            case 13 -> {
                shot(mc, "6-completadas");
                mc.setScreen(null);
                waitUntil = t + 5;
            }
            case 14 -> {
                ComfysAtlas.LOGGER.info("[DevAtlasTest] Done");
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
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
        String name = WORLD;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = WORLD + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20261225L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysatlas-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAtlas.LOGGER.info("[DevAtlasTest] {}", message.getString()));
    }
}
