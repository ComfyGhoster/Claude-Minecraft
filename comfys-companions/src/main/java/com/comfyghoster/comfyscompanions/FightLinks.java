package com.comfyghoster.comfyscompanions;

import java.lang.reflect.Method;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

// El puente con Comfy's Combat (MobCombat) y Comfy's Movements (MobMoves) para que Asha pelee y se mueva como el jugador. Por reflexión:
// no son dependencias, y si falta alguno (o una versión vieja sin estas funciones) Asha pega y se mueve como siempre. Solo en el servidor
final class FightLinks {
    private static boolean combatResolved;
    private static boolean movesResolved;
    private static Method kindOf;
    private static Method pickCombo;
    private static Method comboLength;
    private static Method strikeOf;
    private static Method strikeByName;
    private static Method length;
    private static Method chainTick;
    private static Method impactCount;
    private static Method impactTick;
    private static Method isWide;
    private static Method reach;
    private static Method damageScale;
    private static Method play;
    private static Method guard;
    private static Method stop;
    private static Method hit;
    private static Method whiff;
    private static Method perform;
    private static Method stopMove;

    private FightLinks() {
    }

    // ¿Pelea como el jugador? (Comfy's Combat con MobCombat, y la opción encendida)
    static boolean combat() {
        resolveCombat();
        return hit != null && Config.ASHA_FIGHTS_LIKE_YOU.get();
    }

    // ¿Se mueve como el jugador? (Comfy's Movements con MobMoves, y la opción encendida)
    static boolean moves() {
        resolveMoves();
        return perform != null && Config.ASHA_MOVES_LIKE_YOU.get();
    }

    private static void resolveCombat() {
        if (combatResolved) {
            return;
        }
        combatResolved = true;
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfyscombat.MobCombat");
            kindOf = type.getMethod("kindOf", ItemStack.class);
            pickCombo = type.getMethod("pickCombo", boolean.class, boolean.class, int.class, RandomSource.class);
            comboLength = type.getMethod("comboLength", int.class);
            strikeOf = type.getMethod("strikeOf", int.class, int.class);
            strikeByName = type.getMethod("strikeByName", String.class);
            length = type.getMethod("length", int.class);
            chainTick = type.getMethod("chainTick", int.class);
            impactCount = type.getMethod("impactCount", int.class);
            impactTick = type.getMethod("impactTick", int.class, int.class);
            isWide = type.getMethod("isWide", int.class);
            reach = type.getMethod("reach", int.class);
            damageScale = type.getMethod("damageScale", int.class);
            play = type.getMethod("play", Mob.class, int.class, int.class, int.class);
            guard = type.getMethod("guard", Mob.class, int.class);
            stop = type.getMethod("stop", Mob.class);
            whiff = type.getMethod("whiff", Mob.class);
            hit = type.getMethod("hit", Mob.class, LivingEntity.class, int.class, int.class, float.class);
            ComfysCompanions.LOGGER.info("Comfy's Combat found: Asha fights like the player");
        } catch (ReflectiveOperationException | LinkageError e) {
            hit = null;
            ComfysCompanions.LOGGER.warn("Comfy's Combat is installed but Asha cannot use its strikes (old version?)", e);
        }
    }

    private static void resolveMoves() {
        if (movesResolved) {
            return;
        }
        movesResolved = true;
        if (!ModList.get().isLoaded("comfysmovements")) {
            return;
        }
        try {
            Class<?> type = Class.forName("com.comfyghoster.comfysmovements.MobMoves");
            perform = type.getMethod("perform", Mob.class, String.class);
            stopMove = type.getMethod("stop", Mob.class);
            ComfysCompanions.LOGGER.info("Comfy's Movements found: Asha moves like the player");
        } catch (ReflectiveOperationException | LinkageError e) {
            perform = null;
            ComfysCompanions.LOGGER.warn("Comfy's Movements is installed but Asha cannot use its moves (old version?)", e);
        }
    }

    // Llama a una función de Combat; si falla, se deja de usar Combat (Asha vuelve a pegar como siempre) y se devuelve null
    private static Object combatCall(Method method, Object... args) {
        if (method == null || hit == null) {
            return null;
        }
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            hit = null;
            ComfysCompanions.LOGGER.warn("Calling Comfy's Combat failed; Asha goes back to her simple swing", e);
            return null;
        }
    }

    private static int intCall(Method method, int fallback, Object... args) {
        Object result = combatCall(method, args);
        return result instanceof Integer value ? value : fallback;
    }

    static int kindOf(ItemStack stack) {
        return intCall(kindOf, 0, stack);
    }

    static int pickCombo(boolean sword, boolean agile, int avoid, RandomSource random) {
        return intCall(pickCombo, -1, sword, agile, avoid, random);
    }

    static int comboLength(int combo) {
        return intCall(comboLength, 0, combo);
    }

    static int strikeOf(int combo, int step) {
        return intCall(strikeOf, -1, combo, step);
    }

    static int strikeByName(String name) {
        return intCall(strikeByName, -1, name);
    }

    static int length(int strike) {
        return intCall(length, 10, strike);
    }

    static int chainTick(int strike) {
        return intCall(chainTick, 6, strike);
    }

    static int impactCount(int strike) {
        return intCall(impactCount, 0, strike);
    }

    static int impactTick(int strike, int index) {
        return intCall(impactTick, 0, strike, index);
    }

    static boolean isWide(int strike) {
        return combatCall(isWide, strike) instanceof Boolean value && value;
    }

    static double reach(int strike) {
        return combatCall(reach, strike) instanceof Double value ? value : 2.5;
    }

    static float damageScale(int strike) {
        return combatCall(damageScale, strike) instanceof Float value ? value : 1.0f;
    }

    static void play(Mob mob, int strike, int combo, int step) {
        combatCall(play, mob, strike, combo, step);
    }

    static void guard(Mob mob, int ticks) {
        combatCall(guard, mob, ticks);
    }

    static void stop(Mob mob) {
        combatCall(stop, mob);
    }

    static void whiff(Mob mob) {
        combatCall(whiff, mob);
    }

    // -1 si no le hizo daño; si no, los ticks de la pausa de impacto
    static int hit(Mob attacker, LivingEntity target, int strike, int index, float damage) {
        return intCall(hit, -1, attacker, target, strike, index, damage);
    }

    // Una animación de movimiento de Comfy's Movements (por su nombre en Move: DASH_FORWARD, DODGE_LEFT, JUMP_RUN...)
    static void move(Mob mob, String name) {
        if (perform == null) {
            return;
        }
        try {
            perform.invoke(null, mob, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            perform = null;
            ComfysCompanions.LOGGER.warn("Calling Comfy's Movements failed; Asha stops using its moves", e);
        }
    }

    static void stopMove(Mob mob) {
        if (perform == null || stopMove == null) {
            return;
        }
        try {
            stopMove.invoke(null, mob);
        } catch (ReflectiveOperationException | RuntimeException e) {
            stopMove = null;
        }
    }
}
