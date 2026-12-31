package com.comfyghoster.comfyscombat.client;

import java.io.File;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;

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
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && file.exists()) {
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
        // Más lento para poder mirarlo: 10 ticks por segundo en vez de 20
        if (t == 2 && mc.getSingleplayerServer() != null) {
            net.minecraft.server.MinecraftServer slowServer = mc.getSingleplayerServer();
            slowServer.execute(() -> slowServer.tickRateManager().setTickRate(10.0f));
        }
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
                // (con "botas" en el modo: botas y pantalones de armadura, para ver si se doblan con las rodillas)
                if (mode.contains("botas")) {
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LEATHER_LEGGINGS));
                } else {
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.item.ItemStack.EMPTY);
                    player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.item.ItemStack.EMPTY);
                }
            });
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (mode.startsWith("estelas")) {
            estelas(mc, server, t);
            return;
        }
        if (mode.startsWith("martillo")) {
            martillo(mc, server, t);
            return;
        }
        if (mode.startsWith("combos-espada")) {
            combosEspada(mc, server, t);
            return;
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
        if (mode.startsWith("ballesta")) {
            // La postura de tirador con ballesta (ver CrossbowStance): cargada de perfil quieta y andando, de frente, y sin cargar
            if (t == 20) {
                sideView = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                net.minecraft.world.item.ItemStack bow = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CROSSBOW);
                bow.set(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles
                        .of(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW)));
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bow);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            }
            mc.options.keyLeft.setDown(t >= 44 && t < 64);
            if (t == 40) {
                shot(mc, "ballesta-quieto-perfil");
            } else if (t == 50 || t == 52 || t == 54 || t == 56) {
                ComfysCombat.LOGGER.info("[DevAnimShot] ballesta t={} x={} z={} keyUp={} sostiene={}", t, String.format("%.3f", mc.player.getX()),
                        String.format("%.3f", mc.player.getZ()), mc.options.keyUp.isDown(), CrossbowStance.isHolding(mc.player));
                shot(mc, "ballesta-andar-" + (t - 44));
            } else if (t == 70) {
                sideView = false;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            } else if (t == 80) {
                shot(mc, "ballesta-frente");
            } else if (t == 85) {
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CROSSBOW));
            } else if (t == 100) {
                shot(mc, "ballesta-descargada-frente");
            } else if (t == 110 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("fpcomfy")) {
            // PRIMERA PERSONA de Comfy's First Person: golpes y patadas a mitad de animación (con impact frame forzado en el impacto)
            Strike[] list = { Strike.JAB, Strike.CROSS, Strike.UPPERCUT, Strike.HOOK, Strike.FRONT_KICK, Strike.RISING_KICK, Strike.LOW_SWEEP,
                    Strike.of(4, 0), Strike.of(6, 2) };
            String[] names = { "jab", "cruzado", "gancho-arriba", "gancho", "patada-frontal", "patada-alta", "barrido", "espada-tajo",
                    "espada-rafaga" };
            if (t == 14) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setXRot(8.0f);
            }
            for (int i = 0; i < list.length; i++) {
                int s = 24 + i * 24;
                if (t == s - 4) {
                    mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, i >= 7
                            ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD) : net.minecraft.world.item.ItemStack.EMPTY);
                } else if (t == s) {
                    FistAnimator.playStrike(mc.player, list[i]);
                } else if (t == s + Math.max(1, list[i].impact)) {
                    HitImpactFrame.trigger(2);
                    shot(mc, "fp-" + names[i]);
                }
            }
            int end = 24 + list.length * 24;
            // La patada martillo (en picado, a mano): en el aire y al caer
            int ax = end + 80;
            if (t == ax - 4) {
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            } else if (t == ax) {
                FistAnimator.playPlungeAir(mc.player);
            } else if (t == ax + 4) {
                shot(mc, "fp-martillo-aire");
            } else if (t == ax + 6) {
                FistAnimator.playPlungeLand(mc.player);
            } else if (t == ax + 8) {
                HitImpactFrame.trigger(3);
                shot(mc, "fp-martillo-golpe");
            }
            // El derechazo (gancho de lado con la derecha) mientras la cámara gira a la derecha: 3 capturas a lo largo del golpe
            int hk = end + 40;
            if (t == hk - 4) {
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            } else if (t == hk) {
                FistAnimator.playStrike(mc.player, Strike.RIGHT_HOOK);
            } else if (t > hk && t <= hk + 7) {
                mc.player.setYRot(mc.player.getYRot() + 6.0f);
                if (t == hk + 2 || t == hk + Strike.RIGHT_HOOK.impact || t == hk + 6) {
                    if (t == hk + Strike.RIGHT_HOOK.impact) {
                        HitImpactFrame.trigger(2);
                    }
                    shot(mc, "fp-derechazo-" + (t - hk));
                }
            }
            if (t == end) {
                FistAnimator.playGuard(mc.player);
            } else if (t == end + 8) {
                shot(mc, "fp-guardia");
            } else if (t == end + 12) {
                FistAnimator.stop(mc.player);
            } else if (t == end + 100 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("primera")) {
            // PRIMERA PERSONA (FirstPersonArms): puñetazo sin nada en la mano, golpe de espada y guardia, cada uno a mitad de animación
            if (t == 14) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            } else if (t == 20) {
                shot(mc, "primera-quieto");
            } else if (t == 24) {
                FistAnimator.playStrike(mc.player, Strike.JAB);
            } else if (t == 26) {
                shot(mc, "primera-punetazo");
            } else if (t == 40) {
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            } else if (t == 44) {
                FistAnimator.playStrike(mc.player, Strike.of(0, 0));
            } else if (t == 46) {
                shot(mc, "primera-espada");
            } else if (t == 60) {
                FistAnimator.playGuard(mc.player);
            } else if (t == 68) {
                shot(mc, "primera-guardia");
            } else if (t == 70) {
                mc.player.setXRot(45.0f);
            } else if (t == 74) {
                shot(mc, "primera-guardia-abajo");
            } else if (t == 78) {
                FistAnimator.stop(mc.player);
                mc.player.setXRot(5.0f);
            } else if (t == 92) {
                shot(mc, "primera-despues");
            } else if (t == 100 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("guardia-andar")) {
            // Andar cubriéndose (ver GuardStride): guardia de puños, primero andando hacia delante y luego hacia un lado, de perfil
            if (t == 20) {
                sideView = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            } else if (t == 22) {
                FistAnimator.playGuard(mc.player);
            }
            mc.options.keyUp.setDown(t >= 30 && t < 50);
            mc.options.keyLeft.setDown(t >= 56 && t < 76);
            if (t == 36 || t == 39 || t == 42) {
                shot(mc, "guardia-andar-delante-" + (t - 30));
            } else if (t == 62 || t == 65 || t == 68) {
                shot(mc, "guardia-andar-lado-" + (t - 56));
            } else if (t == 90) {
                shot(mc, "guardia-andar-quieto");
            } else if (t == 95) {
                FistAnimator.stop(mc.player);
            } else if (t == 110 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
            return;
        }
        if (mode.startsWith("guardia")) {
            // Las tres formas de cubrirse con la postura retadora (piernas en "U" invertida): puños, espada y escudo; de frente y de perfil
            String[] kinds = { "punos", "espada", "escudo" };
            for (int v = 0; v < 3; v++) {
                int s = 20 + v * 30;
                if (t == s) {
                    sideView = false;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, v == 1
                            ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD)
                            : net.minecraft.world.item.ItemStack.EMPTY);
                    mc.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, v == 2
                            ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD)
                            : net.minecraft.world.item.ItemStack.EMPTY);
                } else if (t == s + 2 && v < 2) {
                    FistAnimator.playGuard(mc.player);
                } else if (t == s + 10) {
                    shot(mc, "guardia-" + kinds[v] + "-frente");
                } else if (t == s + 12) {
                    sideView = true;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                } else if (t == s + 22) {
                    shot(mc, "guardia-" + kinds[v] + "-perfil");
                } else if (t == s + 24 && v < 2) {
                    FistAnimator.stop(mc.player);
                }
                // El escudo: con la tecla de usar mantenida (con la mano principal vacía, se usa el de la otra mano)
                if (v == 2) {
                    mc.options.keyUse.setDown(t >= s + 1 && t < s + 25);
                }
            }
            if (t == 120 && !new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            return;
        }
        if (mode.startsWith("parry")) {
            // El parry con espada de perfil, de espaldas y de frente
            boolean[] sides2 = { true, false, false };
            CameraType[] cams2 = { CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT };
            String[] names2 = { "perfil", "espalda", "frente" };
            for (int v = 0; v < 3; v++) {
                int s2 = 30 + v * 30;
                if (t == s2) {
                    sideView = sides2[v];
                    mc.options.setCameraType(cams2[v]);
                } else if (t == s2 + 2) {
                    FistAnimator.playGuard(mc.player);
                } else if (t == s2 + 12) {
                    shot(mc, "parry-" + names2[v]);
                }
            }
            if (t == 140 && !new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            return;
        }
        if (mode.startsWith("mezcla")) {
            // EL MEZCLADOR (BlendModifier): de perfil, andando hacia delante, un directo y luego un tajo con espada; capturas en el golpe y
            // mientras se suelta (las piernas deben seguir andando y los brazos volver suaves al balanceo)
            if (t == 20) {
                sideView = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
            }
            mc.options.keyUp.setDown(t >= 24 && t < 110);
            int[] at = { 40, 80 };
            for (int i = 0; i < at.length; i++) {
                int s = at[i];
                if (t == s - 2 && i == 1) {
                    mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                }
                if (t == s) {
                    FistAnimator.playStrike(mc.player, i == 0 ? Strike.JAB : Strike.of(0, 0));
                }
                for (int k : new int[] { 3, 7, 9, 11, 14 }) {
                    if (t == s + k) {
                        shot(mc, "mezcla-" + i + "-" + String.format("%02d", k));
                    }
                }
            }
            if (t == 120 && !new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            return;
        }
        if (mode.startsWith("nuevos")) {
            // Las dos patadas nuevas (barrida deslizándose y patada en picado) de perfil, de espaldas y de frente, a mitad y al final del impacto
            Strike[] list = { Strike.SLIDE_KICK, Strike.DIVE_KICK };
            boolean[] sides = { true, false, false };
            CameraType[] cameras = { CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT };
            String[] views = { "perfil", "espalda", "frente" };
            for (int i = 0; i < list.length; i++) {
                for (int v = 0; v < 3; v++) {
                    int s = 30 + (i * 3 + v) * 36;
                    String label = list[i].name().toLowerCase() + "-" + views[v];
                    if (t == s) {
                        sideView = sides[v];
                        mc.options.setCameraType(cameras[v]);
                    } else if (t == s + 2) {
                        FistAnimator.playStrike(mc.player, list[i]);
                    } else if (t == s + 2 + list[i].impact) {
                        shot(mc, label + "-a");
                    } else if (t == s + 5 + list[i].impact) {
                        shot(mc, label + "-b");
                    }
                }
            }
            // Y la carga apuntando arriba y el trompo de la patada giratoria (de perfil, de espaldas y de frente)
            com.comfyghoster.comfyscombat.SpinAction[] spins = { com.comfyghoster.comfyscombat.SpinAction.KICK_CHARGE_UP,
                    com.comfyghoster.comfyscombat.SpinAction.KICK_SPIN_UP };
            for (int i = 0; i < spins.length; i++) {
                for (int v = 0; v < 3; v++) {
                    int s = 30 + (6 + i * 3 + v) * 36;
                    String label = spins[i].name().toLowerCase() + "-" + views[v];
                    if (t == s) {
                        sideView = sides[v];
                        mc.options.setCameraType(cameras[v]);
                    } else if (t == s + 2) {
                        SpinAnimator.play(mc.player, spins[i]);
                    } else if (t == s + 8) {
                        shot(mc, label + "-a");
                    } else if (t == s + 11) {
                        shot(mc, label + "-b");
                    }
                }
            }
            if (t == 30 + 12 * 36 + 5) {
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
            }
            return;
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
                if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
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
            if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
        }
    }

    // Modo "estelas": prueba de las estelas HD, el contorno de alcance y la pausa de impacto. Zombis quietos (sin IA y con mucha
    // vida) delante a 2,3, 3,6 y 5 bloques, y uno a la izquierda; se lanzan golpes de verdad (el servidor los comprueba) y se
    // hacen capturas justo antes, justo después y un poco después de cada impacto
    private static void estelas(Minecraft mc, MinecraftServer server, int t) {
        var player = mc.player;
        // Vista de perfil: el cuerpo girado 90° respecto a la cámara
        if (sideView) {
            player.yBodyRot = player.getYRot() - 90.0f;
            player.yBodyRotO = player.yBodyRot;
            player.yHeadRot = player.yBodyRot;
            player.yHeadRotO = player.yBodyRot;
        }
        if (t == 8 && server != null) {
            java.util.UUID id = player.getUUID();
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer == null) {
                    return;
                }
                // (En pacífico los monstruos desaparecen)
                server.setDifficulty(Difficulty.EASY, true);
                var level = serverPlayer.serverLevel();
                // Fuera lo que quedara de pruebas anteriores
                level.getEntities((net.minecraft.world.entity.Entity) null,
                        new net.minecraft.world.phys.AABB(-60, -64, -60, -20, -50, -20),
                        entity -> !(entity instanceof net.minecraft.world.entity.player.Player))
                        .forEach(net.minecraft.world.entity.Entity::discard);
                // El jugador mira al norte (-z); la izquierda es el oeste (-x). Zombis del desierto: no arden al sol
                double[][] spots = { { 0.0, -2.3 }, { 0.7, -3.6 }, { -0.5, -5.0 }, { -2.7, -0.7 } };
                for (double[] spot : spots) {
                    var zombie = net.minecraft.world.entity.EntityType.HUSK.create(level);
                    if (zombie == null) {
                        continue;
                    }
                    zombie.moveTo(-40.5 + spot[0], -60.0, -40.5 + spot[1], 0.0f, 0.0f);
                    zombie.setNoAi(true);
                    zombie.setSilent(true);
                    zombie.setPersistenceRequired();
                    var health = zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                    if (health != null) {
                        health.setBaseValue(1000.0);
                    }
                    zombie.setHealth(1000.0f);
                    level.addFreshEntity(zombie);
                }
            });
        }
        mc.options.hideGui = t >= 14;
        net.minecraft.world.item.ItemStack sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        if (t == 20) {
            shot(mc, "contorno-puno");
        } else if (t == 22) {
            give(mc, server, sword);
        } else if (t == 30) {
            shot(mc, "contorno-espada");
        }
        // Golpes {combo, golpe}: con espada, luego a mano, luego en primera persona y desde arriba
        int[][] strikes = { { 4, 0 }, { 6, 0 }, { 6, 2 }, { 0, 0 }, { 2, 0 }, { 4, 0 }, { 6, 2 }, { 4, 0 }, { 6, 0 }, { 6, 2 },
                { 0, 0 }, { 2, 0 } };
        String[] names = { "tajo", "estocada", "rafaga", "jab", "directo", "arriba-tajo", "arriba-rafaga", "perfil-tajo",
                "perfil-estocada", "perfil-rafaga", "perfil-jab", "perfil-directo" };
        for (int i = 0; i < strikes.length; i++) {
            int s = 40 + i * 30;
            Strike strike = Strike.of(strikes[i][0], strikes[i][1]);
            boolean fists = strike.kind == Strike.Kind.FIST;
            if (t >= s && t <= s + strike.length + 2) {
                // Qué capas de animación están puestas en cada tick del golpe (para ver si alguna se corta antes de tiempo)
                ComfysCombat.LOGGER.info("[DevAnimShot] {} +{}: golpes={} congelado={} quieto={}", names[i], t - s,
                        FistAnimator.isAnimating(player), HitStop.isFrozen(player.getId()),
                        FistController.isBusy());
            }
            if (t == s - 6) {
                give(mc, server, fists ? net.minecraft.world.item.ItemStack.EMPTY : sword.copy());
                mc.options.setCameraType(names[i].startsWith("1p") ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                // De vuelta al sitio de salida (cada golpe da un pasito hacia delante)
                float pitch = names[i].startsWith("arriba") ? 60.0f : names[i].startsWith("1p") ? 15.0f : 5.0f;
                backToStart(mc, server, pitch);
                // "perfil": el cuerpo girado 90° respecto a la cámara (para ver bien brazos y piernas de lado; las estelas van
                // hacia donde mira la cámara, así que en estas vistas no coinciden con el cuerpo)
                sideView = names[i].startsWith("perfil");
            } else if (t == s) {
                ComfysCombat.LOGGER.info("[DevAnimShot] golpe {} en el tick {} (z = {})", names[i], FxClock.ticks(),
                        String.format("%.2f", player.getZ()));
                FistController.devStrike(player, strikes[i][0], strikes[i][1]);
            } else if (t == s + strike.length + 2) {
                ComfysCombat.LOGGER.info("[DevAnimShot] tras {}: z = {}", names[i], String.format("%.2f", player.getZ()));
            } else if (names[i].startsWith("perfil") && t > s && t <= s + strike.length + 1) {
                // Un fotograma por tick (como un vídeo a cámara lenta)
                shot(mc, names[i] + "-t" + (t - s));
            } else if (t == s + strike.impact - 1) {
                shot(mc, names[i] + "-a");
            } else if (t == s + strike.impact + 1) {
                shot(mc, names[i] + "-b");
            } else if (t == s + strike.impact + 4) {
                shot(mc, names[i] + "-c");
            }
        }
        // El giro (solo en tu pantalla, sin golpear): a mitad de la vuelta y al acabar
        int spin = 40 + strikes.length * 30;
        if (t == spin - 6) {
            give(mc, server, sword.copy());
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            player.setXRot(30.0f);
        } else if (t == spin) {
            SpinAnimator.play(player, com.comfyghoster.comfyscombat.SpinAction.SPIN);
            SpinTrail.start(player, com.comfyghoster.comfyscombat.SpinAction.SPIN);
        } else if (t == spin + 4) {
            shot(mc, "giro-a");
        } else if (t == spin + 8) {
            shot(mc, "giro-b");
        } else if (t == spin + 13) {
            shot(mc, "giro-c");
        }
        // La pose del escudo: primero en la mano izquierda (la secundaria) y luego en la derecha, de espaldas, de frente y de perfil
        int shield = spin + 20;
        net.minecraft.world.item.ItemStack shieldStack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD);
        for (int side = 0; side < 2; side++) {
            int s = shield + side * 40;
            String name = side == 0 ? "escudo-izq" : "escudo-der";
            if (t == s) {
                mc.options.keyUse.setDown(false);
                sideView = false;
                // De espaldas a los zombis (al sur), para que no tapen la cámara de frente
                backToStart(mc, server, 10.0f);
                mc.player.setYRot(0.0f);
                if (server != null) {
                    java.util.UUID id = mc.player.getUUID();
                    server.execute(() -> {
                        ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                        if (serverPlayer != null) {
                            serverPlayer.teleportTo(serverPlayer.serverLevel(), -40.5, -60.0, -39.5, 0.0f, 10.0f);
                        }
                    });
                }
                give(mc, server, side == 0 ? net.minecraft.world.item.ItemStack.EMPTY : shieldStack.copy());
                giveOffhand(mc, server, side == 0 ? shieldStack.copy() : net.minecraft.world.item.ItemStack.EMPTY);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            } else if (t == s + 4) {
                // Mantener el clic derecho: cubrirse con el escudo
                mc.options.keyUse.setDown(true);
            } else if (t == s + 14) {
                shot(mc, name + "-espalda");
            } else if (t == s + 15) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            } else if (t == s + 20) {
                shot(mc, name + "-frente");
            } else if (t == s + 21) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sideView = true;
            } else if (t == s + 27) {
                shot(mc, name + "-perfil");
            } else if (t == s + 28) {
                sideView = false;
            }
        }
        if (t == shield + 85) {
            mc.options.keyUse.setDown(false);
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (!new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) { mc.stop(); }
        }
    }

    // Vuelve al sitio de salida (mirando al norte) en el servidor y en tu pantalla
    private static void backToStart(Minecraft mc, MinecraftServer server, float pitch) {
        mc.player.setYRot(180.0f);
        mc.player.setXRot(pitch);
        if (server != null) {
            java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer != null) {
                    serverPlayer.teleportTo(serverPlayer.serverLevel(), -40.5, -60.0, -40.5, 180.0f, pitch);
                }
            });
        }
    }

    private static void giveOffhand(Minecraft mc, MinecraftServer server, net.minecraft.world.item.ItemStack stack) {
        mc.player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack.copy());
        if (server != null) {
            java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer != null) {
                    serverPlayer.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack.copy());
                }
            });
        }
    }

    // Pone algo en la mano principal en tu pantalla y también en el servidor (si no, el servidor no deja golpear con la espada)
    private static void give(Minecraft mc, MinecraftServer server, net.minecraft.world.item.ItemStack stack) {
        mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack.copy());
        if (server != null) {
            java.util.UUID id = mc.player.getUUID();
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(id);
                if (serverPlayer != null) {
                    serverPlayer.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack.copy());
                }
            });
        }
    }

    // Prueba de los martillazos: cae sobre un zombi quieto y hace el martillazo con el pie (mirando abajo) y después el de puños
    // (cayendo desde alto). Apunta cada tick en run/comfyscombat-martillo.log si está en la pirueta, si hay animación de Combat o
    // de Movements y si toca el suelo; durante la pirueta intenta atacar y hacer dash (no debe poder) y hace capturas durante la
    // pirueta y tras caer (para ver que no se queda congelado)
    private static final StringBuilder LOG = new StringBuilder();
    private static int flipSeenAt = -1;
    private static int landedAt = -1;
    private static boolean clicked;

    private static void martillo(Minecraft mc, MinecraftServer server, int t) {
        var p = mc.player;
        for (int round = 0; round < 2; round++) {
            int start = 20 + round * 100;
            boolean foot = round == 0;
            // (con "martillo-espada", la primera ronda es la estocada en picado con espada)
            boolean sword = foot && mode.contains("espada");
            String name = sword ? "espada" : foot ? "pie" : "puños";
            if (t == start && server != null) {
                java.util.UUID id = p.getUUID();
                server.execute(() -> {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    var level = sp.serverLevel();
                    server.setDifficulty(Difficulty.NORMAL, true);
                    sp.setGameMode(GameType.SURVIVAL);
                    sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword
                            ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD) : net.minecraft.world.item.ItemStack.EMPTY);
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE,
                            4000, 4, false, false));
                    var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
                    zombie.setNoAi(true);
                    zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(300.0);
                    zombie.setHealth(300.0f);
                    zombie.moveTo(-40.5, -60.0, foot ? -40.5 : -41.3, 0.0f, 0.0f);
                    level.addFreshEntity(zombie);
                    sp.teleportTo(level, -40.5, foot ? -52.0 : -48.0, -40.5, 180.0f, foot ? 80.0f : 25.0f);
                });
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword
                        ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD) : net.minecraft.world.item.ItemStack.EMPTY);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                sideView = true;
                flipSeenAt = -1;
                landedAt = -1;
                clicked = false;
                LOG.append("=== ronda ").append(name).append(" ===\n");
            }
            if (t <= start + 2 || t >= start + 100) {
                continue;
            }
            // El clic del martillazo: con el pie, en cuanto está en el aire; con los puños, ya cayendo desde 5+ bloques y justo encima
            if (!clicked && !p.onGround() && (foot ? t >= start + 4 : p.fallDistance >= 5.5f && p.getY() <= -58.0 + 3.5)) {
                clicked = true;
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
                LOG.append("t").append(t).append(" CLIC martillazo (caído ").append(String.format("%.1f", p.fallDistance)).append(")\n");
            }
            boolean flipping = AirMoves.isBounceFlipping();
            if (flipping && flipSeenAt < 0) {
                flipSeenAt = t;
                LOG.append("t").append(t).append(" EMPIEZA LA PIRUETA\n");
            }
            if (flipSeenAt > 0 && t == flipSeenAt + 2) {
                // Durante la pirueta: atacar y dash (Q) no deben hacer nada
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
                net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(org.lwjgl.glfw.GLFW.GLFW_KEY_Q, 0));
                LOG.append("t").append(t).append(" intento de atacar y dash en la pirueta\n");
            }
            if (flipSeenAt > 0 && (t == flipSeenAt + 3 || t == flipSeenAt + 7)) {
                shot(mc, "martillo-" + name + "-pirueta-" + (t - flipSeenAt));
            }
            if (flipSeenAt > 0 && !flipping && p.onGround() && landedAt < 0) {
                landedAt = t;
            }
            if (landedAt > 0 && t == landedAt + 10) {
                shot(mc, "martillo-" + name + "-despues");
            }
            double speed = Math.hypot(p.getDeltaMovement().x, p.getDeltaMovement().z);
            LOG.append(String.format("t%d y=%.2f suelo=%s pirueta=%s animCombat=%s animMov=%s ocupado=%s picado=%s mirada=%.1f vh=%.3f vy=%.3f%n", t, p.getY(),
                    p.onGround(), flipping, FistAnimator.isAnimating(p), MovementsCompat.isAnimating(p), FistController.isBusy(), PlungeController.isActive(), p.getXRot(), speed,
                    p.getDeltaMovement().y));
        }
        if (t == 225) {
            try {
                java.nio.file.Files.writeString(new File(mc.gameDirectory, "comfyscombat-martillo.log").toPath(), LOG.toString());
            } catch (java.io.IOException e) {
                ComfysCombat.LOGGER.error("[DevAnimShot] no se pudo guardar el registro", e);
            }
            if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                mc.stop();
            }
        }
    }

    // Prueba de los combos de la guardia con espada y de espada y escudo: un aldeano quieto delante; cada golpe se anima en tu pantalla
    // (captura en el impacto) y, si es el primero de su combo, también se lanza en el servidor; se apunta el daño y lo que se movió el
    // aldeano (empuje). El contraataque se prueba dos veces: sin haber bloqueado y justo después de "bloquear" (noteBlocked)
    private static final int[][] COMBO_TESTS = {
            { 53, 0, 1, 0, 0 }, { 53, 2, 0, 0, 0 }, { 54, 2, 0, 0, 0 }, { 55, 0, 1, 0, 0 }, { 56, 0, 1, 0, 0 }, { 56, 0, 1, 0, 1 },
            { 29, 0, 1, 0, 0 }, { 57, 0, 1, 1, 0 }, { 60, 0, 1, 1, 0 }, { 59, 2, 0, 1, 0 } };
    private static final String[] COMBO_NAMES = { "guardia-estocada", "rompeguardias", "pomo", "corte-bajo", "riposte-sin", "riposte-con",
            "tajo-espada", "golpe-escudo", "carga-escudo", "escudo-arriba" };
    private static java.util.UUID dummy;
    private static double maxPush;
    private static final int TEST_SPACING = 36;

    private static void combosEspada(Minecraft mc, MinecraftServer server, int t) {
        java.util.UUID id = mc.player.getUUID();
        if (t == 10) {
            give(mc, server, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
            giveOffhand(mc, server, net.minecraft.world.item.ItemStack.EMPTY);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            sideView = false;
            if (server != null) {
                server.execute(() -> {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    var level = sp.serverLevel();
                    // (los aldeanos de pruebas anteriores, fuera: el mundo de pruebas se guarda)
                    for (var old : level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, sp.getBoundingBox().inflate(16.0))) {
                        old.discard();
                    }
                    var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
                    villager.setNoAi(true);
                    villager.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(500.0);
                    villager.setHealth(500.0f);
                    villager.moveTo(-40.5, -60.0, -42.6, 0.0f, 0.0f);
                    level.addFreshEntity(villager);
                    dummy = villager.getUUID();
                });
            }
        }
        for (int i = 0; i < COMBO_TESTS.length; i++) {
            int[] test = COMBO_TESTS[i];
            int start = 30 + i * TEST_SPACING;
            int combo = test[0];
            int step = test[1];
            boolean serverToo = test[2] == 1;
            boolean shield = test[3] == 1;
            boolean blocked = test[4] == 1;
            String name = COMBO_NAMES[i];
            com.comfyghoster.comfyscombat.Strike strike = com.comfyghoster.comfyscombat.Strike.of(combo, step);
            if (t == start - 6) {
                giveOffhand(mc, server, shield ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD)
                        : net.minecraft.world.item.ItemStack.EMPTY);
                backToStart(mc, server, 5.0f);
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayer(id);
                        var e = sp.serverLevel().getEntity(dummy);
                        if (e instanceof net.minecraft.world.entity.LivingEntity living) {
                            living.teleportTo(-40.5, -60.0, -42.6);
                            living.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                            living.setHealth(500.0f);
                            living.removeAllEffects();
                        }
                    });
                }
            }
            if (t == start) {
                FistAnimator.playStrike(mc.player, strike, combo, step);
                if (serverToo && server != null) {
                    server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayer(id);
                        if (blocked) {
                            com.comfyghoster.comfyscombat.ServerFists.noteBlocked(sp);
                        }
                        com.comfyghoster.comfyscombat.ServerFists.handle(sp, com.comfyghoster.comfyscombat.FistAction.STRIKE, combo, step, -1);
                    });
                }
            }
            if (t == start + Math.max(1, strike.impact - 1)) {
                shot(mc, "combo-" + name);
            }
            if (t == start + strike.impact + 1) {
                shot(mc, "combo-" + name + "-impacto");
            }
            if (t > start && t < start + 20 && server != null) {
                server.execute(() -> {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    var e = sp.serverLevel().getEntity(dummy);
                    if (e != null) {
                        var v = e.getDeltaMovement();
                        maxPush = Math.max(maxPush, Math.sqrt(v.x * v.x + v.z * v.z));
                    }
                });
            }
            if (t == start + 24 && server != null) {
                server.execute(() -> {
                    ServerPlayer sp = server.getPlayerList().getPlayer(id);
                    var e = sp.serverLevel().getEntity(dummy);
                    if (e instanceof net.minecraft.world.entity.LivingEntity living) {
                        double moved = Math.sqrt(Math.pow(living.getX() + 40.5, 2) + Math.pow(living.getZ() + 42.6, 2));
                        ComfysCombat.LOGGER.info("[combos-espada] {} ({} paso {}): dano {} empuje {} bloques{}", name, strike.name(), step,
                                String.format("%.2f", 500.0f - living.getHealth()), String.format("%.2f", moved) + " velocidad max " + String.format("%.3f", maxPush),
                                serverToo ? "" : " (solo animacion)");
                        maxPush = 0.0;
                    }
                });
            }
        }
        if (t == 30 + COMBO_TESTS.length * TEST_SPACING + 10 && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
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
