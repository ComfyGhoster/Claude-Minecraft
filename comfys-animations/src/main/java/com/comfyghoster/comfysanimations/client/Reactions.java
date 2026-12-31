package com.comfyghoster.comfysanimations.client;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

// REACCIONES DEL JUGADOR a lo que pasa a su alrededor (solo se ven: no cambian nada del juego):
//  - EXPLOSIÓN cercana: si está quieto, ASOMBRO (se echa atrás con las manos alzadas mirando hacia ella); si va corriendo, un SALTITO de susto
//  - TRUENO cercano: se ENCOGE (hombros arriba, brazos al pecho, cabeza gacha)
//  - CAÍDA FUERTE: al aterrizar, amortigua con las rodillas y se SACUDE
//  - MONSTRUO que aparece de repente muy cerca: SOBRESALTO (respingo con los brazos delante)
// Cada reacción mueve SOLO sus partes, sumadas a la pose viva que hubiera (GestureLayer): corriendo, las piernas siguen corriendo; con una espada o una
// herramienta, los brazos conservan su postura y solo se alzan un poco; y la antorcha en alto se queda en alto.
//  - Capa 653: por encima de los pasos (650), la postura heroica y la de la espada (651) y el sigilo (652), que de pie fijan todo el cuerpo y la tapaban
//    entera cuando estaba en la 300; por debajo de la antorcha (657), las acciones y los golpes de Combat y Movements
//  - En PRIMERA PERSONA (Eyes, 5060: encima de la de Comfy's First Person o la de Core), las manos libres saltan delante de la vista
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class Reactions {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "reactions");
    private static final ResourceLocation EYES_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "reactions_eyes");
    private static final int LAYER_PRIORITY = 653;
    private static final int EYES_PRIORITY = 5060;
    private static final RandomSource RANDOM = RandomSource.create();

    // Por jugador: velocidad vertical más rápida de la caída actual (para detectar la caída fuerte)
    private static final WeakHashMap<AbstractClientPlayer, float[]> FALLS = new WeakHashMap<>();
    // Monstruos que el jugador local ya "tenía vistos" (id -> último tick en que estaban a la vista)
    private static final Map<Integer, Long> SEEN = new HashMap<>();
    private static long startleCooldownUntil;
    // El mundo de esas dos cuentas: al cambiar de mundo se empieza de cero (cada uno lleva su propio reloj)
    private static ClientLevel seenLevel;

    private Reactions() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, GestureLayer::new);
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(EYES_ID, EYES_PRIORITY, Eyes::new);
    }

    private static GestureLayer layer(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof GestureLayer l ? l : null;
    }

    // ¿Está reaccionando ahora? (las animaciones de espera esperan a que acabe)
    public static boolean isReacting(AbstractClientPlayer player) {
        GestureLayer l = layer(player);
        return l != null && l.playing();
    }

    // Lanza una reacción en un jugador. "from" = de dónde viene (para girar la cabeza hacia allí), puede ser null
    private static void react(AbstractClientPlayer player, GestureLayer.Gesture anim, Vec3 from) {
        GestureLayer l = layer(player);
        if (l == null || player.isSleeping() || player.isSwimming() || player.isFallFlying() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        // Una reacción no pisa otra (ni a sí misma: con varias explosiones seguidas volvería a empezar de golpe una y otra vez)
        if (l.playing()) {
            return;
        }
        float look = 0.0f;
        if (from != null) {
            Vec3 to = from.subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
            look = Mth.clamp(Mth.wrapDegrees(yaw - player.getYHeadRot()), -70.0f, 70.0f) * Mth.DEG_TO_RAD;
        }
        l.situation(running(player), free(player), free(player), canRaise(player));
        l.play(anim, RANDOM.nextBoolean() && from == null, look);
    }

    // ¿Tiene los brazos libres para reaccionar? (un arma o una herramienta se coge con las dos manos en su propia postura; usando algo o golpeando,
    // las manos están a lo suyo)
    private static boolean free(AbstractClientPlayer player) {
        return canRaise(player) && !HeroicStance.ownPose(player.getMainHandItem()) && !HeroicStance.ownPose(player.getOffhandItem());
    }

    private static boolean canRaise(AbstractClientPlayer player) {
        return !player.isUsingItem() && !player.swinging;
    }

    private static boolean running(AbstractClientPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        return player.isSprinting() || dx * dx + dz * dz > 0.15 * 0.15;
    }

    // SONIDOS: explosiones y truenos. Se escucha el sonido (llega igual venga de TNT, creeper, cama en el Nether...)
    @SubscribeEvent
    static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getOriginalSound();
        Minecraft mc = Minecraft.getInstance();
        // (algún mod lanza sonidos desde otro hilo: ahí no se pueden recorrer las entidades)
        if (sound == null || mc.level == null || sound.isRelative() || !mc.isSameThread()) {
            return;
        }
        ResourceLocation id = sound.getLocation();
        boolean explosion = id.equals(SoundEvents.GENERIC_EXPLODE.value().getLocation());
        boolean thunder = id.equals(SoundEvents.LIGHTNING_BOLT_THUNDER.getLocation());
        if (!explosion && !thunder) {
            return;
        }
        Vec3 pos = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        double range = explosion ? 24.0 : 48.0;
        // Los mobs también se asustan (MobReactions decide si está activado)
        MobReactions.onLoudNoise(mc, pos, range, thunder);
        if (!Config.REACTIONS.get()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.position().distanceToSqr(pos) > range * range) {
                continue;
            }
            if (explosion) {
                react(player, running(player) ? HOP : ASTONISH, running(player) ? null : pos);
            } else {
                react(player, CRINGE, null);
            }
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            SEEN.clear();
            startleCooldownUntil = 0L;
        }
        if (mc.level == null) {
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        boolean enabled = Config.REACTIONS.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            GestureLayer l = layer(player);
            if (l == null) {
                continue;
            }
            if (enabled) {
                checkFall(player);
            }
            // Si se pone a nadar, dormir o planear, la reacción se corta
            if (player.isSleeping() || player.isSwimming() || player.isFallFlying() || player.isPassenger()) {
                l.cancel();
            }
            boolean free = free(player);
            l.situation(running(player), free, free, canRaise(player));
            l.advance();
        }
        if (enabled && mc.player != null) {
            checkStartle(mc);
        }
    }

    // CAÍDA FUERTE: mientras cae, apunta la velocidad máxima; al tocar suelo, si caía rápido (unos 6+ bloques), se sacude
    private static void checkFall(AbstractClientPlayer player) {
        float[] f = FALLS.computeIfAbsent(player, p -> new float[1]);
        float vy = (float) (player.getY() - player.yo);
        if (!player.onGround()) {
            f[0] = Math.min(f[0], vy);
            if (player.isInWater() || player.isFallFlying() || player.onClimbable() || player.isPassenger()) {
                f[0] = 0.0f;
            }
            return;
        }
        // Con Comfy's Movements y sus animaciones de aterrizaje encendidas, no: allí ya hay un aterrizaje fuerte (antes salían los dos)
        if (f[0] < -0.85f && !player.isInWater() && player.isAlive() && !MovementsBridge.animatesLandings()) {
            react(player, SHAKE, null);
        }
        f[0] = 0.0f;
    }

    // MONSTRUO DE REPENTE: uno que no estaba a la vista aparece a menos de 3,5 bloques (al doblar una esquina, un enderman...)
    private static void checkStartle(Minecraft mc) {
        AbstractClientPlayer me = mc.player;
        long now = mc.level.getGameTime();
        for (Mob mob : mc.level.getEntitiesOfClass(Mob.class, me.getBoundingBox().inflate(10.0), e -> e instanceof Enemy && e.isAlive())) {
            boolean visible = !mob.isInvisible() && me.hasLineOfSight(mob);
            if (!visible) {
                continue;
            }
            Long last = SEEN.get(mob.getId());
            boolean wasSeen = last != null && now - last < 60;
            if (!wasSeen && mob.distanceToSqr(me) < 3.5 * 3.5 && now >= startleCooldownUntil) {
                react(me, STARTLE, mob.getEyePosition());
                startleCooldownUntil = now + 600;
            }
            SEEN.put(mob.getId(), now);
        }
        // Limpia los que hace mucho que no se ven
        SEEN.values().removeIf(t -> now - t > 200);
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // LAS REACCIONES, en segundos (mismas convenciones que IdleAnimations). El cuerpo y las manos saltan rápido; la cabeza gira en más de un cuarto de
    // segundo, para que sea un respingo y no un tirón
    // ------------------------------------------------------------------------------------------------------------------------------

    // Una reacción dice además dónde van los puños en primera persona (píxeles, desde los ojos y con la mirada)
    private interface Reaction extends GestureLayer.Gesture {
        // Cuánto mandan las manos, y dónde va el puño derecho (el izquierdo, en espejo)
        float hands(float t);

        Vector3f eyes(float t);
    }

    private static void fists(GestureLayer.Move m, float k, float x, float y, float z, float elbowOut, float elbowDown, float elbowBack) {
        m.rightHand = m.leftHand = k;
        m.rightFist.set(-x, y, z);
        m.leftFist.set(x, y, z);
        m.rightElbow.set(-elbowOut, elbowDown, elbowBack);
        m.leftElbow.set(elbowOut, elbowDown, elbowBack);
    }

    // ASOMBRO: respingo hacia atrás, manos alzadas a los lados de la cara, mirando a la explosión, una pierna atrás; se va calmando
    static final Reaction ASTONISH = new Reaction() {
        public float seconds() {
            return 2.0f;
        }

        public float hands(float t) {
            return Pose.window(t, 0.0f, 0.22f, 1.2f, 1.9f);
        }

        public Vector3f eyes(float t) {
            return new Vector3f(-6.8f, 3.6f + 1.5f * Pose.smooth((t - 0.4f) / 1.0f), -10.5f);
        }

        public void move(float t, GestureLayer.Move m) {
            float jolt = Pose.window(t, 0.0f, 0.2f, 0.5f, 1.9f);
            float look = Pose.window(t, 0.0f, 0.42f, 1.3f, 2.0f);
            float calm = Pose.smooth((t - 0.4f) / 1.0f);
            fists(m, hands(t), 8.4f, Mth.lerp(calm, -3.2f, 0.6f), Mth.lerp(calm, -5.0f, -6.4f), 1.0f, 1.0f, 0.3f);
            m.raise = 0.3f * jolt;
            m.shrug = 0.6f * jolt;
            m.torso[0] = -0.2f * jolt;
            m.torso[1] = 0.25f * m.look * look;
            m.head[0] = -0.16f * look;
            m.head[1] = 0.6f * m.look * look;
            m.crouch = 0.42f * jolt;
            m.backStep = 4.5f * Pose.window(t, 0.0f, 0.25f, 1.2f, 1.9f);
        }
    };

    // SALTITO DE SUSTO (corriendo): un brinco (solo visual) sin dejar de correr: encoge un poco las piernas y abre los brazos
    static final Reaction HOP = new Reaction() {
        public float seconds() {
            return 0.7f;
        }

        public float hands(float t) {
            return 0.85f * Pose.window(t, 0.0f, 0.18f, 0.3f, 0.68f);
        }

        public Vector3f eyes(float t) {
            return new Vector3f(-8.0f, 5.0f, -9.5f);
        }

        public void move(float t, GestureLayer.Move m) {
            float air = Mth.sin(Mth.clamp(t / 0.5f, 0.0f, 1.0f) * Mth.PI);
            float up = Pose.window(t, 0.0f, 0.25f, 0.3f, 0.7f);
            fists(m, hands(t), 9.6f, 3.4f, -3.0f, 0.4f, 0.6f, 1.0f);
            m.raise = 0.25f * up;
            m.shrug = 0.8f * up;
            m.head[0] = -0.12f * up;
            m.tuck = 0.45f * air;
            m.lift = 0.3f * air;
        }
    };

    // ENCOGERSE (trueno): hombros arriba, puños pegados a la barbilla, cabeza gacha y rodillas dobladas; las manos tiemblan un poco
    static final Reaction CRINGE = new Reaction() {
        public float seconds() {
            return 1.6f;
        }

        public float hands(float t) {
            return Pose.window(t, 0.0f, 0.2f, 0.9f, 1.55f);
        }

        public Vector3f eyes(float t) {
            return new Vector3f(-2.9f, 3.7f + tremble(t), -9.4f);
        }

        private float tremble(float t) {
            return 0.16f * Mth.sin(t * 30.0f) * Pose.window(t, 0.15f, 0.3f, 0.6f, 1.0f);
        }

        public void move(float t, GestureLayer.Move m) {
            float k = Pose.window(t, 0.0f, 0.2f, 0.7f, 1.6f);
            fists(m, hands(t), 2.5f, 2.4f + tremble(t), -5.4f, 0.7f, 1.0f, 0.0f);
            m.raise = 0.18f * k;
            m.shrug = 1.1f * k;
            m.torso[0] = 0.2f * k;
            m.head[0] = 0.42f * Pose.window(t, 0.0f, 0.3f, 0.8f, 1.6f);
            m.crouch = 0.55f * k;
        }
    };

    // SACUDIRSE (caída fuerte): amortigua el golpe con las rodillas y, al incorporarse, se sacude los brazos y la cabeza (dos veces, sin vibrar)
    static final Reaction SHAKE = new Reaction() {
        public float seconds() {
            return 1.9f;
        }

        public float hands(float t) {
            return Pose.window(t, 0.0f, 0.12f, 1.2f, 1.8f);
        }

        public Vector3f eyes(float t) {
            return new Vector3f(-7.0f, 6.0f + 0.5f * shake(t), -10.0f);
        }

        private float shake(float t) {
            return Mth.sin((t - 0.6f) * 11.0f) * Pose.window(t, 0.6f, 0.8f, 1.2f, 1.6f);
        }

        public void move(float t, GestureLayer.Move m) {
            float land = Pose.window(t, 0.0f, 0.1f, 0.2f, 0.75f);
            float s = shake(t);
            fists(m, hands(t), 7.6f, Mth.lerp(land, 8.8f, 6.4f), Mth.lerp(land, -2.6f, -5.2f), 1.0f, 0.2f, 0.6f);
            m.rightFist.y += 0.6f * s;
            m.leftFist.y -= 0.6f * s;
            m.raise = 0.15f * land;
            m.torso[0] = 0.3f * land;
            m.torso[1] = 0.08f * s;
            m.head[0] = 0.2f * land;
            m.head[1] = 0.17f * s;
            m.crouch = 0.75f * land;
        }
    };

    // SOBRESALTO (monstruo de repente): respingo atrás con un mini salto, las manos delante para protegerse, y mira al monstruo
    static final Reaction STARTLE = new Reaction() {
        public float seconds() {
            return 1.4f;
        }

        public float hands(float t) {
            return Pose.window(t, 0.0f, 0.18f, 0.7f, 1.35f);
        }

        public Vector3f eyes(float t) {
            return new Vector3f(-4.2f, 3.4f, -11.0f);
        }

        public void move(float t, GestureLayer.Move m) {
            float jolt = Pose.window(t, 0.0f, 0.16f, 0.4f, 1.35f);
            float look = Pose.window(t, 0.0f, 0.38f, 0.8f, 1.4f);
            fists(m, hands(t), 3.6f, 0.8f, -7.6f, 0.9f, 1.0f, 0.2f);
            m.raise = 0.3f * jolt;
            m.shrug = 0.8f * jolt;
            m.torso[0] = -0.17f * jolt;
            m.torso[1] = 0.2f * m.look * look;
            m.head[0] = -0.1f * jolt;
            m.head[1] = 0.65f * m.look * look;
            m.crouch = 0.4f * jolt;
            m.backStep = 4.0f * Pose.window(t, 0.0f, 0.2f, 0.7f, 1.35f);
            m.lift = 0.08f * Mth.sin(Mth.clamp(t / 0.25f, 0.0f, 1.0f) * Mth.PI);
        }
    };

    // (para las pruebas: que el siguiente monstruo vuelva a sorprender)
    static void devForget() {
        SEEN.clear();
        startleCooldownUntil = 0L;
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // EN PRIMERA PERSONA: los dos puños suben delante de la vista. Solo con las manos vacías (con algo en la mano se queda donde está: quitarlo de la
    // mano de Minecraft para enseñar el brazo daría un salto)
    // ------------------------------------------------------------------------------------------------------------------------------
    private static final class Eyes implements IAnimation {
        private static final FirstPersonConfiguration BOTH_HANDS = new FirstPersonConfiguration(true, true, true, true);
        private static final float EYE_Y = -3.64f;
        private final AbstractClientPlayer player;
        private final BowAim.Arm[] arms = new BowAim.Arm[2];
        private final Vector3f[] shoulders = new Vector3f[2];
        private float w;

        Eyes(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public boolean isActive() {
            Minecraft mc = Minecraft.getInstance();
            return player == mc.player && mc.options.getCameraType().isFirstPerson() && !player.isScoping() && player.getMainHandItem().isEmpty()
                    && player.getOffhandItem().isEmpty() && !player.swinging && isReacting(player);
        }

        @Override
        public @NotNull FirstPersonMode getFirstPersonMode(float tickDelta) {
            return FirstPersonMode.THIRD_PERSON_MODEL;
        }

        @Override
        public @NotNull FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
            return BOTH_HANDS;
        }

        @Override
        public void setupAnim(float tickDelta) {
            GestureLayer l = layer(player);
            w = 0.0f;
            // (Player Animator prepara también las capas apagadas)
            if (l == null || !(l.current() instanceof Reaction reaction)) {
                return;
            }
            float t = l.seconds(tickDelta);
            w = l.shown(tickDelta) * reaction.hands(t);
            Quaternionf look = BowAim.look(0.0f, Mth.clamp(Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD, -1.5f, 1.5f));
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? -1.0f : 1.0f;
                Vector3f fist = reaction.eyes(t);
                fist.x *= -side;
                shoulders[i] = look.transform(new Vector3f(side * 6.0f, 9.5f, -2.0f)).add(0.0f, EYE_Y, 0.0f);
                look.transform(fist).add(0.0f, EYE_Y, 0.0f);
                arms[i] = BowAim.reach(side, shoulders[i], fist, new Vector3f(side * 0.7f, 1.0f, 0.3f), 12.0f);
            }
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            int i = "rightArm".equals(modelName) ? 0 : "leftArm".equals(modelName) ? 1 : -1;
            if (i < 0 || w <= 0.0f || !FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            BowAim.Arm arm = arms[i];
            return switch (type) {
                case POSITION -> new Vec3f(Mth.lerp(w, value0.getX(), shoulders[i].x + arm.shift.x), Mth.lerp(w, value0.getY(), shoulders[i].y + arm.shift.y),
                        Mth.lerp(w, value0.getZ(), shoulders[i].z + arm.shift.z));
                case ROTATION -> {
                    Vector3f a = BowAim.angles(BowAim.fromAngles(value0.getX(), value0.getY(), value0.getZ()).slerp(arm.turn, w));
                    yield new Vec3f(a.x, a.y, a.z);
                }
                case BEND -> new Vec3f(Mth.lerp(w, value0.getX(), 0.0f), Mth.lerp(w, value0.getY(), arm.bend), value0.getZ());
                default -> new Vec3f(Mth.lerp(w, value0.getX(), 1.0f), Mth.lerp(w, value0.getY(), 1.0f), Mth.lerp(w, value0.getZ(), 1.0f));
            };
        }
    }
}
