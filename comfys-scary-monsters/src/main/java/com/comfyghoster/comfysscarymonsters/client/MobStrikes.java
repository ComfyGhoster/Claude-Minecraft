package com.comfyghoster.comfysscarymonsters.client;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.fml.ModList;

// Los ATAQUES CORRIENTES de un zombi o un esqueleto (los que no son un duelo de Comfy's Combat, que manda sus propias animaciones), con los
// golpes del jugador. El servidor solo avisa de que "mueve el brazo" (swing); aquí se pone el golpe que toca según lo que lleve en la mano.
// EL GOLPE COINCIDE CON EL DAÑO: ese aviso sale unos ticks antes (LEAD) y la animación se ajusta para que su impacto caiga justo ahí. Si el
// aviso y el daño llegan a la vez (sin Combat), la animación empieza ya casi en el impacto.
// Los golpes son los de Comfy's Combat (por reflexión); sin él, dos golpes sencillos de aquí. No cambia nada del ataque, solo cómo se ve
final class MobStrikes {
    // Ticks entre que el mob mueve el brazo y el daño: con Combat, 3 (MeleeAttackGoalMixin); el puñetazo del esqueleto, 4 (SkeletonCombatGoal)
    private static final int LEAD_COMBAT = 3;
    private static final int LEAD_SKELETON_PUNCH = 4;
    // El daño vuelve a mover el brazo: dentro de este rato es el mismo golpe
    private static final int SAME_STRIKE = 10;
    // Cuánto del estirado de dibujos animados del brazo se queda en un mob (como en MobAnimator de Combat: de frente parecían enormes)
    private static final float STRETCH = 0.2F;
    private static final int FADE_OUT = 4;
    // Lo que se ve el golpe, como poco, después del impacto
    private static final int FOLLOW = 5;

    private static final Map<String, KeyframeAnimation> CACHE = new HashMap<>();
    private static boolean resolved;
    private static Class<?> strikeType;
    private static Method weaponStrike;
    private static Method fistStrike;
    private static Method impactTick;
    private static Method frozen;

    private final Mob mob;
    private final ModifierLayer<IAnimation> layer;
    private boolean lastStart;
    private int age = 1000;
    private int length;
    private int combo;

    MobStrikes(Mob mob) {
        this.mob = mob;
        // (cada uno empieza por un golpe distinto)
        combo = mob.getId();
        layer = new ModifierLayer<>(null, new SpeedModifier(1.0F) {
            // La pausa de impacto de Comfy's Combat congela también al que golpea
            @Override
            protected void step(float delta) {
                speed = isFrozen(mob.getId()) ? 0.0F : 1.0F;
                super.step(delta);
            }
        });
    }

    IAnimation layer() {
        return layer;
    }

    boolean isActive() {
        return layer.isActive();
    }

    void tick(boolean allowed) {
        age++;
        boolean start = mob.swinging && mob.swingTime <= 0;
        boolean fresh = start && !lastStart;
        lastStart = start;
        if (!allowed) {
            if (layer.getAnimation() != null) {
                layer.setAnimation(null);
            }
            return;
        }
        if (fresh && age > SAME_STRIKE) {
            strike();
        } else if (age == length && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT, Ease.INOUTSINE), null);
        }
    }

    private void strike() {
        ItemStack held = mob.getItemInHand(mob.swingingArm == null ? InteractionHand.MAIN_HAND : mob.swingingArm);
        String[] names = strikesFor(held);
        String name = names[Math.floorMod(combo++, names.length)];
        boolean left = mob.getMainArm() == HumanoidArm.LEFT;
        int lead = mob instanceof AbstractSkeleton && names == FISTS ? LEAD_SKELETON_PUNCH
                : ModList.get().isLoaded("comfyscombat") ? LEAD_COMBAT : 1;
        // Andando, las piernas siguen con el paso; parado, el golpe usa todo el cuerpo (como en el jugador)
        double dx = mob.getX() - mob.xo;
        double dz = mob.getZ() - mob.zo;
        boolean legs = dx * dx + dz * dz < 0.03 * 0.03;
        KeyframeAnimation animation = CACHE.computeIfAbsent(name + left + lead + legs, key -> build(name, left, lead, legs));
        age = 0;
        length = animation.endTick;
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(Math.min(2, lead), Ease.OUTQUAD), new KeyframeAnimationPlayer(animation));
    }

    // ---- Qué golpe

    private static final String[] FISTS = { "CROSS", "HOOK", "JAB", "RIGHT_HOOK" };
    private static final String[] SWORD = { "SLASH_R", "SLASH_L", "OVERHEAD" };
    private static final String[] AXE = { "AXE_SWING_R", "AXE_SWING_L", "AXE_CHOP" };
    private static final String[] PICK = { "PICK_PECK", "PICK_PECK_BACK", "PICK_OVERHEAD" };
    private static final String[] SHOVEL = { "SHOVEL_SLAP", "SHOVEL_THRUST" };
    private static final String[] HOE = { "HOE_REAP", "HOE_REAP_BACK" };
    private static final String[] MACE = { "MACE_SWING_R", "MACE_SWING_L", "MACE_OVERHEAD" };
    private static final String[] TRIDENT = { "THRUST", "LUNGE_STAB" };

    private static String[] strikesFor(ItemStack held) {
        return switch (held.getItem()) {
            case SwordItem sword -> SWORD;
            case AxeItem axe -> AXE;
            case PickaxeItem pick -> PICK;
            case ShovelItem shovel -> SHOVEL;
            case HoeItem hoe -> HOE;
            case MaceItem mace -> MACE;
            case TridentItem trident -> TRIDENT;
            default -> FISTS;
        };
    }

    // ---- La animación

    private static KeyframeAnimation build(String name, boolean left, int lead, boolean legs) {
        resolve();
        if (strikeType != null) {
            try {
                @SuppressWarnings({ "unchecked", "rawtypes" })
                Object strike = Enum.valueOf((Class) strikeType, name);
                boolean fists = java.util.Arrays.asList(FISTS).contains(name);
                KeyframeAnimation real = (KeyframeAnimation) (fists ? fistStrike.invoke(null, strike) : weaponStrike.invoke(null, strike, left));
                if (real != null) {
                    return retimed(real, (Integer) impactTick.invoke(strike, 0), lead, legs);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysScaryMonsters.LOGGER.warn("Could not get the Comfy's Combat strike {} for zombies and skeletons", name, e);
            }
        }
        return retimed(simple(name, left), 3, lead, legs);
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        String root = "com.comfyghoster.comfyscombat.";
        try {
            Class<?> type = Class.forName(root + "Strike");
            weaponStrike = Class.forName(root + "client.WeaponAnimations").getMethod("of", type, boolean.class);
            fistStrike = Class.forName(root + "client.FistAnimations").getMethod("strike", type);
            impactTick = type.getMethod("impactTick", int.class);
            for (Method method : new Method[] { weaponStrike, fistStrike, impactTick }) {
                method.setAccessible(true);
            }
            strikeType = type;
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysScaryMonsters.LOGGER.warn("Comfy's Combat has changed: zombies and skeletons use simple strikes", e);
        }
        try {
            frozen = Class.forName(root + "client.HitStop").getMethod("isFrozen", int.class);
            frozen.setAccessible(true);
        } catch (ReflectiveOperationException | LinkageError e) {
            frozen = null;
        }
    }

    private static boolean isFrozen(int id) {
        if (frozen == null) {
            return false;
        }
        try {
            return (Boolean) frozen.invoke(null, id);
        } catch (ReflectiveOperationException | RuntimeException e) {
            frozen = null;
            return false;
        }
    }

    // La misma animación con el impacto en el tick "lead": lo de antes se acelera (o se frena) y lo de después va a su ritmo de siempre
    private static KeyframeAnimation retimed(KeyframeAnimation animation, int impact, int lead, boolean legs) {
        KeyframeAnimation.AnimationBuilder b = animation.mutableCopy();
        int from = Math.max(1, impact);
        for (StateCollection part : new StateCollection[] { b.head, b.body, b.torso, b.rightArm, b.leftArm, b.rightLeg, b.leftLeg, b.rightItem, b.leftItem }) {
            for (StateCollection.State state : new StateCollection.State[] { part.x, part.y, part.z, part.pitch, part.yaw, part.roll, part.bend,
                    part.bendDirection, part.scaleX, part.scaleY, part.scaleZ }) {
                if (state == null || !state.isEnabled()) {
                    continue;
                }
                boolean scale = state == part.scaleX || state == part.scaleY || state == part.scaleZ;
                List<KeyframeAnimation.KeyFrame> frames = state.getKeyFrames();
                List<KeyframeAnimation.KeyFrame> moved = new ArrayList<>();
                for (KeyframeAnimation.KeyFrame frame : frames) {
                    int tick = shift(frame.tick, from, lead);
                    // (dos fotogramas que caen en el mismo tick: manda el último, salvo que el que había sea el del impacto)
                    if (!moved.isEmpty() && moved.getLast().tick == tick) {
                        moved.removeLast();
                    }
                    moved.add(new KeyframeAnimation.KeyFrame(tick, scale ? 1.0F + (frame.value - 1.0F) * STRETCH : frame.value, frame.ease, frame.easingArg));
                }
                frames.clear();
                frames.addAll(moved);
            }
        }
        if (!legs) {
            b.rightLeg.setEnabled(false);
            b.leftLeg.setEnabled(false);
        }
        // (el final del golpe se aguanta un momento, como en el jugador: los puñetazos rápidos se borraban nada más dar)
        b.endTick = Math.max(shift(animation.endTick, from, lead), lead + FOLLOW);
        b.stopTick = b.endTick + FADE_OUT + 1;
        return b.build();
    }

    private static int shift(int tick, int impact, int lead) {
        return tick <= impact ? Math.round(tick * lead / (float) impact) : tick - impact + lead;
    }

    // ---- Sin Comfy's Combat: un puñetazo o un golpe de arriba abajo, sencillos pero con todo el cuerpo (impacto en el tick 3)
    private static KeyframeAnimation simple(String name, boolean leftHanded) {
        KeyframeAnimation.AnimationBuilder b = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        boolean fists = java.util.Arrays.asList(FISTS).contains(name);
        boolean left = fists ? name.equals("HOOK") || name.equals("JAB") : leftHanded;
        StateCollection arm = left ? b.leftArm : b.rightArm;
        StateCollection other = left ? b.rightArm : b.leftArm;
        StateCollection front = left ? b.rightLeg : b.leftLeg;
        StateCollection back = left ? b.leftLeg : b.rightLeg;
        float side = left ? -1.0F : 1.0F;
        b.endTick = 11;
        if (fists) {
            keys(arm.pitch, -35.0F, -40.0F, -92.0F, -80.0F, -20.0F);
            keys(arm.yaw, 0.0F, 30.0F * side, -12.0F * side, -8.0F * side, 0.0F);
            keys(arm.bend, -60.0F, -115.0F, -6.0F, -30.0F, -20.0F);
        } else {
            keys(arm.pitch, -60.0F, -165.0F, -55.0F, -35.0F, -20.0F);
            keys(arm.yaw, 0.0F, 12.0F * side, -18.0F * side, -14.0F * side, 0.0F);
            keys(arm.bend, -20.0F, -75.0F, -8.0F, -15.0F, -20.0F);
        }
        keys(other.pitch, -20.0F, -55.0F, -30.0F, -30.0F, -10.0F);
        keys(other.bend, -30.0F, -80.0F, -95.0F, -70.0F, -20.0F);
        keys(b.torso.yaw, 0.0F, 22.0F * side, -26.0F * side, -16.0F * side, 0.0F);
        keys(b.body.pitch, 0.0F, 4.0F, -12.0F, -8.0F, 0.0F);
        keys(front.pitch, 0.0F, -12.0F, -28.0F, -18.0F, 0.0F);
        keys(front.bend, 5.0F, 18.0F, 30.0F, 20.0F, 5.0F);
        keys(back.pitch, 0.0F, 8.0F, 24.0F, 16.0F, 0.0F);
        keys(back.bend, 5.0F, 12.0F, 14.0F, 12.0F, 5.0F);
        return b.build();
    }

    // Preparación (tick 1), impacto (3), sigue de largo (6) y vuelta (11), en grados
    private static void keys(StateCollection.State state, float start, float windup, float hit, float follow, float end) {
        state.setEnabled(true);
        state.addKeyFrame(0, start * Mth.DEG_TO_RAD, Ease.OUTQUAD);
        state.addKeyFrame(1, windup * Mth.DEG_TO_RAD, Ease.INQUAD);
        state.addKeyFrame(3, hit * Mth.DEG_TO_RAD, Ease.OUTQUAD);
        state.addKeyFrame(6, follow * Mth.DEG_TO_RAD, Ease.INOUTSINE);
        state.addKeyFrame(11, end * Mth.DEG_TO_RAD, Ease.LINEAR);
    }
}
