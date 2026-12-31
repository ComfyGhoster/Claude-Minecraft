package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-aire.txt): VOLAR COMO SUPERMAN, FLOTAR, VADEAR Y NADAR COMO UNA
// TORTUGA (FlightPose, StepAnimator, TurtleSwim). En un mundo plano en creativo: flota quieto, vuela hacia delante, subiendo, girando, en
// sprint, de lado y hacia atrás; luego anda por un charco de un bloque y nada en una piscina honda (a flote, despacio y rápido). Una
// cámara (un soporte de armadura invisible que le sigue) saca capturas de lado y en diagonal, y al final de cada parte, en primera
// persona. Capturas: run/screenshots/comfysanimations-aire-*.png
public final class DevAirSwimTest {
    private static final String WORLD = "comfysanimations-aire";
    private static int ticks = -1;
    private static int ground;
    private static int stand = -1;
    // Dónde va la cámara respecto al jugador (bloques) o null = primera persona
    private static Vec3 camOffset;
    private static final Drive DRIVE = new Drive();
    // La velocidad que se le impone (bloques por tick; null = ninguna) y el giro por tick
    private static Vec3 velocity;
    private static float yaw = -90.0f;
    private static float turn;

    private DevAirSwimTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    // Las "teclas" del jugador (con la cámara en otra entidad Minecraft no las lee: también se pone zza a mano)
    private static final class Drive extends Input {
        float fwd;
        float side;
        boolean jump;

        @Override
        public void tick(boolean sneaking, float factor) {
            forwardImpulse = fwd;
            leftImpulse = side;
            up = fwd > 0.0f;
            down = fwd < 0.0f;
            left = side > 0.0f;
            right = side < 0.0f;
            jumping = jump;
            shiftKeyDown = false;
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && new File(mc.gameDirectory, "comfysanimations-aire.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        ticks++;
        int t = ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (player.input != DRIVE) {
            player.input = DRIVE;
        }
        boolean flyPhase = t >= 5 && t < 520;
        switch (t) {
            case 5 -> {
                mc.options.hideGui = true;
                onServer(server, id, p -> {
                    p.setGameMode(GameType.CREATIVE);
                    p.serverLevel().setDayTime(6000L);
                    ground = p.getBlockY();
                    build(p.serverLevel(), ground);
                    p.teleportTo(p.serverLevel(), 0.5, ground + 8, 0.5, -90.0f, 0.0f);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    stand = spawnCamera(p.serverLevel(), 0.5, ground + 8, 5.5);
                });
            }
            case 30 -> camera(mc, new Vec3(0.0, 0.2, 4.2));
            // ---- 1) FLOTANDO QUIETO
            case 70 -> shot(mc, "flota-lado-1");
            case 80 -> shot(mc, "flota-lado-2");
            case 85 -> camOffset = new Vec3(3.0, 0.8, 3.0);
            case 95 -> shot(mc, "flota-diag-1");
            case 108 -> shot(mc, "flota-diag-2");
            case 110 -> camOffset = new Vec3(0.0, 0.2, 4.2);
            // ---- 2) VOLANDO HACIA DELANTE (al este), velocidad normal
            case 115 -> velocity = new Vec3(0.55, 0.0, 0.0);
            case 150 -> shot(mc, "vuela-lado-1");
            case 156 -> shot(mc, "vuela-lado-2");
            case 160 -> camOffset = new Vec3(3.5, 1.2, 3.5);
            case 170 -> shot(mc, "vuela-diag-delante");
            case 172 -> camOffset = new Vec3(-3.5, 1.5, 3.5);
            case 182 -> shot(mc, "vuela-diag-detras");
            // ---- 3) SUBIENDO y BAJANDO
            case 185 -> {
                camOffset = new Vec3(0.0, 0.2, 4.5);
                velocity = new Vec3(0.45, 0.32, 0.0);
            }
            case 205 -> shot(mc, "sube-lado-1");
            case 212 -> shot(mc, "sube-lado-2");
            case 215 -> velocity = new Vec3(0.45, -0.3, 0.0);
            case 235 -> shot(mc, "baja-lado");
            // (subir en vertical: de pie con el puño arriba)
            case 240 -> velocity = new Vec3(0.0, 0.4, 0.0);
            case 262 -> shot(mc, "vertical-lado");
            // ---- 4) GIRANDO (alabeo): sigue hacia delante y gira 4° por tick a la derecha
            case 265 -> {
                velocity = new Vec3(0.55, 0.0, 0.0);
                camOffset = new Vec3(-4.0, 1.2, 0.0);
            }
            case 280 -> turn = 4.0f;
            case 295 -> shot(mc, "gira-detras-1");
            case 300 -> shot(mc, "gira-detras-2");
            case 305 -> camOffset = new Vec3(0.0, 0.4, 4.5);
            case 312 -> shot(mc, "gira-lado");
            case 315 -> {
                turn = 0.0f;
                yaw = -90.0f;
            }
            // ---- 5) A TODA VELOCIDAD (sprint volando)
            case 320 -> {
                velocity = new Vec3(1.05, 0.0, 0.0);
                camOffset = new Vec3(0.0, 0.2, 4.5);
            }
            case 350 -> shot(mc, "sprint-lado-1");
            case 354 -> shot(mc, "sprint-lado-2");
            case 358 -> camOffset = new Vec3(4.0, 1.2, 3.5);
            case 368 -> shot(mc, "sprint-diag");
            // ---- 6) DE LADO (a la derecha = al sur) y HACIA ATRÁS
            case 372 -> {
                velocity = new Vec3(0.0, 0.0, 0.5);
                camOffset = new Vec3(-4.2, 0.4, 0.0);
            }
            case 395 -> shot(mc, "lateral-detras");
            case 397 -> camOffset = new Vec3(3.0, 0.8, 3.5);
            case 405 -> shot(mc, "lateral-diag");
            case 410 -> {
                velocity = new Vec3(-0.5, 0.0, 0.0);
                camOffset = new Vec3(0.0, 0.2, 4.5);
            }
            case 432 -> shot(mc, "atras-lado");
            case 436 -> velocity = new Vec3(0.0, 0.0, 0.0);
            // ---- 7) PRIMERA PERSONA volando y flotando
            case 450 -> {
                camOffset = null;
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                velocity = new Vec3(0.55, 0.0, 0.0);
            }
            case 470 -> shot(mc, "fp-vuela-1");
            case 474 -> shot(mc, "fp-vuela-2");
            case 478 -> velocity = new Vec3(1.05, 0.0, 0.0);
            case 495 -> shot(mc, "fp-sprint");
            case 498 -> velocity = new Vec3(0.0, 0.0, 0.0);
            case 515 -> shot(mc, "fp-flota");
            // ---- 8) EL CHARCO (un bloque de agua), andando hacia el este
            case 520 -> {
                velocity = null;
                onServer(server, id, p -> {
                    p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                    p.teleportTo(p.serverLevel(), 20.5, ground - 1, -4.5, -90.0f, 0.0f);
                });
                player.getAbilities().flying = false;
            }
            case 530 -> {
                onServer(server, id, p -> {
                    if (stand >= 0 && p.serverLevel().getEntity(stand) != null) {
                        p.serverLevel().getEntity(stand).teleportTo(20.5, ground, 0.0);
                    }
                });
            }
            case 540 -> camera(mc, new Vec3(0.0, 0.3, 3.6));
            case 600 -> camOffset = new Vec3(2.8, 1.0, 2.8);
            case 612 -> shot(mc, "charco-diag-1");
            case 618 -> shot(mc, "charco-diag-2");
            case 622 -> {
                camOffset = null;
                mc.setCameraEntity(player);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 640 -> shot(mc, "fp-charco");
            // ---- 9) LA PISCINA HONDA: a flote quieto, despacio y rápido
            case 650 -> onServer(server, id, p -> p.teleportTo(p.serverLevel(), 50.5, ground - 4, 0.5, -90.0f, 0.0f));
            case 660 -> camera(mc, new Vec3(0.0, 0.2, 3.8));
            case 700 -> shot(mc, "flota-agua-lado");
            case 706 -> camOffset = new Vec3(2.8, 0.8, 2.8);
            case 714 -> shot(mc, "flota-agua-diag-1");
            case 722 -> shot(mc, "flota-agua-diag-2");
            case 725 -> camOffset = new Vec3(0.0, 0.2, 4.0);
            default -> {
            }
        }
        // El charco: andando de x=21 a ~38 (t 545-640), con capturas seguidas de lado
        boolean puddleWalk = t >= 545 && t < 645;
        // La piscina: a flote (650-725), despacio (725-790), rápido (790-850), primera persona (850-930)
        boolean slowSwim = t >= 728 && t < 790 || t >= 900 && t < 930;
        boolean fastSwim = t >= 790 && t < 852 || t >= 870 && t < 900;
        if (t >= 560 && t <= 580 && t % 2 == 0) {
            shot(mc, String.format("charco-lado-%03d", t));
        }
        if (t >= 750 && t <= 770 && t % 3 == 0) {
            shot(mc, String.format("nada-lento-lado-%03d", t));
        }
        if (t == 776) {
            camOffset = new Vec3(2.8, 0.8, 2.8);
        }
        if (t == 786) {
            shot(mc, "nada-lento-diag");
            camOffset = new Vec3(0.0, 0.2, 4.0);
        }
        if (t >= 812 && t <= 830 && t % 3 == 0) {
            shot(mc, String.format("nada-rapido-lado-%03d", t));
        }
        if (t == 836) {
            camOffset = new Vec3(2.8, 1.2, 2.8);
        }
        if (t == 846) {
            shot(mc, "nada-rapido-diag");
        }
        if (t == 852) {
            camOffset = null;
            mc.setCameraEntity(player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            onServer(server, id, p -> p.teleportTo(p.serverLevel(), 50.5, ground - 4, 0.5, -90.0f, 0.0f));
        }
        if (t >= 858 && t <= 868 && t % 3 == 0) {
            shot(mc, String.format("fp-flota-agua-%03d", t));
        }
        if (t >= 880 && t <= 898 && t % 3 == 0) {
            shot(mc, String.format("fp-nada-rapido-%03d", t));
        }
        if (t >= 906 && t <= 926 && t % 4 == 0) {
            shot(mc, String.format("fp-nada-lento-%03d", t));
        }
        if (t == 940) {
            mc.options.hideGui = false;
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }

        // Las "teclas": andando por el charco y nadando, adelante; nadando rápido, además corriendo
        DRIVE.fwd = puddleWalk || slowSwim || fastSwim ? 1.0f : 0.0f;
        DRIVE.side = 0.0f;
        DRIVE.jump = false;
        player.zza = DRIVE.fwd;
        player.xxa = 0.0f;
        player.setSprinting(fastSwim);
        if (flyPhase && t > 8) {
            player.getAbilities().flying = true;
        }
        // En el vuelo, la velocidad se impone (con la cámara en otra entidad Minecraft no lee subir/bajar). En la piscina, a media agua
        if (velocity != null && flyPhase) {
            double vx = velocity.x;
            double vz = velocity.z;
            if (turn != 0.0f) {
                // (girando, la velocidad sigue hacia donde mira)
                float r = yaw * Mth.DEG_TO_RAD;
                double s = Math.sqrt(vx * vx + vz * vz);
                vx = -Mth.sin(r) * s;
                vz = Mth.cos(r) * s;
            }
            player.setDeltaMovement(vx, velocity.y, vz);
        }
        if (t >= 650 && t < 935) {
            // (sin hundirse ni salir: a ~3 bloques bajo la superficie, menos al nadar rápido, que Minecraft lleva hacia donde se mira)
            Vec3 dm = player.getDeltaMovement();
            double target = ground - 4.0;
            player.setDeltaMovement(dm.x, Mth.clamp((target - player.getY()) * 0.2, -0.08, 0.08), dm.z);
        }
        yaw += turn;
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(0.0f);
        if (mc.getConnection() != null) {
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(), player.getY(),
                    player.getZ(), player.getYRot(), player.getXRot(), player.onGround()));
        }
        // (el soporte de la cámara también se lleva en el servidor de vez en cuando: si se queda muy lejos, el cliente deja de tenerlo)
        if (t % 20 == 0 && t > 10) {
            double px = player.getX();
            double py = player.getY();
            double pz = player.getZ();
            onServer(server, id, p -> {
                Entity e = p.serverLevel().getEntity(stand);
                if (e != null) {
                    e.teleportTo(px, py, pz + 3.0);
                }
            });
        }
        // La cámara sigue al jugador desde su sitio, mirándole a la cintura
        if (camOffset != null && mc.level.getEntity(stand) instanceof ArmorStand cam) {
            Vec3 target = player.position().add(0.0, 0.9, 0.0);
            Vec3 eye = player.position().add(camOffset).add(0.0, 0.9, 0.0);
            Vec3 d = target.subtract(eye);
            float cy = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float cp = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
            cam.xo = cam.getX();
            cam.yo = cam.getY();
            cam.zo = cam.getZ();
            cam.setPos(eye.x, eye.y - cam.getEyeHeight(), eye.z);
            cam.setYRot(cy);
            cam.yRotO = cy;
            cam.setYHeadRot(cy);
            cam.yHeadRotO = cy;
            cam.setXRot(cp);
            cam.xRotO = cp;
        }
        if (t % 10 == 0 || (t >= 150 && t <= 156)) {
            ComfysAnimations.LOGGER.info("[DevAirSwimTest] t={} pos=({},{},{}) vuela={} agua={} nada={} pasos={} | vuelo: {} | tortuga: {}", t,
                    String.format("%.1f", player.getX()), String.format("%.1f", player.getY()), String.format("%.1f", player.getZ()),
                    player.getAbilities().flying, player.isInWater(), player.isSwimming(), StepAnimator.debug(player), FlightPose.devState,
                    TurtleSwim.devState);
        }
    }

    private static int spawnCamera(ServerLevel level, double x, double y, double z) {
        ArmorStand cam = EntityType.ARMOR_STAND.create(level);
        if (cam == null) {
            return -1;
        }
        cam.moveTo(x, y, z, 180.0f, 0.0f);
        cam.setInvisible(true);
        cam.setNoGravity(true);
        level.addFreshEntity(cam);
        return cam.getId();
    }

    private static void camera(Minecraft mc, Vec3 offset) {
        Entity cam = mc.level.getEntity(stand);
        if (cam != null) {
            mc.setCameraEntity(cam);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            camOffset = offset;
        }
    }

    // Un charco de un bloque de hondo (x 18 a 45, z -7 a -2) y una piscina honda (x 46 a 90, z -6 a 6, 6 bloques)
    private static void build(ServerLevel level, int y) {
        for (int x = 15; x <= 92; x++) {
            for (int z = -8; z <= 8; z++) {
                for (int dy = 0; dy <= 4; dy++) {
                    level.setBlock(new BlockPos(x, y + dy, z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int x = 18; x <= 45; x++) {
            for (int z = -7; z <= -2; z++) {
                level.setBlock(new BlockPos(x, y - 2, z), Blocks.SAND.defaultBlockState(), 2);
                level.setBlock(new BlockPos(x, y - 1, z), Blocks.WATER.defaultBlockState(), 2);
            }
        }
        for (int x = 46; x <= 90; x++) {
            for (int z = -6; z <= 6; z++) {
                level.setBlock(new BlockPos(x, y - 8, z), Blocks.SAND.defaultBlockState(), 2);
                for (int dy = -7; dy <= -1; dy++) {
                    level.setBlock(new BlockPos(x, y + dy, z), Blocks.WATER.defaultBlockState(), 2);
                }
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
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysanimations-aire-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysAnimations.LOGGER.debug("[DevAirSwimTest] {}", message.getString()));
    }
}
