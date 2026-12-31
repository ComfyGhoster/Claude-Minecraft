package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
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
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-reposo.txt): LOS GESTOS DE ESPERA, medidos. Reproduce los seis, del derecho y
// del revés, con la vista quieta y moviéndose, y apunta en cada FOTOGRAMA los ángulos con los que se dibuja de verdad cada parte del cuerpo
// (run/comfysanimations-reposo.csv). Luego, un cerdo justo en el límite del ángulo al que la cabeza deja de mirar.
// Si el archivo contiene "espada" o "antorcha", con ese objeto en la mano
public final class DevIdleTest {
    private static final ResourceLocation IDLE = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "idle");
    private static final int GESTURES = 6;
    private static final int GAP = 16;
    private static int ticks = -1;
    private static String mode = "";
    private static PrintWriter out;
    private static int scene;
    private static int index;
    private static int wait;
    private static boolean moving;
    private static int age;
    private static int lookTicks = -1;
    private static float baseYaw;

    private DevIdleTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, DevIdleTest::sample);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File trigger = new File(mc.gameDirectory, "comfysanimations-reposo.txt");
            if (mc.screen instanceof TitleScreen && trigger.exists()) {
                ticks = 0;
                try {
                    mode = Files.readString(trigger.toPath()).trim();
                    out = new PrintWriter(new File(mc.gameDirectory, "comfysanimations-reposo.csv"));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                out.println("escena,gesto,espejo,ms,parte,x,y,z,doblez");
                openWorld(mc);
            }
            return;
        }
        LocalPlayer player = mc.player;
        MinecraftServer server = mc.getSingleplayerServer();
        if (player == null || mc.level == null || server == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (t == 5) {
            mc.options.hideGui = true;
            Config.IDLE_DELAY.set(120);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            onServer(server, player.getUUID(), p -> {
                p.serverLevel().setDayTime(6000L);
                if (mode.contains("espada")) {
                    p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                } else if (mode.contains("antorcha")) {
                    p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
                }
            });
        }
        if (t < 60) {
            baseYaw = player.getYRot();
            return;
        }
        moving = scene == 1;
        player.setYRot(baseYaw + (moving ? 40.0f * Mth.sin(t * 0.09f) : 0.0f));
        if (lookTicks >= 0) {
            look(mc, player);
            return;
        }
        GestureLayer layer = PlayerAnimationAccess.getPlayerAssociatedData(player).get(IDLE) instanceof GestureLayer l ? l : null;
        if (layer == null) {
            return;
        }
        if (layer.isActive()) {
            age++;
            if (scene == 0 && index % 2 == 0 && age % 12 == 0) {
                shot(mc, String.format("%s%d-%03d", mode, index / 2 + 1, age));
            }
            wait = GAP;
            return;
        }
        if (--wait > 0) {
            return;
        }
        if (age > 0) {
            age = 0;
            if (++index >= GESTURES * 2) {
                index = 0;
                if (++scene >= 2) {
                    lookTicks = 0;
                    return;
                }
                wait = GAP;
                return;
            }
        }
        IdleAnimations.play(player, index / 2, index % 2 == 1);
    }

    // El cerdo en el límite: el jugador mira a un lado y a otro 4 grados alrededor de los 110, como al mover un poco el ratón
    private static void look(Minecraft mc, LocalPlayer player) {
        int t = lookTicks++;
        if (t == 0) {
            onServer(mc.getSingleplayerServer(), player.getUUID(), p -> {
                Pig pig = EntityType.PIG.create(p.serverLevel());
                if (pig != null) {
                    pig.setNoAi(true);
                    double a = Math.toRadians(baseYaw);
                    pig.moveTo(p.getX() - Math.sin(a) * 3.0, p.getY(), p.getZ() + Math.cos(a) * 3.0, 0.0f, 0.0f);
                    p.serverLevel().addFreshEntity(pig);
                }
            });
        }
        scene = 2;
        // (primero de frente, para que lo elija)
        float side = t < 60 ? 60.0f : 110.0f + 4.0f * Mth.sin(t * 0.35f);
        player.setYRot(baseYaw + side);
        if (t >= 60 && t % 10 == 0 && t < 120) {
            shot(mc, "mirar-" + t);
        }
        if (t > 400) {
            out.close();
            mc.stop();
        }
    }

    private static void sample(RenderPlayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (out == null || ticks < 60 || event.getEntity() != mc.player) {
            return;
        }
        PlayerModel<?> m = event.getRenderer().getModel();
        String head = String.format(Locale.ROOT, "%d,%d,%d,%.2f,", scene, age > 0 ? index / 2 + 1 : 0, index % 2, System.nanoTime() / 1.0e6);
        row(head, "head", m.head);
        row(head, "torso", m.body);
        row(head, "rightArm", m.rightArm);
        row(head, "leftArm", m.leftArm);
        row(head, "rightLeg", m.rightLeg);
        row(head, "leftLeg", m.leftLeg);
        Vec3f body = PlayerAnimationAccess.getPlayerAnimLayer(mc.player).get3DTransform("body", TransformType.ROTATION, event.getPartialTick(), Vec3f.ZERO);
        out.println(head + String.format(Locale.ROOT, "body,%.3f,%.3f,%.3f,0", deg(body.getX()), deg(body.getY()), deg(body.getZ())));
    }

    private static void row(String head, String name, ModelPart part) {
        Minecraft mc = Minecraft.getInstance();
        Vec3f bend = PlayerAnimationAccess.getPlayerAnimLayer(mc.player).get3DTransform(name, TransformType.BEND,
                mc.getTimer().getGameTimeDeltaPartialTick(false), Vec3f.ZERO);
        out.println(head + String.format(Locale.ROOT, "%s,%.3f,%.3f,%.3f,%.3f", name, deg(part.xRot), deg(part.yRot), deg(part.zRot), deg(bend.getY())));
    }

    private static float deg(float rad) {
        return rad * Mth.RAD_TO_DEG;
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
        String name = "comfysanimations-reposo";
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = "comfysanimations-reposo-" + n;
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.EASY, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(12345L, false, false),
                registry -> registry.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfysanimations-reposo-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
