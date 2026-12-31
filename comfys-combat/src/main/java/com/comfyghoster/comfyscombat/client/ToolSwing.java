package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Method;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// PICAR Y USAR HERRAMIENTAS (pico, hacha, pala, azada, espada y cualquier otro objeto que no sea para los puños), en vez del balanceo de
// Minecraft. Qué golpe sale lo decide la tabla ToolSwings: la herramienta, si el bloque es el suyo o no (ToolKind.suits) y si va a dos manos
// (la otra mano vacía) o a una. Con una ANTORCHA en la otra mano su brazo no se toca: lo alza Comfy's Animations para alumbrar.
// AL COMPÁS DEL BLOQUE: cada golpe acaba en su impacto, y la duración de los golpes se ajusta para que el último caiga justo cuando el bloque
// se rompe (sale de lo que tarda en romperse con esa herramienta: Eficiencia, Prisa minera, fatiga, el agua... todo lo que cuenta el juego).
// Si no se está rompiendo nada pero hay golpes sueltos (los hachazos de Comfy's Timber, clics seguidos), el golpe cae en cada clic.
// Al USARLA sobre un bloque (botón derecho: arar, hacer camino, descortezar) hace su gesto una vez.
// Para TODOS los jugadores: lo de los demás se saca de lo que se ve (su balanceo, a qué bloque miran, qué llevan, el bloque que cambia), así
// que no hace falta mandar nada por la red. En primera persona Comfy's First Person dibuja esta misma animación (la capa va apuntada en Core)
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ToolSwing {
    public static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tool_swing");
    // Encima de los golpes a mano al picar (1040), debajo del escudo (1050) y de los golpes de combate (1100). Por encima de la postura con
    // espada (651), la antorcha de Comfy's Animations (657) y Movements (900): mientras pica, manda esta
    private static final int LAYER_PRIORITY = 1045;
    private static final float BLEND_IN = 2.5f;
    private static final float BLEND_OUT = 4.0f;
    // Ticks que sigue picando tras dejar de verse el balanceo (los de los demás jugadores llegan a saltos)
    private static final int LINGER_TICKS = 4;
    // Tras romper un bloque, Minecraft espera 5 ticks antes de empezar con el siguiente
    private static final int DESTROY_DELAY = 5;
    // Golpes sueltos a menos de estos ticks unos de otros = se está rompiendo un bloque (el balanceo se repite cada 3 ticks al minar)
    private static final int CONTINUOUS_SWINGS = 4;
    // ---- El gesto de usar la herramienta: ticks de cada parte (cargar, golpe, después) y del fundido de salida
    private static final float USE_RAISE = 2.5f;
    private static final float USE_STRIKE = 2.0f;
    private static final float USE_AFTER = 4.5f;
    private static final float USE_FADE = 3.5f;
    // (los otros jugadores: cuántos ticks se espera a ver si el bloque cambia tras su balanceo, antes de decidir que está picando)
    private static final int USE_WAIT = 3;
    // Cuánto sigue la mirada el golpe (grados de mirada que cuentan, arriba y abajo)
    private static final float LOOK_UP = -40.0f;
    private static final float LOOK_DOWN = 70.0f;

    private ToolSwing() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    private static Layer layerOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer : null;
    }

    // ¿Tiene puesta la animación (contando la entrada y la salida)? (EMF de Comfy's Core no debe taparla)
    public static boolean isAnimating(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Para las pruebas y el registro: el golpe que hace ahora, y cuántos ticks dura (null si ninguno)
    static String debug(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        if (layer == null || !layer.isActive()) {
            return null;
        }
        ToolSwings.Motion m = layer.useMotion != null ? layer.useMotion : layer.motion;
        Minecraft mc = Minecraft.getInstance();
        return String.format("%s ciclo=%.1f fase=%.2f golpes=%d quedan=%.0f seguido=%b", m, layer.cycleLen, layer.cycleT / layer.cycleLen, layer.impacts,
                layer.ticksToBreak(mc), layer.continuous(player == mc.player))
                + (mc.gameMode instanceof com.comfyghoster.comfyscombat.mixin.MultiPlayerGameModeAccessor g
                        ? String.format(" [mc: rompiendo=%b progreso=%.2f espera=%d]", mc.gameMode.isDestroying(), g.comfyscombat$destroyProgress(), g.comfyscombat$destroyDelay()) : "");
    }

    // ¿Está picando (o usando la herramienta) A DOS MANOS ahora? De 0 a 1 (con su entrada y salida). Lo usa TwoHandGrip para poner la otra
    // mano en el mango durante todo el golpe
    static float twoHandWeight(AbstractClientPlayer player, float delta) {
        Layer layer = layerOf(player);
        if (layer == null || !layer.isActive()) {
            return 0.0f;
        }
        float loop = layer.motion != null && layer.motion.twoHands ? Mth.lerp(delta, layer.weightO, layer.weight) : 0.0f;
        float use = layer.useMotion != null && layer.useMotion.twoHands ? 1.0f : 0.0f;
        return Math.max(loop, use);
    }

    // (pruebas) Cuántos golpes han llegado al bloque desde que empezó a picar
    static int impacts(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer == null ? 0 : layer.impacts;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Layer layer = layerOf(player);
            if (layer != null) {
                layer.tick(mc);
            }
        }
    }

    private static boolean enabled(ToolKind kind) {
        return kind == ToolKind.SWORD ? Config.SWORD_MINING_SWING.get() : Config.PICKAXE_SWING.get();
    }

    // ---- Comfy's Animations (opcional, por reflexión): ¿alza una antorcha con la otra mano?
    private static Method holdsLight;
    private static Method raisedLight;
    private static boolean lookedForTorch;

    private static boolean torchRaised(AbstractClientPlayer player) {
        if (!lookedForTorch) {
            lookedForTorch = true;
            try {
                Class<?> torch = Class.forName("com.comfyghoster.comfysanimations.client.TorchLight");
                holdsLight = torch.getMethod("holdsLight", AbstractClientPlayer.class);
                raisedLight = torch.getMethod("raised", AbstractClientPlayer.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                holdsLight = null;
            }
        }
        if (holdsLight == null) {
            return false;
        }
        try {
            return (Boolean) holdsLight.invoke(null, player) && (Float) raisedLight.invoke(null, player) > 0.0f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            holdsLight = null;
            return false;
        }
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        // Un reloj propio (ticks) para medir el tiempo entre balanceos
        private int clock;
        // ---- El balanceo del jugador (para ver cuándo empieza uno nuevo) y el tiempo entre los dos últimos
        private boolean lastSwinging;
        private int lastSwingTime;
        private int lastSwingAt = -100;
        private int swingInterval = -1;
        private int lastDestroyingAt = -100;
        // ---- El bloque que pica y desde cuándo (ticks; negativo = aún no ha empezado: la espera tras romper el anterior)
        private BlockPos target;
        private BlockState targetState;
        private float elapsed;
        // ---- El golpe en bucle
        private ToolSwings.Motion motion;
        private ToolKind chosenKind;
        private boolean otherFree;
        private float cycleLen = 10.0f;
        private float cycleT;
        private int impacts;
        private int linger;
        private int miningStreak;
        private float weight;
        private float weightO;
        // ---- El gesto de usar la herramienta (una vez)
        private ToolSwings.Motion useMotion;
        private boolean useOtherFree;
        private float useAge;
        private int useWait;
        private BlockPos useWaitPos;
        private BlockState useWaitState;
        // ---- Quieto (las piernas solo se tocan sin andar)
        private float still;
        private float stillO;
        // ---- Lo de este fotograma
        private final ToolSwings.Pose pose = new ToolSwings.Pose();
        private float w;
        private float legW;
        private float shakeNow;
        private boolean free;
        private boolean mirror;
        // La inclinación del torso que llega de las capas de debajo (agacharse...), del fotograma anterior
        private float baseBodyPitch;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void tick(Minecraft mc) {
            clock++;
            boolean local = player == mc.player;
            // ¿Empieza un balanceo nuevo?
            boolean swingStart = player.swinging && player.swingTime <= 0 && !(lastSwinging && lastSwingTime <= 0);
            lastSwinging = player.swinging;
            lastSwingTime = player.swingTime;
            if (swingStart) {
                swingInterval = lastSwingAt < 0 ? -1 : clock - lastSwingAt;
                lastSwingAt = clock;
            }
            if (local && mc.gameMode != null && (mc.gameMode.isDestroying() || (mc.options.keyAttack.isDown()
                    && mc.gameMode instanceof com.comfyghoster.comfyscombat.mixin.MultiPlayerGameModeAccessor game
                    && (game.comfyscombat$destroyProgress() > 0.0f || game.comfyscombat$destroyDelay() > 0)))) {
                lastDestroyingAt = clock;
            }
            ItemStack main = player.getMainHandItem();
            ToolKind kind = ToolKind.of(main);
            boolean allowed = kind != null && enabled(kind) && !player.isPassenger() && !player.isSwimming() && !player.isFallFlying()
                    && !player.isSleeping();
            BlockHitResult aim = allowed ? aim(mc, local) : null;
            // ---- Usar la herramienta sobre un bloque (una vez)
            if (allowed && kind.hasUse && Config.TOOL_USE_SWING.get() && aim != null && weight <= 0.0f) {
                checkUse(mc, local, kind, aim, swingStart);
            }
            if (useMotion != null) {
                useAge++;
                if (useAge >= USE_RAISE + USE_STRIKE + USE_AFTER + USE_FADE) {
                    useMotion = null;
                }
            }
            // ---- Picar
            boolean mining = allowed && useMotion == null && useWait <= 0 && aim != null && MiningSwing.isMining(mc, player);
            miningStreak = mining ? miningStreak + 1 : 0;
            // (los otros jugadores con azada, pala o hacha: un balanceo suelto puede ser arar; se espera un poco antes de picar)
            if (mining && !local && kind.hasUse && weight <= 0.0f && miningStreak < USE_WAIT) {
                mining = false;
            }
            trackTarget(mining ? aim.getBlockPos() : null);
            linger = mining ? LINGER_TICKS : Math.max(0, linger - 1);
            boolean on = linger > 0;
            weightO = weight;
            if (on && mining && weight <= 0.0f) {
                start(mc, kind, main);
            }
            if (weight > 0.0f || on) {
                advance(mc, kind, main, mining, swingStart, local);
            }
            weight = on ? Math.min(1.0f, weight + 1.0f / BLEND_IN) : Math.max(0.0f, weight - 1.0f / BLEND_OUT);
            if (weight <= 0.0f) {
                impacts = 0;
            }
            // Quieto o andando (las piernas)
            stillO = still;
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            boolean standing = dx * dx + dz * dz < 0.0004 && player.onGround() && !player.isCrouching();
            still = Mth.clamp(still + (standing ? 0.25f : -0.34f), 0.0f, 1.0f);
        }

        // El bloque al que apunta (el tuyo: el de la mira; los demás: al que miran, a su alcance)
        private BlockHitResult aim(Minecraft mc, boolean local) {
            HitResult hit = local ? mc.hitResult : player.pick(player.blockInteractionRange(), 1.0f, false);
            return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block : null;
        }

        private void trackTarget(BlockPos pos) {
            if (pos == null) {
                target = null;
                targetState = null;
                return;
            }
            BlockState state = player.level().getBlockState(pos);
            if (!pos.equals(target)) {
                // (si el bloque de antes ya no está, se acaba de romper: el siguiente empieza tras la espera de Minecraft)
                boolean broke = target != null && player.level().getBlockState(target).isAir();
                elapsed = broke ? -DESTROY_DELAY : 0.0f;
                target = pos.immutable();
            } else if (targetState != null && state != targetState && !targetState.isAir()) {
                // (el mismo sitio, otro bloque: el de antes se rompió y algo lo ha sustituido)
                elapsed = -DESTROY_DELAY;
            } else {
                elapsed++;
            }
            targetState = state;
        }

        // ¿Cuántos ticks faltan para que se rompa el bloque que pica? (-1 = no se sabe o no se rompe). El tuyo, exacto (lo que lleva roto
        // según Minecraft y la espera entre bloques); el de los demás, calculado con lo que se ve de ellos (su herramienta, si están en el
        // suelo o en el agua...; sus efectos, como Prisa minera, no llegan a los demás jugadores)
        private float ticksToBreak(Minecraft mc) {
            if (target == null || targetState == null || targetState.isAir()) {
                return -1.0f;
            }
            float perTick = targetState.getDestroyProgress(player, player.level(), target);
            if (perTick <= 0.0f || Float.isInfinite(perTick) || Float.isNaN(perTick)) {
                return -1.0f;
            }
            if (player == mc.player && mc.gameMode instanceof com.comfyghoster.comfyscombat.mixin.MultiPlayerGameModeAccessor game) {
                // (durante la espera tras romper uno, la espera más el bloque entero; si no, lo que le falta. Se mira lo que lleva roto y
                // no "isDestroying": si el bloque nuevo aparece en el MISMO sitio (arena o grava que cae, un bloque que se repone), Minecraft
                // sigue picándolo sin volver a marcarlo)
                int delay = game.comfyscombat$destroyDelay();
                if (delay > 0) {
                    return delay + (float) Math.ceil(1.0f / perTick);
                }
                return Math.max(1.0f, (float) Math.ceil((1.0f - Mth.clamp(game.comfyscombat$destroyProgress(), 0.0f, 1.0f)) / perTick));
            }
            return Math.max(1.0f, (float) Math.ceil(1.0f / perTick) - elapsed);
        }

        // Lo que tarda en romperse el bloque que pica, entero (-1 = no se sabe o no se rompe)
        private float breakTicks() {
            if (target == null || targetState == null || targetState.isAir()) {
                return -1.0f;
            }
            float perTick = targetState.getDestroyProgress(player, player.level(), target);
            return perTick > 0.0f && !Float.isInfinite(perTick) && !Float.isNaN(perTick) ? (float) Math.ceil(1.0f / perTick) : -1.0f;
        }

        // ¿Se está rompiendo un bloque (golpes seguidos) o son golpes sueltos (Comfy's Timber, clics)?
        private boolean continuous(boolean local) {
            if (local) {
                return clock - lastDestroyingAt <= 8;
            }
            return swingInterval < 0 || swingInterval <= CONTINUOUS_SWINGS;
        }

        private void choose(ToolKind kind, ItemStack main) {
            boolean suits = !Config.TOOL_MISUSE_SWING.get() || target == null || targetState == null
                    || ToolKind.suits(main, targetState, player.level(), target);
            boolean torch = torchRaised(player);
            boolean twoHands = kind.twoHanded && player.getOffhandItem().isEmpty();
            motion = ToolSwings.loop(kind, suits, twoHands);
            chosenKind = kind;
            // (a una mano con antorcha: ese brazo es de Comfy's Animations)
            otherFree = !motion.twoHands && torch;
        }

        private void start(Minecraft mc, ToolKind kind, ItemStack main) {
            choose(kind, main);
            impacts = 0;
            cycleLen = motion.ideal;
            // El primer golpe empieza cargando (sin la parte de después del impacto); si el bloque se rompe pronto, su impacto cae entonces
            float remain = ticksToBreak(mc);
            if (remain > 0.0f) {
                cycleLen = Mth.clamp(remain / (1.0f - motion.settle), motion.min, motion.max);
            }
            cycleT = motion.settle * cycleLen;
        }

        private void advance(Minecraft mc, ToolKind kind, ItemStack main, boolean mining, boolean swingStart, boolean local) {
            if (motion == null) {
                return;
            }
            boolean continuous = continuous(local);
            // (otra herramienta en la mano: su golpe, ya)
            if (mining && kind != chosenKind) {
                choose(kind, main);
            }
            if (mining && swingStart && !continuous) {
                // Golpes sueltos: el impacto, en el siguiente golpe (o enseguida si ya va bajando)
                float p = cycleT / cycleLen;
                int interval = swingInterval > 0 ? swingInterval : Math.round(motion.ideal);
                retime(p >= motion.wind ? 1.0f : interval);
            }
            cycleT += 1.0f;
            if (cycleT >= cycleLen) {
                cycleT -= cycleLen;
                impacts++;
                if (mining && kind != null) {
                    choose(kind, main);
                }
                // El siguiente golpe: los que quepan hasta que se rompa el bloque, todos iguales, a un ritmo cercano al suyo
                float remain = continuous ? ticksToBreak(mc) : -1.0f;
                // (si el bloque se rompe justo después de este golpe, el siguiente es para el bloque de después: tras la espera de Minecraft
                // y lo que tarde en romperse. Así no sale un golpecito extra corto entre medias)
                if (remain > 0.0f && remain < motion.min * 0.6f) {
                    float full = breakTicks();
                    if (full > 0.0f) {
                        remain += DESTROY_DELAY + full;
                    }
                }
                if (remain > 0.0f) {
                    int n = Math.max(1, Math.round(remain / motion.ideal));
                    cycleLen = Mth.clamp(remain / n, motion.min, motion.max);
                } else if (!continuous && swingInterval > 0) {
                    cycleLen = Mth.clamp(swingInterval, motion.min, motion.max + 6.0f);
                } else {
                    cycleLen = motion.ideal;
                }
                cycleT = Math.min(cycleT, cycleLen * 0.5f);
            } else if (mining && continuous) {
                // Si la rotura del bloque cae dentro de lo que puede durar este golpe, el impacto se ajusta a ella (poco a poco, sin saltos:
                // cada tick se corrige lo que haga falta)
                float remain = ticksToBreak(mc);
                float p = cycleT / cycleLen;
                if (remain > 0.0f && remain >= (1.0f - p) * motion.min && remain <= (1.0f - p) * motion.max) {
                    retime(remain);
                }
            }
        }

        // Que el impacto llegue dentro de "ticks" ticks SIN saltos: se mantiene por dónde va el golpe y se estira o encoge lo que falta
        private void retime(float ticks) {
            float p = cycleT / cycleLen;
            float len = Mth.clamp(ticks / Math.max(0.05f, 1.0f - p), motion.min, motion.max + 6.0f);
            cycleT = p * len;
            cycleLen = len;
        }

        // Usar la herramienta: el tuyo, al hacer clic derecho sobre un bloque; los demás, si tras su balanceo el bloque pasa a arado, camino o
        // descortezado
        private void checkUse(Minecraft mc, boolean local, ToolKind kind, BlockHitResult aim, boolean swingStart) {
            if (local) {
                if (swingStart && mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown()) {
                    playUse(kind);
                }
                return;
            }
            if (swingStart) {
                useWait = USE_WAIT;
                useWaitPos = aim.getBlockPos().immutable();
                useWaitState = player.level().getBlockState(useWaitPos);
                if (kind.isUseResult(useWaitState)) {
                    // (el bloque ya había cambiado cuando llegó el balanceo)
                    useWait = 0;
                    playUse(kind);
                }
                return;
            }
            if (useWait > 0) {
                useWait--;
                BlockState now = player.level().getBlockState(useWaitPos);
                if (now != useWaitState && kind.isUseResult(now)) {
                    useWait = 0;
                    playUse(kind);
                }
            }
        }

        private void playUse(ToolKind kind) {
            boolean twoHands = kind.twoHanded && player.getOffhandItem().isEmpty();
            ToolSwings.Motion m = ToolSwings.use(kind, twoHands);
            if (m != null) {
                useMotion = m;
                useOtherFree = !m.twoHands && torchRaised(player);
                useAge = 0.0f;
            }
        }

        @Override
        public boolean isActive() {
            return weight > 0.0f || weightO > 0.0f || useMotion != null;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        // La pose de este fotograma
        private void compute(float delta) {
            float b = Mth.lerp(delta, weightO, weight);
            float loopW = b * b * (3.0f - 2.0f * b);
            shakeNow = 0.0f;
            if (loopW > 0.0f && motion != null) {
                w = loopW;
                free = otherFree;
                loopPose(motion, Math.min(0.9999f, (cycleT + delta) / cycleLen));
            } else if (useMotion != null) {
                free = useOtherFree;
                w = usePose(useMotion, useAge + delta);
            } else {
                w = 0.0f;
            }
            float s = Mth.lerp(delta, stillO, still);
            legW = w * s * s * (3.0f - 2.0f * s);
            mirror = motion != null && motion.alternate && impacts % 2 == 1 && loopW > 0.0f;
        }

        // El golpe en bucle: después del impacto (con la pausa del peso y la vibración) -> carga (frenando arriba) -> golpe (acelerando)
        private void loopPose(ToolSwings.Motion m, float p) {
            if (p < m.settle) {
                float k = Mth.clamp((p / m.settle - m.hold) / (1.0f - m.hold), 0.0f, 1.0f);
                ToolSwings.Pose.lerp(pose, m.impact, m.after, k * k * (3.0f - 2.0f * k));
                if (m.shake > 0.0f) {
                    float t = p / m.settle;
                    shakeNow = m.shake * Mth.sin(t * Mth.PI * 4.0f) * (1.0f - t);
                }
            } else if (p < m.wind) {
                float k = (p - m.settle) / (m.wind - m.settle);
                ToolSwings.Pose.lerp(pose, m.after, m.raised, 1.0f - (1.0f - k) * (1.0f - k));
            } else {
                float k = (p - m.wind) / (1.0f - m.wind);
                ToolSwings.Pose.lerp(pose, m.raised, m.impact, (float) Math.pow(k, 2.2));
            }
        }

        // El gesto de usar: entra cargando, golpe, la parte de después (arrastrar, empujar) y sale. Devuelve el peso
        private float usePose(ToolSwings.Motion m, float t) {
            if (t < USE_RAISE) {
                pose.copyFrom(m.raised);
                float k = t / USE_RAISE;
                return k * k * (3.0f - 2.0f * k);
            }
            t -= USE_RAISE;
            if (t < USE_STRIKE) {
                ToolSwings.Pose.lerp(pose, m.raised, m.impact, (float) Math.pow(t / USE_STRIKE, 2.0));
                return 1.0f;
            }
            t -= USE_STRIKE;
            if (t < USE_AFTER) {
                float k = Mth.clamp((t / USE_AFTER - 0.15f) / 0.85f, 0.0f, 1.0f);
                ToolSwings.Pose.lerp(pose, m.impact, m.after, k * k * (3.0f - 2.0f * k));
                return 1.0f;
            }
            pose.copyFrom(m.after);
            float k = Mth.clamp((t - USE_AFTER) / USE_FADE, 0.0f, 1.0f);
            return 1.0f - k * k * (3.0f - 2.0f * k);
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.0f) {
                return value0;
            }
            boolean rightHanded = player.getMainArm() == HumanoidArm.RIGHT;
            float side = rightHanded ? 1.0f : -1.0f;
            // (la espada alterna: el revés es el mismo tajo con los giros al otro lado)
            float alt = mirror ? -1.0f : 1.0f;
            String mainArm = rightHanded ? "rightArm" : "leftArm";
            String otherArm = rightHanded ? "leftArm" : "rightArm";
            String mainItem = rightHanded ? "rightItem" : "leftItem";
            String frontLeg = rightHanded ? "leftLeg" : "rightLeg";
            float look = Mth.clamp(player.getViewXRot(tickDelta), LOOK_UP, LOOK_DOWN);
            ToolSwings.Pose p = pose;
            float bodyPitch = p.bodyPitch + Math.max(0.0f, look) * p.bodyAim;
            float bodyYaw = p.bodyYaw * side * alt;
            switch (modelName) {
                case "body" -> {
                    if (type == TransformType.ROTATION) {
                        // (la inclinación se SUMA a la de debajo: agachado sigue agachado)
                        baseBodyPitch = value0.getX();
                        return new Vec3f(value0.getX() + rad(bodyPitch) * w, Mth.lerp(w, value0.getY(), rad(bodyYaw)),
                                value0.getZ() + rad(p.bodyRoll * side) * w);
                    }
                    if (type == TransformType.POSITION) {
                        return new Vec3f(value0.getX(), value0.getY() + p.bodyY * w, value0.getZ());
                    }
                    return value0;
                }
                case "head" -> {
                    // La cabeza sigue mirando adonde mira el jugador
                    return type == TransformType.ROTATION
                            ? new Vec3f(value0.getX() - rad(bodyPitch) * w * 0.6f, value0.getY() - rad(bodyYaw) * w, value0.getZ()) : value0;
                }
                default -> {
                }
            }
            if (modelName.equals(mainArm)) {
                return arm(type, value0, p.main, p.mainAim, look, bodyPitch, side * alt, shakeNow);
            }
            if (modelName.equals(otherArm)) {
                if (free) {
                    // La antorcha la alza Comfy's Animations, que en primera persona no la dibuja (taparía la vista). Aquí, mientras picas, se
                    // pone delante, abajo a un lado de la pantalla, para que se vea con qué alumbras
                    return FirstPersonMode.isFirstPersonPass() ? torchInView(type, value0) : value0;
                }
                return arm(type, value0, p.other, p.otherAim, look, bodyPitch, side * (p.otherAim > 0.0f ? alt : 1.0f), shakeNow * 0.6f);
            }
            if (modelName.equals(mainItem)) {
                if (type != TransformType.ROTATION) {
                    return value0;
                }
                return mix(value0, w, rad(p.item[0]), rad(p.item[1] * side), rad(p.item[2] * side * alt));
            }
            if ((modelName.equals("rightLeg") || modelName.equals("leftLeg")) && legW > 0.0f) {
                boolean front = modelName.equals(frontLeg);
                if (type == TransformType.BEND) {
                    // Rodillas algo dobladas siempre, más con el golpe (la de delante más)
                    float knee = (front ? 1.15f : 0.85f) * (6.0f + p.knee);
                    return mix(value0, legW, 0.0f, rad(knee), 0.0f);
                }
                if (type == TransformType.ROTATION) {
                    // Pies algo abiertos, el contrario a la herramienta delante (compensando la inclinación del torso)
                    float pitch = (front ? -9.0f : 7.0f) - (front ? 0.35f : 0.15f) * p.knee;
                    float yaw = (front ? -6.0f : 9.0f) * side;
                    return mix(value0, legW, rad(pitch), rad(yaw), rad((front ? -3.0f : 4.0f) * side));
                }
            }
            return value0;
        }

        // (primera persona) El brazo de la antorcha, delante y algo hacia el centro, con el codo doblado
        private Vec3f torchInView(TransformType type, Vec3f value0) {
            if (type == TransformType.BEND) {
                return mix(value0, w, 0.0f, -0.5f, 0.0f);
            }
            if (type != TransformType.ROTATION) {
                return value0;
            }
            float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0f : -1.0f;
            return mix(value0, w, -1.12f, 0.15f * side, -0.05f * side);
        }

        // Un brazo: su ángulo (más lo que sigue a la mirada y la inclinación del torso, porque va pegado a él), el codo y la vibración
        private Vec3f arm(TransformType type, Vec3f value0, float[] a, float aimFollow, float look, float bodyPitch, float side, float shake) {
            if (type == TransformType.BEND) {
                return mix(value0, w, 0.0f, -rad(a[3]), 0.0f);
            }
            if (type != TransformType.ROTATION) {
                return value0;
            }
            float pitch = a[0] + look * aimFollow + bodyPitch + shake;
            // (agachado, Minecraft baja los brazos 0,4 rad con el torso: se mantiene)
            float crouch = baseBodyPitch > 0.3f ? 0.4f : 0.0f;
            return mix(value0, w, rad(pitch) + crouch, rad(a[1] * side), rad((a[2] + shake * 0.7f) * side));
        }

        private static Vec3f mix(Vec3f value0, float weight, float x, float y, float z) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y), Mth.lerp(weight, value0.getZ(), z));
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }
    }
}
