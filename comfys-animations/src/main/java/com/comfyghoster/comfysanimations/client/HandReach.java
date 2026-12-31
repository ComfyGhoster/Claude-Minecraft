package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

// MANOS QUE TOCAN LAS COSAS:
//  - PAREDES: al andar pegado a una pared (o con una justo delante), la mano libre de ese lado se apoya en ella y la acompaña
//  - LO QUE MIRAS DE CERCA: la mano agarra de verdad la palanca (la punta del mango), el pomo de la puerta, el borde de la trampilla o de la
//    valla, o el botón; con un cofre, un barril o una caja de shulker, las dos, una a cada lado de la tapa. El tronco se inclina y gira lo justo
//    para llegar. Al dejar de mirarlo, la mano baja
//  - LO QUE USAS: la mano lleva el mango o la hoja hasta su nueva posición, pulsa el botón o levanta la tapa (y la acompaña al cerrarse). Si
//    está lejos, un instante con el brazo estirado hacia ello y vuelve. Con las manos ocupadas, solo este gesto
// Dónde se agarra cada cosa lo sabe Touch; aquí se decide cuándo y con qué mano, y se resuelve el brazo (BowAim). Es para todos los jugadores que
// se ven: de los demás se conoce la mirada, y que un bloque cambie mientras mueven la mano delata que lo han accionado
public final class HandReach {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "hand_reach");
    // Encima de los pasos (650): manda sobre su balanceo de brazos. Las acciones (900), los golpes y las poses de Combat mandan sobre ella
    private static final int LAYER_PRIORITY = 660;
    // Medidas del brazo (bloques): altura del hombro, lo separado del centro y el largo de cada mitad (brazo y antebrazo)
    private static final double SHOULDER_Y = 1.37;
    private static final double SHOULDER_SNEAK_Y = 1.1;
    private static final double SHOULDER_SIDE = 0.33;
    // Hasta dónde busca la pared (bloques)
    private static final double WALL_REACH = 0.85;
    // Largo del brazo estirado, del hombro al centro del puño (bloques)
    private static final double ARM = 0.56;
    // Del centro del puño a la palma, menos lo que se mete a propósito en la pared (ver wall)
    private static final double FIST = 0.09;
    // Lo que se separa la mano del hombro, como poco, al apoyarse delante (bloques): así el codo no se pliega del todo
    private static final double OPEN = 0.42;
    // Lo que se queda atrás la mano que se arrastra por la pared (lo que gira el hombro, en radianes)
    private static final double BEHIND = 0.75;
    // De píxeles del modelo a bloques
    private static final float PX = 0.9375f / 16.0f;
    // Hace falta mirarlo este rato (ticks): al pasar de largo, la mano no se mueve
    private static final int LOOK_TICKS = 4;
    // Lo que dura el brazo estirado hacia algo que está lejos (ticks)
    private static final int FAR_TICKS = 6;
    // Ticks que se espera a que se abra la tapa (la abre el servidor, un poco después del clic)
    private static final int OPEN_WAIT = 20;
    // Hasta dónde llega el puño (píxeles del modelo): cómodo, para empezar a agarrar y para soltar
    private static final float EASY = 8.9f;
    private static final float ENTER = 10.3f;
    private static final float LEAVE = 10.9f;
    // Lo que se inclina y gira el tronco para llegar (radianes): con una mano, y con las dos
    private static final float LEAN_ONE = 0.42f;
    private static final float TWIST_ONE = 0.7f;
    private static final float LEAN_BOTH = 0.62f;
    private static final float RAISE = 1.8f;
    // Para encararse con lo que se toca: a menos de esto (bloques), y lo que puede quedar girado el cuerpo (grados)
    private static final double NEAR = 1.3;
    private static final float TURNED = 12.0f;
    // A los demás jugadores, solo de cerca (bloques)
    private static final double OTHERS = 32.0;

    private static final boolean FIRST_PERSON = ModList.get().isLoaded("comfysfirstperson");

    // Lo que acaba de usar el jugador local (se recoge en el tick siguiente)
    private static BlockPos usedPos;
    private static Vec3 usedSpot;

    private HandReach() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Reach::new);
    }

    // Cada tick (desde BodyTicker)
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            usedPos = null;
            return;
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Reach reach) {
                reach.update(player == mc.player, player == mc.player || player.distanceToSqr(camera) < OTHERS * OTHERS);
            }
        }
        usedPos = null;
    }

    // ¿Está abierta la pantalla de un contenedor? (el inventario propio no cuenta)
    private static boolean containerScreen(Minecraft mc) {
        return mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?>);
    }

    // Al pulsar "usar" sobre un bloque que se toca con la mano
    @EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
    static final class Input {
        @SubscribeEvent
        static void onInteract(InputEvent.InteractionKeyMappingTriggered event) {
            Minecraft mc = Minecraft.getInstance();
            if (!event.isUseItem() || mc.player == null || mc.level == null || !Config.HAND_REACH.get()
                    || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            if (mc.player.isShiftKeyDown() && !mc.player.getItemInHand(event.getHand()).isEmpty()) {
                return;
            }
            BlockPos pos = hit.getBlockPos();
            BlockState state = mc.level.getBlockState(pos);
            if (!touchable(state, pos)) {
                return;
            }
            usedPos = pos.immutable();
            usedSpot = hit.getLocation();
        }

        private static boolean touchable(BlockState state, BlockPos pos) {
            var block = state.getBlock();
            return Touch.kindOf(state) != null || block instanceof BellBlock || block instanceof NoteBlock || block instanceof DiodeBlock
                    || state.getMenuProvider(Minecraft.getInstance().level, pos) != null;
        }
    }

    private static Reach of(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Reach reach ? reach : null;
    }

    // Qué hacen ahora las manos que tocan (nombre estable: lo leen Comfy's First Person y BodyContact):
    // 0 nada, 1 pared, 2 lo que usas, 3 cofre abierto, 4 mirando un cofre de cerca, 5 mirando un botón, palanca o puerta, 6 visera al sol
    public static int mode(AbstractClientPlayer player) {
        Reach reach = of(player);
        if (reach == null) {
            return 0;
        }
        if (reach.holding()) {
            return reach.opened ? 3 : reach.acted >= 0 ? 2 : reach.touch.kind == Touch.Kind.LID ? 4 : 5;
        }
        return reach.amount[0] > 0.05f ? reach.mode : 0;
    }

    // PARA COMFY'S FIRST PERSON (por reflexión, nombre estable): qué toca esa mano en este fotograma. { cuánto (0 a 1), y dónde está el puño
    // respecto a los ojos (x, y, z del mundo, en bloques), y un quinto número si el brazo va recto }; null = nada
    public static float[] touch(AbstractClientPlayer player, boolean right, float tickDelta) {
        Reach reach = of(player);
        int arm = right ? 0 : 1;
        if (reach == null) {
            return null;
        }
        if (reach.aside(arm)) {
            // (la mano que se arrastra por la pared: mirando al frente queda detrás y no se ve; mirando hacia ella, sí)
            Vec3 d = reach.wallO[arm].lerp(reach.wall[arm], tickDelta).add(player.getPosition(tickDelta)).subtract(player.getEyePosition(tickDelta));
            return new float[] { Mth.lerp(tickDelta, reach.amountO[arm], reach.amount[arm]), (float) d.x, (float) d.y, (float) d.z, 1.0f };
        }
        if (reach.touch == null) {
            return null;
        }
        float w = reach.held(arm, tickDelta);
        if (w <= 0.0f) {
            return null;
        }
        Vec3 d = reach.point(arm, tickDelta).subtract(player.getEyePosition(tickDelta));
        return new float[] { w, (float) d.x, (float) d.y, (float) d.z };
    }

    // PARA COMFY'S FIRST PERSON (por reflexión, nombre estable): ¿las manos solo tocan algo concreto (y no una pared ni hacen visera)?
    public static boolean onlyTouching(AbstractClientPlayer player) {
        Reach reach = of(player);
        return reach != null && (reach.holding() || reach.aside(0) || reach.aside(1)) && (reach.amount[0] < 0.05f || reach.aside(0))
                && (reach.amount[1] < 0.05f || reach.aside(1));
    }

    // (para BodyContact: esa mano ya está puesta donde toca, no hay que apartarla del bloque)
    static float grip(AbstractClientPlayer player, boolean right) {
        Reach reach = of(player);
        return reach == null || reach.touch == null ? 0.0f : reach.held(right ? 0 : 1, 1.0f);
    }

    // (para BodyContact: el bloque que tiene agarrado; null = nada)
    static BlockPos gripPos(AbstractClientPlayer player) {
        Reach reach = of(player);
        return reach == null || reach.touch == null || reach.held(0, 1.0f) + reach.held(1, 1.0f) <= 0.0f ? null : reach.touch.pos;
    }

    // (para BodyContact: cuánto se arrastra esa mano por una pared, con el brazo recto, de 0 a 1)
    static float sliding(AbstractClientPlayer player, int arm, float tickDelta) {
        Reach reach = of(player);
        return reach == null || !reach.aside(arm) ? 0.0f : Mth.lerp(tickDelta, reach.amountO[arm], reach.amount[arm]);
    }

    // ¿Esa mano se está apoyando en una pared?
    static boolean leaning(AbstractClientPlayer player, boolean right) {
        Reach reach = of(player);
        return reach != null && reach.wall[right ? 0 : 1] != null && reach.amount[right ? 0 : 1] > 0.6f;
    }

    private static final class Reach implements IAnimation {
        private final AbstractClientPlayer player;
        private int mode;
        // Por brazo (0 = derecho, 1 = izquierdo): cuánto se ve (0 a 1), su valor anterior, y el ángulo al que va (pitch, roll, codo)
        private final float[] amount = new float[2];
        private final float[] amountO = new float[2];
        private final float[][] angles = new float[2][3];
        private final float[][] anglesO = new float[2][3];
        // Dónde se apoya el centro del puño en la pared, respecto a los pies (null = esa mano no va a una pared)
        private final Vec3[] wall = new Vec3[2];
        private final Vec3[] wallO = new Vec3[2];
        // (la pared está a su lado, y no delante)
        private final boolean[] aside = new boolean[2];
        private final boolean[] found = new boolean[2];
        // Ticks que aguanta la mano estirada al acabarse la pared (un hueco pequeño no la hace subir y bajar)
        private final int[] linger = new int[2];
        // La mano que se arrastra: hacia dónde queda (al revés de la marcha, suave: al cambiar de sentido pasa por delante del hombro sin saltar; parado se
        // queda donde estaba), lo que cada mano se ha quedado ya atrás (0 a 1) y lo que lleva andado
        private Vec3 trail = Vec3.ZERO;
        private final float[] dragged = new float[2];
        private float gone;

        Reach(AbstractClientPlayer player) {
            this.player = player;
        }

        void update(boolean local, boolean near) {
            boolean enabled = near && Config.HAND_REACH.get() && player.isAlive() && !player.isSpectator() && !player.isSleeping()
                    && !player.isPassenger() && !player.isSwimming() && !player.isFallFlying() && !player.onClimbable()
                    && !player.isVisuallyCrawling();
            updateTouch(local, enabled);
            boolean onTouch = touch != null && (looked > 0 || holding()) && touch.atRest(true, false, player.getEyePosition()).distanceToSqr(player.getEyePosition()) < 4.0;
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            double step = Math.sqrt(dx * dx + dz * dz);
            if (step > 0.03 && step < 1.0) {
                double k = -Math.min(1.0, step / 0.1) / step;
                trail = trail.lerp(new Vec3(dx * k, 0.0, dz * k), 0.12);
                gone += (float) step;
            }
            Vec3[] targets = { enabled && !onTouch && free(true) ? wall(true) : null, enabled && !onTouch && free(false) ? wall(false) : null };
            for (int arm = 0; arm < 2; arm++) {
                // De apoyarse delante a arrastrarla al lado (o al revés), primero se suelta: son dos posturas distintas y el codo daría un tirón
                if (targets[arm] != null && found[arm] != aside[arm]) {
                    if (amount[arm] > 0.08f) {
                        targets[arm] = null;
                        linger[arm] = 0;
                    } else {
                        aside[arm] = found[arm];
                        wall[arm] = null;
                    }
                }
            }
            if (targets[0] != null && targets[1] != null && aside[0] && aside[1]) {
                // En un pasillo estrecho, solo una mano (con las dos parece que lo empuja): la que ya iba apoyada, y si no la que no es la principal
                int keep = Math.abs(amount[0] - amount[1]) > 0.1f ? amount[0] > amount[1] ? 0 : 1 : 1 - mainArm();
                targets[1 - keep] = null;
                linger[1 - keep] = 0;
            }
            for (int arm = 0; arm < 2; arm++) {
                amountO[arm] = amount[arm];
                wallO[arm] = wall[arm];
                System.arraycopy(angles[arm], 0, anglesO[arm], 0, 3);
                boolean right = arm == 0;
                float[] direct = null;
                // (tocando algo concreto, la otra mano no se apoya en la pared de al lado)
                Vec3 target = targets[arm];
                linger[arm] = target != null ? 3 : linger[arm] - 1;
                if (target == null && enabled && !onTouch && free(right) && aside[arm] && wall[arm] != null && linger[arm] >= 0 && !player.isSprinting()) {
                    target = wall[arm].add(player.position());
                }
                dragged[arm] = target != null && aside[arm] ? Math.min(1.0f, dragged[arm] + 0.08f) : amount[arm] < 0.05f ? 0.0f : dragged[arm];
                if (target == null && enabled && right && !onTouch) {
                    direct = sunVisor();
                }
                if (right) {
                    mode = direct != null ? 6 : target != null ? 1 : 0;
                }
                float want = 0.0f;
                if (target != null || direct != null) {
                    if (target != null) {
                        want = aside[arm] ? 1.0f : 0.9f;
                        Vec3 at = target.subtract(player.position());
                        wall[arm] = wall[arm] == null || amount[arm] < 0.05f ? at : wall[arm].lerp(at, 0.5);
                        wallO[arm] = wallO[arm] == null || amount[arm] < 0.05f ? wall[arm] : wallO[arm];
                    } else {
                        float[] a = direct;
                        want = 0.9f;
                        wall[arm] = null;
                        float k = amount[arm] < 0.05f ? 1.0f : 0.4f;
                        for (int i = 0; i < 3; i++) {
                            angles[arm][i] += (a[i] - angles[arm][i]) * k;
                        }
                        if (amountO[arm] < 0.05f) {
                            System.arraycopy(angles[arm], 0, anglesO[arm], 0, 3);
                        }
                    }
                }
                amount[arm] += (want - amount[arm]) * 0.25f;
                if (amount[arm] > 0.99f && want == 1.0f) {
                    amount[arm] = 1.0f;
                }
                if (amount[arm] < 0.01f && want == 0.0f) {
                    amount[arm] = 0.0f;
                    wall[arm] = null;
                }
            }
        }

        // ---- LO QUE SE TOCA
        // Lo que mira o acaba de usar, cuánto lleva mirándolo y cuántos ticks hace que lo accionó (-1 = no)
        private Touch touch;
        private int looked;
        private int acted = -1;
        private int sinceAct = 100;
        // Accionado desde lejos (o algo sin sitio donde agarrar): solo el gesto
        private boolean far;
        // Una puerta ya abierta o cerrada: la mano la suelta hasta que se vuelva a mirar
        private boolean released;
        private boolean opened;
        private boolean inReach;
        // Qué manos van (por brazo), cuánto están puestas (0 a 1) y lo que les falta para llegar al sitio nuevo si venían de otro
        private final boolean[] uses = new boolean[2];
        private final float[] hold = new float[2];
        private final float[] holdO = new float[2];
        private final Vec3[] slide = { Vec3.ZERO, Vec3.ZERO };
        private final Vec3[] slideO = { Vec3.ZERO, Vec3.ZERO };
        // Lo que se inclina el tronco sobre la cadera y lo que gira (+ = adelanta el hombro izquierdo), en radianes
        private float lean;
        private float leanO;
        private float twist;
        private float twistO;
        // Lo que llega de las capas de debajo: los hombros, el tronco y el cuerpo entero
        private final Vector3f[] shoulders = { new Vector3f(-5.0f, 2.0f, 0.0f), new Vector3f(5.0f, 2.0f, 0.0f) };
        private final Vector3f torso = new Vector3f();
        private final Vector3f torsoTurn = new Vector3f();
        private final Vector3f bodyMove = new Vector3f();
        private final Vector3f bodyTurn = new Vector3f();
        private final Vector3f[] written = { new Vector3f(), new Vector3f() };
        private final BowAim.Arm[] rested = { new BowAim.Arm(), new BowAim.Arm() };
        private final BowAim.Arm[] solved = { new BowAim.Arm(), new BowAim.Arm() };

        boolean holding() {
            return touch != null && (hold[0] > 0.0f || hold[1] > 0.0f);
        }

        float held(int arm, float tickDelta) {
            return Pose.smooth(Mth.lerp(tickDelta, holdO[arm], hold[arm]));
        }

        private boolean empty(int arm) {
            boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
            return ((arm == 0) == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        }

        private int mainArm() {
            return player.getMainArm() == HumanoidArm.RIGHT ? 0 : 1;
        }

        // Ahora no: las manos (o el cuerpo) están en otra cosa (a otro jugador se le ve mover la mano un poco antes de que cambie el bloque)
        private boolean busy(boolean local) {
            return player.isUsingItem() || player.isSprinting() || (player.swinging && sinceAct > 12 && (local || player.swingTime > 3))
                    || (local && Minecraft.getInstance().options.keyAttack.isDown()) || CombatBridge.isGuarding(player)
                    || CombatBridge.isMidStrike(player) || MovementsBridge.isAnimating(player) || TorchLight.raised(player) > 0.05f
                    || TorchLight.raisedMain(player) > 0.05f || !player.onGround() && !player.getAbilities().flying;
        }

        private void updateTouch(boolean local, boolean enabled) {
            leanO = lean;
            twistO = twist;
            for (int arm = 0; arm < 2; arm++) {
                holdO[arm] = hold[arm];
                slideO[arm] = slide[arm];
                slide[arm] = slide[arm].scale(0.6);
            }
            Vec3 eye = player.getEyePosition();
            if (touch != null && !touch.tick(eye)) {
                drop();
            }
            sinceAct++;
            if (!enabled) {
                acted = -1;
                opened = false;
            }
            BlockPos used = enabled && local ? usedPos : null;
            Touch seen = enabled ? look(local, eye, used) : null;
            if (seen != null && seen == touch) {
                looked++;
            } else if (acted < 0 || used != null || !enabled) {
                // (a mitad de un gesto no se cambia de sitio por mover la mirada)
                looked = 0;
                released = false;
                if (seen != null) {
                    take(seen, eye);
                } else if (hold[0] <= 0.0f && hold[1] <= 0.0f) {
                    drop();
                }
            }
            boolean toggled = touch != null && touch.takeToggled();
            if (touch != null) {
                if (used != null) {
                    act(true);
                } else if (!local && toggled && acted < 0 && player.swinging) {
                    // (otro jugador: el bloque ha cambiado mientras movía la mano; una puerta, al abrirse, ya no está donde miraba)
                    act(false);
                }
            }
            boolean busy = busy(local);
            boolean rest = touch != null && seen == touch && looked >= LOOK_TICKS && !busy && !released && touch.kind != Touch.Kind.POINT
                    && (touch.kind == Touch.Kind.LID ? Config.CONTAINER_HANDS.get() : Config.LOOK_REACH.get());
            boolean both = touch != null && touch.kind == Touch.Kind.LID && Config.CONTAINER_HANDS.get();
            if (acted < 0) {
                chooseArms(both, false);
            }
            if (rest && (uses[0] || uses[1]) || acted >= 0 && !far) {
                face(eye);
            }
            float need = touch == null ? 0.0f : effort(eye);
            boolean go = rest && inReach && (uses[0] || uses[1]);
            if (acted >= 0) {
                go = stillActing(local);
                if (!go) {
                    acted = -1;
                    opened = false;
                    if (touch.kind == Touch.Kind.LEAF && !far) {
                        released = true;
                    }
                    far = false;
                } else {
                    acted++;
                }
            }
            boolean any = false;
            for (int arm = 0; arm < 2; arm++) {
                boolean want = go && uses[arm];
                any |= want;
                hold[arm] = Mth.clamp(hold[arm] + (want ? acted >= 0 ? 0.3f : 0.15f : -0.14f), 0.0f, 1.0f);
            }
            if (!any && hold[0] <= 0.0f && hold[1] <= 0.0f && touch != null) {
                touch.settle();
            }
            boolean two = uses[0] && uses[1];
            float turn = two || !any ? 0.0f : (uses[0] ? -1.0f : 1.0f) * TWIST_ONE * need;
            lean += ((any ? need * (two ? LEAN_BOTH : LEAN_ONE) : 0.0f) - lean) * 0.28f;
            twist += (turn - twist) * 0.28f;
            if (!any && lean < 0.004f && Math.abs(twist) < 0.004f) {
                lean = 0.0f;
                twist = 0.0f;
            }
        }

        // Parado, el cuerpo de Minecraft puede quedarse girado respecto a la mirada, con el objeto a un lado: antes de tocarlo se encara con él, poco a
        // poco. Solo se ve (el giro del cuerpo no viaja al servidor ni cambia hacia dónde se mira)
        private void face(Vec3 eye) {
            Vec3 d = touch.atRest(true, false, eye).subtract(eye);
            if (d.horizontalDistance() > NEAR || Math.abs(d.y) > NEAR) {
                return;
            }
            float off = Mth.wrapDegrees(player.getYHeadRot() - player.yBodyRot);
            if (Math.abs(off) > TURNED) {
                player.yBodyRot += (off - Math.copySign(TURNED, off)) * 0.3f;
            }
        }

        // Qué toca ahora: lo que acaba de usar o lo que mira (el mismo objeto si no ha cambiado). null = nada
        private Touch look(boolean local, Vec3 eye, BlockPos used) {
            Minecraft mc = Minecraft.getInstance();
            BlockPos at = used;
            if (at == null) {
                HitResult hit = local ? mc.hitResult : player.pick(3.0, 1.0f, false);
                if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK
                        || hit.getLocation().distanceToSqr(eye) > 3.0 * 3.0 && !local) {
                    return null;
                }
                at = block.getBlockPos();
            }
            BlockState state = player.level().getBlockState(at);
            if (Touch.kindOf(state) == null) {
                return used == null ? null : Touch.point(player.level(), at, usedSpot, eye);
            }
            at = Touch.anchor(at, state);
            return touch != null && touch.kind != Touch.Kind.POINT && touch.pos.equals(at) ? touch : Touch.of(player.level(), at, eye);
        }

        // Pasa a tocar otra cosa: si la mano estaba puesta en la de antes, viaja de una a otra
        private void take(Touch next, Vec3 eye) {
            Vec3[] before = new Vec3[2];
            for (int arm = 0; arm < 2; arm++) {
                before[arm] = touch != null && hold[arm] > 0.0f ? point(arm, 1.0f) : null;
            }
            touch = next;
            acted = -1;
            opened = false;
            far = false;
            inReach = false;
            for (int arm = 0; arm < 2; arm++) {
                slide[arm] = before[arm] == null ? Vec3.ZERO : before[arm].subtract(touch.at(arm == 0, uses[0] && uses[1], eye, 1.0f));
                slideO[arm] = slide[arm];
            }
        }

        private void drop() {
            touch = null;
            acted = -1;
            opened = false;
            far = false;
            inReach = false;
            hold[0] = 0.0f;
            hold[1] = 0.0f;
        }

        // Se ha accionado
        private void act(boolean push) {
            boolean lid = touch.kind == Touch.Kind.LID;
            // (abriendo una puerta tras otra con la misma mano: el gesto empieza otra vez)
            released = false;
            acted = 0;
            sinceAct = 0;
            chooseArms(lid && Config.CONTAINER_HANDS.get(), true);
            effort(player.getEyePosition());
            far = !inReach || touch.kind == Touch.Kind.POINT;
            opened = lid && !far && Config.CONTAINER_HANDS.get() && (empty(0) || empty(1));
            if (far || lid && !opened) {
                chooseArms(false, true);
            }
            if (push) {
                touch.push();
            }
        }

        // Con qué manos: la principal si está libre; si no, la otra; con las dos ocupadas, ninguna (al accionar, la principal)
        private void chooseArms(boolean both, boolean acting) {
            int main = mainArm();
            boolean first = empty(main);
            boolean second = empty(1 - main);
            uses[main] = first || acting && !second;
            uses[1 - main] = second && (both || !first);
        }

        // ¿Sigue el gesto de accionar?
        private boolean stillActing(boolean local) {
            if (player.isUsingItem() && !opened || CombatBridge.isMidStrike(player)) {
                return false;
            }
            if (opened) {
                if (!inReach) {
                    return false;
                }
                Minecraft mc = Minecraft.getInstance();
                return touch.isLidUp() || acted < (local ? OPEN_WAIT : 4) && !(local && acted > 8 && mc.screen == null) || local && containerScreen(mc);
            }
            return far ? acted < FAR_TICKS : acted < FAR_TICKS || touch.isMoving() && acted < 20;
        }

        // El puño de esa mano, en el mundo
        Vec3 point(int arm, float tickDelta) {
            return touch.at(arm == 0, uses[0] && uses[1], player.getEyePosition(tickDelta), tickDelta).add(slideO[arm].lerp(slide[arm], tickDelta));
        }

        // Cuánto tiene que inclinarse el tronco para llegar cómodo (0 a 1). De paso, si llega o no (con margen, para que no dude en el límite)
        private float effort(Vec3 eye) {
            boolean two = uses[0] && uses[1];
            boolean held = hold[0] > 0.0f || hold[1] > 0.0f;
            float need = 0.0f;
            boolean reaches = true;
            for (int arm = 0; arm < 2; arm++) {
                if (!uses[arm]) {
                    continue;
                }
                Vector3f target = toModel(acted >= 0 && !far && touch.kind != Touch.Kind.LID ? touch.at(arm == 0, two, eye, 1.0f)
                        : touch.atRest(arm == 0, two, eye), 1.0f);
                float side = arm == 0 ? -1.0f : 1.0f;
                float distance = 0.0f;
                float amount = 0.0f;
                float best = Float.MAX_VALUE;
                for (int i = 0; i <= 10 && best > EASY; i++) {
                    float k = i / 10.0f;
                    Vector3f shoulder = leaned(shoulders[arm], k * (two ? LEAN_BOTH : LEAN_ONE), two ? 0.0f : side * TWIST_ONE * k);
                    distance = shoulder.distance(target) - raise(shoulder, target);
                    // (hacia algo alto, agacharse aleja: se queda con lo que más acerca)
                    if (distance < best - 0.02f) {
                        best = distance;
                        amount = k;
                    }
                }
                distance = best;
                need = Math.max(need, amount);
                // (ni detrás, ni cruzando el brazo por la espalda)
                reaches &= distance <= (held ? LEAVE : ENTER) && target.z < 1.0f && target.x * side > -9.0f;
            }
            inReach = reaches;
            return reaches ? need : 0.4f;
        }

        // Lo que sube el hombro al estirar el brazo hacia algo alto (píxeles)
        private static float raise(Vector3f shoulder, Vector3f target) {
            return RAISE * Pose.smooth((shoulder.y - target.y) / 6.0f);
        }

        // Un punto del tronco (píxeles) tras inclinarlo y girarlo sobre la cadera
        private Vector3f leaned(Vector3f point, float lean, float twist) {
            Vector3f hip = BowAim.fromAngles(torsoTurn.x, torsoTurn.y, torsoTurn.z).transform(new Vector3f(0.0f, 12.0f, 0.0f)).add(torso);
            return bend(lean, twist).transform(new Vector3f(point).sub(hip)).add(hip);
        }

        private static Quaternionf bend(float lean, float twist) {
            return new Quaternionf().rotateY(twist).rotateX(lean);
        }

        // Del mundo al modelo del jugador tal como se dibuja (píxeles; x+ = su izquierda, y+ = abajo, z- = delante)
        private Vector3f toModel(Vec3 world, float tickDelta) {
            float yaw = BodyContact.bodyYaw(player, tickDelta) * Mth.DEG_TO_RAD;
            float scale = player.getScale();
            Vec3 d = world.subtract(player.getPosition(tickDelta)).add(0.0, player.isCrouching() ? 0.125 * scale : 0.0, 0.0).scale(1.0 / scale);
            Vector3f v = new Vector3f((float) (-Mth.cos(yaw) * d.x - Mth.sin(yaw) * d.z), (float) d.y, (float) (Mth.sin(yaw) * d.x - Mth.cos(yaw) * d.z));
            // (el cuerpo entero, movido y girado por las animaciones de debajo: gira a 0,7 bloques de altura)
            v.sub(bodyMove).sub(0.0f, 0.7f, 0.0f);
            BowAim.fromAngles(bodyTurn.x, bodyTurn.y, bodyTurn.z).conjugate().transform(v).add(0.0f, 0.7f, 0.0f);
            return new Vector3f(-v.x, 1.501f * 0.9375f - v.y, v.z).div(PX);
        }

        private Vec3f reach(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            float leanNow = Mth.lerp(tickDelta, leanO, lean);
            float twistNow = Mth.lerp(tickDelta, twistO, twist);
            switch (modelName) {
                case "body" -> {
                    if (type == TransformType.POSITION) {
                        bodyMove.set(value0.getX(), value0.getY(), value0.getZ());
                    } else if (type == TransformType.ROTATION) {
                        bodyTurn.set(value0.getX(), value0.getY(), value0.getZ());
                    }
                }
                case "head" -> {
                    // (la cabeza va con el cuello, y sigue mirando a donde miraba)
                    if (type == TransformType.POSITION) {
                        return moved(value0, leanNow, twistNow);
                    }
                }
                case "torso" -> {
                    if (type == TransformType.POSITION) {
                        torso.set(value0.getX(), value0.getY(), value0.getZ());
                        return moved(value0, leanNow, twistNow);
                    }
                    if (type == TransformType.ROTATION) {
                        torsoTurn.set(value0.getX(), value0.getY(), value0.getZ());
                        if (leanNow != 0.0f || twistNow != 0.0f) {
                            return turned(bend(leanNow, twistNow).mul(BowAim.fromAngles(torsoTurn.x, torsoTurn.y, torsoTurn.z)), torsoTurn);
                        }
                    }
                }
                case "rightArm", "leftArm" -> {
                    int arm = "rightArm".equals(modelName) ? 0 : 1;
                    float w = touch == null ? 0.0f : held(arm, tickDelta);
                    if (type == TransformType.POSITION) {
                        // (otras capas preguntan por la pose con ceros: eso no es el hombro)
                        if (Math.abs(value0.getX()) < 1.0f) {
                            return value0;
                        }
                        shoulders[arm].set(value0.getX(), value0.getY(), value0.getZ());
                        Vector3f shoulder = leaned(shoulders[arm], leanNow, twistNow);
                        if (w > 0.0f) {
                            float side = arm == 0 ? -1.0f : 1.0f;
                            solved[arm] = BowAim.reach(side, shoulder, toModel(point(arm, tickDelta), tickDelta), new Vector3f(side * 0.45f, 0.85f, 0.5f),
                                    1.0f + raise(shoulder, toModel(point(arm, tickDelta), tickDelta)));
                            shoulder.add(new Vector3f(solved[arm].shift).mul(w));
                        }
                        return new Vec3f(shoulder.x, shoulder.y, shoulder.z);
                    }
                    if (w > 0.0f && type == TransformType.ROTATION) {
                        Vector3f now = new Vector3f(value0.getX(), value0.getY(), value0.getZ());
                        // (escrito como en el fotograma anterior: si los ángulos saltaran de una forma a otra, el muelle daría un latigazo)
                        Vec3f out = turned(BowAim.fromAngles(now.x, now.y, now.z).slerp(solved[arm].turn, w), w > 0.5f ? written[arm] : now);
                        written[arm].set(out.getX(), out.getY(), out.getZ());
                        return out;
                    }
                    if (w > 0.0f && type == TransformType.BEND) {
                        return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), solved[arm].bend), value0.getZ());
                    }
                }
                default -> {
                }
            }
            return value0;
        }

        private Vec3f moved(Vec3f value0, float leanNow, float twistNow) {
            if (leanNow == 0.0f && twistNow == 0.0f) {
                return value0;
            }
            Vector3f p = leaned(new Vector3f(value0.getX(), value0.getY(), value0.getZ()), leanNow, twistNow);
            return new Vec3f(p.x, p.y, p.z);
        }

        private static Vec3f turned(Quaternionf turn, Vector3f near) {
            Vector3f a = BowAim.anglesNear(turn, near);
            return new Vec3f(a.x, a.y, a.z);
        }

        // ---- VISERA AL SOL: mirando cerca del sol de día, con el cielo a la vista, el antebrazo sobre los ojos para taparse el brillo
        private float[] sunVisor() {
            if (!Config.SUN_SHADE.get() || player.isUsingItem() || player.swinging || player.isUnderWater()) {
                return null;
            }
            var level = player.level();
            if (level.dimensionType().hasCeiling() || level.isRaining()) {
                return null;
            }
            float angle = level.getSunAngle(1.0f);
            double sx = -Mth.sin(angle);
            double sy = Mth.cos(angle);
            if (sy < 0.12) {
                return null;
            }
            Vec3 view = Vec3.directionFromRotation(player.getXRot(), player.getYHeadRot());
            double dot = view.x * sx + view.y * sy;
            // (a menos de ~22 grados del sol y viendo el cielo desde los ojos)
            if (dot < 0.93 || !level.canSeeSky(BlockPos.containing(player.getEyePosition()))) {
                return null;
            }
            // El brazo arriba, cruzado hacia la frente y con el codo muy doblado: la mano queda sobre los ojos, como una visera
            float lookUp = Mth.clamp(-player.getXRot() * Mth.DEG_TO_RAD, 0.0f, 1.2f);
            return new float[] { -2.35f - lookUp * 0.35f, -0.55f, 1.9f };
        }

        private boolean aside(int arm) {
            return aside[arm] && wall[arm] != null && amount[arm] > 0.0f;
        }

        // ¿Esa mano está libre para apoyarse? (vacía y sin golpear ni usar nada)
        private boolean free(boolean right) {
            if (player.isUsingItem() || player.swinging) {
                return false;
            }
            boolean mainRight = player.getMainArm() == HumanoidArm.RIGHT;
            return (right == mainRight ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        }

        // LA PARED: delante (las dos manos se apoyan en ella) o al lado. Devuelve dónde va el CENTRO del puño: su grosor queda fuera de la pared, menos un
        // pelín que se mete a propósito: BodyContact lo saca justo hasta la superficie, y así la mano la toca siempre, sin quedarse flotando.
        // Al lado, la mano no sube a la altura del hombro (se iba a la cara): el brazo va casi estirado, abierto hacia la pared y bajando, y la mano
        // roza la pared algo por detrás, como arrastrándola
        private Vec3 wall(boolean right) {
            float size = player.getScale();
            float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
            Vec3 fwd = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
            Vec3 out = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw)).scale(right ? 1.0 : -1.0);
            Vec3 shoulder = player.position().add(out.scale(SHOULDER_SIDE * size)).add(0.0, (player.isCrouching() ? SHOULDER_SNEAK_Y : SHOULDER_Y) * size, 0.0);
            // (se mira desde el centro del cuerpo: el hombro sobresale de la caja de choque y, pegado a una pared, ya está dentro de ella; un rayo que
            // empieza dentro de un bloque dice que ha chocado ahí mismo y con una cara que no es)
            Vec3 middle = shoulder.subtract(out.scale(SHOULDER_SIDE * size));
            BlockHitResult beside = player.level().clip(new ClipContext(middle, shoulder.add(out.scale(0.62 * size)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            double free = beside.getType() == HitResult.Type.BLOCK ? Math.min(SHOULDER_SIDE * size, beside.getLocation().distanceTo(middle) - 0.02) : SHOULDER_SIDE * size;
            Vec3 from = middle.add(out.scale(free)).add(0.0, -0.15 * size, 0.0);
            Vec3 front = fwd.add(out.scale(0.25)).normalize();
            BlockHitResult hit = player.level().clip(new ClipContext(from, from.add(front.scale(WALL_REACH * size)), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            if (isTouched(hit)) {
                return null;
            }
            // (delante del cuerpo de verdad: el canto de un pilar que pasa rozando el hombro no es una pared de frente)
            BlockHitResult ahead = player.level().clip(new ClipContext(middle, middle.add(out.scale(Math.min(free, 0.18 * size))).add(fwd.scale(WALL_REACH * size)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            // (si la cara no mira hacia el pecho es una pared de lado, aunque el rayo, algo abierto, la encuentre)
            if (hit.getType() == HitResult.Type.BLOCK && ahead.getType() == HitResult.Type.BLOCK && Vec3.atLowerCornerOf(hit.getDirection().getNormal()).dot(fwd) < -0.75) {
                found[right ? 0 : 1] = false;
                Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                Vec3 at = hit.getLocation().add(normal.scale(FIST * size));
                // Cuanto más cerca la pared, más se abre la mano hacia arriba y hacia fuera: pegado a ella no cabe el brazo doblado delante del hombro, y
                // así el antebrazo queda tendido sobre la pared. Si ahí arriba no hay pared (es baja), hacia abajo y hacia fuera
                double room = shoulder.subtract(at).dot(normal);
                double spread = Math.sqrt(Math.max(0.0, OPEN * OPEN * size * size - room * room));
                Vec3 wide = out.subtract(normal.scale(out.dot(normal)));
                for (int i = 0; i < 3; i++) {
                    Vec3 open = at.add(wide.scale(spread * (i == 2 ? 0.2 : 0.55))).add(0.0, spread * (i == 0 ? 0.8 : i == 1 ? -0.6 : -0.9), 0.0);
                    BlockHitResult behind = player.level().clip(new ClipContext(open.add(normal.scale(0.05)), open.subtract(normal.scale(0.2)), ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, player));
                    if (behind.getType() == HitResult.Type.BLOCK && !behind.isInside()) {
                        return open;
                    }
                }
                return at;
            }
            found[right ? 0 : 1] = true;
            // (corriendo no: los brazos son de la carrera, y uno estirado le quita la fuerza)
            return player.isSprinting() ? null : slide(right ? 0 : 1, shoulder, out);
        }

        // PASANDO JUNTO A UNA PARED: el brazo de ese lado se queda RECTO y hacia ATRÁS (al revés de como se anda) con la palma en la pared, y la mano se
        // arrastra detrás del cuerpo. Lo que se ajusta a la distancia es el ángulo del hombro: con la pared cerca, el brazo va pegado al cuerpo y hacia
        // atrás; más lejos, abierto hacia el lado; si recto no llega, no lo intenta. El punto va con el cuerpo, no con los bloques: por eso resbala seguido. Al empezar la pared la toca a la altura
        // del hombro y se va quedando atrás. La pared se busca donde está la mano, y también un poco antes y después, para ver venir lo que sobresale
        private Vec3 slide(int arm, Vec3 shoulder, Vec3 out) {
            float size = player.getScale();
            // (cuánto va hacia atrás, en radianes; al avanzar la mano sube y baja un pelín)
            double angle = (BEHIND + 0.05 * Math.sin(gone * 1.9 + arm * 2.1)) * dragged[arm];
            Vec3 back = trail.scale(Math.sin(angle) * 0.5 * size);
            double high = shoulder.y - Math.cos(angle) * 0.45 * size;
            Vec3 from = new Vec3(player.getX(), high, player.getZ());
            double free = 0.26 * size;
            Vec3 start = from.add(back.length() > free ? back.normalize().scale(free) : back);
            Vec3 end = from.add(back).add(out.scale(1.05 * size));
            BlockHitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            if (hit.getType() != HitResult.Type.BLOCK || hit.isInside() || isTouched(hit) || normal.dot(out) > -0.6) {
                return null;
            }
            // (se mira desde donde ha estado y va a estar el cuerpo, que seguro que está libre)
            Vec3 way = new Vec3(player.getX() - player.xo, 0.0, player.getZ() - player.zo);
            double nearer = 0.0;
            if (way.lengthSqr() > 0.0016) {
                way = way.normalize();
                for (int i = 0; i < 3; i++) {
                    Vec3 shift = way.scale((0.2 * i - 0.2 + (i == 0 ? 0.0 : 0.05)) * size);
                    BlockHitResult other = player.level().clip(new ClipContext(start.add(shift), end.add(shift), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                            player));
                    if (other.getType() == HitResult.Type.BLOCK && !other.isInside() && other.getDirection() == hit.getDirection()) {
                        nearer = Math.max(nearer, other.getLocation().subtract(shift).subtract(hit.getLocation()).dot(normal));
                    }
                }
            }
            // Con el brazo recto: lo que se abre hacia la pared, y lo que queda del largo se reparte entre hacia abajo y hacia atrás
            double open = shoulder.subtract(hit.getLocation()).dot(normal) - FIST * size - nearer;
            if (open > 0.46 * size) {
                return null;
            }
            double rest = Math.sqrt(ARM * ARM * size * size - open * open);
            Vec3 along = trail.subtract(normal.scale(trail.dot(normal)));
            return shoulder.subtract(normal.scale(open)).add(along.scale(Math.sin(angle) * rest)).add(0.0, -Math.cos(angle) * rest, 0.0);
        }

        // Una puerta, un cofre...: ahí la mano va a su sitio al mirarlo; no se apoya como en una pared
        private boolean isTouched(BlockHitResult hit) {
            return hit.getType() == HitResult.Type.BLOCK && Config.LOOK_REACH.get() && Touch.kindOf(player.level().getBlockState(hit.getBlockPos())) != null;
        }

        @Override
        public boolean isActive() {
            return amount[0] > 0.0f || amount[1] > 0.0f || amountO[0] > 0.0f || amountO[1] > 0.0f
                    || (holding() || holdO[0] > 0.0f || holdO[1] > 0.0f || lean > 0.0f || leanO > 0.0f) && !plainEyes();
        }

        // Desde los ojos y sin Comfy's First Person, los brazos de tercera persona inclinados sobre el objeto se verían cortados por el hombro:
        // ahí se queda la mano normal de Minecraft
        private boolean plainEyes() {
            Minecraft mc = Minecraft.getInstance();
            return !FIRST_PERSON && player == mc.player && mc.getCameraEntity() == player && mc.options.getCameraType().isFirstPerson();
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            return reach(modelName, type, tickDelta, rest(modelName, type, tickDelta, value0));
        }

        // Las paredes y la visera
        private Vec3f rest(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            int arm = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
            if (arm < 0 || type != TransformType.ROTATION && type != TransformType.BEND && type != TransformType.POSITION) {
                return value0;
            }
            if (type == TransformType.POSITION) {
                if (wall[arm] != null && Math.abs(value0.getX()) >= 1.0f) {
                    float side = arm == 0 ? -1.0f : 1.0f;
                    Vector3f shoulder = new Vector3f(value0.getX(), value0.getY(), value0.getZ());
                    Vector3f target = toModel(wallO[arm].lerp(wall[arm], tickDelta).add(player.getPosition(tickDelta)), tickDelta);
                    if (aside[arm]) {
                        // (recto: hacia el punto, desde donde se dibuja el hombro, que pegado a la pared se mete hacia dentro. Pidiéndole un punto más
                        // allá de lo que alcanza, el codo queda del todo estirado)
                        shoulder.add(BodyContact.tucked(player, arm));
                        target.sub(shoulder).normalize(20.0f).add(shoulder);
                        rested[arm] = BowAim.reach(side, shoulder, target, new Vector3f(0.0f, 0.1f, 1.0f), 0.0f);
                        rested[arm].bend = 0.0f;
                    } else {
                        // (el codo, hacia abajo y hacia fuera)
                        rested[arm] = BowAim.reach(side, shoulder, target, new Vector3f(side * 0.9f, 0.7f, 0.3f), 0.0f);
                    }
                }
                return value0;
            }
            float w = Mth.lerp(tickDelta, amountO[arm], amount[arm]);
            if (w <= 0.001f) {
                return value0;
            }
            if (wall[arm] != null) {
                if (type == TransformType.BEND) {
                    return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), rested[arm].bend), 0.0f);
                }
                // (escrito como en el fotograma anterior: ver "reach")
                Vector3f now = new Vector3f(value0.getX(), value0.getY(), value0.getZ());
                Vec3f out = turned(BowAim.fromAngles(now.x, now.y, now.z).slerp(rested[arm].turn, w), w > 0.5f ? written[arm] : now);
                written[arm].set(out.getX(), out.getY(), out.getZ());
                return out;
            }
            float pitch = Mth.lerp(tickDelta, anglesO[arm][0], angles[arm][0]);
            float roll = Mth.lerp(tickDelta, anglesO[arm][1], angles[arm][1]);
            float elbow = Mth.lerp(tickDelta, anglesO[arm][2], angles[arm][2]);
            if (type == TransformType.BEND) {
                return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -elbow), 0.0f);
            }
            return new Vec3f(Mth.lerp(w, value0.getX(), pitch), Mth.lerp(w, value0.getY(), 0.0f), Mth.lerp(w, value0.getZ(), roll));
        }
    }
}
