package com.comfyghoster.comfystales.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.ModAttachments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerRaces;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
// run/comfystales-preview.txt. Hace capturas en run/screenshots/ y cierra el juego. En el jar del modpack no hace nada.
// Lo que hace depende del texto del archivo:
// - "pantalla": abre la pantalla de elección, corre a saltitos y deja de correr en lo alto de un brinco
// - "mundo": entra en un mundo plano de pruebas siendo elfo, corre en diagonal con la cámara de frente y para
public final class DevPreview {
    private static final String WORLD = "comfystales-test";
    private static int ticks = -1;
    private static int stopTick = -1;
    private static String mode = "";
    private static RaceScreen screen;

    private DevPreview() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (ticks < 0) {
            File file = new File(minecraft.gameDirectory, "comfystales-preview.txt");
            if ((minecraft.screen instanceof TitleScreen || minecraft.screen instanceof StoryTitleScreen) && file.exists()) {
                try {
                    mode = Files.readString(file.toPath()).trim();
                } catch (IOException e) {
                    mode = "pantalla";
                }
                ticks = 0;
                if (mode.startsWith("mundo") || mode.startsWith("habilidades") || mode.startsWith("pausa") || mode.startsWith("baston")) {
                    openWorld(minecraft);
                } else if (mode.startsWith("ajustes")) {
                    // La lista de ajustes con el estilo del menú, y luego una de las pantallas de Minecraft por dentro
                    minecraft.setScreen(new StoryTitleScreen(StoryTitleScreen.Mode.OPTIONS, new StoryTitleScreen()));
                } else if (mode.startsWith("panorama")) {
                    DevPanorama.open(minecraft);
                } else if (mode.startsWith("menu")) {
                    // El menú principal de historia: se queda como está y se le hace una captura
                    if (!(minecraft.screen instanceof StoryTitleScreen)) {
                        minecraft.setScreen(new StoryTitleScreen());
                    }
                } else {
                    screen = new RaceScreen(true);
                    minecraft.setScreen(screen);
                }
            }
            return;
        }
        if (mode.startsWith("habilidades")) {
            if (minecraft.player != null && minecraft.level != null) {
                abilitiesTick(minecraft);
            }
        } else if (mode.startsWith("baston")) {
            if (minecraft.player != null && minecraft.level != null) {
                staffTick(minecraft);
            }
        } else if (mode.startsWith("mundo")) {
            worldTick(minecraft);
        } else if (mode.startsWith("pausa")) {
            // El menú de pausa de Minecraft (con el estilo de botones del mod), dentro de un mundo, y luego los ajustes
            if (minecraft.player != null && minecraft.level != null) {
                ticks++;
                if (ticks == 60) {
                    minecraft.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
                } else if (ticks == 120) {
                    shot(minecraft, "pausa");
                    // Opciones desde la pausa: tiene que abrir la lista de ajustes del mod
                    minecraft.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(minecraft.screen, minecraft.options));
                } else if (ticks == 180) {
                    shot(minecraft, "pausa-ajustes");
                } else if (ticks > 190) {
                    minecraft.stop();
                }
            }
        } else if (mode.startsWith("ajustes")) {
            ticks++;
            if (ticks == 100) {
                shot(minecraft, "ajustes");
                minecraft.setScreen(new net.minecraft.client.gui.screens.options.SoundOptionsScreen(minecraft.screen, minecraft.options));
            } else if (ticks == 160) {
                shot(minecraft, "ajustes-sonido");
                minecraft.setScreen(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(minecraft.screen, minecraft, minecraft.options));
            } else if (ticks == 220) {
                shot(minecraft, "ajustes-video");
            } else if (ticks > 230) {
                minecraft.stop();
            }
        } else if (mode.startsWith("panorama")) {
            DevPanorama.tick(minecraft);
        } else if (mode.startsWith("menu")) {
            ticks++;
            // (el texto de créditos y la capa con viento van cambiando: varias capturas a lo largo de unos 12 segundos)
            if (ticks == 60) {
                shot(minecraft, "menu-inicio");
            } else if (ticks == 130) {
                shot(minecraft, "menu");
            } else if (ticks == 145) {
                shot(minecraft, "menu-2");
            } else if (ticks == 160) {
                shot(minecraft, "menu-3");
            } else if (ticks == 175) {
                shot(minecraft, "menu-4");
            } else if (ticks == 190) {
                shot(minecraft, "menu-5");
            } else if (ticks > 200) {
                minecraft.stop();
            }
        } else {
            screenTick(minecraft);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Pantalla de elección: parar de correr en pleno vuelo

    private static void screenTick(Minecraft minecraft) {
        ticks++;
        // El aspecto (orejas y manto): de frente, de espaldas y de perfil, quieto (tras la reverencia y la carga)
        switch (ticks) {
            case 60 -> shot(minecraft, "humano");
            case 61 -> screen.devSelect(Races.ELF);
            case 80 -> shot(minecraft, "aspecto-frente");
            case 81 -> screen.devView(180.0f);
            case 100 -> shot(minecraft, "aspecto-espalda");
            case 101 -> screen.devView(90.0f);
            case 120 -> shot(minecraft, "aspecto-perfil");
            case 121 -> screen.devView(0.0f);
            default -> {
            }
        }
        if (stopTick < 0) {
            if (ticks > 130) {
                screen.forcedPreview = Races.PREVIEW_RUN;
            }
            // El arranque y el primer brinco (cada 2 ticks desde que empieza a correr)
            if (ticks >= 132 && ticks <= 154 && ticks % 2 == 0) {
                shot(minecraft, "carrera-" + (ticks - 132) / 2);
            }
            if (ticks >= 170 && screen.devAir() > 0.9f) {
                stopTick = ticks;
                shot(minecraft, "parar-0");
                screen.forcedPreview = null;
            }
            return;
        }
        int n = ticks - stopTick;
        if (n <= 14) {
            shot(minecraft, "parar-" + n);
        } else {
            minecraft.stop();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Mundo de pruebas

    private static void openWorld(Minecraft minecraft) {
        if (minecraft.getLevelSource().levelExists(WORLD)) {
            minecraft.createWorldOpenFlows().openWorld(WORLD, () -> minecraft.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules,
                WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Prueba de habilidades: Raíces sobre unos husks (y una vaca, que no debe quedar atrapada), Hijo del bosque (crecer
    // el trigo agachado y recuperar vida de día sobre la hierba). En creativo para que los husks no ataquen

    private static int abilityTicks = -1;
    private static final double TEST_X = -40.5;
    private static final double TEST_Z = -40.5;

    private static void abilitiesTick(Minecraft minecraft) {
        abilityTicks++;
        int t = abilityTicks;
        minecraft.options.pauseOnLostFocus = false;
        MinecraftServer server = minecraft.getSingleplayerServer();
        java.util.UUID id = minecraft.player.getUUID();
        if (t >= 6 && minecraft.screen != null) {
            minecraft.setScreen(null);
        }
        if (t == 5 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) {
                    return;
                }
                var level = player.serverLevel();
                player.setData(ModAttachments.CAN_CHOOSE, true);
                ServerRaces.choose(player, Races.ELF.id());
                player.setGameMode(GameType.CREATIVE);
                level.setDayTime(6000L);
                server.setDifficulty(Difficulty.EASY, true);
                // Un claro limpio: suelo de hierba y aire encima
                int y = -61;
                for (int dx = -8; dx <= 8; dx++) {
                    for (int dz = -8; dz <= 8; dz++) {
                        var pos = new net.minecraft.core.BlockPos((int) Math.floor(TEST_X) + dx, y, (int) Math.floor(TEST_Z) + dz);
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        for (int up = 1; up <= 4; up++) {
                            level.setBlock(pos.above(up), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                player.teleportTo(level, TEST_X, -60.0, TEST_Z, 180.0f, 10.0f);
            });
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 20 && server != null) {
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) {
                    return;
                }
                var level = player.serverLevel();
                // Trigo recién plantado al lado (tierra de cultivo con agua cerca)
                for (int i = 0; i < 3; i++) {
                    var farm = net.minecraft.core.BlockPos.containing(TEST_X + 2, -61, TEST_Z - 1 + i);
                    level.setBlock(farm, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE, 7), 2);
                    level.setBlock(farm.above(), net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState(), 2);
                }
                // Husks alrededor (no se queman de día) y una vaca
                double[][] spots = {{3, 2}, {-3, 2}, {0, 3.5}, {-2.5, -2.5}};
                for (int i = 0; i < spots.length; i++) {
                    var type = i == 3 ? net.minecraft.world.entity.EntityType.COW : net.minecraft.world.entity.EntityType.HUSK;
                    var mob = type.create(level);
                    if (mob != null) {
                        mob.moveTo(TEST_X + spots[i][0], -60.0, TEST_Z + spots[i][1], 0.0f, 0.0f);
                        level.addFreshEntity(mob);
                    }
                }
                player.setHealth(10.0f);
                // Comida a la mitad y sin saturación: así Minecraft no regenera por su cuenta (solo el Hijo del bosque)
                player.getFoodData().setFoodLevel(10);
                player.getFoodData().setSaturation(0.0f);
                ComfysTales.LOGGER.info("[DevPreview] trigo antes: {}", wheatAges(level));
            });
        }
        if (t == 50) {
            ComfysTales.LOGGER.info("[DevPreview] lanzando Raíces (Ctrl+F)");
            ClientAbilities.tryUse(minecraft);
        }
        if (t >= 50 && t <= 64 && t % 2 == 0) {
            shot(minecraft, "raices-" + (t - 50) / 2);
        }
        if ((t == 56 || t == 90 || t == 115) && server != null) {
            int when = t;
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player == null) {
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (var entity : player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        player.getBoundingBox().inflate(8))) {
                    if (entity != player) {
                        sb.append(entity.getType().getDescription().getString()).append(entity.hasEffect(com.comfyghoster.comfystales.ModEffects.ROOTED)
                                ? " ENRAIZADO " : " libre ").append(String.format("(%.1f, %.1f) ", entity.getX(), entity.getZ()));
                    }
                }
                ComfysTales.LOGGER.info("[DevPreview] t={} {}", when, sb);
            });
        }
        if (t == 70) {
            shot(minecraft, "raices-hud");
        }
        if (t == 75) {
            ClientAbilities.tryUse(minecraft);
        }
        // Agachado y quieto junto al trigo
        minecraft.options.keyShift.setDown(t >= 80 && t < 200);
        if (t % 40 == 0 && t >= 80 && server != null) {
            int when = t;
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(id);
                if (player != null) {
                    ComfysTales.LOGGER.info("[DevPreview] t={} vida={} trigo={}", when, player.getHealth(), wheatAges(player.serverLevel()));
                }
            });
        }
        if (t == 150) {
            shot(minecraft, "agachado");
        }
        if (t == 210) {
            minecraft.options.keyShift.setDown(false);
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
            minecraft.stop();
        }
    }

    private static String wheatAges(net.minecraft.server.level.ServerLevel level) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            var state = level.getBlockState(net.minecraft.core.BlockPos.containing(TEST_X + 2, -60, TEST_Z - 1 + i));
            int age = state.hasProperty(net.minecraft.world.level.block.CropBlock.AGE) ? state.getValue(net.minecraft.world.level.block.CropBlock.AGE) : -1;
            sb.append(age).append(' ');
        }
        return sb.toString();
    }

    private static int movesTried;
    private static int lastMoveTry;
    private static int collisions;
    private static int sprintLost;

    // Terreno escalonado en diagonal delante del jugador (por donde va a correr): sube de medio en medio bloque con
    // losas, como con Countered's Terrain Slabs, hasta 2,5 bloques, y vuelve a bajar de golpe
    private static void buildSteps(Minecraft minecraft) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null || minecraft.player == null) {
            return;
        }
        java.util.UUID id = minecraft.player.getUUID();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                return;
            }
            var level = player.serverLevel();
            int px = player.getBlockX();
            int py = player.getBlockY();
            int pz = player.getBlockZ();
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            var slab = net.minecraft.world.level.block.Blocks.STONE_SLAB.defaultBlockState();
            var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            for (int dx = -2; dx <= 60; dx++) {
                for (int dz = -2; dz <= 60; dz++) {
                    int halves = dx < 3 || dz < 3 ? 0 : ((dx + dz) / 5) % 6;
                    for (int dy = 0; dy < 4; dy++) {
                        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(px + dx, py + dy, pz + dz);
                        var state = dy < halves / 2 ? stone : (dy == halves / 2 && halves % 2 == 1 ? slab : air);
                        level.setBlock(pos, state, 2);
                    }
                }
            }
        });
    }

    private static int inWorld = -1;
    private static int hopAir;
    private static double hopStartY;
    private static double hopPeak;
    private static double runStartX;
    private static double runStartZ;

    private static void worldTick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        inWorld++;
        int t = inWorld;
        minecraft.options.pauseOnLostFocus = false;
        if (t == 5) {
            // Hacerse elfo (en el servidor del mundo) y dejarlo de día; cámara de frente
            MinecraftServer server = minecraft.getSingleplayerServer();
            java.util.UUID id = minecraft.player.getUUID();
            if (server != null) {
                server.execute(() -> {
                    ServerPlayer player = server.getPlayerList().getPlayer(id);
                    if (player != null) {
                        player.setData(ModAttachments.CAN_CHOOSE, true);
                        ServerRaces.choose(player, Races.ELF.id());
                        player.serverLevel().setDayTime(6000L);
                        player.setGameMode(GameType.SURVIVAL);
                    }
                });
            }
            minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 10) {
            buildSteps(minecraft);
        }
        // Con Comfy's Movements: pulsar Q (dash) y luego E (esquive) en pleno brinco, y ver qué pasa
        if (t >= 120 && movesTried < 2 && stopTick < 0 && !minecraft.player.onGround()
                && DeerStepAnimator.devAir(minecraft.player) > 0.4f && t - lastMoveTry > 40) {
            String key = movesTried == 0 ? "key.keyboard.e" : "key.keyboard.q";
            ComfysTales.LOGGER.info("[DevPreview] pulsando {} en el aire: vel={} sprint={} ocupado={}", key,
                    minecraft.player.getDeltaMovement(), minecraft.player.isSprinting(), MovementsCompat.isBusy(minecraft.player));
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(key));
            movesTried++;
            lastMoveTry = t;
        }
        if (lastMoveTry > 0 && t - lastMoveTry >= 1 && t - lastMoveTry <= 4) {
            ComfysTales.LOGGER.info("[DevPreview]   +{} ticks: vel={} suelo={} ocupado={}", t - lastMoveTry,
                    minecraft.player.getDeltaMovement(), minecraft.player.onGround(), MovementsCompat.isBusy(minecraft.player));
        }
        // Contar choques de frente y veces que deja de correr sin soltar las teclas
        if (t >= 50 && stopTick < 0) {
            if (minecraft.player.horizontalCollision) {
                collisions++;
            }
            if (!minecraft.player.isSprinting()) {
                sprintLost++;
            }
            if (t % 40 == 0) {
                ComfysTales.LOGGER.info("[DevPreview] t={} altura={} choques={} sin correr={}", t,
                        String.format("%.2f", minecraft.player.getY()), collisions, sprintLost);
            }
        }
        if (t >= 6 && minecraft.screen != null) {
            minecraft.setScreen(null);
        }
        if (t == 40) {
            minecraft.player.setYRot(0.0f);
            minecraft.player.setXRot(10.0f);
        }
        // Correr en diagonal (adelante + izquierda) para que se vean las piernas de lado. Desde el tick 110, se sueltan
        // las teclas en cuanto va en lo alto de un brinco
        if (stopTick < 0 && t >= 170 && DeerStepAnimator.devAir(minecraft.player) > 0.75f) {
            stopTick = t;
        }
        boolean run = t >= 45 && stopTick < 0;
        minecraft.options.keyUp.setDown(run);
        minecraft.options.keyLeft.setDown(run);
        if (run) {
            minecraft.player.setSprinting(true);
        }
        // Medir los brincos: altura, ticks en el aire y velocidad media
        if (t >= 45 && stopTick < 0) {
            if (!minecraft.player.onGround()) {
                if (hopAir == 0) {
                    hopStartY = minecraft.player.yo;
                    hopPeak = 0.0;
                }
                hopAir++;
                hopPeak = Math.max(hopPeak, minecraft.player.getY() - hopStartY);
            } else if (hopAir > 0) {
                ComfysTales.LOGGER.info("[DevPreview] brinco: {} ticks en el aire, {} bloques de alto", hopAir,
                        String.format("%.2f", hopPeak));
                hopAir = 0;
            }
            if (t == 60) {
                runStartX = minecraft.player.getX();
                runStartZ = minecraft.player.getZ();
            }
            if (t == 100) {
                double ddx = minecraft.player.getX() - runStartX;
                double ddz = minecraft.player.getZ() - runStartZ;
                ComfysTales.LOGGER.info("[DevPreview] velocidad media en 2 s: {} bloques/s",
                        String.format("%.2f", Math.sqrt(ddx * ddx + ddz * ddz) / 2.0));
            }
        }
        if (t == 80) {
            var speed = minecraft.player.getAttribute(Attributes.MOVEMENT_SPEED);
            double dx = minecraft.player.getX() - minecraft.player.xo;
            double dz = minecraft.player.getZ() - minecraft.player.zo;
            ComfysTales.LOGGER.info("[DevPreview] raza={} corriendo={} velocidad(atributo)={} velocidad real={} bloques/s vida={}/{}",
                    ClientRaces.race(), minecraft.player.isSprinting(), speed == null ? -1 : speed.getValue(),
                    Math.sqrt(dx * dx + dz * dz) * 20.0, minecraft.player.getHealth(), minecraft.player.getMaxHealth());
        }
        // Al empezar a correr (las hojas se levantan del suelo)
        if (t >= 46 && t <= 56 && t % 2 == 0) {
            shot(minecraft, "mundo-arranque-" + (t - 46) / 2);
        }
        if (t >= 84 && t < 108 && t % 2 == 0) {
            shot(minecraft, "mundo-carrera-" + (t - 84) / 2);
        }
        // Al soltar las teclas: una captura por tick para ver cómo para
        if (stopTick >= 0 && t - stopTick <= 15) {
            shot(minecraft, "mundo-parar-" + (t - stopTick));
        }
        if ((stopTick >= 0 && t - stopTick == 25) || t == 300) {
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
            minecraft.stop();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // "baston": hacerse elfo (tiene que recibir el Bastón élfico) y fotografiarlo: de frente, de espaldas, de perfil, en primera
    // persona, en la barra y en el inventario (el icono 2D), en el suelo y de noche (el cristal y las runas brillan)

    private static int staffTicks = -1;
    private static boolean staffSideView;

    private static void staffTick(Minecraft minecraft) {
        int t = ++staffTicks;
        var player = minecraft.player;
        minecraft.options.pauseOnLostFocus = false;
        MinecraftServer server = minecraft.getSingleplayerServer();
        java.util.UUID id = player.getUUID();
        boolean inventoryShot = t >= 48 && t <= 52;
        if (t >= 3 && minecraft.screen != null && !inventoryShot) {
            minecraft.setScreen(null);
        }
        if (staffSideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        switch (t) {
            case 5 -> {
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) {
                            p.setData(ModAttachments.CAN_CHOOSE, true);
                            ServerRaces.choose(p, Races.ELF.id());
                            p.serverLevel().setDayTime(6000L);
                            p.setGameMode(GameType.CREATIVE);
                        }
                    });
                }
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                minecraft.options.hideGui = true;
                player.setXRot(5.0f);
            }
            case 20 -> ComfysTales.LOGGER.info("[DevPreview] en la mano: {}", player.getMainHandItem());
            case 25 -> shot(minecraft, "baston-frente");
            case 27 -> minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 31 -> shot(minecraft, "baston-espalda");
            case 32 -> staffSideView = true;
            case 36 -> shot(minecraft, "baston-perfil");
            case 37 -> {
                staffSideView = false;
                minecraft.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 41 -> shot(minecraft, "baston-primera");
            case 42 -> minecraft.options.hideGui = false;
            case 46 -> shot(minecraft, "baston-barra");
            case 47 -> minecraft.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(player));
            case 51 -> shot(minecraft, "baston-inventario");
            // Uno en el suelo, delante
            case 54 -> {
                minecraft.options.hideGui = true;
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                player.setXRot(35.0f);
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) {
                            var item = new net.minecraft.world.entity.item.ItemEntity(p.serverLevel(), p.getX(), p.getY() + 0.2,
                                    p.getZ() + 2.0, new net.minecraft.world.item.ItemStack(com.comfyghoster.comfystales.ModItems.ELF_STAFF.get()));
                            item.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                            item.setPickUpDelay(400);
                            p.serverLevel().addFreshEntity(item);
                        }
                    });
                }
            }
            case 66 -> shot(minecraft, "baston-suelo");
            // De noche: el cristal y las runas brillan
            case 67 -> {
                player.setXRot(5.0f);
                minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                if (server != null) {
                    server.execute(() -> server.overworld().setDayTime(18000L));
                }
            }
            case 75 -> shot(minecraft, "baston-noche");
            case 80 -> {
                minecraft.options.hideGui = false;
                minecraft.options.setCameraType(CameraType.FIRST_PERSON);
                minecraft.stop();
            }
            default -> {
            }
        }
    }

    private static void shot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, "comfystales-" + name + ".png", minecraft.getMainRenderTarget(),
                message -> ComfysTales.LOGGER.info("[DevPreview] {}", message.getString()));
    }
}
