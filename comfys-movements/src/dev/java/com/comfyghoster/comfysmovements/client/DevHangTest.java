package com.comfyghoster.comfysmovements.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.comfyghoster.comfysmovements.ComfysMovements;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmovements-flotar.txt. Prueba la flotación en lo alto del salto
// (JumpHang): en un mundo plano, a velocidad normal (20 ticks por segundo), hace cuatro tipos de salto (parado, andando, corriendo y con
// doble salto), cada uno SIN flotar y CON flotar, y apunta en el log la altura máxima, los ticks en el aire y la distancia recorrida (una
// tabla al final: "[DevHangTest] TABLA"). Cámara de lado en un soporte; capturas en lo alto del salto
// (run/screenshots/comfysmovements-flotar-*.png). Luego cierra (salvo run/mantener-abierto.txt)
public final class DevHangTest {
    private static final String WORLD = "comfysmovements-flotar";
    // "doble" = doble salto antes de la cima del primero; "doble-tarde" = el primero flota y luego, cayendo, el doble salto (que NO debe
    // flotar); "otra-vez" = un salto normal justo después de aterrizar del doble salto (debe flotar de nuevo)
    private static final String[] KINDS = { "parado", "andando", "corriendo", "doble", "doble-tarde", "otra-vez" };
    // Lo que dura cada intento (ticks) y cuándo salta dentro de él
    private static final int TRIAL = 60;
    private static final int JUMP_AT = 24;
    private static int ticks = -1;
    private static int ground;
    private static int standId = -1;
    // El intento en curso: lo que se mide
    private static boolean airborne;
    private static double y0;
    private static double x0;
    private static double maxY;
    private static int air;
    private static boolean done;
    private static int apexShots;
    private static boolean prevOnGround = true;
    private static final List<String> ROWS = new ArrayList<>();

    private DevHangTest() {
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
            if (mc.screen instanceof TitleScreen && mc.level == null && new File(mc.gameDirectory, "comfysmovements-flotar.txt").exists()) {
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
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            mc.options.hideGui = true;
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p == null) {
                    return;
                }
                p.setGameMode(GameType.SURVIVAL);
                p.serverLevel().setDayTime(6000L);
                ground = p.getBlockY();
                ArmorStand stand = EntityType.ARMOR_STAND.create(p.serverLevel());
                if (stand != null) {
                    stand.moveTo(2.0, ground + 0.7, 5.0, 180.0f, 2.0f);
                    stand.setInvisible(true);
                    stand.setNoGravity(true);
                    p.serverLevel().addFreshEntity(stand);
                    standId = stand.getId();
                }
            });
        }
        if (t == 30 && mc.level.getEntity(standId) != null) {
            mc.setCameraEntity(mc.level.getEntity(standId));
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        int first = 40;
        int trials = KINDS.length * 2;
        if (t < first) {
            return;
        }
        int index = (t - first) / TRIAL;
        int at = (t - first) % TRIAL;
        if (index >= trials) {
            if (at == 1) {
                JumpHang.devEnabled = null;
                ComfysMovements.LOGGER.info("[DevHangTest] TABLA (altura máxima sobre el suelo, ticks en el aire, distancia en x):");
                for (String row : ROWS) {
                    ComfysMovements.LOGGER.info("[DevHangTest] {}", row);
                }
            } else if (at == 5) {
                mc.setCameraEntity(player);
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            return;
        }
        // Cada tipo, SIN y luego CON flotar; "otra-vez" solo CON (las dos veces), para que su primer intento vaya justo después de aterrizar
        // del doble salto de "doble-tarde CON"
        String kind = KINDS[index / 2];
        boolean hang = index % 2 == 1 || kind.equals("otra-vez");
        boolean moving = kind.equals("andando") || kind.equals("corriendo");
        boolean sprint = kind.equals("corriendo");
        if (at == 0) {
            JumpHang.devEnabled = hang;
            double startX = moving ? -3.0 : 2.0;
            server.execute(() -> {
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) {
                    p.teleportTo(p.serverLevel(), startX, ground, 0.5, -90.0f, 0.0f);
                    p.setDeltaMovement(0, 0, 0);
                }
            });
            airborne = false;
            done = false;
            apexShots = 0;
            maxY = 0;
            air = 0;
        }
        // (la cámara está en un soporte: el jugador se mueve con zza y saltando a mano; las teclas también, para la entrada del cliente)
        boolean go = moving && at >= JUMP_AT - 12 && at < JUMP_AT + 22;
        player.setYRot(-90.0f);
        player.setXRot(0.0f);
        player.zza = go ? 1.0f : 0.0f;
        player.xxa = 0.0f;
        mc.options.keyUp.setDown(go);
        mc.options.keySprint.setDown(go && sprint);
        if (go && sprint) {
            player.setSprinting(true);
        } else if (!go) {
            player.setSprinting(false);
        }
        boolean jumpNow = at == JUMP_AT || (kind.equals("doble") && at == JUMP_AT + 6) || (kind.equals("doble-tarde") && at == JUMP_AT + 9);
        mc.options.keyJump.setDown(jumpNow);
        player.setJumping(jumpNow);
        // La medida (después de moverse este tick)
        boolean onGround = player.onGround();
        if (!airborne && prevOnGround && !onGround && at >= JUMP_AT && !done) {
            airborne = true;
            y0 = ground;
            x0 = player.xo;
            maxY = player.getY() - y0;
            air = 1;
        } else if (airborne) {
            air++;
            maxY = Math.max(maxY, player.getY() - y0);
            ComfysMovements.LOGGER.info("[DevHangTest] {} {} tick={} y={} vy={} flota={}", kind, hang ? "CON" : "SIN", air,
                    String.format("%.4f", player.getY() - y0), String.format("%.4f", player.getDeltaMovement().y), JumpHang.isHanging());
            // Capturas en lo alto (en "corriendo" y "doble"): la cima y dos ticks después
            boolean apex = player.getDeltaMovement().y <= 0.03 && player.getDeltaMovement().y > -0.2;
            if (apex && apexShots < 3 && (kind.equals("corriendo") || kind.equals("doble") || kind.equals("parado"))) {
                shot(mc, kind + "-" + (hang ? "con" : "sin") + "-" + air);
                apexShots++;
            }
            if (onGround) {
                airborne = false;
                done = true;
                String row = String.format("%-9s %s  altura=%.4f  aire=%d ticks (%d ms)  distancia=%.3f", kind, hang ? "CON flotar" : "SIN flotar",
                        maxY, air, air * 50, player.getX() - x0);
                ROWS.add(row);
                ComfysMovements.LOGGER.info("[DevHangTest] {}", row);
            }
        }
        prevOnGround = onGround;
        if (mc.level.getEntity(standId) instanceof ArmorStand stand) {
            stand.setYRot(180.0f);
            stand.yRotO = 180.0f;
            stand.setYHeadRot(180.0f);
            stand.yHeadRotO = 180.0f;
            stand.setXRot(2.0f);
            stand.xRotO = 2.0f;
        }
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
        LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysmovements-flotar-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysMovements.LOGGER.debug("[DevHangTest] {}", message.getString()));
    }
}
