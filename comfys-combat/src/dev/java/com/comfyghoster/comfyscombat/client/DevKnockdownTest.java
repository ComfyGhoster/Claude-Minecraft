package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.lang.reflect.Field;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Knockdown;
import com.comfyghoster.comfyscombat.Tumble;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-barrida.txt. LA BARRIDA, EL DERRIBO RÁPIDO, LA RECUPERACIÓN
// AL CAER y LOS COMBOS DE MIRAR ABAJO Y ARRIBA. Escenas (capturas en run/screenshots/comfyscombat-barrida-*.png, resultados en el registro
// con "[DevKnockdownTest]"):
//  - la patada deslizante de verdad (correr + agacharse + clic) a un zombi: cae tirado
//  - cada remate al suelo (puños, espada, hacha, pico, pala, azada, escudo; puños y espada también en 1ª persona) a un zombi tirado
//  - cada lanzador de las herramientas y el escudo mirando arriba; uno contra un zombi en el aire (antiaéreo)
//  - un jugador (falso) barre al jugador: derribo corto de espaldas; y otra vez con el jugador AGACHADO: lo cubre
//  - recuperarse al caer: rodando adelante (3ª), en el sitio (1ª), atrás (3ª); fallar por pulsar demasiado pronto; el derribo rápido medido
//  - comprobaciones: combo normal, golpe hacia arriba y abajo de siempre (sin nadie tirado), el barrido al cielo en el aire y picar mirando
//    abajo sin enemigo
public final class DevKnockdownTest {
    private static final String WORLD = "comfyscombat-barrida";
    private static int ticks = -1;
    private static int sceneIndex;
    private static int base;
    private static UUID huskId;
    private static int groundY;
    private static FakePlayer fake;
    // La recuperación: 0 = no pulsar; 1 = pulsar justo antes de tocar el suelo; 2 = pulsar demasiado pronto (y otra vez al final)
    private static int techMode;
    private static boolean techPressed;
    private static int launchedAt;
    private static double maxY;
    private static Tumble.Phase lastPhase = Tumble.Phase.NONE;

    private record Scene(String name, int length) {
    }

    private static final Scene[] SCENES = {
            new Scene("barrida-zombi", 80),
            new Scene("suelo-punos", 60), new Scene("suelo-punos-1p", 60), new Scene("suelo-espada", 60), new Scene("suelo-espada-1p", 60),
            new Scene("suelo-hacha", 60), new Scene("suelo-pico", 60), new Scene("suelo-pala", 60), new Scene("suelo-azada", 60),
            new Scene("suelo-escudo", 60),
            new Scene("arriba-pico", 40), new Scene("arriba-pala", 40), new Scene("arriba-azada", 40), new Scene("arriba-escudo", 40),
            new Scene("antiaereo-pico", 45),
            new Scene("jugador-barrido", 60), new Scene("jugador-cubierto", 40),
            new Scene("tech-adelante", 60), new Scene("tech-sitio-1p", 60), new Scene("tech-atras", 60), new Scene("tech-pronto", 70),
            new Scene("derribo-rapido", 80),
            new Scene("comprobar", 120) };

    // Con run/comfyscombat-barrida-perfil.txt (además del marcador): solo los remates y lanzadores DE PERFIL, con capturas en el impacto
    private static final Scene[] PROFILE_SCENES = {
            new Scene("suelo-punos-perfil", 60), new Scene("suelo-espada-perfil", 60), new Scene("suelo-hacha-perfil", 60),
            new Scene("suelo-pico-perfil", 60), new Scene("suelo-pala-perfil", 60), new Scene("suelo-azada-perfil", 60),
            new Scene("suelo-escudo-perfil", 60), new Scene("arriba-pico-perfil", 40), new Scene("arriba-pala-perfil", 40),
            new Scene("arriba-escudo-perfil", 40), new Scene("tech-adelante-perfil", 60), new Scene("tech-sitio-perfil", 60) };
    private static Scene[] scenes = SCENES;

    private DevKnockdownTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        // (la tecla de esquivar se pulsa al empezar el tick, antes de que Combat la lea: como una pulsación de verdad)
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, ClientTickEvent.Pre.class, event -> techTick());
    }

    private static boolean active() {
        return ticks >= 0;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")
                    && new File(mc.gameDirectory, "comfyscombat-barrida.txt").exists()) {
                ticks = 0;
                if (new File(mc.gameDirectory, "comfyscombat-barrida-perfil.txt").exists()) {
                    scenes = PROFILE_SCENES;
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
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        UUID id = player.getUUID();
        if (t == 5) {
            onServer(server, id, p -> {
                server.setDifficulty(Difficulty.EASY, true);
                p.setGameMode(GameType.SURVIVAL);
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 20 * 900, 4, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.SATURATION, 20 * 900, 1, false, false));
                p.serverLevel().setDayTime(6000L);
                groundY = (int) Math.floor(p.getY());
                Knockdown.devReset();
            });
            return;
        }
        if (t < 30) {
            return;
        }
        if (sceneIndex >= scenes.length) {
            if (t == base + 10) {
                ComfysCombat.LOGGER.info("[DevKnockdownTest] fin. Knockdown.STATS={} Tumble.STATS={}", java.util.Arrays.toString(Knockdown.STATS),
                        java.util.Arrays.toString(Tumble.STATS));
                mc.options.hideGui = false;
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            return;
        }
        if (base == 0) {
            base = t;
        }
        int s = t - base;
        Scene scene = scenes[sceneIndex];
        try {
            boolean profile = scene.name().endsWith("-perfil");
            String name = profile ? scene.name().substring(0, scene.name().length() - "-perfil".length()) : scene.name();
            run(mc, server, player, id, name, s);
            if (profile) {
                // De perfil: el cuerpo girado 90° respecto a la cámara (la animación va con el cuerpo), capturas en cada tick del golpe
                if (s >= 2 && s < 45) {
                    player.yBodyRot = -90.0f;
                    player.yBodyRotO = -90.0f;
                    player.yHeadRot = -90.0f;
                    player.yHeadRotO = -90.0f;
                }
                if ((s >= 14 && s <= 22) || s == 26 || s == 28) {
                    shot(mc, scene.name() + "-t" + s);
                }
            }
        } catch (RuntimeException e) {
            ComfysCombat.LOGGER.error("[DevKnockdownTest] fallo en {} s={}", scene.name(), s, e);
        }
        if (s >= scene.length()) {
            sceneIndex++;
            base = t + 1;
        }
    }

    private static void run(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, String name, int s) {
        if (name.equals("barrida-zombi")) {
            slideScene(mc, server, player, id, s);
        } else if (name.startsWith("suelo-")) {
            groundScene(mc, server, player, id, name, s);
        } else if (name.startsWith("arriba-") || name.startsWith("antiaereo-")) {
            upScene(mc, server, player, id, name, s);
        } else if (name.startsWith("jugador-")) {
            playerSweepScene(mc, server, player, id, name, s);
        } else if (name.startsWith("tech-") || name.equals("derribo-rapido")) {
            techScene(mc, server, player, id, name, s);
        } else if (name.equals("comprobar")) {
            checks(mc, server, player, id, s);
        }
    }

    // ---- La patada deslizante de verdad a un zombi
    private static void slideScene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        String name = "barrida-zombi";
        switch (s) {
            case 0 -> {
                reset(mc, server, id, Items.AIR, Items.AIR, 0.5, -40.5, 0.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            case 4 -> {
                player.setYRot(0.0f);
                player.setXRot(15.0f);
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 14 -> {
                double z = player.getZ();
                onServer(server, id, p -> spawnHusk(p, 0.5, z + 3.6));
            }
            case 15 -> mc.options.keyShift.setDown(true);
            case 17 -> {
                ComfysCombat.LOGGER.info("[DevKnockdownTest] barrida: deslizando={} corriendo={}", MovementsCompat.isSliding(), player.isSprinting());
                mc.options.keySprint.setDown(false);
                click(mc);
            }
            case 19, 22, 26, 32, 45, 60 -> shot(mc, name + "-" + s);
            case 24 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyShift.setDown(false);
                ComfysCombat.LOGGER.info("[DevKnockdownTest] barrida: combo={} paso={} zombi tirado (cliente)={} STATS={}", FistController.combo,
                        FistController.step, husk(mc) != null && Knockdown.isDown(husk(mc)), java.util.Arrays.toString(Knockdown.STATS));
            }
            case 50 -> onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevKnockdownTest] barrida: zombi tirado (servidor)={} STATS={}",
                    huskOn(p) != null && Knockdown.isDown(huskOn(p)), java.util.Arrays.toString(Knockdown.STATS)));
            default -> {
            }
        }
        if (s > 4 && s < 24) {
            player.setYRot(0.0f);
        }
    }

    // ---- Los remates al suelo a un zombi tirado: tres clics mirando abajo
    private static void groundScene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, String name, int s) {
        Item item = switch (name.replace("-1p", "")) {
            case "suelo-espada" -> Items.DIAMOND_SWORD;
            case "suelo-hacha" -> Items.DIAMOND_AXE;
            case "suelo-pico" -> Items.DIAMOND_PICKAXE;
            case "suelo-pala" -> Items.DIAMOND_SHOVEL;
            case "suelo-azada" -> Items.DIAMOND_HOE;
            case "suelo-escudo" -> Items.SHIELD;
            default -> Items.AIR;
        };
        boolean firstPerson = name.endsWith("-1p");
        switch (s) {
            case 0 -> {
                reset(mc, server, id, item, Items.AIR, 0.5, 0.5, 0.0f);
                mc.options.setCameraType(firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            case 3 -> onServer(server, id, p -> spawnHusk(p, 0.5, 1.8));
            case 6 -> onServer(server, id, p -> {
                if (huskOn(p) != null) {
                    Knockdown.devKnockDown(huskOn(p), p);
                }
            });
            case 9 -> shot(mc, name + "-0-tirado");
            case 10, 20, 30 -> {
                // (con el zombi aún tirado: el derribo dura 1,25 s; para la prueba se le vuelve a tumbar antes de cada golpe)
                if (s > 10) {
                    onServer(server, id, p -> {
                        if (huskOn(p) != null) {
                            Knockdown.devKnockDown(huskOn(p), p);
                        }
                    });
                }
            }
            case 12, 22, 32 -> {
                LivingEntity target = FistController.groundTarget(player);
                ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: clic {} mira={} tirado delante={} pitch={}", name, s, mc.hitResult == null ? null
                        : mc.hitResult.getType(), target != null, player.getXRot());
                click(mc);
            }
            case 15, 17, 25, 27, 35, 37 -> {
                shot(mc, name + "-" + s);
                if (s == 15 || s == 25 || s == 35) {
                    ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: combo={} paso={} golpe={}", name, FistController.combo, FistController.step,
                            com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
                }
            }
            case 50 -> onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: vida del zombi={} STATS={}", name,
                    huskOn(p) == null ? -1 : huskOn(p).getHealth(), java.util.Arrays.toString(Knockdown.STATS)));
            default -> {
            }
        }
        if (s >= 1 && s < 45) {
            player.setYRot(0.0f);
            player.setXRot(55.0f);
        }
    }

    // ---- Los lanzadores mirando arriba (y uno contra un zombi en el aire)
    private static void upScene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, String name, int s) {
        Item item = switch (name.substring(name.indexOf('-') + 1)) {
            case "pala" -> Items.DIAMOND_SHOVEL;
            case "azada" -> Items.DIAMOND_HOE;
            case "escudo" -> Items.SHIELD;
            default -> Items.DIAMOND_PICKAXE;
        };
        boolean antiAir = name.startsWith("antiaereo");
        switch (s) {
            case 0 -> {
                reset(mc, server, id, item, Items.AIR, 0.5, 0.5, 0.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            case 3 -> onServer(server, id, p -> spawnHusk(p, 0.5, 2.2));
            case 8 -> {
                if (antiAir) {
                    onServer(server, id, p -> {
                        if (huskOn(p) != null) {
                            huskOn(p).setDeltaMovement(0.0, 0.55, 0.0);
                            huskOn(p).hurtMarked = true;
                        }
                    });
                }
            }
            case 11 -> click(mc);
            case 13, 15, 17, 20, 26 -> {
                shot(mc, name + "-" + s);
                if (s == 13) {
                    ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: combo={} golpe={}", name, FistController.combo,
                            com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
                }
            }
            case 18 -> onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: zombi y={} vel={} vida={} STATS={}", name,
                    huskOn(p) == null ? 0 : huskOn(p).getY() - groundY, huskOn(p) == null ? null : huskOn(p).getDeltaMovement(),
                    huskOn(p) == null ? -1 : huskOn(p).getHealth(), java.util.Arrays.toString(Knockdown.STATS)));
            default -> {
            }
        }
        if (s >= 1 && s < 30) {
            player.setYRot(0.0f);
            player.setXRot(-62.0f);
        }
    }

    // ---- Un jugador (falso) barre al jugador; agachado, lo cubre
    private static void playerSweepScene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, String name, int s) {
        boolean crouch = name.endsWith("cubierto");
        switch (s) {
            case 0 -> {
                reset(mc, server, id, Items.DIAMOND_SWORD, Items.AIR, 0.5, 0.5, 0.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = crouch ? false : true;
            }
            case 2 -> {
                player.setYRot(-60.0f);
                player.setXRot(15.0f);
                if (crouch) {
                    mc.options.keyShift.setDown(true);
                }
            }
            case 6 -> onServer(server, id, p -> {
                fake = FakePlayerFactory.get(p.serverLevel(), new GameProfile(UUID.fromString("41c82c87-7afb-4024-ba57-13d2c99cae77"), "Barredor"));
                fake.moveTo(p.getX(), p.getY(), p.getZ() + 1.8, 180.0f, 0.0f);
                boolean covers = Knockdown.covers(p);
                ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: agachado={} cubre={}", name, p.isShiftKeyDown(), covers);
                // (lo mismo que hace ServerStrikes con la patada deslizante)
                if (covers) {
                    Knockdown.cover(fake, p);
                } else {
                    Knockdown.sweep(fake, p);
                }
                launchedAt = server.getTickCount();
            });
            case 7, 9, 12, 16, 20, 26, 34 -> shot(mc, name + "-" + s);
            default -> {
            }
        }
        if (s > 6 && s < 50) {
            logPhase(player, name, s);
        }
        if (s == 38) {
            mc.options.keyShift.setDown(false);
        }
    }

    // ---- Recuperarse al caer (y el derribo rápido medido)
    private static void techScene(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, String name, int s) {
        boolean firstPerson = name.endsWith("-1p");
        switch (s) {
            case 0 -> {
                reset(mc, server, id, Items.DIAMOND_SWORD, Items.AIR, 0.5, 0.5, 0.0f);
                mc.options.setCameraType(firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = false;
                mc.options.keyUp.setDown(false);
                mc.options.keyDown.setDown(false);
            }
            case 3 -> {
                player.setYRot(-60.0f);
                player.setXRot(10.0f);
            }
            case 6 -> {
                techMode = name.equals("derribo-rapido") ? 0 : name.equals("tech-pronto") ? 2 : 1;
                techPressed = false;
                maxY = 0.0;
                if (name.equals("tech-adelante")) {
                    mc.options.keyUp.setDown(true);
                } else if (name.equals("tech-atras")) {
                    mc.options.keyDown.setDown(true);
                }
                onServer(server, id, p -> {
                    Tumble.devLaunch(p, p.position().add(0.0, 1.0, 2.0), 14.0f);
                    launchedAt = server.getTickCount();
                });
            }
            case 8, 11, 14, 17, 20, 24, 30, 40 -> shot(mc, name + "-" + s);
            case 55 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keyDown.setDown(false);
                techMode = 0;
                ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: altura máx={} Tumble.STATS={}", name, String.format("%.2f", maxY),
                        java.util.Arrays.toString(Tumble.STATS));
            }
            default -> {
            }
        }
        if (s > 6 && s < 55) {
            maxY = Math.max(maxY, player.getY() - groundY);
            logPhase(player, name, s);
        }
    }

    // La pulsación de esquivar (al empezar el tick)
    private static void techTick() {
        if (!active() || techMode == 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || Tumble.phaseOf(player) != Tumble.Phase.AIR) {
            return;
        }
        double height = player.getY() - groundY;
        boolean falling = player.getDeltaMovement().y < 0.0;
        if (techMode == 2 && !techPressed && sceneTick() >= 8) {
            // Demasiado pronto: nada más salir despedido
            techPressed = true;
            pressDodge(mc, "pronto (altura " + String.format("%.2f", height) + ")");
            return;
        }
        if (falling && height < 1.0 && (techMode == 1 && !techPressed || techMode == 2)) {
            techPressed = true;
            pressDodge(mc, "antes de caer (altura " + String.format("%.2f", height) + ")");
            if (techMode == 2) {
                techMode = 3;
            }
        }
    }

    private static int sceneTick() {
        return ticks - base;
    }

    private static void pressDodge(Minecraft mc, String what) {
        try {
            Field field = Class.forName("com.comfyghoster.comfysmovements.client.MovementController").getField("DODGE_KEY");
            KeyMapping key = (KeyMapping) field.get(null);
            KeyMapping.click(key.getKey());
            ComfysCombat.LOGGER.info("[DevKnockdownTest] esquivar pulsado: {}", what);
        } catch (ReflectiveOperationException e) {
            ComfysCombat.LOGGER.info("[DevKnockdownTest] sin Movements: {}", e.toString());
        }
    }

    private static void logPhase(LocalPlayer player, String name, int s) {
        Tumble.Phase phase = Tumble.phaseOf(player);
        if (phase != lastPhase) {
            ComfysCombat.LOGGER.info("[DevKnockdownTest] {}: s={} fase {} -> {} (altura {})", name, s, lastPhase, phase,
                    String.format("%.2f", player.getY() - groundY));
            lastPhase = phase;
        }
    }

    // ---- Lo de siempre sigue igual
    private static void checks(Minecraft mc, MinecraftServer server, LocalPlayer player, UUID id, int s) {
        switch (s) {
            case 0 -> {
                reset(mc, server, id, Items.DIAMOND_SWORD, Items.AIR, 0.5, 0.5, 0.0f);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.options.hideGui = true;
            }
            case 3 -> onServer(server, id, p -> spawnHusk(p, 0.5, 2.2));
            case 6 -> {
                player.setXRot(10.0f);
                click(mc);
            }
            case 8 -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar combo normal: combo={} golpe={}", FistController.combo,
                    com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
            case 26 -> {
                player.setXRot(-62.0f);
                click(mc);
            }
            case 28 -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar arriba con espada (de pie): combo={} golpe={}", FistController.combo,
                    com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
            case 46 -> {
                player.setXRot(50.0f);
                click(mc);
            }
            case 48 -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar abajo sin nadie tirado: combo={} golpe={}", FistController.combo,
                    com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
            // El barrido al cielo en el aire
            case 64 -> {
                player.setXRot(-62.0f);
                player.jumpFromGround();
            }
            case 68 -> click(mc);
            case 70 -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar en el aire mirando arriba: combo={} golpe={}", FistController.combo,
                    com.comfyghoster.comfyscombat.Strike.of(FistController.combo, FistController.step));
            // Picar mirando abajo SIN enemigo: se rompe el bloque (no sale un remate)
            case 80 -> onServer(server, id, p -> {
                if (huskOn(p) != null) {
                    huskOn(p).discard();
                }
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
                p.level().setBlockAndUpdate(BlockPos.containing(0.5, groundY, 1.5), Blocks.STONE.defaultBlockState());
            });
            case 84 -> {
                player.setYRot(0.0f);
                player.setXRot(55.0f);
                mc.mouseHandler.grabMouse();
                mc.options.keyAttack.setDown(true);
                KeyMapping.click(mc.options.keyAttack.getKey());
            }
            case 86 -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar picar: mira={} combo={} estado={}", mc.hitResult == null ? null
                    : mc.hitResult.getType(), FistController.combo, FistController.state);
            case 110 -> {
                mc.options.keyAttack.setDown(false);
                onServer(server, id, p -> ComfysCombat.LOGGER.info("[DevKnockdownTest] comprobar picar: bloque ahora = {}",
                        p.level().getBlockState(BlockPos.containing(0.5, groundY, 1.5))));
            }
            default -> {
            }
        }
        if (s >= 1 && s < 84) {
            player.setYRot(0.0f);
        }
    }

    // ---- Ayudas
    private static void reset(Minecraft mc, MinecraftServer server, UUID id, Item main, Item off, double x, double z, float yaw) {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyAttack.setDown(false);
        lastPhase = Tumble.Phase.NONE;
        onServer(server, id, p -> {
            clearArea(p);
            p.teleportTo(p.serverLevel(), x, groundY, z, yaw, 0.0f);
            p.setDeltaMovement(Vec3.ZERO);
            p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(main));
            p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(off));
            p.getFoodData().setFoodLevel(20);
            p.setHealth(p.getMaxHealth());
        });
    }

    private static void click(Minecraft mc) {
        KeyMapping.click(mc.options.keyAttack.getKey());
    }

    private static void spawnHusk(ServerPlayer p, double x, double z) {
        var level = p.serverLevel();
        Zombie husk = EntityType.HUSK.create(level); // (un husk: no se quema al sol)
        if (husk != null) {
            husk.moveTo(x, groundY, z, 180.0f, 0.0f);
            husk.setYHeadRot(180.0f);
            husk.setYBodyRot(180.0f);
            husk.setNoAi(true);
            husk.setSilent(true);
            husk.setPersistenceRequired();
            husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(300.0);
            husk.setHealth(300.0f);
            level.addFreshEntity(husk);
            huskId = husk.getUUID();
        }
    }

    private static LivingEntity huskOn(ServerPlayer p) {
        return huskId != null && p.serverLevel().getEntity(huskId) instanceof LivingEntity living ? living : null;
    }

    private static LivingEntity husk(Minecraft mc) {
        if (huskId == null || mc.level == null) {
            return null;
        }
        for (var entity : mc.level.entitiesForRendering()) {
            if (entity.getUUID().equals(huskId) && entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    private static void clearArea(ServerPlayer p) {
        var level = p.serverLevel();
        if (huskId != null && level.getEntity(huskId) != null) {
            level.getEntity(huskId).discard();
        }
        for (int z = -45; z <= 8; z++) {
            for (int x = -3; x <= 3; x++) {
                for (int y = 0; y < 3; y++) {
                    BlockPos pos = new BlockPos(x, groundY + y, z);
                    if (!level.getBlockState(pos).isAir()) {
                        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                    }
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
        if (mc.getLevelSource().levelExists(WORLD)) {
            mc.createWorldOpenFlows().openWorld(WORLD, () -> mc.setScreen(new TitleScreen()));
            return;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.EASY, true, rules,
                WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(55L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value()
                        .createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyscombat-barrida-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysCombat.LOGGER.info("[DevKnockdownTest] {}", message.getString()));
    }
}
