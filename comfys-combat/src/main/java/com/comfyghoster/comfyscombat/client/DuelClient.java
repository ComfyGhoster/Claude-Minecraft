package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.DuelFxPayload;
import com.comfyghoster.comfyscombat.Strike;

import com.comfyghoster.comfyscombat.ComfysCombat;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// El duelo con los mobs, en pantalla: las posturas y golpes de los zombis (el servidor dice qué hacen y durante cuánto; aquí se les mueven los
// brazos, las piernas y el cuerpo en AbstractZombieModelMixin) y la sacudida de cámara de los choques y las paradas
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class DuelClient {
    private record Pose(int kind, long start, int ticks) {
    }

    private static final Map<Integer, Pose> POSES = new HashMap<>();
    // Mobs con una animación larga (la guardia, el aturdimiento) y cuándo se les quita
    private static final Map<Integer, Long> STOP_AT = new HashMap<>();
    private static final Map<String, KeyframeAnimation> MOVES = new HashMap<>();

    private DuelClient() {
    }

    public static void onFx(DuelFxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        switch (payload.fx()) {
            case DuelFxPayload.POSE -> {
                // (opción mobDuelPoses apagada: los zombis duelistas se ven con su aspecto normal o el de otro mod)
                if (!com.comfyghoster.comfyscombat.Config.MOB_DUEL_POSES.get()) {
                    return;
                }
                // Con Mob Player Animator, el mob hace la MISMA animación que el jugador; si no está, la postura sencilla de aquí
                if (mc.level.getEntity(payload.entityId()) instanceof Mob mob && MobAnimator.available() && playReal(mob, payload.kind(), payload.strength() <= 0 ? 1.0f : payload.strength() / 100.0f)) {
                    POSES.remove(payload.entityId());
                    if (payload.kind() == DuelFxPayload.GUARD || payload.kind() == DuelFxPayload.STAGGER) {
                        STOP_AT.put(payload.entityId(), mc.level.getGameTime() + payload.ticks());
                    } else {
                        STOP_AT.remove(payload.entityId());
                    }
                } else {
                    POSES.put(payload.entityId(), new Pose(payload.kind(), mc.level.getGameTime(), Math.max(1, payload.ticks())));
                }
            }
            case DuelFxPayload.MOB_STRIKE -> {
                if (mc.level.getEntity(payload.entityId()) instanceof Mob mob) {
                    mobStrike(mob, payload.kind(), payload.ticks(), payload.strength());
                }
            }
            case DuelFxPayload.MOB_POSE -> {
                if (mc.level.getEntity(payload.entityId()) instanceof Mob mob && payload.kind() == DuelFxPayload.GUARD) {
                    boolean sword = com.comfyghoster.comfyscombat.Fists.kindOf(mob.getMainHandItem()) == Strike.Kind.SWORD;
                    if (MobAnimator.play(mob, sword ? FistAnimations.swordGuard() : FistAnimations.guard(), 3)) {
                        STOP_AT.put(payload.entityId(), mc.level.getGameTime() + payload.ticks());
                    }
                }
            }
            case DuelFxPayload.MOB_STOP -> {
                STOP_AT.remove(payload.entityId());
                if (mc.level.getEntity(payload.entityId()) instanceof Mob mob) {
                    MobAnimator.stop(mob, 3);
                }
            }
            case DuelFxPayload.CLASH -> {
                // Choque: sacudida, impact frame y los dos salen deslizándose hacia atrás sobre las suelas, con polvo (ClashSkid).
                // strength 4 = el zombi pega mucho más fuerte: sales más lejos
                CameraShake.kick(payload.strength());
                HitImpactFrame.trigger(3);
                net.minecraft.world.entity.Entity rival = mc.level.getEntity(payload.entityId());
                if (mc.player != null && rival != null) {
                    ClashSkid.start(mc.player, rival, payload.strength() >= 4 ? 1.3f : payload.strength() <= 2 ? 0.55f : 1.0f);
                }
            }
            case DuelFxPayload.THROWN -> {
                // Perdiste el forcejeo: te tiran hacia delante y vas tropezando
                CameraShake.kick(3);
                HitImpactFrame.trigger(2);
                if (mc.player != null) {
                    FistAnimator.playCustom(mc.player, stumble(), 1);
                }
            }
            case DuelFxPayload.PARRY -> CameraShake.kick(payload.strength());
            case DuelFxPayload.PUSH -> {
                if (mc.player != null) {
                    FistAnimator.playStrike(mc.player, Strike.DOUBLE_PALM);
                    CameraShake.kick(2);
                }
            }
            default -> {
            }
        }
    }

    private static KeyframeAnimation recoilAnim;
    private static KeyframeAnimation stumbleAnim;

    // Retroceso del choque: el cuerpo se echa atrás, los brazos salen despedidos hacia fuera y se recupera
    static KeyframeAnimation recoil() {
        if (recoilAnim == null) {
            recoilAnim = SpinAnimations.build("clash_recoil", 10, false, a -> {
                SpinAnimations.key(a.body.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.body.pitch, 2, 14, Ease.OUTCUBIC);
                SpinAnimations.key(a.body.pitch, 10, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.rightArm.pitch, 0, -60, Ease.LINEAR);
                SpinAnimations.key(a.rightArm.pitch, 2, -10, Ease.OUTCUBIC);
                SpinAnimations.key(a.rightArm.pitch, 10, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.leftArm.pitch, 0, -40, Ease.LINEAR);
                SpinAnimations.key(a.leftArm.pitch, 2, 5, Ease.OUTCUBIC);
                SpinAnimations.key(a.leftArm.pitch, 10, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.rightArm.roll, 2, 35, Ease.OUTCUBIC);
                SpinAnimations.key(a.rightArm.roll, 10, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.leftArm.roll, 2, -35, Ease.OUTCUBIC);
                SpinAnimations.key(a.leftArm.roll, 10, 0, Ease.INOUTSINE);
            });
        }
        return recoilAnim;
    }

    // Tropiezo hacia delante: el cuerpo se va hacia delante, los brazos aletean para no caer, una pierna se adelanta y se recupera
    static KeyframeAnimation stumble() {
        if (stumbleAnim == null) {
            stumbleAnim = SpinAnimations.build("duel_stumble", 22, false, a -> {
                SpinAnimations.key(a.body.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.body.pitch, 4, 38, Ease.OUTCUBIC);
                SpinAnimations.key(a.body.pitch, 12, 26, Ease.INOUTSINE);
                SpinAnimations.key(a.body.pitch, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.rightArm.pitch, 4, -110, Ease.OUTCUBIC);
                SpinAnimations.key(a.rightArm.pitch, 9, -60, Ease.INOUTSINE);
                SpinAnimations.key(a.rightArm.pitch, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.leftArm.pitch, 4, -70, Ease.OUTCUBIC);
                SpinAnimations.key(a.leftArm.pitch, 9, -115, Ease.INOUTSINE);
                SpinAnimations.key(a.leftArm.pitch, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.rightArm.roll, 6, 30, Ease.OUTCUBIC);
                SpinAnimations.key(a.rightArm.roll, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.leftArm.roll, 6, -30, Ease.OUTCUBIC);
                SpinAnimations.key(a.leftArm.roll, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.rightLeg.pitch, 5, -45, Ease.OUTCUBIC);
                SpinAnimations.key(a.rightLeg.pitch, 22, 0, Ease.INOUTSINE);
                SpinAnimations.key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
                SpinAnimations.key(a.leftLeg.pitch, 5, 25, Ease.OUTCUBIC);
                SpinAnimations.key(a.leftLeg.pitch, 22, 0, Ease.INOUTSINE);
            });
        }
        return stumbleAnim;
    }

    // Un mob que pelea como el jugador (MobCombat): la MISMA animación del golpe (con el movimiento de cuerpo de su combo), su estela HD y,
    // los barridos de pierna, las hojas y marcas del suelo. Sin Mob Player Animator se ve solo la estela
    private static void mobStrike(Mob mob, int id, int combo, int step) {
        if (id < 0 || id >= Strike.values().length) {
            return;
        }
        Strike strike = Strike.values()[id];
        STOP_AT.remove(mob.getId());
        POSES.remove(mob.getId());
        if (MobAnimator.available()) {
            try {
                KeyframeAnimation animation = strike.kind == Strike.Kind.SWORD
                        ? WeaponAnimations.of(strike, mob.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, combo, step)
                        : FistAnimations.strike(strike, combo, step);
                // (los giros enteros entran al instante, como en el jugador)
                int fade = strike == Strike.BACKFLIP_KICK || strike == Strike.SPIN_SWEEP || strike == Strike.AIR_SPIN_KICK ? 0 : 2;
                MobAnimator.play(mob, animation, fade);
            } catch (RuntimeException e) {
                // (sin animación: el golpe sigue, con su estela)
            }
        }
        if (strike == Strike.DIVE_KICK && combo == Strike.DIAGONAL_STOMP_VARIANT) {
            SwingTrails.diveStomp(mob);
        } else {
            SwingTrails.strike(mob, strike);
        }
        if (strike.isLegSweep()) {
            LegTrail.start(mob, strike);
        }
    }

    // La animación del jugador para este golpe o postura (kind = número de Strike, o negativo: ver DuelFxPayload)
    private static boolean playReal(Mob mob, int kind, float speed) {
        KeyframeAnimation animation = null;
        int fade = 2;
        if (kind >= 0 && kind < Strike.values().length) {
            Strike strike = Strike.values()[kind];
            animation = strike.kind == Strike.Kind.SWORD ? WeaponAnimations.of(strike, false, -1, 0) : FistAnimations.strike(strike);
        } else if (kind == DuelFxPayload.GUARD) {
            animation = FistAnimations.guard();
            fade = 3;
        } else if (kind == DuelFxPayload.DODGE_LEFT) {
            animation = moveAnimation("DODGE_LEFT");
            fade = 0;
        } else if (kind == DuelFxPayload.DODGE_RIGHT) {
            animation = moveAnimation("DODGE_RIGHT");
            fade = 0;
        } else if (kind == DuelFxPayload.DODGE_BACK) {
            animation = moveAnimation("DODGE_BACK");
            fade = 0;
        } else if (kind == DuelFxPayload.STAGGER) {
            animation = moveAnimation("HARD_LANDING");
            fade = 2;
        }
        return animation != null && MobAnimator.play(mob, animation, fade, speed);
    }

    // Las animaciones de esquive del jugador (Comfy's Movements, por reflexión)
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static KeyframeAnimation moveAnimation(String name) {
        if (MOVES.containsKey(name)) {
            return MOVES.get(name);
        }
        KeyframeAnimation animation = null;
        // Sin Comfy's Movements no hay esas animaciones: el zombi esquiva igual, sin animación (y sin avisos en el registro)
        if (!net.neoforged.fml.ModList.get().isLoaded("comfysmovements")) {
            MOVES.put(name, null);
            return null;
        }
        try {
            Class<?> moveType = Class.forName("com.comfyghoster.comfysmovements.Move");
            Object move = Enum.valueOf((Class) moveType, name);
            animation = (KeyframeAnimation) Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimations").getMethod("get", moveType).invoke(null, move);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Could not get the Comfy's Movements animation {} for the zombies", name);
        }
        MOVES.put(name, animation);
        return animation;
    }

    // (al salir del mundo o cambiar de dimensión: ClientReset)
    static void reset() {
        POSES.clear();
        STOP_AT.clear();
    }

    // Cada tick: se quita a los mobs la animación larga (guardia, aturdimiento) cuando toca
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        long now = mc.level.getGameTime();
        // (las posturas se quitan al dibujarlas; las de los mobs que nadie mira, aquí)
        if (!POSES.isEmpty()) {
            POSES.values().removeIf(pose -> now - pose.start > pose.ticks);
        }
        if (STOP_AT.isEmpty()) {
            return;
        }
        STOP_AT.entrySet().removeIf(entry -> {
            if (now < entry.getValue()) {
                return false;
            }
            if (mc.level.getEntity(entry.getKey()) instanceof Mob mob) {
                MobAnimator.stop(mob, 4);
            }
            return true;
        });
    }

    // Pone al modelo la pose que lleve ese mob (si lleva alguna) por encima de la de siempre
    // ¿Lleva ahora ese mob una de estas posturas sencillas? (lo pregunta Comfy's Scary Monsters por reflexión: su caminar de muerto viviente
    // mueve los brazos después y las tapaba, y el golpe llegaba sin verse)
    public static boolean isPosing(int entityId) {
        Pose pose = POSES.get(entityId);
        Minecraft mc = Minecraft.getInstance();
        return pose != null && mc.level != null && mc.level.getGameTime() - pose.start < pose.ticks;
    }

    public static void apply(HumanoidModel<?> model, int entityId) {
        Pose pose = POSES.get(entityId);
        Minecraft mc = Minecraft.getInstance();
        if (pose == null || mc.level == null) {
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float age = mc.level.getGameTime() - pose.start + partial;
        if (age >= pose.ticks) {
            POSES.remove(entityId);
            return;
        }
        float t = age / pose.ticks;
        int kind = pose.kind;
        if (kind == DuelFxPayload.GUARD) {
            model.rightArm.xRot = -1.65f;
            model.rightArm.yRot = -0.55f;
            model.leftArm.xRot = -1.65f;
            model.leftArm.yRot = 0.55f;
            model.body.xRot = 0.12f;
            return;
        }
        if (kind == DuelFxPayload.DODGE_LEFT || kind == DuelFxPayload.DODGE_RIGHT || kind == DuelFxPayload.DODGE_BACK) {
            float lean = Mth.sin(t * Mth.PI);
            float side = kind == DuelFxPayload.DODGE_LEFT ? 1.0f : kind == DuelFxPayload.DODGE_RIGHT ? -1.0f : 0.0f;
            model.body.zRot = 0.5f * lean * side;
            model.body.xRot = kind == DuelFxPayload.DODGE_BACK ? -0.4f * lean : 0.15f * lean;
            model.rightArm.zRot = 0.9f * lean;
            model.leftArm.zRot = -0.9f * lean;
            model.rightArm.xRot = -0.3f;
            model.leftArm.xRot = -0.3f;
            model.rightLeg.xRot = -0.55f * lean;
            return;
        }
        if (kind == DuelFxPayload.STAGGER) {
            float sway = Mth.sin(age * 0.9f) * 0.08f;
            model.body.xRot = 0.45f;
            model.head.xRot += 0.35f;
            model.rightArm.xRot = 0.4f + sway;
            model.leftArm.xRot = 0.4f - sway;
            model.rightArm.yRot = 0.0f;
            model.leftArm.yRot = 0.0f;
            return;
        }
        if (kind < 0 || kind >= Strike.values().length) {
            return;
        }
        Strike strike = Strike.values()[kind];
        // 0 = empieza a cargar, 1 = el momento del impacto, y de ahí vuelve a su sitio
        float impact = Math.max(0.15f, (float) strike.impactTick(0) / Math.max(1, strike.length));
        float u = t < impact ? t / impact : 1.0f - (t - impact) / (1.0f - impact) * 0.85f;
        u = Mth.clamp(u, 0.0f, 1.0f);
        boolean right = strike.ordinal() % 2 == 0;
        net.minecraft.client.model.geom.ModelPart arm = right ? model.rightArm : model.leftArm;
        net.minecraft.client.model.geom.ModelPart other = right ? model.leftArm : model.rightArm;
        float side = right ? 1.0f : -1.0f;
        switch (strike) {
            case HOOK, RIGHT_HOOK, ELBOW -> {
                // Gancho: el brazo barre de fuera a dentro en horizontal
                arm.xRot = -1.55f;
                arm.yRot = side * Mth.lerp(u, -1.25f, 0.55f);
                model.body.yRot = side * Mth.lerp(u, -0.3f, 0.45f);
            }
            case UPPERCUT, RISING_KICK, SKY_UPPERCUT -> {
                arm.xRot = Mth.lerp(u, -0.4f, -2.8f);
                arm.yRot = 0.0f;
                model.body.xRot = Mth.lerp(u, 0.25f, -0.15f);
            }
            case SLASH_R, SLASH_L, OVERHEAD, X_SLASH, RISING_SLASH, SKY_SLASH, GROUND_SLASH, AIR_SLASH, DASH_SLASH, TWO_HAND_DIAGONAL, TWO_HAND_SWEEP,
                    TWO_HAND_CLEAVE, TWO_HAND_RISING, QUICK_CUT_IN, QUICK_CUT_OUT, QUICK_RISE, RUNNING_CUT -> {
                // Tajo: el brazo sube a la espalda y baja de golpe
                arm.xRot = Mth.lerp(u, -2.9f, -0.5f);
                arm.yRot = side * Mth.lerp(u, 0.35f, -0.35f);
                model.body.xRot = Mth.lerp(u, -0.2f, 0.3f);
            }
            case THRUST, LUNGE_STAB, FLURRY -> {
                arm.xRot = Mth.lerp(u, -1.0f, -1.6f);
                arm.yRot = side * Mth.lerp(u, 0.5f, -0.1f);
                model.body.yRot = side * Mth.lerp(u, -0.35f, 0.3f);
            }
            case FRONT_KICK, ROUNDHOUSE, LOW_SWEEP, SPIN_SWEEP, BACKFLIP_KICK, AIR_SPIN_KICK, DROPKICK -> {
                model.rightLeg.xRot = Mth.lerp(u, 0.0f, -1.6f);
                model.body.xRot = Mth.lerp(u, 0.0f, -0.22f);
                model.rightArm.xRot = -0.6f;
                model.leftArm.xRot = -0.9f;
            }
            default -> {
                // Jab, directo, palma...: el brazo se echa atrás y sale recto
                arm.xRot = Mth.lerp(u, -0.95f, -1.7f);
                arm.yRot = side * Mth.lerp(u, 0.45f, -0.05f);
                model.body.yRot = side * Mth.lerp(u, -0.3f, 0.3f);
                other.xRot = -1.2f;
            }
        }
    }
}
