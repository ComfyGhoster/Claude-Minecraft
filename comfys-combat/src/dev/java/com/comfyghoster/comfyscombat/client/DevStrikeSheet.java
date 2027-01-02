package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Combo;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyscombat-golpes.txt, que dice qué combos reproducir (sus números,
// separados por comas, p. ej. "0,1,2,3"; vacío = todos los de puños y espada). En un mundo plano nuevo, a cámara lenta (10 ticks por
// segundo) y con el cuerpo de perfil a la cámara, reproduce cada golpe de cada combo encadenado como en el juego y saca tres fotos de cada
// uno (con la palabra "vuelo", volando hacia delante; con "primera", en primera persona): la preparación (a), el impacto (b) y el remate (c): run/screenshots/comfyscombat-golpe-<combo>-<golpe>-<a|b|c>.png
public final class DevStrikeSheet {
    private static final String WORLD = "comfyscombat-golpes";
    private static final int[] DEFAULT_COMBOS = { 0, 1, 2, 3, 12, 13, 14, 4, 5, 6, 7, 17, 18, 19 };
    private static int ticks = -1;
    // Lo que pasa en cada tick: jugar un golpe {combo, golpe}, dar el arma (-1: puños, -2: espada) o sacar una foto (nombre)
    private static final Map<Integer, int[]> PLAYS = new HashMap<>();
    private static final Map<Integer, String> SHOTS = new HashMap<>();
    private static int last;
    private static boolean flight;
    private static boolean firstPerson;
    // Los golpes del tridente, con el tridente en la mano
    private static boolean trident;
    private static boolean mace;
    // Hacia dónde mira el cuerpo: -70 enseña su lado izquierdo; con "derecha", el derecho (la pierna que patea)
    private static float side = -70.0f;

    private DevStrikeSheet() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void plan(int[] combos) {
        int t = 40;
        Strike.Kind kind = null;
        for (int combo : combos) {
            if (Combo.byId(combo) == null) {
                continue;
            }
            Strike.Kind k = Strike.kindOf(combo);
            if (k != kind) {
                PLAYS.put(t, new int[] { k == Strike.Kind.SWORD ? -2 : -1, 0 });
                trident = Combo.byId(combo).name().startsWith("TIDE_");
                mace = Combo.byId(combo).name().startsWith("MACE_");
                t += 8;
                kind = k;
            }
            for (int step = 0; step < Strike.comboLength(combo); step++) {
                Strike strike = Strike.of(combo, step);
                int impact = Math.min(strike.impactTick(0), strike.length - 1);
                PLAYS.put(t, new int[] { combo, step });
                String name = combo + "-" + step;
                SHOTS.put(t + Math.max(1, impact - 2), name + "-a");
                SHOTS.put(t + impact, name + "-b");
                SHOTS.put(t + Math.min(strike.length - 1, impact + 3), name + "-c");
                t += strike.length + 1;
            }
            t += 14;
            if (Combo.byId(combo).isBoxing()) {
                // (y la guardia, el bloqueo y el parry de boxeo: "golpes" -3, -4 y -5)
                PLAYS.put(t, new int[] { -3, 0 });
                SHOTS.put(t + 8, combo + "-4-a");
                PLAYS.put(t + 12, new int[] { -4, 0 });
                SHOTS.put(t + 14, combo + "-4-b");
                PLAYS.put(t + 24, new int[] { -5, 0 });
                SHOTS.put(t + 27, combo + "-4-c");
                t += 40;
            }
        }
        last = t + 10;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File file = new File(mc.gameDirectory, "comfyscombat-golpes.txt");
            if ((mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen")) && mc.level == null && file.exists()) {
                int[] combos = DEFAULT_COMBOS;
                try {
                    String text = Files.readString(file.toPath()).trim();
                    flight = text.contains("vuelo");
                    firstPerson = text.contains("primera");
                    side = text.contains("derecha") ? 70.0f : text.contains("espalda") ? 20.0f : -70.0f;
                    text = text.replace("vuelo", "").replace("primera", "").replace("derecha", "").replace("espalda", "").trim();
                    if (!text.isEmpty()) {
                        String[] parts = text.split("[,\\s]+");
                        combos = new int[parts.length];
                        for (int i = 0; i < parts.length; i++) {
                            combos[i] = Integer.parseInt(parts[i]);
                        }
                    }
                } catch (Exception e) {
                    combos = DEFAULT_COMBOS;
                }
                plan(combos);
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (t == 2 && server != null) {
            server.execute(() -> server.tickRateManager().setTickRate(10.0f));
        }
        if (t == 10) {
            mc.options.setCameraType(firstPerson ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
            // (en primera persona, con la interfaz escondida no se dibujan las manos)
            mc.options.hideGui = !firstPerson;
        }
        // De perfil (algo girado hacia la cámara): el cuerpo mira 70° a un lado de donde mira la cámara
        var player = mc.player;
        player.setYRot(0.0f);
        player.setXRot(8.0f);
        player.yBodyRot = side;
        player.yBodyRotO = side;
        player.yHeadRot = side;
        player.yHeadRotO = side;
        if (flight && t > 12) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            // (hacia delante según la mirada, que Minecraft vuelve a poner a 0 cada tick)
            player.setDeltaMovement(0.0, t < 30 ? 0.5 : 0.0, 0.7);
        }
        if (firstPerson) {
            player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = 0.0f;
        }
        int[] play = PLAYS.get(t);
        if (play != null) {
            if (play[0] == -3) {
                FistAnimator.playGuard(player);
            } else if (play[0] <= -4) {
                FistAnimator.playClash(player, play[0] == -4 ? BladeAnimations.block() : BladeAnimations.deflect(), 1, 12);
            } else if (play[0] < 0) {
                ItemStack item = play[0] == -2 ? new ItemStack(trident ? Items.TRIDENT : mace ? Items.MACE : Items.IRON_SWORD) : ItemStack.EMPTY;
                player.setItemInHand(InteractionHand.MAIN_HAND, item);
                UUID id = player.getUUID();
                if (server != null) {
                    server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p != null) {
                            p.setItemInHand(InteractionHand.MAIN_HAND, item.copy());
                        }
                    });
                }
            } else {
                // (cada herramienta, con la suya en la mano)
                String name = Strike.of(play[0], 0).name();
                var tool = name.startsWith("AXE") || name.startsWith("HAFT") ? Items.IRON_AXE : name.startsWith("HOE") ? Items.IRON_HOE
                        : name.startsWith("SHOVEL") ? Items.IRON_SHOVEL : name.startsWith("PICK") ? Items.IRON_PICKAXE : null;
                if (tool != null && !player.getMainHandItem().is(tool) && server != null) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool));
                    server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tool))));
                }
                FistAnimator.playStrike(player, Strike.of(play[0], play[1]), play[0], play[1]);
            }
        }
        // (los ángulos del brazo derecho y la rodilla en cada tick, para ver saltos entre golpe y golpe)
        var stack = dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAnimLayer(player);
        var zero = dev.kosmx.playerAnim.core.util.Vec3f.ZERO;
        var arm = stack.get3DTransform("rightArm", dev.kosmx.playerAnim.api.TransformType.ROTATION, 1.0f, zero);
        var elbow = stack.get3DTransform("rightArm", dev.kosmx.playerAnim.api.TransformType.BEND, 1.0f, zero);
        var knee = stack.get3DTransform("leftLeg", dev.kosmx.playerAnim.api.TransformType.BEND, 1.0f, zero);
        ComfysCombat.LOGGER.info("[DevStrikeSheet] t={} {} brazo={} codo={} rodilla={} golpe={} mezcla={}", t, play == null ? "" : "EMPIEZA " + play[0] + "-" + play[1],
                Math.round(Math.toDegrees(arm.getX())), Math.round(Math.toDegrees(elbow.getY())), Math.round(Math.toDegrees(knee.getY())),
                FistAnimator.currentStrike(player), blend(player));
        String shot = SHOTS.get(t);
        if (shot != null) {
            if (flight) {
                try {
                    ComfysCombat.LOGGER.info("[DevStrikeSheet] {} {}", shot, Class.forName("com.comfyghoster.comfysanimations.client.FlightPose").getField("devState").get(null));
                } catch (ReflectiveOperationException e) {
                    // (sin Animations)
                }
            }
            Screenshot.grab(mc.gameDirectory, "comfyscombat-golpe-" + shot + ".png", mc.getMainRenderTarget(),
                    message -> ComfysCombat.LOGGER.info("[DevStrikeSheet] {}", message.getString()));
        }
        if (t == last && !new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }

    // El peso del golpe en los brazos, y si se está soltando
    private static String blend(net.minecraft.client.player.AbstractClientPlayer player) {
        try {
            var blends = FistAnimator.class.getDeclaredField("BLENDS");
            blends.setAccessible(true);
            Object b = ((Map<?, ?>) blends.get(null)).get(player);
            StringBuilder out = new StringBuilder();
            for (String name : new String[] { "weight", "speed", "releasing", "last" }) {
                var field = BlendModifier.class.getDeclaredField(name);
                field.setAccessible(true);
                Object v = field.get(b);
                out.append(name).append('=').append(v instanceof float[] w ? java.util.Arrays.toString(w) : v instanceof Map<?, ?> m ? m.size() : v).append(' ');
            }
            return out.toString();
        } catch (ReflectiveOperationException | NullPointerException e) {
            return e.toString();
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
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(777L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
