package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerFists.*;
import static com.comfyghoster.comfyscombat.ServerStrikes.*;
import static com.comfyghoster.comfyscombat.ServerGuard.*;
import static com.comfyghoster.comfyscombat.ServerWaterLatch.*;
import static com.comfyghoster.comfyscombat.AirBounce.*;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Combos en el aire (parte de ServerFists): los enemigos lanzados por un golpe se pueden seguir golpeando en el aire
final class Juggle {
    private Juggle() {
    }

    // ---- Combos en el aire: los enemigos lanzados por un golpe (uppercut, patada alta, voltereta, tajo ascendente) cuentan como
    // "lanzados" unos segundos. Mientras estén en el aire, cada golpe que reciban los vuelve a subir un poco y los empuja mucho
    // menos, para poder seguirlos saltando y encadenar. Guarda por enemigo: {golpes dados en el aire, hasta cuándo, cuándo se lanzó}
    static final Map<LivingEntity, int[]> JUGGLED = new WeakHashMap<>();
    // Ticks tras el lanzamiento en los que aún figura en el suelo (el golpe tarda en despegarlo)
    static final int JUGGLE_LAUNCH_GRACE_TICKS = 3;

    // ¿Está lanzado y aún en el aire? (si ya tocó suelo o pasó el tiempo, deja de estarlo)
    static boolean isJuggled(LivingEntity target, int now) {
        int[] state = JUGGLED.get(target);
        if (state == null) {
            return false;
        }
        boolean grounded = target.onGround() && now - state[2] > JUGGLE_LAUNCH_GRACE_TICKS;
        if (!Config.JUGGLE.get() || now > state[1] || grounded || !target.isAlive()) {
            JUGGLED.remove(target);
            return false;
        }
        return true;
    }

    // Tras un golpe que acertó: si lo lanzó, queda "lanzado"; si ya lo estaba, vuelve a subir (cada vez algo menos) hasta el
    // máximo de golpes, y luego cae. Los jefes no se lanzan
    static void juggleAfterHit(LivingEntity target, boolean launched, boolean wasJuggled, int now) {
        if (!Config.JUGGLE.get() || isBoss(target)) {
            return;
        }
        if (launched) {
            JUGGLED.put(target, new int[] { 0, now + Config.toTicks(Config.JUGGLE_SECONDS.get()), now });
            return;
        }
        int[] state = JUGGLED.get(target);
        if (!wasJuggled || state == null) {
            return;
        }
        state[0]++;
        if (state[0] > Config.JUGGLE_MAX_HITS.get()) {
            JUGGLED.remove(target);
            return;
        }
        double lift = Config.JUGGLE_LIFT.get() * Config.LIFT_SCALE.get() * Math.max(0.4, 1.0 - 0.12 * (state[0] - 1));
        Vec3 motion = target.getDeltaMovement();
        target.setDeltaMovement(motion.x, Math.max(motion.y, lift), motion.z);
        target.hasImpulse = true;
    }

    // Empujón de un golpe: mucho menos si el golpeado está lanzado (para que no se aleje de quien lo sigue)
    static float juggleKnockback(float knockback, boolean wasJuggled) {
        return wasJuggled ? knockback * Config.JUGGLE_KNOCKBACK.get().floatValue() : knockback;
    }
}
