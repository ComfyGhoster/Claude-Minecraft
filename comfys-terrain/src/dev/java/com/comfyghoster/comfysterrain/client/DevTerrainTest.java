package com.comfyghoster.comfysterrain.client;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator;
import com.comfyghoster.comfysterrain.worldgen.ComfysWorldgen;
import com.comfyghoster.comfysterrain.worldgen.TerrainEngine;
import com.comfyghoster.comfysterrain.worldgen.TerrainPresets;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Pruebas de desarrollo de Comfy's Terrain (SOLO con runClient; no van en el jar). Cada una arranca si existe su archivo en run/:
//   comfysterrain-mundo.txt   → crea un mundo Comfy's Terrain (en el archivo, opcional: el preajuste, p. ej. "extreme_mountains"),
//                               mide el tiempo por chunk, busca una cumbre, un río de montaña, un río grande, una costa y una llanura
//                               y hace capturas desde el aire (en perspectiva y desde arriba) en run/screenshots/comfysterrain-*.png
//   comfysterrain-vanilla.txt → lo mismo con un mundo vanilla normal (para comparar tiempos y aspecto)
//   comfysterrain-editor.txt  → abre el editor con la semilla 12345 y hace una captura de la vista previa con cada preajuste
// Al acabar cierra el juego (salvo que exista run/mantener-abierto.txt). El registro dice "[DevTerrainTest]"
public final class DevTerrainTest {
    private static int mode = 0; // 1 mundo, 2 vanilla, 3 editor
    private static int ticks = -1;
    private static String presetName = "";
    private static final List<Shot> shots = new ArrayList<>();
    private static int shotIndex = 0;
    private static int shotTicks = 0;
    private static volatile boolean spotsReady = false;
    private static int editorStep = 0;
    private static int editorWait = 0;

    private record Shot(String name, double x, double y, double z, float yaw, float pitch) {
    }

    private DevTerrainTest() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (!(mc.screen instanceof TitleScreen) || mc.level != null) {
                return;
            }
            File run = mc.gameDirectory;
            if (new File(run, "comfysterrain-mundo.txt").exists()) {
                mode = 1;
                presetName = read(new File(run, "comfysterrain-mundo.txt"));
            } else if (new File(run, "comfysterrain-vanilla.txt").exists()) {
                mode = 2;
            } else if (new File(run, "comfysterrain-editor.txt").exists()) {
                mode = 3;
            } else {
                return;
            }
            ticks = 0;
            ComfysTerrain.LOGGER.info("[DevTerrainTest] modo {} {}", mode, presetName);
            if (mode == 3) {
                CreateWorldScreen.openFresh(mc, mc.screen);
            } else {
                openWorld(mc);
            }
            return;
        }
        ticks++;
        if (mode == 3) {
            editorTick(mc);
        } else {
            worldTick(mc);
        }
    }

    private static String read(File f) {
        try {
            return Files.readString(f.toPath()).trim();
        } catch (Exception e) {
            return "";
        }
    }

    // ------------------------------------------------------------------------------------------------------------------------
    private static void openWorld(Minecraft mc) {
        String base = mode == 1 ? "comfysterrain-prueba" : "comfysterrain-vanilla";
        String name = base;
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = base + "-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        TerrainSettings terrain = TerrainSettings.DEFAULT;
        for (TerrainPresets.Preset p : TerrainPresets.builtIn()) {
            if (!presetName.isEmpty() && p.name().endsWith("." + presetName)) {
                terrain = p.settings();
            }
        }
        if (presetName.equals("formaciones")) {
            terrain = TerrainSettings.DEFAULT.with(TerrainSettings.Param.PONDS, 2.0).with(TerrainSettings.Param.BIG_PONDS, 1.0)
                    .with(TerrainSettings.Param.POND_TREES, 1.0).with(TerrainSettings.Param.CRATERS, 2.0);
        }
        if (presetName.equals("lava")) {
            terrain = TerrainSettings.DEFAULT.with(TerrainSettings.Param.VOLCANOES, 2.0).with(TerrainSettings.Param.LAVA_VALLEYS, 2.0)
                    .with(TerrainSettings.Param.VOLCANIC_ISLANDS, 2.0).with(TerrainSettings.Param.SINKHOLES, 2.0)
                    .with(TerrainSettings.Param.LAVA_POOLS, 2.0).with(TerrainSettings.Param.ROCKS, 2.0);
        }
        com.comfyghoster.comfysterrain.worldgen.Gen.RECORD = true;
        final TerrainSettings chosen = terrain;
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, true, false), registry -> {
            if (mode == 2) {
                return registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions();
            }
            WorldDimensions dims = registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(ComfysWorldgen.PRESET).value().createWorldDimensions();
            if (dims.overworld() instanceof ComfysChunkGenerator g) {
                dims = dims.replaceOverworldGenerator(registry, g.withTerrain(chosen));
            }
            return dims;
        }, new TitleScreen());
    }

    private static void worldTick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        if (ticks == 40) {
            mc.options.renderDistance().set(16);
            mc.options.hideGui = true;
            mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
            UUID id = mc.player.getUUID();
            server.execute(() -> prepare(server, id));
        }
        if (!spotsReady || ticks < 60) {
            return;
        }
        if (shotIndex >= shots.size()) {
            if (shotTicks++ == 5) {
                ComfysTerrain.LOGGER.info("[DevTerrainTest] FIN");
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            return;
        }
        Shot s = shots.get(shotIndex);
        if (shotTicks == 0) {
            UUID id = mc.player.getUUID();
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), s.x(), s.y(), s.z(), s.yaw(), s.pitch()));
        }
        shotTicks++;
        mc.player.setYRot(s.yaw());
        mc.player.setXRot(s.pitch());
        boolean ready = shotTicks > 520 && mc.levelRenderer.hasRenderedAllSections();
        if (ready || shotTicks > 1100) {
            String file = "comfysterrain-" + (mode == 2 ? "vanilla-" : presetName.isEmpty() ? "" : presetName + "-") + s.name() + ".png";
            Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), c -> {
            });
            ComfysTerrain.LOGGER.info("[DevTerrainTest] captura {} en ({}, {}, {}) tras {} ticks", file, (int) s.x(), (int) s.y(), (int) s.z(), shotTicks);
            shotIndex++;
            shotTicks = 0;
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

    // En el servidor: medir tiempos de generación y buscar lugares bonitos para las capturas
    private static void prepare(MinecraftServer server, UUID id) {
        ServerLevel level = server.overworld();
        // 1) Tiempo por chunk: 64 chunks lejos hasta el paso "noise" (solo forma del terreno) y otros 64 completos
        long t0 = System.nanoTime();
        for (int a = 0; a < 8; a++) {
            for (int b = 0; b < 8; b++) {
                level.getChunkSource().getChunk(1250 + a, 1250 + b, ChunkStatus.NOISE, true);
            }
        }
        long t1 = System.nanoTime();
        for (int a = 0; a < 8; a++) {
            for (int b = 0; b < 8; b++) {
                level.getChunk(-1250 + a, 1250 + b);
            }
        }
        long t2 = System.nanoTime();
        ComfysTerrain.LOGGER.info("[DevTerrainTest] TIEMPOS ({}): hasta NOISE {} ms/chunk; COMPLETOS {} ms/chunk (64 + 64 chunks, en serie)",
                mode == 2 ? "vanilla" : "comfy", String.format(Locale.ROOT, "%.2f", (t1 - t0) / 64.0e6), String.format(Locale.ROOT, "%.2f", (t2 - t1) / 64.0e6));

        TerrainEngine engine = TerrainEngine.fromRouter(level.getChunkSource().randomState().router());
        int spawnX = level.getSharedSpawnPos().getX();
        int spawnZ = level.getSharedSpawnPos().getZ();
        if (engine == null) {
            // Vanilla: dos vistas del spawn
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, spawnX, spawnZ);
            shots.add(new Shot("spawn-perspectiva", spawnX, y + 90, spawnZ - 150, 0.0f, 32.0f));
            shots.add(new Shot("spawn-arriba", spawnX, Math.min(400, y + 200), spawnZ, 0.0f, 90.0f));
            spotsReady = true;
            return;
        }
        // 2) Rendimiento del motor solo: columnas por segundo en un hilo
        long t3 = System.nanoTime();
        int count = 0;
        for (int i = 0; i < 40000; i++) {
            engine.columnForMap(70000 + (i % 200) * 4, 70000 + (i / 200) * 4, 0.0);
            count++;
        }
        long t4 = System.nanoTime();
        ComfysTerrain.LOGGER.info("[DevTerrainTest] MOTOR: {} µs por columna (con ríos), {} columnas", String.format(Locale.ROOT, "%.2f", (t4 - t3) / 1000.0 / count), count);

        // 3) Buscar lugares
        double bestPeak = -1;
        int[] peak = null;
        double bestMRiver = -1;
        int[] mriver = null;
        double bestRiver = -1;
        int[] river = null;
        double bestCoast = -1;
        int[] coast = null;
        double bestPlain = -1;
        int[] plain = null;
        int r = 2600;
        for (int x = spawnX - r; x <= spawnX + r; x += 40) {
            for (int z = spawnZ - r; z <= spawnZ + r; z += 40) {
                TerrainEngine.Column c = engine.columnForMap(x, z, 0.0);
                double dist = Math.sqrt((x - spawnX) * (double) (x - spawnX) + (z - spawnZ) * (double) (z - spawnZ));
                double near = 1.0 - dist / (r * 1.5);
                if (c.mountain > 0.5 && c.height > bestPeak) {
                    bestPeak = c.height;
                    peak = new int[] { x, z };
                }
                if (!Double.isNaN(c.waterLevel) && c.waterLevel > TerrainEngine.SEA + 6) {
                    double sc = c.waterLevel * near;
                    if (sc > bestMRiver) {
                        bestMRiver = sc;
                        mriver = new int[] { x, z };
                    }
                }
                if (c.riverness > 0.95 && c.cn > 0.25 && c.cn < 1.2 && c.height < TerrainEngine.SEA + 1) {
                    double sc = near + c.cn * 0.2;
                    if (sc > bestRiver) {
                        bestRiver = sc;
                        river = new int[] { x, z };
                    }
                }
                if (Math.abs(c.cn) < 0.03) {
                    double sc = near + (c.mountain > 0.2 ? 0.5 : 0.0);
                    if (sc > bestCoast) {
                        bestCoast = sc;
                        coast = new int[] { x, z };
                    }
                }
                if (c.cn > 0.5 && c.mountain < 0.05 && c.plateau < 0.05 && c.hill < 0.15 && c.height < TerrainEngine.SEA + 30) {
                    double sc = near;
                    if (sc > bestPlain) {
                        bestPlain = sc;
                        plain = new int[] { x, z };
                    }
                }
            }
        }
        if (presetName.equals("lava")) {
            DevLavaSpots.find(level, engine, spawnX, spawnZ, (n, x, y, z, yaw, pitch) -> shots.add(new Shot(n, x, y, z, yaw, pitch)));
            spotsReady = true;
            return;
        }
        if (!presetName.equals("formaciones")) {
        addSpot(engine, "cumbre", peak, 170, 130);
        addSpot(engine, "rio-montana", mriver, 110, 90);
        addSpot(engine, "rio", river, 90, 70);
        addSpot(engine, "costa", coast, 110, 90);
        addSpot(engine, "llanura", plain, 90, 70);
        }
        findFormations(level, engine, plain != null ? plain : new int[] { spawnX, spawnZ }, spawnX, spawnZ);
        ComfysTerrain.LOGGER.info("[DevTerrainTest] lugares: cumbre {} (y {}), río montaña {}, río {}, costa {}, llanura {}", str(peak),
                (int) bestPeak, str(mriver), str(river), str(coast), str(plain));
        spotsReady = true;
    }


    // Busca un cráter de cada tipo (con el motor) y el charco más vistoso (generando los chunks y mirando los bloques)
    private static void findFormations(ServerLevel level, TerrainEngine engine, int[] around, int spawnX, int spawnZ) {
        boolean[] typeDone = new boolean[4];
        String[] names = { "crater-viejo", "crater-grava", "crater-lago", "crater-reciente" };
        for (int[] cc : engine.craterCenters(spawnX - 4000, spawnZ - 4000, spawnX + 4000, spawnZ + 4000)) {
            if (typeDone[cc[2]]) {
                continue;
            }
            typeDone[cc[2]] = true;
            int x = cc[0];
            int z = cc[1];
            double h = Math.max(engine.columnForMap(x, z, 0.0).height, TerrainEngine.SEA);
            int r = cc[3];
            shots.add(new Shot(names[cc[2]] + "-suelo", x + 0.5, h + 8 + r * 0.9, z + r * 2.6 + 0.5, 180.0f, 24.0f));
            shots.add(new Shot(names[cc[2]] + "-arriba", x + 0.5, h + 25 + r * 2.2, z + 0.5, 180.0f, 90.0f));
            ComfysTerrain.LOGGER.info("[DevTerrainTest] {} en {},{} radio {}", names[cc[2]], x, z, r);
        }
        // Charcos: se generan del todo los chunks alrededor de una llanura y se buscan aguas por encima del mar que no sean ríos
        int bcx = around[0] >> 4;
        int bcz = around[1] >> 4;
        int R = 7;
        for (int a = -R; a <= R; a++) {
            for (int b = -R; b <= R; b++) {
                level.getChunk(bcx + a, bcz + b);
            }
        }
        int best = -1;
        int bx = 0;
        int by = 0;
        int bz = 0;
        int ponds = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int x = (bcx - R) * 16 + 8; x < (bcx + R) * 16 - 8; x++) {
            for (int z = (bcz - R) * 16 + 8; z < (bcz + R) * 16 - 8; z++) {
                int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
                net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(x, y, z);
                if (y <= TerrainEngine.SEA + 1 || level.getFluidState(p).isEmpty() || !Double.isNaN(engine.column(x, z).waterLevel)) {
                    continue;
                }
                long key = ((long) (x >> 3) << 32) ^ ((z >> 3) & 0xFFFFFFFFL);
                if (!seen.add(key)) {
                    continue;
                }
                ponds++;
                int score = 0;
                for (int dx = -9; dx <= 9; dx += 1) {
                    for (int dz = -9; dz <= 9; dz += 1) {
                        for (int dy = 0; dy <= 14; dy += 2) {
                            net.minecraft.world.level.block.state.BlockState s = level.getBlockState(p.offset(dx, dy, dz));
                            if (s.is(net.minecraft.tags.BlockTags.LOGS)) {
                                score += 3;
                            } else if (s.is(net.minecraft.world.level.block.Blocks.MANGROVE_LEAVES) || s.is(net.minecraft.world.level.block.Blocks.MOSS_BLOCK)) {
                                score += 1;
                            } else if (!level.getFluidState(p.offset(dx, 0, dz)).isEmpty() && dy == 0) {
                                score += 1;
                            }
                        }
                    }
                }
                if (score > best) {
                    best = score;
                    bx = x;
                    by = y;
                    bz = z;
                }
            }
        }
        ComfysTerrain.LOGGER.info("[DevTerrainTest] charcos encontrados: {} (mejor puntuación {} en {},{},{})", ponds, best, bx, by, bz);
        if (best >= 0) {
            shots.add(new Shot("charco-suelo", bx + 0.5, by + 7, bz + 18.5, 180.0f, 16.0f));
            shots.add(new Shot("charco-cerca", bx + 12.5, by + 9, bz + 12.5, 135.0f, 25.0f));
            shots.add(new Shot("charco-arriba", bx + 0.5, by + 42, bz + 0.5, 180.0f, 90.0f));
        }
    }
    private static String str(int[] p) {
        return p == null ? "-" : p[0] + "," + p[1];
    }

    private static void addSpot(TerrainEngine engine, String name, int[] p, int back, int up) {
        if (p == null) {
            return;
        }
        double h = engine.columnForMap(p[0], p[1], 0.0).height;
        double y = Math.min(300, Math.max(h, TerrainEngine.SEA) + up);
        // Perspectiva: desde el sur mirando al norte (yaw 180), inclinada
        shots.add(new Shot(name + "-perspectiva", p[0] + 0.5, y, p[1] + back + 0.5, 180.0f, 28.0f));
        // Desde arriba
        shots.add(new Shot(name + "-arriba", p[0] + 0.5, Math.min(310, Math.max(h, TerrainEngine.SEA) + 150), p[1] + 0.5, 180.0f, 90.0f));
    }

    // ------------------------------------------------------------------------------------------------------------------------
    private static void editorTick(Minecraft mc) {
        if (editorStep == 0) {
            if (mc.screen instanceof CreateWorldScreen cws) {
                WorldCreationUiState ui = cws.getUiState();
                Holder<WorldPreset> holder = ui.getSettings().worldgenLoadContext().registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(ComfysWorldgen.PRESET);
                ComfysTerrain.LOGGER.info("[DevTerrainTest] tipo de mundo preseleccionado: {}", ui.getWorldType().preset() == null ? "-" : ui.getWorldType().preset().unwrapKey().map(Object::toString).orElse("?"));
                ui.setWorldType(new WorldCreationUiState.WorldTypeEntry(holder));
                ui.setSeed("12345");
                editorStep = 1;
                editorWait = 0;
            }
            return;
        }
        if (editorStep == 1) {
            if (++editorWait < 10) {
                return;
            }
            if (mc.screen instanceof CreateWorldScreen cws) {
                mc.setScreen(new TerrainEditorScreen(cws, cws.getUiState().getSettings()));
                editorStep = 2;
                editorWait = 0;
            }
            return;
        }
        if (!(mc.screen instanceof TerrainEditorScreen ed)) {
            return;
        }
        int preset = editorStep - 2;
        if (preset == 5 || preset == 6) {
            // Vistas del mapa sobre la isla volcánica y el valle de lava más cercanos (preajuste Standard)
            if (editorWait == 0) {
                ed.applyPresetIndex(0);
                ed.setTab(TerrainSettings.Tab.FORMATIONS);
                TerrainEngine e = MapPreview.lastEngine != null ? MapPreview.lastEngine : TerrainEngine.get(TerrainSettings.DEFAULT, 12345L);
                int kind = preset == 5 ? 2 : 3;
                int R = kind == 2 ? 60000 : 20000;
                java.util.List<int[]> l = e.volcanicCenters(kind, -R, -R, R, R);
                l.sort((a, b) -> Double.compare(Math.hypot(a[0], a[1]), Math.hypot(b[0], b[1])));
                if (!l.isEmpty()) {
                    int[] c = l.get(0);
                    ed.setView(c[0], c[1], kind == 2 ? 2400 : 900);
                    ComfysTerrain.LOGGER.info("[DevTerrainTest] editor: vista {} en {},{}", kind == 2 ? "isla" : "valle", c[0], c[1]);
                }
            }
            editorWait++;
            if ((editorWait > 40 && ed.previewReady()) || editorWait > 1200) {
                String file = "comfysterrain-editor-" + (preset == 5 ? "isla" : "valle") + ".png";
                Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), c -> {
                });
                editorStep++;
                editorWait = 0;
            }
            return;
        }
        if (preset >= 7 || preset >= ed.presetCount() && preset < 5) {
            ComfysTerrain.LOGGER.info("[DevTerrainTest] FIN editor");
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            editorStep = 999;
            return;
        }
        if (editorWait == 0) {
            ed.applyPresetIndex(preset);
            ed.setTab(TerrainSettings.Tab.values()[preset % TerrainSettings.Tab.values().length]);
        }
        editorWait++;
        if ((editorWait > 20 && ed.previewReady() && editorWait > 40) || editorWait > 1200) {
            String file = "comfysterrain-editor-" + preset + ".png";
            Screenshot.grab(mc.gameDirectory, file, mc.getMainRenderTarget(), c -> {
            });
            ComfysTerrain.LOGGER.info("[DevTerrainTest] captura {} tras {} ticks", file, editorWait);
            editorStep++;
            editorWait = 0;
        }
    }
}
