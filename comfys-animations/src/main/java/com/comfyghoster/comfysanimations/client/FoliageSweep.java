package com.comfyghoster.comfysanimations.client;


import org.jetbrains.annotations.NotNull;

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
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// APARTAR LA VEGETACIÓN DE LA CARA: cuando hay hierba alta, helechos, flores, arbustos, cultivos u hojas a la altura de los ojos (o del pecho)
// DELANTE del jugador, este la aparta con la mano MÁS CERCANA: la mano entra por delante de la cara y barre hacia fuera de su lado (codo
// doblado, palma hacia fuera, el hombro y la cabeza acompañan un poco). Si hay mucha vegetación a los dos lados y avanza, las dos manos se
// ALTERNAN con un ritmo que va con la velocidad. Funciona con objetos en las manos (el objeto va con la mano).
//  - Detección barata: ~20 puntos delante de la cabeza y el pecho, cada 2 ticks (nada detrás ni lejos)
//  - Cede durante ataques, usar objetos, comer, minar, escalar, nadar, planear... y la mano que se está apoyando en una pared (Movements)
//  - Tercera persona: esta capa de Player Animator (prioridad 670: por encima de los pasos, por debajo de las acciones de Combat/Movements)
//  - Primera persona: Comfy's First Person pregunta por reflexión sweep(...) y dibuja el gesto encuadrado desde los ojos
// Otros sistemas (contacto con paredes) pueden preguntar handWeight(...) para ceder esa mano
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class FoliageSweep {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "foliage_sweep");
    private static final int LAYER_PRIORITY = 670;
    private static final RandomSource RANDOM = RandomSource.create();
    // Densidad a partir de la cual la mano de ese lado aparta la planta, y la de "mucha vegetación" (alternar las dos manos)
    private static final float START = 0.14f;
    private static final float DENSE = 0.28f;
    // Por debajo de esta densidad la mano que ya aparta la suelta (más baja que START: así no entra y sale a cada paso)
    private static final float RELEASE = 0.07f;
    // El instante del gesto en el que la mano SE QUEDA apartando la planta (el brazo abierto hacia su lado, la planta lejos de la cara)
    static final float HOLD = 0.8f;

    // Puntos de muestreo (respecto a los ojos): adelante (bloques), al lado (+ = derecha) y altura (0 ojos, negativo hacia el pecho)
    private static final float[] AHEAD = { 0.3f, 0.65f };
    private static final float[] SIDE = { -0.5f, -0.18f, 0.18f, 0.5f };
    private static final float[] HEIGHT = { 0.05f, -0.4f };

    private FoliageSweep() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    // ---- API pública (también por reflexión desde Comfy's First Person y Comfy's Movements)

    // Cuánto está usando esa mano para apartar hierba (0 nada, 1 de lleno), en este tick
    public static float handWeight(AbstractClientPlayer player, boolean rightHand) {
        Layer l = layer(player);
        return l == null ? 0.0f : l.weight(rightHand, 1.0f);
    }

    // (la misma, con Player: así la encuentra por reflexión el contacto con paredes de Comfy's Movements, BodyContact)
    public static float handWeight(net.minecraft.world.entity.player.Player player, boolean rightHand) {
        return player instanceof AbstractClientPlayer p ? handWeight(p, rightHand) : 0.0f;
    }

    // Para la primera persona: { peso (0..1), progreso del gesto (0..1), fuerza (opción de intensidad) } de esa mano en este fotograma
    public static float[] sweep(AbstractClientPlayer player, boolean rightHand, float tickDelta) {
        Layer l = layer(player);
        if (l == null) {
            return new float[] { 0.0f, 0.0f, 1.0f };
        }
        return new float[] { l.weight(rightHand, tickDelta), l.progress(rightHand, tickDelta), amount() };
    }

    // ¿Hay vegetación delante de la cara? (0..1, la del lado más tapado): para que la primera persona saque la mano izquierda a tiempo
    public static float density(AbstractClientPlayer player) {
        Layer l = layer(player);
        return l == null ? 0.0f : Math.max(l.densL, l.densR);
    }

    private static Layer layer(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer l ? l : null;
    }

    private static float amount() {
        return (float) Mth.clamp(Config.FOLIAGE_SWEEP_INTENSITY.get(), 0.0, 1.0);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.FOLIAGE_SWEEP.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            boolean near = player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) <= 40.0 * 40.0;
            Layer l = layer(player);
            // (lejos no busca plantas, pero el gesto que tuviera a medias se acaba)
            if (l != null && (near || l.fade > 0.0f || l.fadeO > 0.0f)) {
                l.tick(mc, enabled && near);
            }
        }
    }

    // ---- Detección

    // ¿Es una planta que se puede apartar con la mano? Hojas (aunque tengan colisión) o plantas SIN colisión (hierba alta, helechos,
    // flores, arbustos, cultivos, retoños, lianas, caña... y las de otros mods que hereden de BushBlock o usen las etiquetas de Minecraft)
    static boolean isFoliage(Level level, BlockPos pos, BlockState s) {
        if (s.isAir() || !s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES)) {
            return false;
        }
        Block b = s.getBlock();
        if (b instanceof LeavesBlock || s.is(BlockTags.LEAVES)) {
            return true;
        }
        boolean plant = b instanceof BushBlock || b instanceof VineBlock || b instanceof SugarCaneBlock || s.is(BlockTags.REPLACEABLE_BY_TREES)
                || s.is(BlockTags.FLOWERS) || s.is(BlockTags.CROPS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.CAVE_VINES);
        return plant && s.getCollisionShape(level, pos).isEmpty();
    }

    // ---- La capa (una por jugador): detección, ritmo de las manos y la pose en tercera persona

    private static final class Hand {
        // Progreso del gesto (0..1; <0 = sin gesto) y el del tick anterior. El gesto ya no se repite en bucle: la mano entra (0 -> HOLD),
        // se QUEDA apartando la planta en HOLD mientras siga habiendo vegetación de su lado (también quieto) y solo sale (HOLD -> 1)
        // cuando ya no hay planta
        float progress = -1.0f;
        float progressO = -1.0f;
        float speed;
        int cooldown;
        boolean particles;
        // ¿Tiene que seguir apartando? (si no, sale) y cuántos ticks lleva sosteniendo (para el leve movimiento vivo de la mano)
        boolean hold;
        int holdTicks;

        boolean active() {
            return progress >= 0.0f;
        }

        // Entrando o sosteniendo (no saliendo)
        boolean engaged() {
            return progress >= 0.0f && (hold || progress <= HOLD);
        }
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        final Hand right = new Hand();
        final Hand left = new Hand();
        // Densidad de vegetación a cada lado de la cara (suavizada) y la planta de cada lado (para las partículas)
        float densL;
        float densR;
        private BlockState plantL;
        private BlockState plantR;
        // Todo el sistema entra y sale suave (ocupado, desactivado...)
        private float fade;
        private float fadeO;
        private int ticks;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void tick(Minecraft mc, boolean enabled) {
            right.progressO = right.progress;
            left.progressO = left.progress;
            fadeO = fade;
            ticks++;
            boolean busy = !enabled || busy(mc);
            if (!busy && (ticks & 1) == 0) {
                detect();
            } else if (busy) {
                densL *= 0.6f;
                densR *= 0.6f;
            }
            fade += ((busy ? 0.0f : 1.0f) - fade) * (busy ? 0.4f : 0.25f);
            if (fade < 0.01f && busy) {
                fade = 0.0f;
            }
            // Ritmo: cuánto dura un gesto según lo rápido que va (quieto ~1 s, andando ~0,65 s, corriendo ~0,45 s)
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            float dur = Mth.clamp(20.0f - speed * 46.0f, 9.0f, 20.0f);
            // ¿Qué mano tiene que estar apartando? (un ESTADO, no un gesto que se repite: entra, se queda y sale cuando ya no hay planta)
            boolean wantR = false;
            boolean wantL = false;
            if (!busy) {
                // La mano que se apoya en una pared no aparta hierba (cede al contacto con paredes, BodyContact)
                boolean braceR = BodyContact.handWeight(player, true) > 0.4f;
                boolean braceL = BodyContact.handWeight(player, false) > 0.4f;
                // La mano que alza la antorcha (TorchLight) tampoco: sigue alumbrando y aparta la otra
                if (TorchLight.raised(player) > 0.3f) {
                    if (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) {
                        braceL = true;
                    } else {
                        braceR = true;
                    }
                }
                if (TorchLight.raisedMain(player) > 0.3f) {
                    if (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) {
                        braceR = true;
                    } else {
                        braceL = true;
                    }
                }
                // La que ya aparta sigue mientras quede algo de planta de su lado
                wantR = right.engaged() && densR > RELEASE && !braceR;
                wantL = left.engaged() && densL > RELEASE && !braceL;
                boolean both = densL > DENSE && densR > DENSE;
                if (!wantR && !wantL) {
                    // Ninguna aparta: entra la del lado MÁS tapado (si esa se apoya en una pared, la otra)
                    if (Math.max(densL, densR) >= START) {
                        boolean useRight = densR >= densL;
                        if (useRight ? braceR : braceL) {
                            useRight = !useRight;
                        }
                        if (!(useRight ? braceR : braceL) && (useRight ? densR : densL) > RELEASE) {
                            wantR = useRight;
                            wantL = !useRight;
                        }
                    }
                }
                // Mucha vegetación a los DOS lados: las dos manos apartan, cada una la de su lado
                if (both) {
                    wantR |= !braceR;
                    wantL |= !braceL;
                }
            }
            right.hold = wantR;
            left.hold = wantL;
            if (wantR && !right.active() && right.cooldown <= 0) {
                start(right, dur);
            }
            if (wantL && !left.active() && left.cooldown <= 0) {
                start(left, dur * (wantR ? 1.15f : 1.0f));
            }
            advance(right);
            advance(left);
            if (!busy) {
                pushPlants();
            }
        }

        private void start(Hand h, float dur) {
            h.progress = 0.0f;
            h.progressO = 0.0f;
            h.speed = 1.0f / dur;
            h.particles = false;
            h.holdTicks = 0;
        }

        private void advance(Hand h) {
            if (h.cooldown > 0) {
                h.cooldown--;
            }
            if (!h.active()) {
                return;
            }
            if (h.hold) {
                // Entrando: hasta HOLD y ahí se queda. Si estaba saliendo y vuelve a haber planta, vuelve atrás a sostenerla (sin repetir)
                if (h.progress < HOLD) {
                    h.progress = Math.min(HOLD, h.progress + h.speed);
                } else if (h.progress > HOLD) {
                    h.progress = Math.max(HOLD, h.progress - h.speed * 0.7f);
                } else {
                    h.holdTicks++;
                }
            } else {
                // Saliendo (o soltó a medio entrar: termina el barrido y baja), algo más despacio que la entrada
                h.progress += h.progress < HOLD ? h.speed : h.speed * 0.55f;
            }
            // Partículas de hoja al pasar la mano por delante de la cara (una vez al entrar)
            if (!h.particles && h.progress > 0.45f) {
                h.particles = true;
                leafParticles(h == right);
            }
            if (h.progress >= 1.0f) {
                h.progress = -1.0f;
                h.cooldown = 4;
                h.holdTicks = 0;
            }
        }

        // La mano MUEVE LA PLANTA DE VERDAD: un "empujador" de las físicas de las plantas de Comfy's Atmosphere (WindShader) delante de la
        // cara, que crece con el peso de la mano: aparta la vegetación de la cara hacia fuera mientras la mano la sostiene y, al soltarla,
        // la planta vuelve con su rebote. Sin Atmosphere, nada (por reflexión)
        private void pushPlants() {
            Vec3 eye = player.getEyePosition();
            float yaw = player.getYHeadRot() * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            for (int i = 0; i < 2; i++) {
                boolean isRight = i == 0;
                float w = weight(isRight, 1.0f);
                if (w <= 0.05f) {
                    continue;
                }
                float p = progress(isRight, 1.0f);
                // Dónde está la mano: al principio cruza por delante de la cara; sosteniendo, abierta hacia su lado. El empuje sale de un poco
                // más hacia el centro que la mano, para que la planta de su lado se vaya hacia fuera (como si la mano la sujetara apartada)
                float s = isRight ? 1.0f : -1.0f;
                float open = Pose.smooth((p - 0.28f) / (HOLD - 0.28f));
                double side = s * Mth.lerp(open, -0.05f, 0.1f);
                double ahead = Mth.lerp(open, 0.3f, 0.4f);
                double rx = -fz;
                double rz = fx;
                double x = eye.x + fx * ahead + rx * side;
                double y = eye.y - 0.3;
                double z = eye.z + fz * ahead + rz * side;
                WindPush.push(player.getId() * 2L + i, x, y, z, 0.55f + 0.35f * w, 1.25f * w);
            }
        }

        // ¿Ocupado en algo que manda sobre las manos?
        private boolean busy(Minecraft mc) {
            if (player.isUsingItem() || player.swinging || player.isSleeping() || player.isSwimming() || player.isFallFlying()
                    || player.isSpectator() || !player.isAlive() || player.onClimbable() || player.isEyeInFluid(FluidTags.WATER)
                    || player.isEyeInFluid(FluidTags.LAVA) || player.isVisuallyCrawling() || player.isAutoSpinAttack()) {
                return true;
            }
            return player == mc.player && (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()
                    || (mc.gameMode != null && mc.gameMode.isDestroying()));
        }

        // Mira ~16 puntos delante de los ojos y el pecho, y suma la vegetación de cada lado
        private void detect() {
            Level level = player.level();
            Vec3 eye = player.getEyePosition();
            float yaw = player.getYHeadRot() * Mth.DEG_TO_RAD;
            // (adelante en horizontal: aunque mire al suelo, lo que tapa la cara es lo que tiene delante a la altura de los ojos)
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            double rx = -fz;
            double rz = fx;
            float sumL = 0.0f;
            float sumR = 0.0f;
            float bestL = 0.0f;
            float bestR = 0.0f;
            BlockState foundL = null;
            BlockState foundR = null;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (float ahead : AHEAD) {
                for (float h : HEIGHT) {
                    for (float side : SIDE) {
                        double x = eye.x + fx * ahead + rx * side;
                        double y = eye.y + h;
                        double z = eye.z + fz * ahead + rz * side;
                        pos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
                        BlockState s = level.getBlockState(pos);
                        if (!isFoliage(level, pos, s)) {
                            continue;
                        }
                        // (el punto tiene que estar DENTRO de la planta: la hierba baja no llega a la cara)
                        if (!s.is(BlockTags.LEAVES)) {
                            VoxelShape shape = s.getShape(level, pos);
                            double ly = y - pos.getY();
                            if (shape.isEmpty() || ly > shape.max(net.minecraft.core.Direction.Axis.Y) + 0.05
                                    || ly < shape.min(net.minecraft.core.Direction.Axis.Y) - 0.05) {
                                continue;
                            }
                        }
                        // Lo más cercano y a la altura de los ojos pesa más; el centro cuenta para los dos lados (más para el suyo)
                        float w = (ahead < 0.5f ? 1.0f : 0.65f) * (h > -0.2f ? 1.0f : 0.7f);
                        float toRight = side > 0.3f ? 1.0f : side > 0.0f ? 0.7f : side > -0.3f ? 0.3f : 0.0f;
                        sumR += w * toRight;
                        sumL += w * (1.0f - toRight);
                        if (w * toRight > bestR) {
                            bestR = w * toRight;
                            foundR = s;
                        }
                        if (w * (1.0f - toRight) > bestL) {
                            bestL = w * (1.0f - toRight);
                            foundL = s;
                        }
                    }
                }
            }
            // (el máximo posible por lado es ~5,6: con la mitad de los puntos llenos ya es "mucha")
            float tl = Mth.clamp(sumL / 3.0f, 0.0f, 1.0f);
            float tr = Mth.clamp(sumR / 3.0f, 0.0f, 1.0f);
            densL += (tl - densL) * 0.5f;
            densR += (tr - densR) * 0.5f;
            if (foundL != null) {
                plantL = foundL;
            }
            if (foundR != null) {
                plantR = foundR;
            }
        }

        // Unas pocas partículas de la planta, del lado de la mano, que salen hacia fuera (las de Minecraft: respetan su opción de partículas)
        private void leafParticles(boolean isRight) {
            BlockState s = isRight ? plantR : plantL;
            if (s == null || (isRight ? densR : densL) < 0.05f) {
                return;
            }
            Vec3 eye = player.getEyePosition();
            float yaw = player.getYHeadRot() * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yaw);
            double fz = Mth.cos(yaw);
            double side = isRight ? 1.0 : -1.0;
            double rx = -fz * side;
            double rz = fx * side;
            for (int i = 0; i < 3; i++) {
                double a = 0.55 + RANDOM.nextDouble() * 0.3;
                double o = 0.25 + RANDOM.nextDouble() * 0.3;
                player.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s), eye.x + fx * a + rx * o,
                        eye.y - 0.15 - RANDOM.nextDouble() * 0.3, eye.z + fz * a + rz * o, rx * 0.6, 0.05, rz * 0.6);
            }
        }

        // Peso de la mano: sube al empezar el gesto y baja al acabar, con curvas suaves
        float weight(boolean isRight, float tickDelta) {
            Hand h = isRight ? right : left;
            float p = Mth.lerp(tickDelta, h.progressO, h.progress);
            if (h.progress < 0.0f && h.progressO >= 0.0f) {
                p = Mth.lerp(tickDelta, h.progressO, 1.0f);
            }
            if (p < 0.0f || (h.progress < 0.0f && h.progressO < 0.0f)) {
                return 0.0f;
            }
            // (en HOLD ya pesa del todo: sosteniendo la planta la mano manda sobre el brazo)
            float env = Pose.smooth(p / 0.22f) * Pose.smooth((1.0f - p) / (1.0f - HOLD));
            return env * Mth.lerp(tickDelta, fadeO, fade) * amount();
        }

        @Override
        public boolean isActive() {
            return right.active() || left.active() || right.progressO >= 0.0f || left.progressO >= 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            switch (modelName) {
                case "rightArm" -> {
                    return arm(true, type, tickDelta, value0);
                }
                case "leftArm" -> {
                    return arm(false, type, tickDelta, value0);
                }
                case "head" -> {
                    if (type == TransformType.ROTATION) {
                        // La cabeza se aparta un poco de la planta (hacia el lado contrario a la mano que barre) y se agacha un pelín
                        float wr = weight(true, tickDelta);
                        float wl = weight(false, tickDelta);
                        if (wr + wl <= 0.001f) {
                            return value0;
                        }
                        return new Vec3f(value0.getX() + 0.12f * Math.max(wr, wl), value0.getY() + 0.16f * (wr - wl), value0.getZ() - 0.06f * (wr - wl));
                    }
                }
                case "body" -> {
                    if (type == TransformType.ROTATION) {
                        // El hombro acompaña: el tronco gira un poco hacia donde barre la mano
                        float sr = shoulderTwist(true, tickDelta);
                        float sl = shoulderTwist(false, tickDelta);
                        if (sr == 0.0f && sl == 0.0f) {
                            return value0;
                        }
                        return new Vec3f(value0.getX(), value0.getY() + sr - sl, value0.getZ());
                    }
                }
                default -> {
                }
            }
            return value0;
        }

        private float shoulderTwist(boolean isRight, float tickDelta) {
            float w = weight(isRight, tickDelta);
            if (w <= 0.001f) {
                return 0.0f;
            }
            float p = progress(isRight, tickDelta);
            // (primero gira hacia dentro con la mano que cruza la cara, luego hacia fuera con el barrido)
            return w * 0.14f * Mth.sin((p - 0.3f) * Mth.PI * 1.4f) * -1.0f;
        }

        private float progress(boolean isRight, float tickDelta) {
            Hand h = isRight ? right : left;
            if (h.progress < 0.0f) {
                return h.progressO < 0.0f ? 0.0f : Mth.lerp(tickDelta, h.progressO, 1.0f);
            }
            return Mth.lerp(tickDelta, h.progressO, h.progress);
        }

        // El brazo que aparta: mezcla desde lo que ya hay hasta el gesto según su peso
        private Vec3f arm(boolean isRight, TransformType type, float tickDelta, Vec3f value0) {
            if (type != TransformType.ROTATION && type != TransformType.BEND) {
                return value0;
            }
            float w = weight(isRight, tickDelta);
            if (w <= 0.001f) {
                return value0;
            }
            float[] k = gesture(progress(isRight, tickDelta), amount());
            Hand h = isRight ? right : left;
            if (h.hold && h.progress >= HOLD) {
                // Sosteniendo la planta: la mano no se queda de piedra; respira un poco y, andando, empuja con cada paso
                float t = player.tickCount + tickDelta;
                float walk = Math.min(1.0f, player.walkAnimation.speed(tickDelta));
                float ph = player.walkAnimation.position(tickDelta) * 0.6662f + (isRight ? 0.0f : Mth.PI);
                float in = Pose.smooth(h.holdTicks / 6.0f);
                k[0] += in * (0.035f * Mth.sin(t * 0.11f + (isRight ? 0.0f : 1.7f)) + 0.08f * walk * Mth.sin(ph));
                k[1] += in * 0.07f * walk * Mth.cos(ph);
            }
            float s = isRight ? 1.0f : -1.0f;
            if (type == TransformType.ROTATION) {
                // (brazo derecho: giro Y negativo = hacia dentro (cruza la cara), inclinación Z positiva = hacia fuera; el izquierdo, al revés)
                return new Vec3f(Mth.lerp(w, value0.getX(), k[0]), Mth.lerp(w, value0.getY(), -k[1] * s), Mth.lerp(w, value0.getZ(), k[2] * s));
            }
            // Doblez del codo (bendy-lib: Vec3f(0, ángulo, 0), negativo en los codos)
            return new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), -k[3]), 0.0f);
        }
    }

    // EL GESTO (brazo derecho; el izquierdo es su espejo) en el instante p (0..1): { cabeceo, hacia dentro (+), hacia fuera (Z), codo }
    //  0,00-0,28: la mano sube por delante del pecho hasta la cara, cruzando un poco hacia el centro (codo muy doblado)
    //  0,28-0,80: BARRE hacia fuera de su lado (el brazo se abre y el codo se estira, palma hacia fuera)
    //  0,80-1,00: baja suave a su sitio
    static float[] gesture(float p, float amount) {
        float[][] keys = {
                // p      cabeceo  dentro   fuera   codo
                { 0.00f, -0.45f, 0.10f, 0.06f, 0.45f },
                { 0.28f, -2.05f, 0.85f, 0.00f, 1.40f },
                { 0.52f, -1.95f, 0.15f, 0.20f, 1.05f },
                { 0.80f, -1.45f, -0.70f, 0.55f, 0.50f },
                { 1.00f, -0.70f, -0.45f, 0.35f, 0.40f } };
        p = Mth.clamp(p, 0.0f, 1.0f);
        int i = 0;
        while (i < keys.length - 2 && p > keys[i + 1][0]) {
            i++;
        }
        float[] a = keys[i];
        float[] b = keys[i + 1];
        float t = Pose.smooth((p - a[0]) / (b[0] - a[0]));
        float[] out = new float[4];
        for (int j = 0; j < 4; j++) {
            out[j] = Mth.lerp(t, a[j + 1], b[j + 1]);
        }
        // La intensidad abre más o menos el barrido (no cambia la altura de la mano)
        out[1] *= amount;
        out[2] *= amount;
        return out;
    }
}
