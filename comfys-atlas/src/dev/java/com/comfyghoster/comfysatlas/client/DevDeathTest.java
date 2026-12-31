package com.comfyghoster.comfysatlas.client;

import java.io.File;
import java.util.function.Consumer;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.client.screen.AtlasScreen;
import com.comfyghoster.comfysatlas.network.DeathTeleportPayload;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysatlas-muertes.txt. Prueba las criaturas del
// mapa, el menú del clic derecho y el viaje a los puntos de muerte. Escribe "[DevDeathTest] OK/FALLO ..." y capturas comfysatlas-muertes-*
public final class DevDeathTest {
    private static final String WORLD = "comfysatlas-muertes";
    private static int step = -1;
    private static int wait;
    private static BlockPos death;
    private static BlockPos before;

    private DevDeathTest() {
    }

    static void init() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (step < 0) {
            if (mc.screen instanceof TitleScreen && mc.level == null && mc.getOverlay() == null
                    && new File(mc.gameDirectory, "comfysatlas-muertes.txt").exists()) {
                step = 0;
                wait = 60;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null || --wait > 0) {
            return;
        }
        mc.options.pauseOnLostFocus = false;
        wait = 20;
        switch (step++) {
            case 0 -> {
                mc.setScreen(null);
                mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
                check("mundo sin trucos", !mc.player.hasPermissions(2));
                // Con "lugares" en el archivo: solo el viaje a cualquier lugar del mapa
                try {
                    if (java.nio.file.Files.readString(new File(mc.gameDirectory, "comfysatlas-muertes.txt").toPath()).contains("lugares")) {
                        server(mc, p -> {
                            p.server.getPlayerList().setAllowCommandsForAllPlayers(true);
                            p.server.getPlayerList().sendPlayerPermissionLevel(p);
                            p.teleportTo(p.server.getLevel(Level.NETHER), 0.5, 70, 0.5, 0, 0);
                        });
                        step = 30;
                        wait = 200;
                        return;
                    }
                } catch (java.io.IOException e) {
                    check("leer el archivo: " + e, false);
                }
                server(mc, p -> {
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ComfysAtlas.ATLAS.get()));
                    for (int i = 0; i < 4; i++) {
                        spawn(p, EntityType.ZOMBIE, 9 + i * 5, -12 + i * 4, 0);
                        spawn(p, EntityType.COW, -9 - i * 5, 8 - i * 4, 0);
                    }
                    spawn(p, EntityType.CREEPER, 4, 18, 30);
                    spawn(p, EntityType.VILLAGER, -4, -18, 30);
                });
                wait = 200;
            }
            case 1 -> {
                shot(mc, "1-libro");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                wait = 10;
            }
            case 2 -> {
                shot(mc, "2-hud");
                open(mc);
            }
            case 3 -> {
                shot(mc, "3-criaturas");
                mc.setScreen(null);
                death = mc.player.blockPosition();
                server(mc, p -> p.kill());
            }
            case 4 -> {
                mc.player.respawn();
                // El punto de muerte se llena de lava, y el jugador aparece lejos
                server(mc, p -> {
                    for (BlockPos pos : BlockPos.betweenClosed(death.offset(-2, 0, -2), death.offset(2, 2, 2))) {
                        p.serverLevel().setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
                    }
                    BlockPos far = p.serverLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, death.offset(60, 0, 40));
                    p.teleportTo(far.getX() + 0.5, far.getY() + 1, far.getZ() + 0.5);
                });
                wait = 40;
            }
            case 5 -> {
                check("supervivencia sin permisos", !mc.player.isCreative() && !mc.player.hasPermissions(2));
                refused(mc);
                open(mc).mapTab.centerOn(death.getX(), death.getZ());
            }
            case 6 -> {
                check("supervivencia sin permisos: rechazado", mc.player.blockPosition().closerThan(before, 5));
                times(mc);
                step = 100;
                wait = 5;
            }
            case 100 -> {
                shot(mc, "3b-horas");
                step = 101;
                wait = 5;
            }
            case 101 -> {
                shot(mc, "3c-raton");
                // (se quitan las inventadas: en el mismo sitio saldrían dos veces en el menú)
                java.util.List<com.comfyghoster.comfysatlas.client.map.MapStore.Marker> all = com.comfyghoster.comfysatlas.client.map.MapStore.markers();
                all.subList(0, all.size() - 1).clear();
                step = 7;
                rightClick(mc, death.getX() + 0.5, death.getZ() + 0.5);
                wait = 3;
            }
            case 7 -> {
                shot(mc, "7-menu-sin-permisos");
                mc.setScreen(null);
                server(mc, p -> p.setGameMode(GameType.CREATIVE));
            }
            case 8 -> {
                check("creativo sin permisos", mc.player.isCreative() && !mc.player.hasPermissions(2));
                refused(mc);
            }
            case 9 -> {
                check("creativo sin permisos: rechazado", mc.player.blockPosition().closerThan(before, 5));
                server(mc, p -> {
                    p.server.getPlayerList().setAllowCommandsForAllPlayers(true);
                    p.server.getPlayerList().sendPlayerPermissionLevel(p);
                    p.setGameMode(GameType.SURVIVAL);
                });
            }
            case 10 -> {
                check("supervivencia con permisos", !mc.player.isCreative() && mc.player.hasPermissions(2));
                check("sin Atlas en el inventario", !ComfysAtlasClient.hasAtlas(mc.player));
                // La tecla M de verdad
                net.minecraft.client.KeyMapping.click(AtlasKeys.OPEN.getKey());
            }
            case 11 -> {
                check("la M abre el mapa sin el Atlas", mc.screen instanceof AtlasScreen);
                AtlasScreen screen = open(mc);
                screen.mapTab.centerOn(death.getX(), death.getZ());
            }
            case 12 -> {
                rightClick(mc, death.getX() + 0.5, death.getZ() + 0.5);
                wait = 3;
            }
            case 13 -> {
                shot(mc, "4-menu-muerte");
                choose(mc, 0);
                wait = 40;
            }
            case 14 -> {
                check("viaja junto a la muerte (" + mc.player.blockPosition() + " / " + death + ")", mc.player.blockPosition().closerThan(death, 30));
                check("a salvo de la lava", mc.player.isAlive() && !mc.player.isInLava() && !mc.player.isOnFire());
                check("al viajar se borra el punto (" + deaths() + ")", deaths() == 0);
                shot(mc, "5-llegada");
                server(mc, p -> {
                    ServerLevel nether = p.server.getLevel(Level.NETHER);
                    p.teleportTo(nether, 0.5, 70, 0.5, 0, 0);
                });
                wait = 200;
            }
            case 15 -> {
                death = mc.player.blockPosition();
                check("en el Nether", mc.level.dimension() == Level.NETHER);
                server(mc, p -> p.kill());
            }
            case 16 -> {
                mc.player.respawn();
                wait = 80;
            }
            case 17 -> {
                check("reaparece en el mundo normal", mc.level.dimension() == Level.OVERWORLD);
                open(mc).mapTab.centerOn(5000, 5000);
            }
            case 18 -> {
                rightClick(mc, 5000, 5000);
                wait = 3;
            }
            case 19 -> {
                shot(mc, "6-menu-otra-dimension");
                // (0 = teletransportarse, apagada por estar sin explorar; 1 = poner marca; 2 = última muerte)
                before = mc.player.blockPosition();
                choose(mc, 0);
                check("sin explorar: la opción está apagada", mc.screen instanceof AtlasScreen screen && screen.mapTab.menuOption(0) != null);
                choose(mc, 2);
                wait = 100;
            }
            case 20 -> {
                check("vuelve al Nether (" + mc.player.blockPosition() + " / " + death + ")",
                        mc.level.dimension() == Level.NETHER && mc.player.blockPosition().closerThan(death, 40));
                check("a salvo", mc.player.isAlive() && !mc.player.isInLava());
                check("al viajar a otra dimensión se borra el punto (" + deaths() + ")", deaths() == 0);
                // Dos puntos: a 4 bloques (se borra solo) y a 20 (se queda)
                BlockPos at = mc.player.blockPosition();
                for (int dx : new int[] { 4, 20 }) {
                    com.comfyghoster.comfysatlas.client.map.MapStore.markers().add(new com.comfyghoster.comfysatlas.client.map.MapStore.Marker("death",
                            mc.level.dimension().location().toString(), at.getX() + dx, at.getY(), at.getZ(), "", 0L));
                }
            }
            case 21 -> {
                check("cerca se borra y lejos se queda (" + deaths() + ")", deaths() == 1);
                com.comfyghoster.comfysatlas.client.map.MapStore.markers().clear();
                // VIAJE A CUALQUIER LUGAR EXPLORADO. Primero en el Nether
                step = 30;
                wait = 100;
            }
            case 30 -> openAt(mc, 24, 10);
            case 31 -> {
                rightClick(mc, target.getX() + 0.5, target.getZ() + 0.5);
                shot(mc, "8-nether");
                choose(mc, 0);
                wait = 60;
            }
            case 32 -> {
                arrived(mc, "Nether", 26);
                check("Nether: bajo el techo de roca", mc.player.getY() < 125);
                server(mc, p -> {
                    ServerLevel world = p.server.overworld();
                    // (lejos del principio, que está lleno de la lava de antes)
                    world.getChunk(world.getSharedSpawnPos().offset(150, 0, 150));
                    BlockPos at = world.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, world.getSharedSpawnPos().offset(150, 0, 150));
                    p.teleportTo(world, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 0, 0);
                });
                wait = 200;
            }
            case 33 -> openAt(mc, -45, 38);
            case 34 -> {
                rightClick(mc, target.getX() + 0.5, target.getZ() + 0.5);
                wait = 3;
            }
            case 35 -> {
                shot(mc, "9-menu-lugar");
                choose(mc, 0);
                wait = 60;
            }
            case 36 -> {
                arrived(mc, "tierra", 6);
                check("en la superficie", mc.level.canSeeSky(mc.player.blockPosition().above()) || mc.player.getY() >= mc.level.getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mc.player.getBlockX(), mc.player.getBlockZ()) - 1);
                shot(mc, "10-llegada-lugar");
                // Un lago hondo y, más allá, uno de lava
                BlockPos at = mc.player.blockPosition();
                server(mc, p -> {
                    pool(p.serverLevel(), at.offset(40, 0, 0), Blocks.WATER);
                    pool(p.serverLevel(), at.offset(-40, 0, 0), Blocks.LAVA);
                });
                before = at;
                wait = 60;
            }
            case 37 -> openAt(mc, 40, 0);
            case 38 -> {
                rightClick(mc, target.getX() + 0.5, target.getZ() + 0.5);
                choose(mc, 0);
                wait = 10;
            }
            case 39 -> {
                arrived(mc, "agua", 2);
                check("en el agua, con la cabeza fuera", mc.player.isInWater() && !mc.player.isUnderWater());
                BlockPos lava = before.offset(-40, 0, 0);
                openAt(mc, lava.getX() - mc.player.getBlockX(), lava.getZ() - mc.player.getBlockZ());
            }
            case 40 -> {
                rightClick(mc, target.getX() + 0.5, target.getZ() + 0.5);
                choose(mc, 0);
                wait = 60;
            }
            case 41 -> {
                arrived(mc, "lava", 16);
                // Sobre una chincheta también se ofrece
                BlockPos at = mc.player.blockPosition();
                com.comfyghoster.comfysatlas.client.map.MapStore.markers().add(new com.comfyghoster.comfysatlas.client.map.MapStore.Marker("pin",
                        mc.level.dimension().location().toString(), at.getX() + 20, at.getY(), at.getZ() + 20, "", 0L));
                openAt(mc, 20, 20);
            }
            case 42 -> {
                int[] p = ((AtlasScreen) mc.screen).mapTab.screenPos(target.getX() + 0.5, target.getZ() + 0.5);
                mc.screen.mouseClicked(p[0], p[1] - 6, 1);
                wait = 3;
            }
            case 43 -> {
                shot(mc, "11-menu-marca");
                choose(mc, 0);
                wait = 60;
            }
            case 44 -> {
                arrived(mc, "marca", 6);
                // Sin permisos: ni opción ni viaje
                server(mc, p -> {
                    p.server.getPlayerList().setAllowCommandsForAllPlayers(false);
                    p.server.getPlayerList().sendPlayerPermissionLevel(p);
                });
            }
            case 45 -> {
                before = mc.player.blockPosition();
                PacketDistributor.sendToServer(new com.comfyghoster.comfysatlas.network.MapTeleportPayload(before.getX() + 40, before.getZ()));
            }
            case 46 -> {
                check("sin permisos: viaje al mapa rechazado", !mc.player.hasPermissions(2) && mc.player.blockPosition().closerThan(before, 3));
                openAt(mc, 30, 0);
            }
            case 47 -> {
                rightClick(mc, target.getX() + 0.5, target.getZ() + 0.5);
                wait = 3;
            }
            case 48 -> {
                shot(mc, "12-menu-lugar-sin-permisos");
                wait = 20;
            }
            case 49 -> {
                ComfysAtlas.LOGGER.info("[DevDeathTest] Fin");
                mc.stop();
            }
            default -> {
            }
        }
    }

    // La hora real de las muertes: la de verdad se guardó al morir; delante de ella (más antiguas) se añaden una de hace 3 horas en el mismo
    // sitio, una de ayer al lado y otra sin hora (de antes de esta versión). Se escriben, se vuelven a leer del disco y se apunta con el ratón
    private static void times(Minecraft mc) {
        java.util.List<com.comfyghoster.comfysatlas.client.map.MapStore.Marker> markers = com.comfyghoster.comfysatlas.client.map.MapStore.markers();
        com.comfyghoster.comfysatlas.client.map.MapStore.Marker last = com.comfyghoster.comfysatlas.client.map.MapStore.lastDeath();
        long now = System.currentTimeMillis();
        check("una sola muerte apuntada, con la hora de ahora", markers.size() == 1 && now - last.time() < 60_000 && now >= last.time());
        long hour = 3_600_000L;
        long[][] old = { { 30, 0, 0 }, { -28, 6, now - 26 * hour }, { 0, 0, now - 3 * hour } };
        for (int i = 0; i < old.length; i++) {
            markers.add(i, new com.comfyghoster.comfysatlas.client.map.MapStore.Marker("death", last.dimension(), last.x() + (int) old[i][0], last.y(),
                    last.z() + (int) old[i][1], "", old[i][2]));
        }
        java.util.List<Object> expected = new java.util.ArrayList<>(markers);
        try {
            for (String name : new String[] { "saveMarkers", "loadMarkers" }) {
                java.lang.reflect.Method method = com.comfyghoster.comfysatlas.client.map.MapStore.class.getDeclaredMethod(name);
                method.setAccessible(true);
                method.invoke(null);
                Thread.sleep(300);
            }
            check("las horas se guardan y se leen del disco", expected.equals(markers));
            int[] p = ((AtlasScreen) mc.screen).mapTab.screenPos(last.x() + 0.5, last.z() + 0.5);
            double scale = mc.getWindow().getGuiScale();
            for (String name : new String[] { "xpos", "ypos" }) {
                java.lang.reflect.Field field = net.minecraft.client.MouseHandler.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, (name.equals("xpos") ? p[0] : p[1]) * scale);
            }
        } catch (ReflectiveOperationException | InterruptedException e) {
            check("prueba de las horas: " + e, false);
        }
    }

    private static BlockPos target;

    // Abre el mapa centrado en un punto a dx, dz del jugador
    private static void openAt(Minecraft mc, int dx, int dz) {
        target = mc.player.blockPosition().offset(dx, 0, dz);
        open(mc).mapTab.centerOn(target.getX(), target.getZ());
    }

    private static void arrived(Minecraft mc, String what, double max) {
        double dx = mc.player.getX() - target.getX() - 0.5, dz = mc.player.getZ() - target.getZ() - 0.5;
        double d = Math.sqrt(dx * dx + dz * dz);
        check(what + ": llega a " + String.format("%.1f", d) + " bloques (" + mc.player.blockPosition() + " / " + target + ")", d <= max);
        check(what + ": a salvo", mc.player.isAlive() && !mc.player.isInLava() && !mc.player.isOnFire() && !mc.player.isInWall()
                && mc.screen == null);
    }

    // Un estanque de 9x9 y 6 de hondo, a ras de la superficie de su centro y despejado por encima
    private static void pool(ServerLevel level, BlockPos center, net.minecraft.world.level.block.Block fluid) {
        level.getChunk(center);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ()) - 1;
        for (BlockPos pos : BlockPos.betweenClosed(center.atY(y - 6).offset(-5, 0, -5), center.atY(y + 20).offset(5, 0, 5))) {
            boolean edge = Math.abs(pos.getX() - center.getX()) == 5 || Math.abs(pos.getZ() - center.getZ()) == 5 || pos.getY() == y - 6;
            level.setBlock(pos, (pos.getY() > y ? Blocks.AIR : edge ? Blocks.STONE : fluid).defaultBlockState(), 2);
        }
    }

    private static long deaths() {
        return com.comfyghoster.comfysatlas.client.map.MapStore.markers().stream().filter(m -> m.isDeath()).count();
    }

    // Pide el viaje saltándose el menú, como haría un cliente tramposo
    private static void refused(Minecraft mc) {
        before = mc.player.blockPosition();
        PacketDistributor.sendToServer(new DeathTeleportPayload(GlobalPos.of(Level.OVERWORLD, death)));
    }

    private static AtlasScreen open(Minecraft mc) {
        AtlasScreen screen = new AtlasScreen(0);
        mc.setScreen(screen);
        screen.mapTab.setZoom(3.0f);
        return screen;
    }

    private static void rightClick(Minecraft mc, double x, double z) {
        if (mc.screen instanceof AtlasScreen screen) {
            int[] p = screen.mapTab.screenPos(x, z);
            screen.mouseClicked(p[0], p[1], 1);
        }
    }

    private static void choose(Minecraft mc, int option) {
        int[] p = mc.screen instanceof AtlasScreen screen ? screen.mapTab.menuOption(option) : null;
        check("menú abierto", p != null);
        if (p != null) {
            mc.screen.mouseClicked(p[0], p[1], 0);
        }
    }

    private static void check(String what, boolean ok) {
        ComfysAtlas.LOGGER.info("[DevDeathTest] {} {}", ok ? "OK" : "FALLO", what);
    }

    private static void spawn(ServerPlayer p, EntityType<? extends Mob> type, int dx, int dz, int up) {
        BlockPos pos = p.serverLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, p.blockPosition().offset(dx, 0, dz)).above(up);
        Mob mob = type.create(p.serverLevel());
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        p.serverLevel().addFreshEntity(mob);
    }

    private static void server(Minecraft mc, Consumer<ServerPlayer> action) {
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void openWorld(Minecraft mc) {
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, false, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261225L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysatlas-muertes-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
