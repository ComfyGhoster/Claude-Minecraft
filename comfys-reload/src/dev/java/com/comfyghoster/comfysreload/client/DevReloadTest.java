package com.comfyghoster.comfysreload.client;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysreload.ComfysReload;
import com.comfyghoster.comfysreload.reload.MemoryProbe;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysreload-prueba.txt. Prueba la RECARGA PARCIAL:
// crea dos paquetes en run/resourcepacks (A: piedra, tierra y hierba de colores llamativos a 16x16 + la vaca; B: la piedra a 32x32),
// abre un mundo plano con un muro de piedra/tierra/hierba y una vaca, y activa/desactiva los paquetes como lo hace la pantalla de
// paquetes (Options.updateResourcePacks): A → camino rápido; quitar A → camino rápido; B → recarga completa; quitar B → completa.
// Capturas en run/screenshots/comfysreload-*.png; los tiempos y la memoria en el registro ("[Comfy's Reload]" y "[DevReloadTest]")
public final class DevReloadTest {
    private static final String WORLD = "comfysreload-prueba";
    private static final String PACK_A = "comfysreload_prueba_a";
    private static final String PACK_B = "comfysreload_prueba_b";
    private static final String PACK_C = "comfysreload_prueba_c";
    private static final String PACK_D = "comfysreload_prueba_d";
    private static int ticks = -1;
    private static int step;
    private static int waitUntil;
    private static int ground;

    private DevReloadTest() {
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
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)
                    && mc.level == null && mc.getOverlay() == null
                    && new File(mc.gameDirectory, "comfysreload-prueba.txt").exists()) {
                ticks = 0;
                try {
                    makePacks(mc);
                } catch (Exception e) {
                    ComfysReload.LOGGER.error("[DevReloadTest] Could not create the test packs", e);
                }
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
        if (t >= 3 && mc.screen != null && !mc.screen.getClass().getSimpleName().equals("MemoryWarningScreen")) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            onServer(server, id, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.serverLevel().setDayTime(6000L);
                ground = p.getBlockY();
                build(p.serverLevel());
                p.teleportTo(p.serverLevel(), 0.5, ground, -2.5, 0.0f, 12.0f);
            });
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t >= 10 && t < 2000) {
            player.setYRot(0.0f);
            player.setXRot(12.0f);
        }
        // Una prueba detrás de otra: cada paso espera a que acabe la recarga anterior (sin pantalla de carga) y unos tics más
        if (t < 80 || t < waitUntil || mc.getOverlay() != null) {
            return;
        }
        switch (step++) {
            case 0 -> {
                logSprite(mc, "original");
                shot(mc, "0-original");
                waitUntil = t + 5;
            }
            case 1 -> {
                setPack(mc, PACK_A, true);
                waitUntil = t + 25;
            }
            case 2 -> {
                logSprite(mc, "con A");
                shot(mc, "1-paquete-a");
                waitUntil = t + 5;
            }
            case 3 -> {
                setPack(mc, PACK_A, false);
                waitUntil = t + 25;
            }
            case 4 -> {
                logSprite(mc, "sin A");
                shot(mc, "2-sin-a");
                waitUntil = t + 5;
            }
            case 5 -> {
                setPack(mc, PACK_B, true);
                waitUntil = t + 40;
            }
            case 6 -> {
                logSprite(mc, "con B");
                shot(mc, "3-paquete-b");
                waitUntil = t + 5;
            }
            case 7 -> {
                setPack(mc, PACK_B, false);
                waitUntil = t + 40;
            }
            case 8 -> {
                logSprite(mc, "sin B");
                shot(mc, "4-sin-b");
                waitUntil = t + 5;
            }
            // Otra vez A, para ver el tiempo con todo ya "caliente"
            case 9 -> {
                setPack(mc, PACK_A, true);
                waitUntil = t + 25;
            }
            case 10 -> {
                logSprite(mc, "con A (2)");
                shot(mc, "5-paquete-a-otra-vez");
                waitUntil = t + 5;
            }
            case 11 -> {
                setPack(mc, PACK_A, false);
                waitUntil = t + 25;
            }
            // C: solo un archivo de idioma (camino rápido + solo el idioma)
            case 12 -> {
                setPack(mc, PACK_C, true);
                waitUntil = t + 25;
            }
            case 13 -> {
                ComfysReload.LOGGER.info("[DevReloadTest] con C: block.minecraft.stone = {}",
                        net.minecraft.client.resources.language.I18n.get("block.minecraft.stone"));
                shot(mc, "6-paquete-c-idioma");
                setPack(mc, PACK_C, false);
                waitUntil = t + 25;
            }
            case 14 -> {
                ComfysReload.LOGGER.info("[DevReloadTest] sin C: block.minecraft.stone = {}",
                        net.minecraft.client.resources.language.I18n.get("block.minecraft.stone"));
                // D: un modelo (debe ir a la recarga completa)
                setPack(mc, PACK_D, true);
                waitUntil = t + 40;
            }
            case 15 -> {
                shot(mc, "7-paquete-d-modelo");
                setPack(mc, PACK_D, false);
                waitUntil = t + 40;
            }
            // E: la guardia de memoria. Se finge que una recarga completa necesita el doble de la memoria máxima: con D (un modelo) NO
            // debe recargar, sino mostrar el aviso
            case 16 -> {
                com.comfyghoster.comfysreload.reload.MemoryGuard.testNeedBytes = Runtime.getRuntime().maxMemory() * 2;
                setPack(mc, PACK_D, true);
                waitUntil = t + 30;
            }
            case 17 -> {
                // (la primera opción "señalada", para ver la flechita en la captura)
                ComfysReload.LOGGER.info("[DevReloadTest] guardia: pantalla = {}", mc.screen == null ? "ninguna" : mc.screen.getClass().getSimpleName());
                if (mc.screen != null && !mc.screen.children().isEmpty()) {
                    mc.screen.setFocused(mc.screen.children().get(0));
                }
                shot(mc, "8-guardia-aviso");
                waitUntil = t + 5;
            }
            case 18 -> {
                mc.setScreen(null);
                com.comfyghoster.comfysreload.reload.MemoryGuard.testNeedBytes = -1;
                shot(mc, "9-guardia-sin-recargar");
                // Se quita D otra vez: el juego nunca lo llegó a cargar, así que no hay nada que recargar
                setPack(mc, PACK_D, false);
                waitUntil = t + 30;
            }
            case 19 -> {
                ComfysReload.LOGGER.info("[DevReloadTest] Done");
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    // Como la pantalla de paquetes al pulsar "Hecho": cambia la selección y llama a Options.updateResourcePacks
    private static void setPack(Minecraft mc, String name, boolean on) {
        PackRepository repository = mc.getResourcePackRepository();
        repository.reload();
        String packId = "file/" + name;
        List<String> ids = new ArrayList<>(repository.getSelectedIds());
        ids.remove(packId);
        if (on) {
            ids.add(packId);
        }
        repository.setSelected(ids);
        long used = MemoryProbe.used();
        long start = System.nanoTime();
        ComfysReload.LOGGER.info("[DevReloadTest] {} {} (heap {} MB)", on ? "Activating" : "Deactivating", packId, used / (1024 * 1024));
        mc.options.updateResourcePacks(repository);
        ComfysReload.LOGGER.info("[DevReloadTest] updateResourcePacks returned after {} ms", (System.nanoTime() - start) / 1_000_000L);
    }

    // El color del primer píxel de la piedra en el atlas de bloques (para comprobar sin mirar la captura)
    private static void logSprite(Minecraft mc, String when) {
        TextureAtlasSprite stone = mc.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(ResourceLocation.withDefaultNamespace("block/stone"));
        TextureAtlasSprite dirt = mc.getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(ResourceLocation.withDefaultNamespace("block/dirt"));
        ComfysReload.LOGGER.info("[DevReloadTest] {}: stone {}x{} px(0,0)={} dirt px(0,0)={} heap {} MB", when, stone.contents().width(),
                stone.contents().height(), String.format(Locale.ROOT, "%08X", stone.contents().getOriginalImage().getPixelRGBA(0, 0)),
                String.format(Locale.ROOT, "%08X", dirt.contents().getOriginalImage().getPixelRGBA(0, 0)), MemoryProbe.used() / (1024 * 1024));
    }

    // Un muro de piedra, tierra y hierba delante del jugador, y una vaca quieta delante del muro
    private static void build(ServerLevel level) {
        BlockState[] column = { Blocks.STONE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState() };
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y < 3; y++) {
                level.setBlockAndUpdate(new BlockPos(x, ground + y, 3), column[Math.floorMod(x + y, 3)]);
            }
        }
        Cow cow = EntityType.COW.create(level);
        if (cow != null) {
            cow.moveTo(1.2, ground, 1.2, 135.0f, 0.0f);
            cow.setNoAi(true);
            level.addFreshEntity(cow);
        }
    }

    // Los paquetes de prueba (se rehacen en cada prueba)
    private static void makePacks(Minecraft mc) throws Exception {
        Path packs = mc.gameDirectory.toPath().resolve("resourcepacks");
        Path a = packs.resolve(PACK_A);
        Path b = packs.resolve(PACK_B);
        writeMeta(a, "Comfy's Reload: prueba A (16x16)");
        writeMeta(b, "Comfy's Reload: prueba B (32x32)");
        Path blocksA = a.resolve("assets/minecraft/textures/block");
        Files.createDirectories(blocksA);
        // (colores en formato ABGR: 0xAABBGGRR)
        checker(16, 16, 4, 0xFFFF00FF, 0xFF00FFFF).writeToFile(blocksA.resolve("stone.png"));
        checker(16, 16, 8, 0xFFFFFF00, 0xFF0000FF).writeToFile(blocksA.resolve("dirt.png"));
        checker(16, 16, 2, 0xFFFFFFFF, 0xFF000000).writeToFile(blocksA.resolve("grass_block_top.png"));
        // La vaca: mismo tamaño que la original, a rayas
        int cowW = 64;
        int cowH = 32;
        try (InputStream in = mc.getResourceManager().open(ResourceLocation.withDefaultNamespace("textures/entity/cow/cow.png"));
                NativeImage original = NativeImage.read(in)) {
            cowW = original.getWidth();
            cowH = original.getHeight();
        }
        Path cowA = a.resolve("assets/minecraft/textures/entity/cow");
        Files.createDirectories(cowA);
        NativeImage cow = new NativeImage(cowW, cowH, false);
        for (int y = 0; y < cowH; y++) {
            for (int x = 0; x < cowW; x++) {
                cow.setPixelRGBA(x, y, ((x / 4 + y / 4) % 2 == 0) ? 0xFF00FF00 : 0xFFFF00FF);
            }
        }
        cow.writeToFile(cowA.resolve("cow.png"));
        cow.close();
        Path blocksB = b.resolve("assets/minecraft/textures/block");
        Files.createDirectories(blocksB);
        checker(32, 32, 4, 0xFF0080FF, 0xFFFFFFFF).writeToFile(blocksB.resolve("stone.png"));
        Path c = packs.resolve(PACK_C);
        writeMeta(c, "Comfy's Reload: prueba C (idioma)");
        Files.createDirectories(c.resolve("assets/minecraft/lang"));
        Files.writeString(c.resolve("assets/minecraft/lang/en_us.json"), "{\"block.minecraft.stone\": \"PIEDRA DE PRUEBA\"}", StandardCharsets.UTF_8);
        Path d = packs.resolve(PACK_D);
        writeMeta(d, "Comfy's Reload: prueba D (modelo)");
        Files.createDirectories(d.resolve("assets/minecraft/models/block"));
        Files.writeString(d.resolve("assets/minecraft/models/block/stone.json"), "{\"parent\": \"minecraft:block/cube_all\", \"textures\": {\"all\": \"minecraft:block/diamond_block\"}}", StandardCharsets.UTF_8);
        ComfysReload.LOGGER.info("[DevReloadTest] Test packs written to {}", packs);
    }

    private static void writeMeta(Path dir, String description) throws Exception {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"description\":\"" + description + "\"}}",
                StandardCharsets.UTF_8);
    }

    private static NativeImage checker(int w, int h, int cell, int c1, int c2) {
        NativeImage image = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setPixelRGBA(x, y, ((x / cell + y / cell) % 2 == 0) ? c1 : c2);
            }
        }
        return image;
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
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysreload-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysReload.LOGGER.info("[DevReloadTest] {}", message.getString()));
    }
}
