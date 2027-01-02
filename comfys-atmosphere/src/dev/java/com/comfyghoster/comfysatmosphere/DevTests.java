package com.comfyghoster.comfysatmosphere;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;
import com.comfyghoster.comfysatmosphere.shadow.ShadowMap;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import static com.comfyghoster.comfysatmosphere.DevKit.*;

// PRUEBAS AUTOMÁTICAS (herramienta de desarrollo). Viven en src/dev: solo existen con runClient y no van en el jar publicado. Se
// enganchan solas (@EventBusSubscriber, al preparar el cliente): el mod no las llama.
// Con el archivo run/comfysatmosphere-sombras.txt, al llegar al menú abre un mundo nuevo (sin borrar los de antes), va a una llanura,
// aplana un trozo y monta una escena de prueba (muro con antorcha, pilar, valla, cristal, roble y estanque). Luego saca capturas desde el
// mismo sitio (run/screenshots/comfysatmosphere-*.png) por la mañana, a mediodía, por la tarde, al atardecer y de noche, cada una con
// sombras y sin ellas ("-sin") para comparar, y sigue con el agua y el fuego. En el registro ("[DevTests]") apunta cuántas mallas hay y
// lo que tarda dibujar el mapa de sombras.
// Con otro archivo más, run/comfysatmosphere-<prueba>.txt, tras montar la escena salta a esa prueba (una clase Dev...Test por prueba;
// lo que comparten está en DevKit). run/mantener-abierto.txt deja el juego abierto al terminar
@net.neoforged.fml.common.EventBusSubscriber(modid = ComfysAtmosphere.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class DevTests {
    private DevTests() {
    }

    @net.neoforged.bus.api.SubscribeEvent
    static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        init();
    }

    private static final String WORLD = "comfysatmosphere-prueba";

    private static final String[] HOURS = { "manana", "mediodia", "tarde", "atardecer", "noche" };

    private static final long[] TIMES = { 2500L, 6000L, 9500L, 11600L, 18000L };

    private static final int FIRST = 200;

    private static final int STEP = 120;

    // Una prueba: su archivo (run/comfysatmosphere-<marker>.txt), en qué tick empieza (contado desde el del fuego, "fire" en tick) y qué hace
    // cada tick (s = ticks desde que empezó). Van de la última a la primera: a partir de su tick, se hace la primera de la lista que toque
    private interface Step {
        void run(Minecraft mc, MinecraftServer server, UUID id, int s);
    }

    private record Test(String marker, int offset, Step step) {
    }

    private static final java.util.List<Test> TESTS = java.util.List.of(
            new Test("oleaje", 180000, DevSwellTest::run),
            // el color de las nubes del horizonte con el estilo turquesa (foto del usuario, 2027-01-01)
            // el recorte de lo que no se ve (2027-01-01)
            new Test("arrastre", 160000, DevWaterPushTest::run),
            new Test("nado", 150000, DevSwimCurrentTest::run),
            new Test("recorte", 132000, DevCullTest::run),
            // las olas de agua segun el viento y el tipo de agua (2027-01-01)
            new Test("corriente", 130000, DevCurrentTest::run),
            new Test("aguas", 128000, DevWaterKindsTest::run),
            new Test("neblinanubes", 124000, DevCloudHazeTest::run),
            // la resolucion 3D (2026-12-30): escalas, con y sin interfaces, menus, cambio de ventana y FPS
            new Test("resol", 120000, DevResolutionTest::run),
            // las rayas de televisor (2026-12-30): barranco de piedra, quitando un efecto cada vez
            new Test("rejilla", 116000, DevGridTest::run),
            // las motas y bordes blancos en la niebla de la selva (foto del usuario, 2026-12-28)
            new Test("ruido", 112000, DevFogNoiseTest::run),
            // el preajuste Maximo en 6 escenas y lo que cuestan las sombras de las nubes (2026-12-25)
            new Test("maximo", 110000, DevMaxTest::run),
            // las rayas negras desde lo alto y la lejania fea (fotos del usuario, 2026-12-25)
            new Test("rayas", 108000, DevStripesTest::run),
            // las sombras de las nubes vistas desde el suelo, con el jugador (2026-12-25): llanura, ráfaga, estilos, tarde, mano y bosque
            new Test("sombrasuelo", 107000, DevCloudShadowGroundTest::run),
            // los eventos de nubes con sus comandos (2026-12-25): círculo, cielo y camino despejados, con los tres estilos
            new Test("eventosnubes", 105000, DevCloudEventsTest::run),
            // las olas que suben a la orilla (2026-12-24): playa con viento a lo largo de una ola, con tormenta y sin la opción
            new Test("olasorilla", 103000, DevShoreWavesTest::run),
            // las estelas de viento y el polvo (2026-12-24): llanura con viento fuerte, brisa, desierto a contraluz, tormenta y bajo tierra
            new Test("estelas", 101000, DevWindStreaksTest::run),
            // las luces dinámicas propias: antorcha en la mano junto a un muro, moviéndose, de almas, tirada y en primera persona
            new Test("lucesdin", 99000, DevDynLightTest::run),
            // el suavizado de bordes en un bosque: sin él, FXAA, SMAA, con el enfoque y las máscaras de dónde suaviza
            new Test("suavizado", 97000, DevSmoothingTest::run),
            // las "franjas de televisor viejo" (2026-12-21) junto al agua, con la config tal cual y apagando una opción cada vez
            new Test("franjas", 95000, DevStripesTest::run),
            // un cubo de hojas en el aire con el cielo detrás (las "hojas de dentro" de Comfy's Compat)
            new Test("hojas", 90000, DevLeavesTest::run),
            // el estilo ilustrado en una selva en tercera persona (vestido de verde: el caso difícil del contorno) y bajo el agua
            new Test("trazo", 80000, DevIllustratedTest::run),
            // la luz volumétrica y la exposición automática en un bosque por la mañana
            new Test("volumetrica", 60000, DevVolumetricLightTest::run),
            // la niebla de dentro de una nube, con bloques a 4, 8, 12 y 16 (2027-01-02)
            new Test("nubedentro", 42000, DevCloudShadowsTest::inside),
            // las sombras de las nubes sobre el suelo a mediodía
            new Test("sombranubes", 40000, DevCloudShadowsTest::run),
            // el paisaje lejano con el preset Máximo (tercera y primera persona, y sin desenfoque)
            new Test("lejania", 36000, DevDistanceTest::run),
            // los tres estilos de nubes de día, al atardecer y desde arriba
            new Test("nubesestilos", 35000, DevCloudStylesTest::run),
            // las olas del mar: con sol, sin olas, tormenta, atardecer y a ras del agua
            new Test("olas", 30000, DevWavesTest::run),
            // las plantas que se mecen, el empuje al tocarlas, vendaval y remolino
            new Test("viento", 20000, DevWindTest::run),
            // estrellas, auroras, eventos del cielo, planetas, luna de sangre y lluvia
            new Test("cielo2", 12000, DevSkyEventsTest::run),
            // oclusión, sombras de contacto, contornos y desenfoque de profundidad
            new Test("profundidad", 11000, DevDepthTest::run),
            // la niebla propia en pantano, desierto y taiga nevada
            new Test("niebla", 10000, DevFogTest::run),
            // el cielo nocturno en todas direcciones, con luna llena y al anochecer
            new Test("cielo", 9000, DevSkyTest::run),
            // la luz de borde al atardecer y de noche con un fuego detrás
            new Test("borde", 8000, DevRimLightTest::run),
            // el brillo de las fuentes de luz de noche
            new Test("brillo", 7000, DevGlowTest::run),
            // las nubes a varias horas, con lluvia, de noche y desde encima
            new Test("nubes", 6000, DevCloudsTest::run),
            // cuánto cuesta en la gráfica cada efecto, con cada preset
            new Test("coste", 5000, DevCostTest::run),
            // saltos lejos (llegan trozos de mundo nuevos) midiendo lo que tardan las mallas de sombra
            new Test("viaje", 4000, DevTravelTest::run),
            // las salas bajo tierra (la niebla y la luz de las cuevas)
            new Test("cueva", 3200, DevCaveTest::run),
            // los estilos visuales y los presets de gráficos
            new Test("estilos", 2000, DevStylesTest::run),
            // el fuego: ardiendo de noche, recién apagado y lo chamuscado de día
            new Test("fuego", 0, DevFireTest::run),
            // el agua a mediodía (360 ticks antes que el fuego: va justo tras el giro y la luz cinemática)
            new Test("agua", -360, DevWaterTest::run));

    static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        // (la niebla con la que se dibuja el terreno, para la prueba de las cuevas)
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, event -> {
            if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS) {
                fogStart = com.mojang.blaze3d.systems.RenderSystem.getShaderFogStart();
                fogEnd = com.mojang.blaze3d.systems.RenderSystem.getShaderFogEnd();
                fogColor = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor().clone();
            }
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // Girar la cámara un poco en cada fotograma (como al mover el ratón), para probar el desenfoque de movimiento
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, event -> {
            Minecraft mc = Minecraft.getInstance();
            if (spinning && mc.player != null) {
                mc.player.turn(spinSpeed, 0.0);
            }
            // (prueba de las franjas: un número fijo de FOTOGRAMAS girando y la captura en el último, para comparar igual con igual)
            if (spinFrames > 0 && mc.player != null) {
                mc.player.turn(spinSpeed, 0.0);
                spinFrames--;
                spinShotNow = spinFrames == 0;
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> {
            if (spinShotNow) {
                spinShotNow = false;
                shot(Minecraft.getInstance(), spinShot);
            }
        });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            // (el menú principal de Minecraft o el de Comfy's Tales, si está en run/mods)
            boolean title = mc.screen instanceof TitleScreen || (mc.screen != null
                    && (mc.screen.getClass().getSimpleName().equals("StoryTitleScreen") || mc.screen.getClass().getSimpleName().equals("IntroScreen")));
            if (title && mc.level == null && (new File(mc.gameDirectory, "comfysatmosphere-sombras.txt").exists())) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (menuTicks >= 0) {
            DevMenuTest.run(mc);
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        // Con run/comfysatmosphere-menu.txt: salir del mundo al menú principal y mirar si se ve (pantalla negra con Distant Horizons)
        // (con Comfy's Tales en run/mods: se elige raza, o el creador de personaje deja el servidor en pausa y no termina de guardar)
        if (t == 30 && (new File(mc.gameDirectory, "comfysatmosphere-menu.txt").exists())) {
            MinecraftServer s0 = mc.getSingleplayerServer();
            UUID me = mc.player.getUUID();
            if (s0 != null) {
                onServer(s0, me, p -> {
                    try {
                        Class.forName("com.comfyghoster.comfystales.ServerRaces").getMethod("choose", ServerPlayer.class, String.class).invoke(null, p, "human");
                    } catch (ReflectiveOperationException | LinkageError e) {
                        ComfysAtmosphere.LOGGER.info("[DevTests] menu: sin Comfy's Tales");
                    }
                });
            }
        }
        if (t == 200 && (new File(mc.gameDirectory, "comfysatmosphere-menu.txt").exists())) {
            shot(mc, "menu-antes");
            ComfysAtmosphere.LOGGER.info("[DevTests] antes de salir: blit programa {} | BLIT_SCREEN {}", mc.gameRenderer.blitShader.getId(),
                    describeImmediate(com.mojang.blaze3d.vertex.DefaultVertexFormat.BLIT_SCREEN));
            menuTicks = 0;
            return;
        }
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = mc.player.getUUID();
        switch (t) {
            case 10 -> {
                ComfysAtmosphere.LOGGER.info("[DevTests] grafica: {}", com.mojang.blaze3d.platform.GlUtil.getRenderer());
                mc.options.hideGui = true;
                // Sin límite de fotogramas, para medir lo que cuestan las sombras
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(260);
                mc.getWindow().updateVsync(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setWeatherParameters(999999, 0, false, false);
                });
            }
            case 20 -> travel(server, id, Biomes.PLAINS, TIMES[0]);
            case 50 -> onServer(server, id, DevTests::buildScene);
            case 55, 110 -> view(server, id);
            default -> {
            }
        }
        // Las capturas: cada hora con sombras y luego sin ellas (desde el mismo sitio, para comparar)
        for (int i = 0; i < HOURS.length; i++) {
            int at = FIRST + i * STEP;
            if (t == at - 60) {
                time(server, id, TIMES[i]);
                Config.SHADOWS.set(true);
            } else if (t == at) {
                shot(mc, HOURS[i]);
            } else if (t == at + 2) {
                Config.SHADOWS.set(false);
            } else if (t == at + 40) {
                shot(mc, HOURS[i] + "-sin");
            }
        }
        // El desenfoque de movimiento: a mediodía, girando la cámara deprisa (30 grados por tick), con él y sin él
        int end = FIRST + HOURS.length * STEP;
        int fire = end + 600;
        // Con run/comfysatmosphere-<prueba>.txt: a los 120 ticks se salta a esa prueba; desde su tick, se hace ella (ver TESTS). Sin
        // ninguno, siguen el agua y el fuego tras las horas (y antes, a "end", el giro y la luz cinemática de abajo)
        for (Test test : TESTS) {
            int at = fire + test.offset();
            if (t == 120 && test.marker() != null && new File(mc.gameDirectory, "comfysatmosphere-" + test.marker() + ".txt").exists()) {
                ticks = at - 1;
                return;
            }
            if (t >= at) {
                test.step().run(mc, server, id, t - at);
                return;
            }
        }
        // Con run/comfysatmosphere-cine.txt se salta todo lo anterior: directo a la luz cinemática
        if (t == 120 && new File(mc.gameDirectory, "comfysatmosphere-cine.txt").exists()) {
            ticks = end + 89;
            return;
        }
        if (t == end) {
            Config.SHADOWS.set(true);
            time(server, id, 6000L);
        }
        // (se gira en cada fotograma, como con el ratón: ver init)
        spinning = t >= end + 40 && t < end + 52 || t >= end + 70 && t < end + 82;
        if (t == end + 50) {
            shot(mc, "giro");
        } else if (t == end + 60) {
            Config.MOTION_BLUR.set(false);
        } else if (t == end + 80) {
            shot(mc, "giro-sin");
        } else if (t == end + 90) {
            Config.MOTION_BLUR.set(true);
            // La luz cinemática: al atardecer, al este del roble y mirando al oeste (al sol) a través de su copa
            time(server, id, 11300L);
            onServer(server, id, p -> {
                if (spot != null) {
                    p.teleportTo(p.serverLevel(), spot.getX() - 1.5, spot.getY() + 2.0, spot.getZ() - 5.5, 90.0f, -14.0f);
                }
            });
        } else if (t == end + 150) {
            shot(mc, "cine");
        } else if (t == end + 152) {
            Config.SUN_RAYS.set(false);
            Config.BLOOM.set(false);
            Config.CINEMATIC_COLOR.set(false);
            Config.VIGNETTE.set(0.0);
        } else if (t == end + 170) {
            shot(mc, "cine-sin");
        } else if (t == end + 172) {
            Config.SUN_RAYS.set(true);
            Config.BLOOM.set(true);
            Config.CINEMATIC_COLOR.set(true);
            Config.VIGNETTE.set(0.3);
            // Y a mediodía mirando al cielo, para ver el bloom alrededor del sol
            time(server, id, 5000L);
            onServer(server, id, p -> {
                if (spot != null) {
                    p.teleportTo(p.serverLevel(), spot.getX() + 0.5, spot.getY() + 2.0, spot.getZ() + 0.5, -90.0f, -60.0f);
                }
            });
        } else if (t == end + 220) {
            shot(mc, "cine-cielo");
        } else if (t == end + 230) {
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    private static boolean spinShotNow;

    // La escena de prueba en el sitio: el suelo aplanado (25 x 25), un muro de piedra (con una antorcha en su cara de la sombra), un
    // pilar de tronco, una valla, dos cristales, un roble y un estanque
    private static void buildScene(ServerPlayer p) {
        if (spot == null) {
            return;
        }
        ServerLevel level = p.serverLevel();
        BlockPos base = spot.below();
        for (int x = -12; x <= 12; x++) {
            for (int z = -12; z <= 12; z++) {
                for (int y = -3; y <= 16; y++) {
                    BlockState state = y < 0 ? Blocks.DIRT.defaultBlockState()
                            : y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    level.setBlock(base.offset(x, y, z), state, 2);
                }
            }
        }
        // El muro va de norte a sur, al este del centro: el sol de la mañana le da por el este y la antorcha queda en su cara oeste
        for (int z = -3; z <= 3; z++) {
            for (int y = 1; y <= 4; y++) {
                level.setBlock(base.offset(3, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            }
        }
        level.setBlock(base.offset(2, 3, 0), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST), 2);
        for (int y = 1; y <= 6; y++) {
            level.setBlock(base.offset(-4, y, -2), Blocks.OAK_LOG.defaultBlockState(), 2);
        }
        for (int x = -3; x <= 0; x++) {
            level.setBlock(base.offset(x, 1, 4), Blocks.OAK_FENCE.defaultBlockState(), 2);
        }
        level.setBlock(base.offset(-1, 1, 1), Blocks.GLASS.defaultBlockState(), 2);
        level.setBlock(base.offset(-1, 2, 1), Blocks.GLASS.defaultBlockState(), 2);
        // El estanque (x -10 a -4, z 1 a 8): rodeado de una playa de arena y cada vez más hondo hacia el centro (1, 2 y 3 bloques), para
        // ver la espuma de la orilla, el agua clara y las cáusticas del fondo
        for (int x = -11; x <= -3; x++) {
            for (int z = 0; z <= 9; z++) {
                int edge = Math.min(Math.min(x + 10, -4 - x), Math.min(z - 1, 8 - z));
                if (edge < 0) {
                    level.setBlock(base.offset(x, 0, z), Blocks.SAND.defaultBlockState(), 2);
                    continue;
                }
                int depth = Math.min(edge + 1, 3);
                for (int y = 0; y > -depth; y--) {
                    level.setBlock(base.offset(x, y, z), Blocks.WATER.defaultBlockState(), 2);
                }
                level.setBlock(base.offset(x, -depth, z), Blocks.SAND.defaultBlockState(), 2);
            }
        }
        level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolderOrThrow(TreeFeatures.OAK).value()
                .place(level, level.getChunkSource().getGenerator(), level.random, base.offset(-7, 1, -6));
        // Las entidades: una vaca bajo el roble y otra al aire libre, un soporte con armadura junto a la cara del muro de la sombra de la
        // mañana, y un cofre al sol
        cow(level, base.offset(-6, 1, -5), 120.0f);
        cow(level, base.offset(-2, 1, -8), 90.0f);
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        if (stand != null) {
            stand.moveTo(base.getX() + 1.5, base.getY() + 1, base.getZ() - 0.5, 180.0f, 0.0f);
            stand.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            stand.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            level.addFreshEntity(stand);
        }
        level.setBlock(base.offset(6, 1, -5), Blocks.CHEST.defaultBlockState(), 2);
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
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20261120L, true, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }
}
