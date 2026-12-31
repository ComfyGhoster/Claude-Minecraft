package com.comfyghoster.comfystales.client;

import java.io.File;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.ModAttachments;
import com.comfyghoster.comfystales.Races;
import com.comfyghoster.comfystales.ServerWardrobe;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y si existe run/comfystales-dobleces.txt. Crea el personaje en un mundo plano nuevo, le
// pone distintos conjuntos (mangas largas y pantalones largos sin zapatos; y también con botas, zapatillas y faldones, para ver que nada se
// descoloca) y le fotografía de PERFIL y de cerca andando, corriendo y andando agachado, para ver que los puños y los bajos en relieve se
// doblan con el codo y la rodilla (GarmentRelief). La cámara es un soporte de armadura invisible (solo en el cliente) que va a su lado.
// Los dos primeros conjuntos se fotografían también "antes" (GarmentRelief.splitAtJoint = false), para comparar. Partículas al mínimo
// (las de correr, trocitos de tierra, se confundían con piezas sueltas). Capturas en run/screenshots/comfystales-dobleces-*.png
public final class DevBendTest {
    private static int ticks = -1;
    private static int screenAt = -1;
    private static int worldAt = -1;
    private static ArmorStand camera;

    private record Run(String name, boolean split, Garments.Garment... pieces) {
    }

    private static final Run[] RUNS = {
            new Run("vaqueros-antes", false, Garments.HOODIE, Garments.JEANS),
            new Run("vaqueros-despues", true, Garments.HOODIE, Garments.JEANS),
            new Run("tela-antes", false, Garments.LINEN_SHIRT, Garments.CLOTH_TROUSERS),
            new Run("tela-despues", true, Garments.LINEN_SHIRT, Garments.CLOTH_TROUSERS),
            new Run("tunica-botas", true, Garments.TUNIC, Garments.CLOTH_TROUSERS, Garments.LEATHER_BOOTS),
            new Run("abrigo-zapatillas", true, Garments.WAYFARER_COAT, Garments.JEANS, Garments.SNEAKERS) };
    private static final String[] POSES = { "andando", "corriendo", "agachado", "doblado" };
    private static final int POSE_TICKS = 40;
    private static final int RUN_TICKS = 20 + POSES.length * POSE_TICKS;

    private DevBendTest() {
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
            if ((mc.screen instanceof TitleScreen || mc.screen instanceof StoryTitleScreen)
                    && new File(mc.gameDirectory, "comfystales-dobleces.txt").exists()) {
                ticks = 0;
                DevCreatorTest.openWorld(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        ticks++;
        mc.options.pauseOnLostFocus = false;
        var player = mc.player;
        if (screenAt < 0) {
            if (mc.screen instanceof CharacterScreen screen) {
                screenAt = ticks;
                screen.devSet(new Appearance(true, false, false, 1.0f, 0.4f, -1, 0, 0, 2, 0, 0), Races.byId("human"), "BODY", 0, 180.0f);
                screen.devConfirm();
            } else if (ticks > 400) {
                mc.stop();
            }
            return;
        }
        if (worldAt < 0) {
            // (tras la introducción)
            if (ticks - screenAt > 450) {
                worldAt = ticks;
                if (mc.screen != null) {
                    mc.setScreen(null);
                }
                mc.options.hideGui = true;
                mc.options.particles().set(ParticleStatus.MINIMAL);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
                camera.setInvisible(true);
                camera.setNoGravity(true);
                camera.setPos(player.getX(), player.getY(), player.getZ());
                mc.level.addEntity(camera);
                mc.setCameraEntity(camera);
            }
            return;
        }
        int t = ticks - worldAt;
        int index = t / RUN_TICKS;
        int local = t % RUN_TICKS;
        if (index >= RUNS.length) {
            release(mc);
            mc.setCameraEntity(player);
            mc.stop();
            return;
        }
        if (!forcedAdded) {
            forcedAdded = true;
            dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess.getPlayerAnimLayer(player).addAnimLayer(2000, FORCED);
        }
        Run run = RUNS[index];
        var server = mc.getSingleplayerServer();
        var id = player.getUUID();
        int pose = (local - 20) / POSE_TICKS;
        int inPose = (local - 20) % POSE_TICKS;
        if (local == 1) {
            GarmentRelief.splitAtJoint = run.split();
            GarmentRelief.clear();
            if (server != null) {
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayer(id);
                    if (p != null) {
                        var data = ServerWardrobe.dataOf(p);
                        for (Garments.Slot slot : Garments.Slot.values()) {
                            data = data.takeOff(slot);
                        }
                        p.setData(ModAttachments.WARDROBE, data);
                        for (Garments.Garment g : run.pieces()) {
                            ServerWardrobe.wearFromHand(p, new ItemStack(g.item().get()));
                        }
                    }
                });
            }
        }
        if (local >= 20 && inPose == 0) {
            // Cada pose empieza de pie en el suelo, en el mismo sitio, mirando hacia +Z
            release(mc);
            if (server != null) {
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayer(id);
                    if (p != null) {
                        var level = p.serverLevel();
                        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                        p.teleportTo(level, 0.5, y, 0.5, 0.0f, 0.0f);
                    }
                });
            }
        }
        if (local >= 20 && inPose == 3) {
            switch (POSES[pose]) {
                case "andando" -> mc.options.keyUp.setDown(true);
                case "corriendo" -> {
                    mc.options.keyUp.setDown(true);
                    mc.options.keySprint.setDown(true);
                }
                case "doblado" -> FORCED.active = true;
                case "agachado" -> {
                    mc.options.keyUp.setDown(true);
                    mc.options.keyShift.setDown(true);
                }
                default -> {
                }
            }
        }
        // (con la cámara en otra entidad, Minecraft no pasa las teclas de andar al jugador: se le empuja a mano)
        if (local >= 20 && inPose >= 3 && mc.options.keyUp.isDown()) {
            player.zza = 1.0f;
            if (mc.options.keySprint.isDown()) {
                player.setSprinting(true);
            }
        }
        // La cámara: a su derecha (-X... la que mira hacia -X), a media altura y cerca; le sigue cada tick
        if (camera != null) {
            camera.setOldPosAndRot();
            camera.setPos(player.getX() + 2.4, player.getY() + 0.95 - camera.getEyeHeight(), player.getZ());
            camera.setYRot(90.0f);
            camera.setXRot(0.0f);
            camera.yRotO = 90.0f;
            camera.xRotO = 0.0f;
            camera.setYHeadRot(90.0f);
        }
        if (local >= 20 && (inPose == 22 || inPose == 26 || inPose == 30)) {
            shot(mc, run.name() + "-" + POSES[pose] + "-" + (inPose == 22 ? "a" : inPose == 26 ? "b" : "c"));
        }
    }

    // Una pose quieta con las rodillas y los codos MUY doblados (Player Animator, por encima de todo), para ver bien si los bajos y los
    // puños en relieve siguen a la espinilla y al antebrazo. BEND: x = eje del doblez, y = cuánto
    private static final ForcedBend FORCED = new ForcedBend();
    private static boolean forcedAdded;

    private static final class ForcedBend implements dev.kosmx.playerAnim.api.layered.IAnimation {
        boolean active;

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public dev.kosmx.playerAnim.core.util.Vec3f get3DTransform(String modelName, dev.kosmx.playerAnim.api.TransformType type,
                float tickDelta, dev.kosmx.playerAnim.core.util.Vec3f value) {
            boolean bend = type == dev.kosmx.playerAnim.api.TransformType.BEND;
            boolean rotation = type == dev.kosmx.playerAnim.api.TransformType.ROTATION;
            switch (modelName) {
                case "rightLeg" -> {
                    if (bend) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(0.0f, 1.3f, 0.0f);
                    }
                    if (rotation) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(-0.9f, 0.0f, 0.0f);
                    }
                }
                case "leftLeg" -> {
                    if (bend) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(0.0f, 1.0f, 0.0f);
                    }
                    if (rotation) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(0.4f, 0.0f, 0.0f);
                    }
                }
                case "rightArm", "leftArm" -> {
                    if (bend) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(0.0f, -1.2f, 0.0f);
                    }
                    if (rotation) {
                        return new dev.kosmx.playerAnim.core.util.Vec3f(-0.6f, 0.0f, 0.0f);
                    }
                }
                default -> {
                }
            }
            return value;
        }
    }

    private static void release(Minecraft mc) {
        FORCED.active = false;
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyShift.setDown(false);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfystales-dobleces-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
    }
}
