package com.comfyghoster.comfysanimations.client;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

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
//  - EXPLOSIÓN cercana: si está quieto, ASOMBRO (se echa atrás con los brazos arriba mirando hacia ella); si va corriendo, un SALTITO de susto
//  - TRUENO cercano: se ENCOGE (hombros arriba, brazos al pecho, cabeza gacha)
//  - CAÍDA FUERTE: al aterrizar, amortigua con las rodillas y se SACUDE
//  - MONSTRUO que aparece de repente muy cerca: SOBRESALTO (respingo con los brazos delante)
// Capa de prioridad 300: por encima de las animaciones de espera (80) y por debajo de Combat/Movements
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class Reactions {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "reactions");
    private static final int LAYER_PRIORITY = 300;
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
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, PoseLayer::new);
    }

    private static PoseLayer layer(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof PoseLayer l ? l : null;
    }

    // ¿Está reaccionando ahora? (las animaciones de espera esperan a que acabe)
    public static boolean isReacting(AbstractClientPlayer player) {
        PoseLayer l = layer(player);
        return l != null && l.playing();
    }

    // Lanza una reacción en un jugador. "from" = de dónde viene (para girar la cabeza hacia allí), puede ser null
    private static void react(AbstractClientPlayer player, PoseLayer.Anim anim, Vec3 from) {
        PoseLayer l = layer(player);
        if (l == null || player.isSleeping() || player.isSwimming() || player.isFallFlying() || player.isSpectator() || !player.isAlive()) {
            return;
        }
        // Una reacción no pisa otra que acaba de empezar
        if (l.playing() && l.current() != anim) {
            return;
        }
        l.lookYaw = 0.0f;
        if (from != null) {
            Vec3 to = from.subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
            l.lookYaw = Mth.clamp(Mth.wrapDegrees(yaw - player.getYHeadRot()), -70.0f, 70.0f) * Mth.DEG_TO_RAD;
        }
        l.play(anim, RANDOM.nextBoolean() && from == null);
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
            PoseLayer l = layer(player);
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
    // LAS ANIMACIONES DE REACCIÓN (todo el cuerpo; mismas convenciones de ángulos que IdleAnimations)
    // ------------------------------------------------------------------------------------------------------------------------------

    // ASOMBRO: respingo hacia atrás, brazos arriba con las palmas hacia fuera, cabeza mirando a la explosión, una pierna atrás
    static final PoseLayer.Anim ASTONISH = new PoseLayer.Anim() {
        public int duration() {
            return 55;
        }

        public int fadeIn() {
            return 3;
        }

        public int fadeOut() {
            return 22;
        }

        public void pose(float t, Pose p, PoseLayer l) {
            // Primero el sobresalto (más fuerte) y luego se queda mirando, algo más calmado
            float jolt = 1.0f - Pose.smooth((t - 4) / 14.0f) * 0.4f;
            float shake = Mth.sin(t * 2.1f) * 0.03f * (1.0f - Pose.smooth(t / 20.0f));
            Pose.set(p.rightArm, -2.0f * jolt + shake, -0.25f, 0.55f * jolt);
            Pose.set(p.leftArm, -1.8f * jolt - shake, 0.25f, -0.6f * jolt);
            p.rightElbow = 1.35f;
            p.leftElbow = 1.5f;
            Pose.add(p.body, 1, -0.22f * jolt, 0.35f * l.lookYaw, 0);
            Pose.add(p.head, 1, -0.25f * jolt, 0.75f * l.lookYaw, 0);
            // Retrocede: una pierna atrás, rodillas dobladas y el cuerpo bajado
            p.rightLeg[0] += 0.35f * jolt;
            p.leftLeg[0] -= 0.12f * jolt;
            p.rightKnee = 0.45f * jolt;
            p.leftKnee = 0.6f * jolt;
            p.bodyY -= 0.06f * jolt;
        }
    };

    // SALTITO DE SUSTO (corriendo): da un brinco (solo visual), encoge las piernas y abre los brazos
    static final PoseLayer.Anim HOP = new PoseLayer.Anim() {
        public int duration() {
            return 20;
        }

        public int fadeIn() {
            return 2;
        }

        public int fadeOut() {
            return 6;
        }

        public void pose(float t, Pose p, PoseLayer l) {
            float air = Mth.sin(Mth.clamp(t / 14.0f, 0.0f, 1.0f) * Mth.PI);
            Pose.set(p.rightArm, -0.9f * air - 0.2f, 0, 0.9f * air + 0.1f);
            Pose.set(p.leftArm, -0.7f * air - 0.2f, 0, -0.9f * air - 0.1f);
            p.rightElbow = 0.9f;
            p.leftElbow = 0.9f;
            Pose.set(p.rightLeg, -0.5f * air, 0.05f, 0.08f);
            Pose.set(p.leftLeg, 0.25f * air, -0.05f, -0.08f);
            p.rightKnee = 1.1f * air;
            p.leftKnee = 0.8f * air + 0.15f;
            Pose.add(p.body, 1, 0.1f * air, 0, 0);
            Pose.add(p.head, 1, -0.2f * air, 0, 0.1f * air);
            p.bodyY += 0.32f * air;
        }
    };

    // ENCOGERSE (trueno): hombros arriba, brazos pegados al pecho, cabeza gacha, rodillas dobladas, y un temblor
    static final PoseLayer.Anim CRINGE = new PoseLayer.Anim() {
        public int duration() {
            return 40;
        }

        public int fadeIn() {
            return 3;
        }

        public int fadeOut() {
            return 16;
        }

        public void pose(float t, Pose p, PoseLayer l) {
            float k = 1.0f - Pose.smooth((t - 8) / 30.0f) * 0.5f;
            float tremble = Mth.sin(t * 2.6f) * 0.03f * (1.0f - Pose.smooth(t / 25.0f));
            Pose.set(p.rightArm, -0.55f * k + tremble, -0.45f * k, -0.2f * k);
            Pose.set(p.leftArm, -0.55f * k - tremble, 0.45f * k, 0.2f * k);
            p.rightElbow = 1.9f * k;
            p.leftElbow = 1.9f * k;
            Pose.add(p.head, k, 0.45f, 0, tremble);
            Pose.add(p.body, k, 0.2f, 0, 0);
            p.rightKnee = 0.45f * k;
            p.leftKnee = 0.45f * k;
            p.rightLeg[0] -= 0.15f * k;
            p.leftLeg[0] -= 0.15f * k;
            p.bodyY -= 0.07f * k;
        }
    };

    // SACUDIRSE (caída fuerte): amortigua el golpe con las rodillas y, al incorporarse, se sacude el cuerpo y los brazos
    static final PoseLayer.Anim SHAKE = new PoseLayer.Anim() {
        public int duration() {
            return 45;
        }

        public int fadeIn() {
            return 2;
        }

        public int fadeOut() {
            return 12;
        }

        public void pose(float t, Pose p, PoseLayer l) {
            float land = 1.0f - Pose.smooth(t / 12.0f);
            float shake = Mth.sin(t * 1.7f) * Pose.window(t, 10, 15, 32, 40);
            p.rightKnee = 1.3f * land + 0.15f;
            p.leftKnee = 1.3f * land + 0.15f;
            p.rightLeg[0] -= 0.5f * land;
            p.leftLeg[0] -= 0.5f * land;
            p.bodyY -= 0.22f * land;
            Pose.add(p.body, 1, 0.45f * land, 0.12f * shake, 0.12f * shake);
            // Brazos: primero apoyados hacia delante (equilibrio), luego sueltos sacudiéndose
            Pose.set(p.rightArm, -0.8f * land + 0.15f * shake, 0, 0.35f * land + 0.25f + 0.2f * shake);
            Pose.set(p.leftArm, -0.8f * land - 0.15f * shake, 0, -0.35f * land - 0.25f + 0.2f * shake);
            p.rightElbow = 0.6f + 0.3f * Math.abs(shake);
            p.leftElbow = 0.6f + 0.3f * Math.abs(shake);
            Pose.add(p.head, 1, 0.25f * land, 0.35f * shake, -0.1f * shake);
        }
    };

    // SOBRESALTO (monstruo de repente): respingo atrás con un mini salto, brazos delante para protegerse, mira al monstruo
    static final PoseLayer.Anim STARTLE = new PoseLayer.Anim() {
        public int duration() {
            return 32;
        }

        public int fadeIn() {
            return 2;
        }

        public int fadeOut() {
            return 14;
        }

        public void pose(float t, Pose p, PoseLayer l) {
            float jolt = 1.0f - Pose.smooth((t - 3) / 18.0f) * 0.6f;
            float hop = Mth.sin(Mth.clamp(t / 7.0f, 0.0f, 1.0f) * Mth.PI);
            Pose.set(p.rightArm, -1.45f * jolt, -0.35f * jolt, -0.1f);
            Pose.set(p.leftArm, -1.3f * jolt, 0.35f * jolt, 0.1f);
            p.rightElbow = 1.8f * jolt;
            p.leftElbow = 1.7f * jolt;
            Pose.add(p.body, 1, -0.18f * jolt, 0.3f * l.lookYaw, 0);
            Pose.add(p.head, 1, -0.15f * jolt, 0.8f * l.lookYaw, 0);
            p.rightLeg[0] += 0.25f * jolt;
            p.rightKnee = 0.55f * jolt;
            p.leftKnee = 0.4f * jolt;
            p.bodyY += 0.08f * hop - 0.05f * jolt;
        }
    };
}
