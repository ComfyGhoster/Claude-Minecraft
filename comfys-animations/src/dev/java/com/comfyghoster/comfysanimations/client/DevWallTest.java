package com.comfyghoster.comfysanimations.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

// PRUEBA (solo en el Minecraft de pruebas, con run/comfysanimations-paredes.txt): CUÁNTO SE METEN LAS MANOS Y LOS ANTEBRAZOS EN LOS BLOQUES. En cada
// fotograma, con la matriz REAL con la que se dibuja el brazo (así cuentan la estatura, el agachado, la inclinación del cuerpo... vengan del mod que
// vengan), mira 27 puntos del puño y 27 del antebrazo contra las formas de choque reales. Por escena: el máximo (píxeles), qué parte del tiempo pasa
// de medio píxel y de uno, lo que quedan flotando al apoyarse y la rapidez de la mano respecto al cuerpo. El archivo dice las escenas, separadas
// por comas: <sitio>[-ojos][-espada][-zurdo][-grande][-chico]
public final class DevWallTest {
    private static final int END = 64;
    private static final int[] SHOTS = { 12, 20, 28, 36, 44, 52, 60 };
    private static final float PX = 0.9375f / 16.0f;
    private static final List<PlayerRenderer> HOOKED = new ArrayList<>();
    private static int ticks = -1;
    private static int waited;
    private static String[] scenes;
    private static int scene;
    private static int t;
    private static BlockPos base;
    private static ArmorStand camera;
    // Lo medido en la escena: por zona (0 puño, 1 antebrazo) el máximo, y los tiempos
    private static final double[] worst = new double[3];
    private static final int[] worstAt = new int[3];
    private static double half;
    private static double one;
    private static double total;
    private static double floating;
    private static double floatTime;
    private static double fastest;
    private static double leap;
    private static float slideFold = -1.0f;
    private static float fold;
    private static long last;
    private static final Vec3[] lastFist = new Vec3[2];
    private static final double[] sum = new double[3];

    private DevWallTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, e -> {
            if (scenes != null && !HOOKED.contains(e.getRenderer())) {
                HOOKED.add(e.getRenderer());
                e.getRenderer().addLayer(new Probe(e.getRenderer()));
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ScreenEvent.Opening.class, e -> {
            if (ticks >= 0 && Minecraft.getInstance().level != null && e.getNewScreen() != null && e.getNewScreen().getClass().getName().contains("comfystales")) {
                e.setCanceled(true);
            }
        });
    }

    // Una capa del jugador que no dibuja nada: mide (es de las de objetos en la mano porque esas también salen en primera persona)
    private static final class Probe extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Probe(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent, Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffer, int light, AbstractClientPlayer player, float limbSwing, float limbAmount, float partial,
                float age, float headYaw, float headPitch) {
            Minecraft mc = Minecraft.getInstance();
            if (player == mc.player && scenes != null && scene < scenes.length && t > 4 && mc.screen == null && !shadows()) {
                measure(pose, getParentModel(), mc.player, partial);
            }
        }
    }

    // La pasada de sombras de Comfy's Atmosphere dibuja otra vez al jugador, visto desde el sol: esa no se mide
    private static boolean shadows() {
        try {
            java.lang.reflect.Field f = Class.forName("com.comfyghoster.comfysatmosphere.shadow.EntityShadows").getDeclaredField("rendering");
            f.setAccessible(true);
            return f.getBoolean(null);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static List<AABB> solids(LocalPlayer player) {
        List<AABB> out = new ArrayList<>();
        for (VoxelShape s : player.level().getBlockCollisions(player, player.getBoundingBox().inflate(1.4))) {
            out.addAll(s.toAabbs());
        }
        return out;
    }

    // Lo que hay que mover el punto para sacarlo de lo macizo (por el camino más corto, contando los bloques pegados), en bloques. 0 = está fuera
    private static double depth(List<AABB> solids, Vec3 p) {
        if (at(solids, p) == null) {
            return 0.0;
        }
        double best = 9.0;
        for (Direction d : Direction.values()) {
            Vec3 q = p;
            for (int i = 0; i < 6; i++) {
                AABB in = at(solids, q);
                if (in == null) {
                    break;
                }
                double step = switch (d) {
                    case EAST -> in.maxX - q.x;
                    case WEST -> q.x - in.minX;
                    case UP -> in.maxY - q.y;
                    case DOWN -> q.y - in.minY;
                    case SOUTH -> in.maxZ - q.z;
                    default -> q.z - in.minZ;
                };
                q = q.add(Vec3.atLowerCornerOf(d.getNormal()).scale(step + 1.0e-5));
            }
            best = Math.min(best, q.distanceTo(p));
        }
        return best;
    }

    private static AABB at(List<AABB> solids, Vec3 p) {
        for (AABB b : solids) {
            if (p.x > b.minX && p.x < b.maxX && p.y > b.minY && p.y < b.maxY && p.z > b.minZ && p.z < b.maxZ) {
                return b;
            }
        }
        return null;
    }

    private static double away(List<AABB> solids, Vec3 p) {
        double best = 9.0;
        for (AABB b : solids) {
            best = Math.min(best, Math.sqrt(b.distanceToSqr(p)));
        }
        return best;
    }

    private static void measure(PoseStack pose, PlayerModel<?> model, LocalPlayer player, float partial) {
        Vec3 cam = Minecraft.getInstance().getEntityRenderDispatcher().camera.getPosition();
        List<AABB> solids = solids(player);
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - last) / 1.0e9);
        last = now;
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        double deepest = 0.0;
        for (int a = 0; a < 2; a++) {
            ModelPart arm = a == 0 ? model.rightArm : model.leftArm;
            if (!arm.visible) {
                continue;
            }
            Vec3f bend = PlayerAnimationAccess.getPlayerAnimLayer(player).get3DTransform(a == 0 ? "rightArm" : "leftArm", TransformType.BEND, partial, Vec3f.ZERO);
            fold = Math.max(fold, Math.abs(bend.getY()));
            if (HandReach.sliding(player, a, partial) >= 0.95f) {
                slideFold = Math.max(slideFold, Math.abs(bend.getY()) * Mth.RAD_TO_DEG);
            }
            pose.pushPose();
            arm.translateAndRotate(pose);
            Matrix4f m = new Matrix4f(pose.last().pose());
            pose.popPose();
            float side = a == 0 ? -1.0f : 1.0f;
            float c = Mth.cos(bend.getY());
            float s = Mth.sin(bend.getY());
            double near = 9.0;
            for (int zone = 0; zone < 3; zone++) {
                for (int i = 0; i < 27; i++) {
                    float x = side * (-1.0f + (slim ? 3.0f : 4.0f) * (i % 3) / 2.0f);
                    float z = -2.0f + 2.0f * (i / 3 % 3);
                    float l = (zone == 0 ? 3.0f : 0.5f) + (zone == 0 ? 3.0f : 2.5f) * (i / 9) / 2.0f;
                    // (zona 2, el brazo por encima del codo: solo se anota)
                    Vector3f v = m.transformPosition((zone == 2 ? new Vector3f(x, -2.0f + 5.0f * (i / 9) / 2.0f, z) : new Vector3f(x, 4.0f + l * c - z * s, l * s + z * c)).div(16.0f));
                    Vec3 p = cam.add(v.x, v.y, v.z);
                    double d = depth(solids, p) / PX;
                    if (d > worst[zone]) {
                        worst[zone] = d;
                        worstAt[zone] = t;
                    }
                    deepest = zone == 2 ? deepest : Math.max(deepest, d);
                    if (zone == 0) {
                        near = Math.min(near, d > 0.0 ? 0.0 : away(solids, p) / PX);
                    }
                }
            }
            if (deepest > 0.9 && t != told) {
                told = t;
                ComfysAnimations.LOGGER.info(String.format(Locale.ROOT, "[DevWallTest] DENTRO %s t%02d brazo %d: %.2f hombro %.1f %.1f %.1f giro %.2f %.2f %.2f codo %.2f %s", scenes[scene].trim(), t, a,
                        deepest, arm.x, arm.y, arm.z, arm.xRot, arm.yRot, arm.zRot, bend.getY(), BodyContact.debug(player, a)));
            }
            Vector3f f = m.transformPosition(new Vector3f(side, 4.0f + 5.5f * c, 5.5f * s).div(16.0f));
            Vec3 fist = cam.add(f.x, f.y, f.z).subtract(player.getPosition(partial));
            if (lastFist[a] != null && dt > 0.004 && t > 10 && !timed) {
                double speed = fist.distanceTo(lastFist[a]) / dt;
                fastest = Math.max(fastest, speed);
                leap = Math.max(leap, speed * dt / PX);
                if (speed > 25.0) {
                    ComfysAnimations.LOGGER.info(String.format(Locale.ROOT, "[DevWallTest] SALTO %s t%02d brazo %d: %.0f (%.2f bloques en %.0f ms) apoyada %s %s", scenes[scene].trim(), t, a,
                            speed, speed * dt, dt * 1000.0, HandReach.leaning(player, a == 0), BodyContact.debug(player, a)));
                }
            }
            if (dt > 0.004 || lastFist[a] == null) {
                lastFist[a] = fist;
            }
            if (HandReach.leaning(player, a == 0) && t > 24) {
                floating += near * dt;
                floatTime += dt;
            }
        }
        if (t == 62 && !timed) {
            timed = true;
            cost(player, partial);
        }
        total += dt;
        half += deepest > 0.5 ? dt : 0.0;
        one += deepest > 1.0 ? dt : 0.0;
    }

    // Lo que cuesta la corrección en un fotograma (los dos brazos), aquí mismo
    private static void cost(LocalPlayer player, float partial) {
        if (!(PlayerAnimationAccess.getPlayerAssociatedData(player).get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID,
                "body_contact")) instanceof dev.kosmx.playerAnim.api.layered.IAnimation layer)) {
            return;
        }
        int n = 2000;
        long from = System.nanoTime();
        for (int i = 0; i < n; i++) {
            for (int a = 0; a < 2; a++) {
                String arm = a == 0 ? "rightArm" : "leftArm";
                layer.get3DTransform(arm, TransformType.POSITION, partial, new Vec3f(a == 0 ? -5.0f : 5.0f, 2.0f, 0.0f));
                layer.get3DTransform(arm, TransformType.ROTATION, partial, new Vec3f(-0.9f, 0.0f, 0.1f));
                layer.get3DTransform(arm, TransformType.BEND, partial, new Vec3f(0.0f, -0.4f, 0.0f));
            }
        }
        ComfysAnimations.LOGGER.info(String.format(Locale.ROOT, "[DevWallTest] COSTE %s: %.1f microsegundos por fotograma", scenes[scene].trim(), (System.nanoTime() - from) / 1000.0 / n));
    }

    private static boolean timed;
    private static int told;

    private static boolean has(String option) {
        return java.util.Arrays.asList(scenes[scene].trim().split("-")).contains(option);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            File trigger = new File(mc.gameDirectory, "comfysanimations-paredes.txt");
            waited = mc.screen != null && mc.level == null && mc.getOverlay() == null ? waited + 1 : 0;
            if ((mc.screen instanceof TitleScreen || waited > 160) && trigger.exists()) {
                ticks = 0;
                try {
                    scenes = Files.readString(trigger.toPath()).trim().split(",");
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
        if (mc.screen != null) {
            mc.setScreen(null);
        }
        if (ticks < 60) {
            return;
        }
        if (scene >= scenes.length) {
            if (scene == scenes.length) {
                scene++;
                ComfysAnimations.LOGGER.info(String.format(Locale.ROOT, "[DevWallTest] TOTAL %d escenas: puño medio %.2f, antebrazo medio %.2f, tiempo >1px %.1f%%",
                        scenes.length, sum[0] / scenes.length, sum[1] / scenes.length, sum[2] / scenes.length));
            }
            mc.stop();
            return;
        }
        String what = scenes[scene].trim().split("-")[0];
        if (t == 0) {
            setup(mc, player, server, what);
        }
        drive(mc, player, what);
        for (int shot : SHOTS) {
            if (t == shot) {
                Screenshot.grab(mc.gameDirectory, String.format("paredes-%02d-%s-%03d.png", scene, scenes[scene].trim(), t), mc.getMainRenderTarget(), message -> {
                });
            }
        }
        follow(player, what);
        if (++t > (what.equals("desliza") || what.equals("saliente") ? has("corre") ? 46 : 58 : END)) {
            ComfysAnimations.LOGGER.info(String.format(Locale.ROOT,
                    "[DevWallTest] %-22s puño %5.2f (t%02d) antebrazo %5.2f (t%02d) >0,5px %5.1f%% >1px %5.1f%% flota %.2f rapidez %5.1f salto %.1f codo %.2f hombro %.2f CODO AL DESLIZAR %.1f grados", scenes[scene].trim(),
                    worst[0], worstAt[0], worst[1], worstAt[1], 100.0 * half / total, 100.0 * one / total, floatTime > 0.1 ? floating / floatTime : -1.0, fastest, leap, fold, worst[2], slideFold));
            sum[0] += worst[0];
            sum[1] += worst[1];
            sum[2] += 100.0 * one / total;
            worst[0] = worst[1] = worst[2] = half = one = total = floating = floatTime = fastest = leap = 0.0;
            fold = 0.0f;
            slideFold = -1.0f;
            timed = false;
            lastFist[0] = lastFist[1] = null;
            t = 0;
            scene++;
            free(mc);
        }
    }

    // (en las escenas largas la cámara va al lado del jugador)
    private static void follow(LocalPlayer player, String what) {
        if (camera == null || has("ojos") || !what.equals("desliza") && !what.equals("saliente")) {
            return;
        }
        double z = player.getZ() + (has("detras") ? 2.0 : 1.2) * (has("vuelta") == has("detras") ? -1.0 : 1.0);
        camera.xo = camera.xOld = camera.getX();
        camera.yo = camera.yOld = camera.getY();
        camera.zo = camera.zOld = camera.getZ();
        camera.setPos(base.getX() - 1.5, camera.getY(), z);
        float yaw = (float) (Mth.atan2(-(player.getX() - camera.getX()), player.getZ() - z) * Mth.RAD_TO_DEG);
        camera.setYRot(yaw);
        camera.yRotO = yaw;
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
    }

    private static void free(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keySprint.setDown(false);
    }

    // Lo que hace el jugador en cada escena (los muros quedan al sur, +z, o a los lados)
    private static void drive(Minecraft mc, LocalPlayer player, String what) {
        boolean go = t > 6;
        float yaw = 0.0f;
        float pitch = 10.0f;
        free(mc);
        if (has("ataca") && t > 14 && t % 12 == 0) {
            net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
        }
        switch (what) {
            case "lado" -> {
                // (rozando la pared, que queda a su derecha al ir hacia el norte y a su izquierda al volver)
                yaw = t < 34 ? 180.0f : 0.0f;
                mc.options.keyUp.setDown(go);
                (t < 34 ? mc.options.keyRight : mc.options.keyLeft).setDown(go);
            }
            case "ladoquieto" -> {
                yaw = t < 34 ? 180.0f : 0.0f;
                (t < 34 ? mc.options.keyRight : mc.options.keyLeft).setDown(go && t % 34 < 14);
            }
            case "angulo" -> {
                yaw = t < 34 ? 45.0f : -45.0f;
                mc.options.keyUp.setDown(go);
            }
            case "rincon" -> {
                yaw = -45.0f + (t > 34 ? (t - 34) * 3.0f : 0.0f);
                mc.options.keyUp.setDown(go);
            }
            case "esquina" -> {
                yaw = t < 30 ? 180.0f : 180.0f + Math.min(90.0f, (t - 30) * 9.0f);
                mc.options.keyUp.setDown(go);
                mc.options.keyRight.setDown(go && t < 30);
            }
            case "desliza", "saliente" -> {
                // (vuelta: en el otro sentido, la pared a su izquierda; espaldas: andando hacia atrás; cambio: a mitad, media vuelta de espaldas)
                yaw = has("vuelta") ? 0.0f : 180.0f;
                boolean backwards = has("espaldas") || has("cambio") && t > 30;
                (backwards ? mc.options.keyDown : mc.options.keyUp).setDown(go);
                mc.options.keySprint.setDown(go && has("corre"));
            }
            case "corre" -> {
                mc.options.keyUp.setDown(go);
                mc.options.keySprint.setDown(go);
            }
            case "gira" -> {
                yaw = go ? (t - 6) * 24.0f : 0.0f;
                mc.options.keyUp.setDown(go && t < 12);
            }
            case "salta" -> {
                mc.options.keyUp.setDown(go);
                mc.options.keyJump.setDown(go);
            }
            case "agacha" -> {
                mc.options.keyUp.setDown(go);
                mc.options.keyShift.setDown(go && t % 24 < 12);
            }
            case "techo" -> {
                yaw = t * 4.0f;
                pitch = t < 34 ? 10.0f : -50.0f;
                mc.options.keyUp.setDown(go);
                mc.options.keyJump.setDown(go && t % 20 < 4);
            }
            case "pasillo" -> {
                yaw = 180.0f;
                mc.options.keyUp.setDown(go);
                mc.options.keySprint.setDown(go && t > 30);
            }
            default -> mc.options.keyUp.setDown(go);
        }
        player.setYRot(yaw);
        if (!go) {
            // (empieza ya de cara a donde va: sin una media vuelta en un tick)
            player.yBodyRot = player.yBodyRotO = player.yHeadRot = player.yHeadRotO = player.yRotO = yaw;
        }
        // (desde los ojos: mirando al frente, a la pared, o hacia atrás y abajo)
        if (has("ojos") && what.equals("desliza") && t > 24) {
            // (sigue andando a lo largo de la pared, con la cabeza vuelta hacia ella)
            player.setYRot(yaw + (has("vuelta") ? -45.0f : 45.0f));
            (has("vuelta") ? mc.options.keyRight : mc.options.keyLeft).setDown(true);
            pitch = t < 40 ? 40.0f : 70.0f;
        }
        player.setXRot(pitch);
        if (!has("ojos")) {
            // (con la cámara aparte, Minecraft no hace caso a las teclas: se le empuja como andaría)
            double f = mc.options.keyUp.isDown() ? 1.0 : mc.options.keyDown.isDown() ? -1.0 : 0.0;
            double s = (mc.options.keyLeft.isDown() ? 1.0 : 0.0) - (mc.options.keyRight.isDown() ? 1.0 : 0.0);
            boolean run = mc.options.keySprint.isDown();
            double v = (run ? 0.153 : mc.options.keyShift.isDown() ? 0.035 : 0.118) / Math.max(1.0, Math.hypot(f, s));
            if (what.equals("desliza") || what.equals("saliente")) {
                v *= run ? 0.281 / 0.153 : 0.216 / 0.118;
            }
            float r = yaw * Mth.DEG_TO_RAD;
            player.setSprinting(run);
            if (go) {
                player.setDeltaMovement((-Mth.sin(r) * f + Mth.cos(r) * s) * v, mc.options.keyJump.isDown() && player.onGround() ? 0.42 : player.getDeltaMovement().y,
                        (Mth.cos(r) * f + Mth.sin(r) * s) * v);
            }
        }
    }

    private static void setup(Minecraft mc, LocalPlayer player, MinecraftServer server, String what) {
        if (base == null) {
            base = player.blockPosition();
        }
        Config.IDLE_DELAY.set(120);
        boolean eyes = has("ojos");
        mc.options.hideGui = !eyes;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.mainHand().set(has("zurdo") ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT);
        mc.options.broadcastOptions();
        java.util.Map<BlockPos, BlockState> put = new java.util.LinkedHashMap<>();
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        double x = 0.5;
        double z = 0.0;
        Vec3 eye = new Vec3(-2.4, 1.2, -0.6);
        switch (what) {
            case "lado", "ladoquieto", "esquina" -> {
                // (muro al este, largo; en "esquina" se acaba a mitad)
                for (int i = what.equals("esquina") ? -2 : -8; i <= 4; i++) {
                    put.put(base.offset(1, 0, i), stone);
                    put.put(base.offset(1, 1, i), stone);
                    put.put(base.offset(1, 2, i), stone);
                }
                x = 0.69;
                z = what.equals("ladoquieto") ? 0.0 : 2.0;
                eye = new Vec3(-2.4, 1.6, what.equals("ladoquieto") ? -1.2 : -1.0);
            }
            case "desliza", "saliente" -> {
                // (11 bloques de pared. "desliza": lisa, con un hueco de puerta; "saliente": de cristal, con pilares que salen medio bloque)
                for (int i = -5; i <= 5; i++) {
                    boolean pillar = i == 2 || i == 1 || i == -2;
                    for (int y = 0; y < 3; y++) {
                        if (what.equals("saliente")) {
                            put.put(base.offset(1, y, i), pillar ? stone : Blocks.GLASS_PANE.defaultBlockState());
                        } else if (i != 0 || y == 2) {
                            put.put(base.offset(1, y, i), stone);
                        }
                    }
                }
                x = what.equals("saliente") ? 0.67 : 0.45;
                z = has("vuelta") != has("espaldas") ? -5.0 : 5.0;
                eye = new Vec3(-2.0, 1.6, z);
            }
            case "pasillo" -> {
                for (int i = -8; i <= 4; i++) {
                    for (int y = 0; y < 3; y++) {
                        put.put(base.offset(1, y, i), stone);
                        put.put(base.offset(-1, y, i), stone);
                    }
                }
                z = 3.0;
                eye = new Vec3(0.0, 1.9, -4.0);
            }
            case "techo" -> {
                for (BlockPos p : BlockPos.betweenClosed(base.offset(-3, 2, -3), base.offset(3, 2, 3))) {
                    put.put(p.immutable(), stone);
                }
                eye = new Vec3(-3.0, 1.2, -1.5);
            }
            case "rincon" -> {
                for (int i = -2; i <= 1; i++) {
                    for (int y = 0; y < 3; y++) {
                        put.put(base.offset(1, y, i), stone);
                        put.put(base.offset(i, y, 1), stone);
                    }
                }
            }
            default -> {
                BlockState low = stone;
                BlockState high = stone;
                switch (what) {
                    case "losa" -> high = Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
                    case "escalera" -> high = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
                    case "valla" -> low = high = Blocks.OAK_FENCE.defaultBlockState();
                    case "muro" -> low = high = Blocks.COBBLESTONE_WALL.defaultBlockState();
                    case "cristal" -> low = high = Blocks.GLASS_PANE.defaultBlockState();
                    case "puerta" -> {
                        low = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
                        high = low.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
                    }
                    default -> {
                    }
                }
                for (int i = -3; i <= 3; i++) {
                    put.put(base.offset(i, 0, 1), low);
                    put.put(base.offset(i, 1, 1), high);
                    if (low == stone && high == stone) {
                        put.put(base.offset(i, 2, 1), stone);
                    }
                }
                z = what.equals("corre") ? -4.5 : 0.0;
            }
        }
        double startX = x - (what.startsWith("lado") || what.equals("esquina") ? (has("grande") ? 0.04 : 0.0) : 0.0);
        double size = has("grande") ? 1.12 : has("chico") ? 0.85 : 1.0;
        // (el grande no cabe tan pegado a la pared)
        double startZ = z - Math.max(0.0, size - 1.0) * 0.35;
        UUID id = player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            ServerLevel level = p.serverLevel();
            level.setDayTime(5000L);
            for (BlockPos pos : BlockPos.betweenClosed(base.offset(-5, 0, -9), base.offset(5, 4, 7))) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            put.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            // (vallas, muros y cristales, unidos entre ellos)
            put.keySet().forEach(pos -> level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.getAbilities().mayfly = false;
            p.onUpdateAbilities();
            p.getInventory().clearContent();
            if (!net.neoforged.fml.ModList.get().isLoaded("comfystales") || size != 1.0) {
                p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(size);
            }
            p.setItemSlot(EquipmentSlot.MAINHAND, has("espada") ? new ItemStack(Items.IRON_SWORD) : ItemStack.EMPTY);
            p.teleportTo(level, base.getX() + startX, base.getY(), base.getZ() + 0.5 + startZ, 0.0f, 0.0f);
        });
        if (eyes) {
            mc.setCameraEntity(player);
            return;
        }
        ArmorStand stand = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        Vec3 at = new Vec3(base.getX() + 0.5 + eye.x, base.getY() + eye.y - 1.0, base.getZ() + 0.5 + eye.z);
        Vec3 look = new Vec3(base.getX() + 0.5, base.getY() + 1.1, base.getZ() + (what.startsWith("lado") || what.equals("desliza") || what.equals("saliente") || what.equals("esquina") ? 0.3 : 0.7)).subtract(at.add(0.0, 1.6, 0.0));
        float yaw = (float) (Mth.atan2(-look.x, look.z) * Mth.RAD_TO_DEG);
        stand.moveTo(at.x, at.y, at.z, yaw, (float) (-Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG));
        stand.setYHeadRot(yaw);
        stand.yHeadRotO = yaw;
        stand.yBodyRot = yaw;
        stand.setOldPosAndRot();
        camera = stand;
        mc.setCameraEntity(camera);
    }

    private static void openWorld(Minecraft mc) {
        String name = "comfysanimations-paredes";
        for (int n = 2; mc.getLevelSource().levelExists(name); n++) {
            name = "comfysanimations-paredes-" + n;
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
}
