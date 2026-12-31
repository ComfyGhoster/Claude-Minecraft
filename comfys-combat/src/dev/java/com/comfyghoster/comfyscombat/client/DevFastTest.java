package com.comfyghoster.comfyscombat.client;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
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
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (run/comfyscombat-rapido.txt): clics MUY rápidos (uno cada 2 ticks) contra clics tranquilos, con puños y con espada, al aire y
// contra un golem quieto. De cada golpe dice cuántos ticks se vio y cuánto se movió de verdad el cuerpo (la postura FINAL, ya con los
// muelles de Comfy's Animations): "dibujado" frente a "golpe" (lo que pedía la animación). Si un golpe se queda en poco, no se vio
public final class DevFastTest {
    private static final String[] PARTS = { "rightArm", "leftArm", "rightLeg", "leftLeg" };
    private static final int PHASE = 100;
    // {espada, con golem, rápido}
    private static final boolean[][] PHASES = { { false, false, false }, { false, false, true }, { false, true, false }, { false, true, true },
            { true, false, false }, { true, false, true }, { true, true, false }, { true, true, true } };
    private static int ticks = -1;
    private static long seenStart = Long.MIN_VALUE;
    private static String name;
    private static int startTick;
    private static float[][] drawn;
    private static float[][] asked;
    private static final List<Double> SHARES = new ArrayList<>();
    private static int shortest;
    private static int voices;

    private DevFastTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
            // Los gruñidos de ataque de Comfy's Voice que suenan de verdad
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.sound.PlaySoundEvent.class, event -> {
                if (event.getName().contains("attack") && event.getOriginalSound().getLocation().getNamespace().equals("comfysvoice")) {
                    voices++;
                }
            });
            NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> frame(event.getPartialTick().getGameTimeDeltaPartialTick(true)));
        }
    }

    private static float[][] ranges() {
        float[][] r = new float[PARTS.length * 3][2];
        for (float[] x : r) {
            x[0] = Float.MAX_VALUE;
            x[1] = -Float.MAX_VALUE;
        }
        return r;
    }

    private static void add(float[][] r, dev.kosmx.playerAnim.api.layered.IAnimation from, float partial) {
        for (int i = 0; i < PARTS.length; i++) {
            Vec3f v = from.get3DTransform(PARTS[i], TransformType.ROTATION, partial, Vec3f.ZERO);
            float[] a = { v.getX(), v.getY(), v.getZ() };
            for (int k = 0; k < 3; k++) {
                r[i * 3 + k][0] = Math.min(r[i * 3 + k][0], a[k]);
                r[i * 3 + k][1] = Math.max(r[i * 3 + k][1], a[k]);
            }
        }
    }

    // Lo que más se movió un brazo o una pierna, en grados
    private static double widest(float[][] r) {
        double best = 0.0;
        for (float[] x : r) {
            best = Math.max(best, Math.toDegrees(x[1] - x[0]));
        }
        return best;
    }

    private static void frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0 || mc.player == null || drawn == null) {
            return;
        }
        add(drawn, PlayerAnimationAccess.getPlayerAnimLayer(mc.player), partial);
        var layer = PlayerAnimationAccess.getPlayerAssociatedData(mc.player)
                .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fists"));
        if (layer != null && layer.isActive()) {
            add(asked, layer, partial);
        }
    }

    private static void close(int t) {
        if (name == null) {
            return;
        }
        double d = widest(drawn);
        double a = widest(asked);
        int seen = t - startTick;
        SHARES.add(d);
        shortest = Math.min(shortest, seen);
        ComfysCombat.LOGGER.info("[DevFastTest]   {} ticks={} dibujado={} golpe={}", name, seen, Math.round(d), Math.round(a));
        name = null;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("TitleScreen") && mc.level == null && new File(mc.gameDirectory, "comfyscombat-rapido.txt").exists()) {
                ticks = 0;
                openWorld(mc);
            }
            return;
        }
        var player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t < 60) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            return;
        }
        int phase = (t - 60) / PHASE;
        int in = (t - 60) % PHASE;
        player.setYRot(0.0f);
        player.setXRot(0.0f);
        if (in == 0) {
            close(t);
            summary(phase - 1);
            if (phase >= PHASES.length) {
                mc.stop();
                return;
            }
            setup(mc, player, PHASES[phase][0], PHASES[phase][1]);
        }
        if (phase >= PHASES.length || in < 14) {
            return;
        }
        if (in < PHASE - 16 && in % (PHASES[phase][2] ? 2 : 18) == 0) {
            FistController.onClick(player);
        }
        if (FistController.state == FistController.State.STRIKING && FistController.stepStartedAt != seenStart) {
            // (la pausa de impacto mueve stepStartedAt: es el mismo golpe si el golpe y el combo no cambian)
            String now = FistController.combo + "-" + FistController.step + " " + Strike.of(FistController.combo, FistController.step);
            if (name == null || FistController.nextImpact == 0) {
                close(t);
                name = now;
                startTick = t;
                drawn = ranges();
                asked = ranges();
            }
            seenStart = FistController.stepStartedAt;
        } else if (FistController.state != FistController.State.STRIKING) {
            close(t);
        }
    }

    private static void summary(int phase) {
        if (phase < 0 || SHARES.isEmpty()) {
            shortest = 99;
            return;
        }
        boolean[] p = PHASES[phase];
        ComfysCombat.LOGGER.info(String.format(Locale.ROOT, "[DevFastTest] RESUMEN %s %s %s: golpes=%d voces=%d mas-corto=%d ticks, movimiento medio=%.0f minimo=%.0f",
                p[0] ? "espada" : "punos", p[1] ? "golem" : "aire", p[2] ? "RAPIDO" : "tranquilo", SHARES.size(), voices, shortest,
                SHARES.stream().mapToDouble(x -> x).average().orElse(0), SHARES.stream().mapToDouble(x -> x).min().orElse(0)));
        SHARES.clear();
        voices = 0;
        shortest = 99;
    }

    private static void setup(Minecraft mc, net.minecraft.client.player.LocalPlayer player, boolean sword, boolean golem) {
        ItemStack item = sword ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY;
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        MinecraftServer server = mc.getSingleplayerServer();
        UUID id = player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            p.setItemInHand(InteractionHand.MAIN_HAND, item.copy());
            p.teleportTo(p.serverLevel(), 0.5, -60.0, 0.5, 0.0f, 0.0f);
            for (IronGolem old : p.serverLevel().getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(40.0))) {
                old.discard();
            }
            if (golem) {
                IronGolem target = EntityType.IRON_GOLEM.create(p.serverLevel());
                target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
                target.setHealth(1000.0f);
                target.setNoAi(true);
                target.moveTo(0.5, -60.0, 2.7, 180.0f, 0.0f);
                p.serverLevel().addFreshEntity(target);
            }
        });
    }

    private static void openWorld(Minecraft mc) {
        String world = "comfyscombat-rapido";
        for (int n = 2; mc.getLevelSource().levelExists(world); n++) {
            world = "comfyscombat-rapido-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(world, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(777L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }
}
