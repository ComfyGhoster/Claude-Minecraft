package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.decoration.ArmorStand;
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

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-arco.txt): TENSAR EL ARCO (BowDraw), escena por escena, con capturas al
// empezar, al 25, 50, 75 y 100 % y al soltar. El archivo dice qué escenas (separadas por comas; vacío = todas): lado, frente, dorso, arriba, abajo,
// zurdo, zurdofrente, segunda, agachado, andando, caballo, aire, ojos, ojosarriba, ojosabajo, ojoszurdo, ballesta, toque
public final class DevBowTest {
    private static final String ALL = "lado,frente,dorso,arriba,abajo,zurdo,zurdofrente,segunda,agachado,andando,caballo,aire,ojos,ojosarriba,ojosabajo,ojoszurdo,"
            + "ballesta,toque";
    private static final int START = 24;
    private static final int LET_GO = START + 36;
    private static final int END = LET_GO + 18;
    private static int ticks = -1;
    private static final List<String> scenes = new ArrayList<>();
    private static int scene;
    private static int t;
    private static int stand = -1;
    private static Horse horse;

    private DevBowTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File trigger = new File(mc.gameDirectory, "comfysanimations-arco.txt");
            if (mc.screen instanceof TitleScreen && trigger.exists()) {
                ticks = 0;
                try {
                    String text = Files.readString(trigger.toPath()).trim();
                    for (String name : (text.isEmpty() ? ALL : text).split(",")) {
                        scenes.add(name.trim());
                    }
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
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
        if (ticks == 5) {
            onServer(server, player.getUUID(), p -> {
                p.serverLevel().setDayTime(6000L);
                ArmorStand s = EntityType.ARMOR_STAND.create(p.serverLevel());
                s.moveTo(p.getX(), p.getY(), p.getZ() + 3.0, 180.0f, 0.0f);
                s.setInvisible(true);
                s.setNoGravity(true);
                p.serverLevel().addFreshEntity(s);
                stand = s.getId();
            });
        }
        if (ticks == 45) {
            justArrived(mc);
        }
        if (ticks < 50) {
            return;
        }
        if (scene >= scenes.size()) {
            mc.stop();
            return;
        }
        run(mc, player, server, scenes.get(scene));
        if (++t > END) {
            t = 0;
            scene++;
        }
    }

    private static void run(Minecraft mc, LocalPlayer player, MinecraftServer server, String name) {
        boolean eyes = name.startsWith("ojos");
        boolean lefty = name.contains("zurdo");
        if (t == 0) {
            if (scene == 0) {
                BowShape s = BowShape.of(new ItemStack(Items.BOW));
                ComfysAnimations.LOGGER.info("[DevBowTest] forma: flecha {} brazos {} empuñadura {} tamaño {}", s.arrow, s.limbs, s.grip, s.size);
            }
            mc.options.mainHand().set(lefty ? HumanoidArm.LEFT : HumanoidArm.RIGHT);
            mc.options.hideGui = !eyes;
            onServer(server, player.getUUID(), p -> {
                p.setGameMode(GameType.CREATIVE);
                p.stopRiding();
                if (horse != null) {
                    horse.discard();
                    horse = null;
                }
                p.getInventory().clearContent();
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(name.equals("segunda") ? Items.IRON_SWORD : name.equals("ballesta") ? Items.CROSSBOW : Items.BOW));
                p.setItemSlot(EquipmentSlot.OFFHAND, name.equals("segunda") ? new ItemStack(Items.BOW) : name.equals("dorso") ? new ItemStack(Items.TORCH)
                        : ItemStack.EMPTY);
                p.getInventory().setItem(20, new ItemStack(Items.ARROW, 64));
                if (name.equals("caballo")) {
                    horse = EntityType.HORSE.create(p.serverLevel());
                    horse.moveTo(p.getX(), p.getY(), p.getZ(), -90.0f, 0.0f);
                    horse.setTamed(true);
                    horse.setNoAi(true);
                    horse.setOwnerUUID(p.getUUID());
                    horse.equipSaddle(new ItemStack(Items.SADDLE), null);
                    p.serverLevel().addFreshEntity(horse);
                    p.startRiding(horse, true);
                }
            });
        }
        float pitch = name.endsWith("arriba") ? -55.0f : name.endsWith("abajo") ? 50.0f : 0.0f;
        player.setYRot(-90.0f);
        player.setXRot(pitch);
        mc.options.keyShift.setDown(name.equals("agachado"));
        // (con otra cámara, Minecraft no mueve al jugador con las teclas: se le empuja aquí)
        player.zza = name.equals("andando") && t > 6 ? player.isUsingItem() ? 0.35f : 0.98f : 0.0f;
        mc.options.keyJump.setDown(name.equals("aire") && t >= START - 2 && t < START + 2);
        int go = name.equals("toque") ? START + 3 : LET_GO;
        mc.options.keyUse.setDown(t >= START && t < go);
        if (name.equals("aire") && t >= START - 2) {
            player.setDeltaMovement(player.getDeltaMovement().x, t < START + 6 ? 0.5 : Math.max(player.getDeltaMovement().y, -0.05), player.getDeltaMovement().z);
        }
        if (eyes) {
            mc.setCameraEntity(player);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        } else if (mc.level.getEntity(stand) instanceof ArmorStand s) {
            // Mira al este (x+): su derecha es el sur (z+)
            double d = name.equals("caballo") ? 3.6 : 2.5;
            double[] c = name.endsWith("frente") ? new double[] { d, 0.0, 90.0 } : name.equals("dorso") ? new double[] { -1.6, -1.8, -45.0 }
                    : name.equals("zurdo") ? new double[] { 0.6, -d, 0.0 } : name.equals("segunda") ? new double[] { 1.9, 1.9, 135.0 } : new double[] { 0.6, d, 180.0 };
            double y = player.getY() + 0.9 - 1.78 + (name.equals("arriba") ? 0.25 : 0.1);
            s.xo = s.getX();
            s.yo = s.getY();
            s.zo = s.getZ();
            s.setPos(player.getX() + c[0], y, player.getZ() + c[1]);
            s.setYRot((float) c[2]);
            s.yRotO = (float) c[2];
            s.setYHeadRot((float) c[2]);
            s.yHeadRotO = (float) c[2];
            s.setXRot(3.0f);
            s.xRotO = 3.0f;
            mc.setCameraEntity(s);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (mc.getConnection() != null) {
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(player.getX(), player.getY(), player.getZ(),
                        player.getYRot(), player.getXRot(), player.onGround()));
            }
        }
        int a = t - START;
        int r = t - go;
        boolean shoot = a == -1 || a >= 1 && a <= 4 || a == 5 || a == 10 || a == 15 || a == 20 || a == 34 || r == 1 || r == 2 || r == 4 || r == 7 || r == 10 || r == 11 || r == 12 || r == 13 || r == 14
                || r == 15;
        if (shoot) {
            shot(mc, String.format("%02d-%s-%s", scene, name, r >= 0 ? String.format("s%02d", r) : a < 0 ? "a-antes" : String.format("t%02d", a)));
        }
        if (a == 20) {
            ComfysAnimations.LOGGER.info("[DevBowTest] {} usando={} ticks={}", name, player.isUsingItem(), player.getTicksUsingItem());
        }
    }

    // Un jugador que acaba de llegar, dibujado antes de su primer tick (aquí se cerraba el juego: la capa de los ojos aún no tenía estado)
    private static void justArrived(Minecraft mc) {
        for (boolean first : new boolean[] { false, true }) {
            var arrived = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Nuevo"));
            arrived.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            var layers = ((dev.kosmx.playerAnim.impl.IAnimatedPlayer) arrived).playerAnimator_getAnimation();
            if (first) {
                // (y preguntándole a las capas sin prepararlas)
                layers.get3DTransform("rightArm", dev.kosmx.playerAnim.api.TransformType.ROTATION, dev.kosmx.playerAnim.core.util.Vec3f.ZERO);
            }
            var buffers = mc.renderBuffers().bufferSource();
            mc.getEntityRenderDispatcher().getRenderer(arrived).render(arrived, 0.0f, 0.5f, new com.mojang.blaze3d.vertex.PoseStack(), buffers, 15728880);
            buffers.endBatch();
        }
        ComfysAnimations.LOGGER.info("[DevBowTest] jugador recién llegado dibujado sin fallos");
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
        String name = "comfysanimations-arco";
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = "comfysanimations-arco-" + n;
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
        Screenshot.grab(mc.gameDirectory, "arco-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
