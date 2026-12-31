package com.comfyghoster.comfysanimations.client;

import java.util.Comparator;
import java.util.List;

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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// EL PERSONAJE MIRA A LO QUE TIENE CERCA: gira la cabeza (solo la cabeza; el cuerpo y la cámara no) hacia la criatura más cercana que
// tenga delante. Para que parezca vivo y no un radar:
//  - la mira un rato (2-6 s), luego APARTA la vista otro rato (1,5-4 s) y, a veces, pasa a OTRA criatura cercana
//  - OCUPADO (picando, atacando, usando un objeto, durmiendo, nadando, planeando...) deja de mirar: se concentra en lo que hace
//  - gira suave y con límite (no se tuerce el cuello: lo que tiene detrás no lo mira)
// Es una capa de Player Animator de prioridad muy baja: lo que hagan las animaciones de Combat o Movements va por encima
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class HeadLook {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "head_look");
    private static final int LAYER_PRIORITY = 50;
    // Hasta dónde gira la cabeza respecto a donde mira el jugador (grados) y a partir de qué ángulo ya no intenta mirar
    private static final float MAX_YAW = 70.0f;
    private static final float GIVE_UP_YAW = 110.0f;
    // Para EMPEZAR a mirar algo tiene que estar más de frente: si no, una criatura justo en el límite hacía girar la cabeza de un lado a otro sin parar
    private static final float START_YAW = 85.0f;
    // El giro: cuánto tira hacia su sitio y lo más rápido que va (grados por tick; 6 = 120 por segundo)
    private static final float PULL = 0.3f;
    private static final float MAX_SPEED = 6.0f;
    private static final float MAX_PITCH = 40.0f;
    private static final RandomSource RANDOM = RandomSource.create();

    private HeadLook() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.HEAD_LOOK.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 48.0 * 48.0) {
                // (lejos deja de mirar y la cabeza vuelve a su sitio: si no, se quedaría temblando a medio giro)
                if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer && (layer.active || layer.target != null)) {
                    layer.tick(mc, false);
                }
                continue;
            }
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer) {
                layer.tick(mc, enabled);
            }
        }
    }

    // ¿Está la cabeza mirando algo (o todavía girada)? Las animaciones de espera esperan a que vuelva al centro
    public static boolean isLooking(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer l
                && (l.target != null || Math.abs(l.yaw) > 4.0f || Math.abs(l.pitch) > 4.0f);
    }

    // ¿Está ocupado en algo que pide concentración?
    private static boolean busy(Minecraft mc, AbstractClientPlayer player) {
        if (player.isUsingItem() || player.swinging || player.isSleeping() || player.isSwimming() || player.isFallFlying()
                || player.isSpectator() || !player.isAlive() || player.onClimbable()
                // (mientras hace un gesto de espera o una reacción, la cabeza la mueve ese gesto: si no, las dos se suman y se vuelve loca)
                || IdleAnimations.isPlaying(player) || Reactions.isReacting(player)) {
            return true;
        }
        return player == mc.player && (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()
                || (mc.gameMode != null && mc.gameMode.isDestroying()));
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        private LivingEntity target;
        // Ticks que le quedan mirando (>0) o apartando la vista (<0)
        private int timer;
        private boolean lookingAway;
        // Giro actual de la cabeza respecto al normal (grados) y el del tick anterior
        private float yaw;
        private float yawO;
        private float pitch;
        private float pitchO;
        private float yawSpeed;
        private float pitchSpeed;
        private boolean active;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        void tick(Minecraft mc, boolean enabled) {
            yawO = yaw;
            pitchO = pitch;
            float wantYaw = 0.0f;
            float wantPitch = 0.0f;
            // En primera persona tu cabeza no se ve: no hace falta (y así no estorba)
            boolean firstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
            if (enabled && !firstPerson && !busy(mc, player)) {
                timer--;
                if (timer <= 0) {
                    if (lookingAway || target == null) {
                        // Vuelve a mirar: casi siempre a lo más cercano; a veces a otra cosa cercana (se alterna)
                        lookingAway = false;
                        target = pick(RANDOM.nextFloat() < 0.35f);
                        timer = 40 + RANDOM.nextInt(80);
                    } else {
                        // Aparta la vista un rato
                        lookingAway = true;
                        target = null;
                        timer = 30 + RANDOM.nextInt(50);
                    }
                }
                if (target != null && (!target.isAlive() || target.isRemoved()
                        || target.distanceToSqr(player) > sq(Config.LOOK_RANGE.get() + 2.0))) {
                    target = null;
                    timer = Math.min(timer, 10);
                }
                if (target != null) {
                    float[] angles = anglesTo(target);
                    if (angles != null) {
                        wantYaw = angles[0];
                        wantPitch = angles[1];
                    } else {
                        // (se quedó detrás: la deja estar un rato en vez de volver a por ella en cuanto asoma)
                        target = null;
                        lookingAway = true;
                        timer = 30 + RANDOM.nextInt(50);
                    }
                }
            } else {
                // Ocupado: se concentra; al terminar, vuelve a mirar enseguida
                target = null;
                lookingAway = false;
                timer = 8;
            }
            // Gira suave hacia donde quiere mirar (arranca y frena poco a poco)
            yawSpeed = Mth.clamp(yawSpeed + PULL * PULL * (wantYaw - yaw) - 2.0f * PULL * yawSpeed, -MAX_SPEED, MAX_SPEED);
            pitchSpeed = Mth.clamp(pitchSpeed + PULL * PULL * (wantPitch - pitch) - 2.0f * PULL * pitchSpeed, -MAX_SPEED, MAX_SPEED);
            yaw += yawSpeed;
            pitch += pitchSpeed;
            active = Math.abs(yaw) > 0.05f || Math.abs(pitch) > 0.05f || Math.abs(yawO) > 0.05f || Math.abs(pitchO) > 0.05f;
        }

        // La criatura que mirar: la más cercana delante (o, si "other", otra de las cercanas)
        private LivingEntity pick(boolean other) {
            double range = Config.LOOK_RANGE.get();
            List<LivingEntity> near = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                    e -> e != player && e.isAlive() && !e.isInvisible() && !(e instanceof ArmorStand) && e != player.getVehicle()
                            && !e.isPassengerOfSameVehicle(player) && inFront(e) && player.hasLineOfSight(e));
            if (near.isEmpty()) {
                return null;
            }
            near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
            if (other && near.size() > 1) {
                return near.get(1 + RANDOM.nextInt(Math.min(near.size() - 1, 3)));
            }
            return near.get(0);
        }

        // Cuánto hay que girar la cabeza (grados, respecto a donde mira el jugador) para mirar a "e"; null si queda detrás
        private float[] anglesTo(LivingEntity e) {
            Vec3 eye = player.getEyePosition();
            Vec3 to = e.getEyePosition().subtract(eye);
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            float targetYaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
            float targetPitch = (float) (-Mth.atan2(to.y, flat) * Mth.RAD_TO_DEG);
            float dy = Mth.wrapDegrees(targetYaw - player.getYHeadRot());
            if (Math.abs(dy) > GIVE_UP_YAW) {
                return null;
            }
            float dp = targetPitch - player.getXRot();
            return new float[] { Mth.clamp(dy, -MAX_YAW, MAX_YAW), Mth.clamp(dp, -MAX_PITCH, MAX_PITCH) };
        }

        private boolean inFront(LivingEntity e) {
            float[] angles = anglesTo(e);
            Vec3 to = e.getEyePosition().subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
            return angles != null && Math.abs(Mth.wrapDegrees(yaw - player.getYHeadRot())) < START_YAW;
        }

        private static double sq(double v) {
            return v * v;
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (!modelName.equals("head") || type != TransformType.ROTATION) {
                return value0;
            }
            float y = Mth.lerp(tickDelta, yawO, yaw) * Mth.DEG_TO_RAD;
            float p = Mth.lerp(tickDelta, pitchO, pitch) * Mth.DEG_TO_RAD;
            // (el giro total respecto al cuerpo, con límite: que no se tuerza el cuello)
            float total = Mth.clamp(value0.getY() + y, -85.0f * Mth.DEG_TO_RAD, 85.0f * Mth.DEG_TO_RAD);
            return new Vec3f(Mth.clamp(value0.getX() + p, -1.4f, 1.4f), total, value0.getZ());
        }
    }
}
