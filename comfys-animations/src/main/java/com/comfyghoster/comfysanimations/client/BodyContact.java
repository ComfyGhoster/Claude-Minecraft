package com.comfyghoster.comfysanimations.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

// EL CUERPO NO ATRAVIESA LAS COSAS (tercera persona). La caja de choque de Minecraft (0,6 de ancho) no se toca: lo que se corrige es lo que
// SE VE. Es la capa más alta de tercera persona (4500): recibe la pose final de todas las demás (pasos, manos que tocan, Combat...) y
// solo cambia lo que se metería dentro de un bloque:
//  - BRAZOS: cada tick se guarda lo macizo que hay alrededor (las formas de choque REALES: losas, vallas, escaleras...) y EN CADA FOTOGRAMA se mira
//    si el puño o el antebrazo de la pose de ese fotograma, con su grosor, el tamaño del jugador y la inclinación del cuerpo, quedan dentro de
//    algo; si es así, la mano se saca a la superficie y el codo se dobla lo justo (ArmGuard) => la mano queda APOYADA.
//    Pegado de lado a una pared, el hombro (el modelo es más ancho que la caja de choque) se mete un poco hacia dentro
//  - CABEZA: mirando abajo junto a una pared, la cabeza (que gira desde el cuello) se metería en ella: se levanta un poco y se aparta
//  - Todo entra y sale con suavidad (pesos que se acercan poco a poco) y no hace nada si nada choca
// Rendimiento: solo jugadores a menos de 24 bloques; sin nada sólido cerca del brazo no se hace ninguna cuenta
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class BodyContact {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "body_contact");
    // Por encima de todas, también de la cintura (5050) y la respiración (5100), que mueven los hombros y los brazos: si alguna los moviera después,
    // la mano volvería a entrar en la pared. En primera persona no hace nada
    private static final int LAYER_PRIORITY = 5200;
    // Píxeles del modelo a bloques (el jugador se dibuja a 0,9375)
    private static final float PX = 0.9375f / 16.0f;
    // Lo que sobresale por delante de la mano un objeto (espada, ballesta...), bloques
    private static final double ITEM = 0.45;
    private static final double RANGE_SQR = 24.0 * 24.0;
    // Lo que tarda en soltarse una corrección que ya no hace falta (ticks)
    private static final float RELEASE = 2.5f;

    // ¿Se está dibujando el mundo? (el muñeco del inventario y el del HUD son el mismo jugador, girado y sin paredes)
    private static boolean world;

    // (solo para las pruebas: apagarla para comparar)
    static boolean disabled;

    private BodyContact() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Contact::new);
    }

    // ---- Para otras animaciones (FoliageSweep de Comfy's Animations...): ¿esa mano está apoyada en algo? (0 = nada, 1 = del todo)
    public static float handWeight(Player player, boolean rightHand) {
        if (player instanceof AbstractClientPlayer p && PlayerAnimationAccess.getPlayerAssociatedData(p).get(LAYER_ID) instanceof Contact c) {
            return c.weight[rightHand ? 0 : 1];
        }
        return 0.0f;
    }

    // ¿Se está apoyando en una superficie con alguna mano (o con las manos que tocan paredes de HandReach)?
    public static boolean isBracing(Player player) {
        return handWeight(player, true) > 0.3f || handWeight(player, false) > 0.3f
                || (player instanceof AbstractClientPlayer p && HandReach.mode(p) == 1);
    }

    // Lo que la animación de apartar vegetación (FoliageSweep, del mismo mod) usa esa mano: entonces esta cede
    private static float foliage(Player player, boolean right) {
        return Mth.clamp(FoliageSweep.handWeight(player, right), 0.0f, 1.0f);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c) {
                c.update(player.distanceToSqr(cam) < RANGE_SQR
                        && !(player == mc.player && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player));
            }
        }
    }

    // (solo para las pruebas)
    static String debug(AbstractClientPlayer player, int a) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c
                ? String.format(java.util.Locale.ROOT, "movida %.1f codo %.2f (llega %.2f)", c.guard[a].moved, c.guard[a].bend, c.inBend[a])
                : "";
    }

    // Lo que está metido el hombro hacia dentro junto a una pared (píxeles)
    static Vector3f tucked(AbstractClientPlayer player, int a) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c ? c.guard[a].tucked() : new Vector3f();
    }

    // Hacia dónde está girado el cuerpo en el mundo (también mientras se dibuja su muñeco en la pantalla, que lo gira un momento)
    static float bodyYaw(AbstractClientPlayer player, float tickDelta) {
        if (!world && PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c) {
            return Mth.rotLerp(tickDelta, c.bodyYawO, c.bodyYaw);
        }
        return Mth.rotLerp(tickDelta, player.yBodyRotO, player.yBodyRot);
    }

    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Pre event) {
        world = true;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c) {
                c.bodyYaw = player.yBodyRot;
                c.bodyYawO = player.yBodyRotO;
            }
        }
    }

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Pre event) {
        world = false;
    }

    @SubscribeEvent
    static void onScreen(ScreenEvent.Render.Pre event) {
        world = false;
    }

    // Lo que otros mods cambian al terminar de colocar el modelo (Comfy's Tales: brazos más o menos gruesos, y su sitio), para el fotograma siguiente
    @SubscribeEvent
    static void onDrawn(RenderPlayerEvent.Post event) {
        if (world && event.getEntity() instanceof AbstractClientPlayer player && !FirstPersonMode.isFirstPersonPass()
                && PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Contact c) {
            c.drawn(event.getRenderer().getModel());
        }
    }

    // ---- Matemáticas del brazo en el espacio del modelo (píxeles; +x = izquierda del jugador, +y = abajo, -z = delante)

    // Aplica el giro de una pieza (Minecraft gira Z·Y·X) a un vector
    private static double[] rotate(double rx, double ry, double rz, double x, double y, double z) {
        double c = Math.cos(rx);
        double s = Math.sin(rx);
        double y1 = y * c - z * s;
        double z1 = y * s + z * c;
        c = Math.cos(ry);
        s = Math.sin(ry);
        double x2 = x * c + z1 * s;
        double z2 = -x * s + z1 * c;
        c = Math.cos(rz);
        s = Math.sin(rz);
        return new double[] { x2 * c - y1 * s, x2 * s + y1 * c, z2 };
    }

    private static final class Contact implements IAnimation {
        private final AbstractClientPlayer player;
        // Lo que llega de las capas de abajo (el codo, del fotograma anterior: Player Animator lo pide después que el giro)
        private final float[] inBend = new float[2];
        private final float[] headRot = new float[3];
        // Ticks desde que se dibujó por última vez (en un tirón pasan varios sin dibujar: no por eso hay que soltar la pared)
        private int unseen = 100;
        // Por brazo (0 derecho, 1 izquierdo): cuánto se está corrigiendo (0 a 1, para otras animaciones), sus cuentas y dónde se dibuja el hombro
        final float[] weight = new float[2];
        private final ArmGuard[] guard = { new ArmGuard(), new ArmGuard() };
        private final Vector3f[] shoulder = { new Vector3f(-5.0f, 2.0f, 0.0f), new Vector3f(5.0f, 2.0f, 0.0f) };
        private final Vector3f[] written = { new Vector3f(), new Vector3f() };
        private final boolean[] solved = new boolean[2];
        // Lo que se retira la mano para que no se meta lo que lleva (píxeles): lo que haría falta, y lo que se retira ya
        private final Vector3f[] pullWanted = { new Vector3f(), new Vector3f() };
        private final Vector3f[] pull = { new Vector3f(), new Vector3f() };
        private final Vector3f[] pullO = { new Vector3f(), new Vector3f() };
        // Lo macizo de alrededor, respecto a "origin"; el cuerpo entero (movido y girado por las animaciones) y hacia dónde está girado
        private List<ArmGuard.Box> boxes = List.of();
        private Vec3 origin = Vec3.ZERO;
        private final Vector3f bodyMove = new Vector3f();
        private final Vector3f bodyTurn = new Vector3f();
        float bodyYaw;
        float bodyYawO;
        // El grosor de los brazos y lo que se les mueve el hombro al dibujarlos; y cuándo fue el último fotograma
        private float thickX = 1.0f;
        private float thickZ = 1.0f;
        private float shift;
        private final float[] lastTime = new float[2];
        // Cabeza: cuánto se levanta (radianes) y cuánto se echa atrás (píxeles)
        private float headLift;
        private float headLiftO;
        private float headBack;
        private float headBackO;

        Contact(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean near) {
            headLiftO = headLift;
            headBackO = headBack;
            boolean on = near && unseen++ < 10 && player.isAlive() && !player.isSpectator() && !player.isSleeping() && !player.isPassenger()
                    && !player.isSwimming() && !player.isFallFlying() && !player.isVisuallyCrawling();
            Level level = player.level();
            // Comprobación barata: ¿hay algo sólido alrededor de la parte de arriba del cuerpo? Si no, todo se suelta y no se lanza ningún rayo
            if (on) {
                AABB box = player.getBoundingBox();
                AABB upper = new AABB(box.minX - 0.75, box.minY + 0.4, box.minZ - 0.75, box.maxX + 0.75, box.maxY + 0.3, box.maxZ + 0.75);
                on = !level.noCollision(upper);
            }
            boxes = on && !StepAnimator.holdsAtlasTwoHanded(player) ? gather(level) : List.of();
            for (int a = 0; a < 2; a++) {
                float want = boxes.isEmpty() ? 0.0f : Mth.clamp(guard[a].moved / 1.5f, 0.0f, 1.0f);
                weight[a] = approach(weight[a], want, want > weight[a] ? 0.45f : 0.25f);
                pullO[a].set(pull[a]);
                if (boxes.isEmpty()) {
                    pullWanted[a].zero();
                }
                pull[a].lerp(pullWanted[a], 0.35f);
            }
            float[] head = on ? solveHead(level) : null;
            headLift = approach(headLift, head == null ? 0.0f : head[0], 0.35f);
            headBack = approach(headBack, head == null ? 0.0f : head[1], 0.35f);
        }

        private static float approach(float v, float target, float k) {
            float n = v + (target - v) * k;
            return Math.abs(n - target) < 0.005f ? target : n;
        }

        // Lo macizo que alcanzan los brazos (el suelo no: de eso se ocupa FloorGuard)
        private List<ArmGuard.Box> gather(Level level) {
            float size = player.getScale();
            origin = Vec3.atLowerCornerOf(player.blockPosition());
            AABB area = player.getBoundingBox().inflate(0.6 * size, 0.0, 0.6 * size).expandTowards(0.0, 0.5 * size, 0.0);
            BlockPos held = HandReach.gripPos(player);
            CollisionContext context = CollisionContext.of(player);
            List<ArmGuard.Box> out = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(area.minX), Mth.floor(area.minY), Mth.floor(area.minZ), Mth.floor(area.maxX),
                    Mth.floor(area.maxY), Mth.floor(area.maxZ))) {
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.is(BlockTags.CLIMBABLE)) {
                    continue;
                }
                // (lo que está agarrando no estorba: la tapa de un cofre y la hoja de una puerta se mueven con la mano)
                if (held != null && held.distManhattan(pos) <= 1 && state.is(level.getBlockState(held).getBlock())) {
                    continue;
                }
                VoxelShape shape = state.getCollisionShape(level, pos, context);
                if (shape.isEmpty()) {
                    continue;
                }
                for (AABB box : shape.toAabbs()) {
                    AABB at = box.move(pos);
                    if (at.maxY > player.getY() + 0.3 && at.intersects(area)) {
                        out.add(ArmGuard.Box.of(at.move(-origin.x, -origin.y, -origin.z)));
                    }
                }
            }
            return out;
        }

        void drawn(PlayerModel<?> model) {
            thickX = model.rightArm.xScale;
            thickZ = model.rightArm.zScale;
            shift = Mth.clamp(model.rightArm.x - shoulder[0].x, -2.0f, 2.0f);
        }

        // Del modelo (píxeles) al mundo (bloques, respecto a "origin"), tal como se dibuja en este fotograma
        private void begin(ArmGuard arm, float side, float tickDelta) {
            float size = player.getScale();
            Vec3 at = player.getPosition(tickDelta).subtract(origin);
            Matrix4f m = new Matrix4f()
                    .translate((float) at.x, (float) at.y - (player.isCrouching() ? 0.125f * size : 0.0f), (float) at.z)
                    .rotateY(Mth.PI - bodyYaw(player, tickDelta) * Mth.DEG_TO_RAD).scale(size)
                    .translate(bodyMove.x, bodyMove.y + 0.7f, bodyMove.z).rotate(BowAim.fromAngles(bodyTurn.x, bodyTurn.y, bodyTurn.z)).translate(0.0f, -0.7f, 0.0f)
                    .scale(-PX, -PX, PX).translate(0.0f, -1.501f * 16.0f, 0.0f);
            // (el sitio libre: el cuerpo a la altura del brazo, dentro de su caja de choque)
            Vector3f s = m.transformPosition(new Vector3f(side * 5.0f, 2.0f, 0.0f));
            double half = player.getBbWidth() * 0.5 - 0.01;
            arm.begin(boxes, m, Mth.clamp(s.x, at.x - half, at.x + half), Mth.clamp(s.y, at.y + 0.1, at.y + player.getBbHeight() - 0.05),
                    Mth.clamp(s.z, at.z - half, at.z + half));
        }

        private boolean idle(int a) {
            return boxes.isEmpty() && guard[a].idle() && pull[a].lengthSquared() < 1.0e-3f && pullO[a].lengthSquared() < 1.0e-3f;
        }

        // Lo que lleva en la mano (sale del puño hacia delante): si se mete en algo, cuánto hay que retirar la mano
        private void pullItem(int a, Quaternionf turn, float bend) {
            pullWanted[a].zero();
            boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
            if ((a == 0 == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty()) {
                return;
            }
            Vector3f dir = turn.transform(new Vector3f(0.0f, Mth.sin(bend), -Mth.cos(bend)));
            Vector3f hand = turn.transform(new Vector3f(0.0f, 4.0f + 5.0f * Mth.cos(bend), 5.0f * Mth.sin(bend))).add(shoulder[a]);
            float length = (float) (ITEM / PX);
            float over = guard[a].blocked(hand, new Vector3f(dir).mul(length).add(hand));
            if (over > 0.0f) {
                pullWanted[a].set(dir).mul(-Math.min(over * length, 6.0f));
            }
        }

        // Cuánto se deja la pose como llega: la mano que aparta la hierba, y en una voltereta (el cuerpo entero muy girado: ahí un brazo buscando la
        // pared se retuerce)
        private float cede(int a) {
            float spin = 2.0f * (float) Math.acos(Mth.clamp(Math.abs(BowAim.fromAngles(bodyTurn.x, bodyTurn.y, bodyTurn.z).w), 0.0f, 1.0f));
            return Math.max(foliage(player, a == 0), Mth.clamp((spin - 0.7f) / 0.5f, 0.0f, 1.0f));
        }

        // BRAZO: la pose de este fotograma, sin meterse en nada
        private Vec3f arm(int a, TransformType type, float tickDelta, Vec3f value0) {
            float side = a == 0 ? -1.0f : 1.0f;
            ArmGuard arm = guard[a];
            boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
            float out = ((slim ? 3.0f : 4.0f) - 1.0f) * thickX;
            switch (type) {
                case POSITION -> {
                    // (otras capas preguntan por la pose con ceros: eso no es el hombro)
                    if (Math.abs(value0.getX()) < 1.0f) {
                        return value0;
                    }
                    shoulder[a].set(value0.getX(), value0.getY(), value0.getZ());
                    if (idle(a)) {
                        arm.clear();
                        return value0;
                    }
                    float now = player.tickCount + tickDelta;
                    arm.relax((float) Math.exp(-Mth.clamp(now - lastTime[a], 0.0f, 4.0f) / RELEASE));
                    lastTime[a] = now;
                    begin(arm, side, tickDelta);
                    Vector3f drawnAt = new Vector3f(shoulder[a]).add(-side * shift, 0.0f, 0.0f);
                    shoulder[a].add(arm.tuck(side, out, 2.0f * thickZ, drawnAt));
                    return new Vec3f(shoulder[a].x, shoulder[a].y, shoulder[a].z);
                }
                case ROTATION -> {
                    solved[a] = !idle(a);
                    if (!solved[a]) {
                        written[a].set(value0.getX(), value0.getY(), value0.getZ());
                        arm.turn.set(BowAim.fromAngles(written[a].x, written[a].y, written[a].z));
                        return value0;
                    }
                    begin(arm, side, tickDelta);
                    Quaternionf in = BowAim.fromAngles(value0.getX(), value0.getY(), value0.getZ());
                    pullItem(a, in, inBend[a]);
                    Vector3f back = new Vector3f(pullO[a]).lerp(pull[a], tickDelta);
                    arm.solve(side, out, 2.0f * thickZ, new Vector3f(shoulder[a]).add(-side * shift, 0.0f, 0.0f), in, inBend[a], back, HandReach.sliding(player, a, tickDelta));
                    // (retirar lo que lleva también mueve el brazo, aunque después ya no haya nada que sacar)
                    if (arm.moved < 0.01f && back.lengthSquared() < 1.0e-4f) {
                        written[a].set(value0.getX(), value0.getY(), value0.getZ());
                        return value0;
                    }
                    Quaternionf turn = new Quaternionf(arm.turn).slerp(in, cede(a));
                    Vector3f angles = BowAim.anglesNear(turn, new Vector3f(value0.getX(), value0.getY(), value0.getZ()));
                    return new Vec3f(angles.x, angles.y, angles.z);
                }
                case BEND -> {
                    float before = inBend[a];
                    inBend[a] = value0.getY();
                    return solved[a] ? new Vec3f(value0.getX(), value0.getY() + (arm.bend - before) * (1.0f - cede(a)), value0.getZ()) : value0;
                }
                default -> {
                    return value0;
                }
            }
        }

        // CABEZA: lo más adelantado de la cabeza (gira desde el cuello) contra la pared que tiene delante
        private float[] solveHead(Level level) {
            float yaw = player.yHeadRot * Mth.DEG_TO_RAD;
            Vec3 face = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
            Vec3 neck = player.position().add(0.0, (player.isCrouching() ? 1.18 : 1.501 * 0.9375), 0.0);
            Vec3 from = neck.add(0.0, 0.2, 0.0);
            BlockHitResult hit = clip(level, from, from.add(face.scale(0.75)));
            if (hit == null) {
                return null;
            }
            double wall = hit.getLocation().subtract(from).dot(face) - 0.02;
            float pitch = headRot[0];
            double ext = headFront(pitch);
            if (ext <= wall) {
                return null;
            }
            // Se levanta la cabeza (hasta 0,5 rad) lo que haga falta; lo que no se arregle así, se echa atrás
            float lift = 0.0f;
            if (pitch > 0.0f) {
                float lo = Math.max(0.0f, pitch - 0.5f);
                float hi = pitch;
                for (int i = 0; i < 8; i++) {
                    float mid = (lo + hi) * 0.5f;
                    if (headFront(mid) > wall) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                lift = pitch - hi;
                ext = headFront(hi);
            }
            float back = ext > wall ? (float) Math.min(3.0, (ext - wall) / PX) : 0.0f;
            return new float[] { lift, back };
        }

        // Hasta dónde llega por delante la cabeza (bloques, desde el cuello) con ese giro hacia abajo: esquinas delanteras de la caja de 8 px
        private static double headFront(float pitch) {
            double best = 0.0;
            for (int i = 0; i < 2; i++) {
                double y = i == 0 ? 0.0 : -8.0;
                double[] v = rotate(pitch, 0.0, 0.0, 0.0, y, -4.0);
                best = Math.max(best, -v[2]);
            }
            return best * PX;
        }

        private BlockHitResult clip(Level level, Vec3 from, Vec3 to) {
            if (from.distanceToSqr(to) < 1.0e-6) {
                return null;
            }
            BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return hit.getType() == HitResult.Type.BLOCK && !hit.isInside() ? hit : null;
        }

        @Override
        public boolean isActive() {
            // (siempre activa para poder ver la pose que llega; si no hay nada que corregir, devuelve lo mismo)
            return true;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (disabled || !world || FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            int a = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
            if (a >= 0) {
                unseen = 0;
                return arm(a, type, tickDelta, value0);
            }
            if ("body".equals(modelName)) {
                if (type == TransformType.POSITION) {
                    bodyMove.set(value0.getX(), value0.getY(), value0.getZ());
                } else if (type == TransformType.ROTATION) {
                    bodyTurn.set(value0.getX(), value0.getY(), value0.getZ());
                }
                return value0;
            }
            if ("head".equals(modelName)) {
                if (type == TransformType.ROTATION) {
                    headRot[0] = value0.getX();
                    headRot[1] = value0.getY();
                    headRot[2] = value0.getZ();
                    float lift = Mth.lerp(tickDelta, headLiftO, headLift);
                    return lift <= 0.0f ? value0 : new Vec3f(value0.getX() - lift, value0.getY(), value0.getZ());
                }
                if (type == TransformType.POSITION) {
                    float back = Mth.lerp(tickDelta, headBackO, headBack);
                    return back <= 0.0f ? value0 : new Vec3f(value0.getX(), value0.getY(), value0.getZ() + back);
                }
            }
            return value0;
        }

    }
}
