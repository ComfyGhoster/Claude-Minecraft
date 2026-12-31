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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-reacciones.txt): LAS REACCIONES (Reactions), provocadas DE VERDAD (una explosión sin
// daño, un rayo, una caída, un zombi que aparece) y medidas en cada fotograma (run/comfysanimations-reacciones.csv: escena, reacción). El archivo dice
// las escenas, separadas por comas: <objeto>-<reacción>-<quieto|corre|ojos>; objetos: nada, espada, antorcha, bloque; reacciones: bum, trueno, caida, zombi
public final class DevReactTest {
    private static final int[] SHOTS = { 1, 3, 5, 8, 13, 20, 28, 40 };
    private static int ticks = -1;
    private static String[] scenes;
    private static int scene;
    private static int t;
    private static int since = -1;
    private static PrintWriter out;
    private static Zombie zombie;

    private DevReactTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Post.class, DevReactTest::sample);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File trigger = new File(mc.gameDirectory, "comfysanimations-reacciones.txt");
            if (mc.screen instanceof TitleScreen && trigger.exists()) {
                ticks = 0;
                try {
                    scenes = Files.readString(trigger.toPath()).trim().split(",");
                    out = new PrintWriter(new File(mc.gameDirectory, "comfysanimations-reacciones.csv"));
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
        ticks++;
        mc.options.pauseOnLostFocus = false;
        if (ticks >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        if (ticks < 60) {
            return;
        }
        if (scene >= scenes.length) {
            out.close();
            mc.stop();
            return;
        }
        String[] name = scenes[scene].trim().split("-");
        boolean run = name[2].equals("corre");
        boolean eyes = name[2].equals("ojos");
        if (t == 0) {
            since = -1;
            Config.IDLE_DELAY.set(120);
            mc.options.hideGui = !eyes;
            mc.options.setCameraType(eyes ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_FRONT);
            onServer(server, player.getUUID(), p -> {
                p.serverLevel().setDayTime(6000L);
                p.setGameMode(GameType.CREATIVE);
                p.getInventory().clearContent();
                p.setItemSlot(EquipmentSlot.MAINHAND, name[0].equals("espada") ? new ItemStack(Items.IRON_SWORD)
                        : name[0].equals("bloque") ? new ItemStack(Items.STONE) : ItemStack.EMPTY);
                p.setItemSlot(EquipmentSlot.OFFHAND, name[0].equals("antorcha") ? new ItemStack(Items.TORCH) : ItemStack.EMPTY);
            });
        }
        player.setYRot(0.0f);
        player.setXRot(0.0f);
        mc.options.keyUp.setDown(run);
        player.setSprinting(run);
        if (t == 40) {
            onServer(server, player.getUUID(), p -> {
                Vec3 at = p.position();
                switch (name[1]) {
                    case "bum" -> p.serverLevel().explode(null, at.x + 6.0, at.y + 0.5, at.z + 6.0, 1.0f, Level.ExplosionInteraction.NONE);
                    case "trueno" -> {
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(p.serverLevel());
                        bolt.moveTo(at.x + 9.0, at.y, at.z - 14.0);
                        bolt.setVisualOnly(true);
                        p.serverLevel().addFreshEntity(bolt);
                    }
                    case "caida" -> p.teleportTo(at.x, at.y + 12.0, at.z);
                    default -> {
                        zombie = EntityType.ZOMBIE.create(p.serverLevel());
                        zombie.setNoAi(true);
                        zombie.moveTo(at.x + 1.8, at.y, at.z + 1.8, 135.0f, 0.0f);
                        p.serverLevel().addFreshEntity(zombie);
                    }
                }
            });
        }
        if (since < 0 && t > 40 && Reactions.isReacting(player)) {
            since = 0;
            ComfysAnimations.LOGGER.info("[DevReactTest] {} reacciona en el tick {}", scenes[scene], t - 40);
        } else if (since >= 0) {
            since++;
        }
        if (since >= 0 && since <= 6) {
            ComfysAnimations.LOGGER.info("[DevReactTest]   tick {}: altura {} suelo {}", since, player.getY(), player.onGround());
        }
        for (int shot : SHOTS) {
            if (since == shot) {
                Screenshot.grab(mc.gameDirectory, String.format("reaccion-%02d-%s-%02d.png", scene, scenes[scene].trim(), since), mc.getMainRenderTarget(),
                        message -> {
                        });
            }
        }
        if (++t > (since >= 0 ? 1000 : 130) || since > 48) {
            if (since < 0) {
                ComfysAnimations.LOGGER.info("[DevReactTest] {} NO reacciona", scenes[scene]);
            }
            Zombie old = zombie;
            zombie = null;
            if (old != null) {
                server.execute(old::discard);
            }
            Reactions.devForget();
            t = 0;
            scene++;
        }
    }

    private static void sample(RenderPlayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (out == null || scene >= scenes.length || t < 20 || event.getEntity() != mc.player) {
            return;
        }
        PlayerModel<?> m = event.getRenderer().getModel();
        String head = String.format(Locale.ROOT, "%d,%d,0,%.2f,", scene, since >= 0 ? 1 : 0, System.nanoTime() / 1.0e6);
        row(head, "head", m.head);
        row(head, "torso", m.body);
        row(head, "rightArm", m.rightArm);
        row(head, "leftArm", m.leftArm);
        row(head, "rightLeg", m.rightLeg);
        row(head, "leftLeg", m.leftLeg);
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
        String name = "comfysanimations-reacciones";
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = "comfysanimations-reacciones-" + n;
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
        Screenshot.grab(mc.gameDirectory, "comfysanimations-reacciones-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
