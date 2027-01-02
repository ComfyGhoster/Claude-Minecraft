package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// EL DASH (Q), según dónde esté y hacia dónde pulse:
//  - en el suelo: atrás = voltereta hacia atrás apoyando las manos (back handspring); corriendo hacia delante = salto largo; si no,
//    dash corto (de lado con giro, o hacia delante/atrás)
//  - en el aire: de lado o atrás = el mismo dash corto; hacia delante = zambullida (o clavado si delante hay un precipicio), o el salto
//    largo si el suelo está cerca
//  - la zambullida termina con una voltereta al tocar el suelo (dive roll)
// (Antes estaba dentro de MovementController)
final class DashMove {
    // Distancias por delante (en bloques) a las que se mira si hay precipicio para el clavado
    private static final double[] CLIFF_PROBES = { 1.5, 3.0 };
    // Voltereta hacia atrás: en este tick las manos tocan el suelo (tiene que coincidir con la animación) y empieza el empujón,
    // que se va frenando un poco cada tick hasta terminar
    private static final int HANDS_DOWN_TICK = 5;
    private static final int HANDSPRING_END_TICK = 11;
    private static final double HANDSPRING_PUSH_DECAY = 0.82;
    // Voltereta del final de la zambullida: lo que dura (igual que su animación), velocidad mínima con la que rueda y cuánto
    // se frena cada tick (rueda unos 1,5-2 bloques). La de aterrizaje (E) dura lo mismo
    static final int DIVE_ROLL_TICKS = 10;
    private static final double DIVE_ROLL_MIN_SPEED = 0.3;
    private static final double DIVE_ROLL_DECAY = 0.82;
    // El impulso hacia arriba del saltito del dash (un salto normal son 0,42 y sube 1,25 bloques; con 0,5 pasa una valla aunque vaya rápido)
    private static final double DASH_HOP_LIFT = 0.5;
    // Lo que se acorta el dash (Q): en el suelo y en el aire (en el aire más, y su impulso hacia arriba a la mitad)
    private static final double GROUND_DASH_SCALE = 0.75;
    private static final double AIR_DASH_SCALE = 0.55;
    private static final double AIR_DASH_LIFT_SCALE = 0.5;
    // Para Comfy's Combat: tras un dash en el aire, cuántos ticks vale el barrido horizontal con espada
    private static final int AIR_DASH_ATTACK_TICKS = 20;

    // Voltereta hacia atrás en curso: hacia dónde se desliza y cuándo empezó (null = ninguna)
    private static Vec3 handspringDirection;
    private static long handspringStartedAt;
    // La voltereta del final de la zambullida: hacia dónde rueda, desde cuándo y a qué velocidad (la zambullida en sí, esperando a
    // tocar el suelo, es MovementController.diving: Combat lo lee por su nombre)
    private static Vec3 diveRollDirection;
    private static long diveRollStartedAt = Long.MIN_VALUE / 2;
    private static double diveRollSpeed;
    // Cuándo fue el último dash en el aire de este vuelo (se olvida al tocar el suelo)
    private static long airDashAt = Long.MIN_VALUE / 2;
    // Cuándo fue el último dash potenciado (corriendo rápido): para el golpe de FOV de MoveCamera
    private static long boostedAt = Long.MIN_VALUE / 2;

    private DashMove() {
    }

    static long boostedAt() {
        return boostedAt;
    }

    static void reset() {
        handspringDirection = null;
        MovementController.diving = false;
        diveRollDirection = null;
    }

    static void onGround() {
        airDashAt = Long.MIN_VALUE / 2;
    }

    static void cancelHandspring() {
        handspringDirection = null;
    }

    static void cancelDive() {
        MovementController.diving = false;
        diveRollDirection = null;
        diveRollStartedAt = Long.MIN_VALUE / 2;
    }

    static void tryDash(LocalPlayer player) {
        if (FlyMoves.tryDash(player)) {
            return;
        }
        long ticks = MovementController.now();
        if (!MovementController.DASH.isReady(ticks) || DodgeMove.isDodging() || !MovementController.canMove(player)) {
            return;
        }
        float forwardInput = player.input.forwardImpulse;
        float leftInput = player.input.leftImpulse;
        Vec3 forward = MovementController.forward(player);
        Vec3 left = MovementController.left(player);
        Vec3 input = forward.scale(forwardInput).add(left.scale(leftInput));
        Vec3 direction = input.lengthSqr() > 1.0E-4 ? input.normalize() : forward;
        boolean sideways = Math.abs(leftInput) > MovementController.INPUT_THRESHOLD && Math.abs(forwardInput) < MovementController.INPUT_THRESHOLD;
        boolean backwards = forwardInput < -MovementController.INPUT_THRESHOLD;
        Vec3 motion = player.getDeltaMovement();
        // DASH POTENCIADO: corriendo rápido (tecla de correr sostenida), el dash sale aún más impulsado (fastSprintDashMultiplier).
        // Se mira antes de nada: el propio dash puede cortar el correr rápido en el tick siguiente
        double boost = FastSprint.isFast(player) ? Config.FAST_SPRINT_DASH_MULTIPLIER.get() : 1.0;

        Move move;
        double speed;
        double lift;
        if (player.onGround()) {
            if (backwards && !sideways && Config.BACK_HANDSPRING.get()) {
                // Hacia atrás: voltereta apoyando las manos. Va pegada al suelo (sin saltito); el resto del deslizamiento
                // y el empujón de las manos los pone updateHandspring en los ticks siguientes
                move = Move.BACK_HANDSPRING;
                speed = Config.HANDSPRING_SPEED.get();
                lift = motion.y;
                handspringDirection = direction;
                handspringStartedAt = ticks;
            } else if (player.isSprinting() && forwardInput > MovementController.INPUT_THRESHOLD) {
                // Corriendo: salto largo
                move = Move.LONG_JUMP;
                speed = Config.LONG_JUMP_SPEED.get();
                lift = Config.LONG_JUMP_LIFT.get();
            } else {
                // Andando o quieto: dash corto (de lado con giro, o hacia delante/atrás)
                move = sideways ? (leftInput > 0 ? Move.DASH_LEFT : Move.DASH_RIGHT) : (backwards ? Move.DASH_BACK : Move.DASH_FORWARD);
                speed = Config.SIDE_DASH_SPEED.get();
                lift = Config.SIDE_DASH_HOP.get();
            }
        } else if (sideways || backwards) {
            // En el aire hacia un lado o hacia atrás: el mismo dash corto, sin perder la altura que llevaba
            move = sideways ? (leftInput > 0 ? Move.DASH_LEFT : Move.DASH_RIGHT) : Move.DASH_BACK;
            speed = Config.SIDE_DASH_SPEED.get();
            lift = Math.max(motion.y, Config.SIDE_DASH_HOP.get() * 0.5);
        } else if (!isHighEnoughToDive(player)) {
            // En el aire hacia delante pero con el suelo cerca (menos de airDiveMinHeight bloques de vacío debajo): no hay
            // zambullida; hace lo mismo que corriendo + dash en el suelo (el salto largo)
            move = Move.LONG_JUMP;
            speed = Config.LONG_JUMP_SPEED.get();
            lift = Math.max(motion.y, Config.LONG_JUMP_LIFT.get());
        } else {
            // En el aire hacia delante y a buena altura: zambullida, o clavado si delante hay un precipicio (o agua honda)
            move = isCliffAhead(player, direction) ? Move.CLIFF_DIVE : Move.AIR_DIVE;
            speed = Config.AIR_DIVE_SPEED.get();
            lift = Math.max(motion.y, Config.AIR_DIVE_LIFT.get());
        }

        // SALTITO DEL DASH (dashHop): si en el suelo hay delante un obstáculo bajo (de 1 bloque o menos, como una valla o un escalón alto),
        // el dash sube lo justo para pasar por encima. Solo cuando hace falta: sin obstáculo, el dash sigue pegado al suelo como siempre
        if (player.onGround() && move != Move.BACK_HANDSPRING && Config.DASH_HOP.get() && lowObstacleAhead(player, direction)) {
            lift = Math.max(lift, DASH_HOP_LIFT);
        }
        // El dash se acorta (daba demasiada ventaja), más aún en el aire: ahí se sumaba a lo que ya se iba volando
        boolean inAir = !player.onGround();
        speed *= (inAir ? AIR_DASH_SCALE : GROUND_DASH_SCALE) * WaterPush.factor(player, direction);
        if (boost > 1.0) {
            speed *= boost;
            // (el salto largo sube algo más para que la distancia extra no se la coma el suelo; los demás, igual)
            if (move == Move.LONG_JUMP) {
                lift *= 1.0 + (boost - 1.0) * 0.35;
            }
            boostedAt = ticks;
        }
        if (inAir) {
            lift = Math.min(lift, Math.max(motion.y, lift * AIR_DASH_LIFT_SCALE));
            // Para Comfy's Combat: con la espada, el siguiente clic en este vuelo es el barrido horizontal (airDashedRecently)
            airDashAt = ticks;
        }
        SlideMove.end(player);
        // El dash despega de la pared (por ejemplo, zambullida desde ella), también si estaba agarrado
        WallRunController.stop(player);
        ClimbController.release(player);
        WallSlideController.stop(player);
        player.setDeltaMovement(direction.x * speed, lift, direction.z * speed);
        MovementController.DASH.start(ticks, Config.dashCooldownTicks());
        // La zambullida termina con una voltereta al tocar el suelo (updateDiveLanding)
        MovementController.diving = move == Move.AIR_DIVE;
        MovementController.perform(player, move);
    }

    // Mientras dura la voltereta hacia atrás, mantiene al jugador deslizándose por el suelo (el rozamiento del suelo lo
    // pararía en un par de ticks): primero despacio mientras gira, y al apoyar las manos un empujón fuerte que se va frenando.
    // Se corta si choca con una pared o deja de poder moverse (agua, escalera...)
    static void updateHandspring(LocalPlayer player) {
        if (handspringDirection == null) {
            return;
        }
        long elapsed = MovementController.now() - handspringStartedAt;
        if (elapsed >= HANDSPRING_END_TICK || player.horizontalCollision || !MovementController.canMove(player)) {
            handspringDirection = null;
            return;
        }
        double speed = elapsed < HANDS_DOWN_TICK ? Config.HANDSPRING_SPEED.get()
                : Config.HANDSPRING_PUSH.get() * Math.pow(HANDSPRING_PUSH_DECAY, elapsed - HANDS_DOWN_TICK);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(handspringDirection.x * speed, motion.y, handspringDirection.z * speed);
    }

    // Zambullida: al tocar el suelo (no agua, ni escalera...), sigue con una voltereta hacia delante por el suelo.
    // Si se pulsó la voltereta de aterrizaje (E), gana esa; si el servidor avisa de caída fuerte, la corta startStun
    static void updateDiveLanding(LocalPlayer player) {
        if (!MovementController.diving) {
            return;
        }
        if (player.isInWater() || player.isInLava() || player.onClimbable() || player.isFallFlying()
                || player.getAbilities().flying || !player.isAlive()) {
            MovementController.diving = false;
            return;
        }
        if (!player.onGround()) {
            return;
        }
        MovementController.diving = false;
        if (DodgeMove.isBreakfallPending() || StunState.isStunned()) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(motion.x, 0.0, motion.z);
        diveRollDirection = horizontal.lengthSqr() > 1.0E-4 ? horizontal.normalize() : MovementController.forward(player);
        diveRollSpeed = Math.max(DIVE_ROLL_MIN_SPEED, horizontal.length());
        diveRollStartedAt = MovementController.now();
        MoveCamera.startSpin(DIVE_ROLL_TICKS, false, 1);
        MovementController.perform(player, Move.DIVE_ROLL);
    }

    // Mientras rueda, sigue avanzando por el suelo frenándose (sin esto, el rozamiento lo pararía de golpe)
    static void updateDiveRoll(LocalPlayer player) {
        if (diveRollDirection == null) {
            return;
        }
        long elapsed = MovementController.now() - diveRollStartedAt;
        if (elapsed >= DIVE_ROLL_TICKS || player.horizontalCollision || !MovementController.canMove(player)) {
            diveRollDirection = null;
            return;
        }
        double speed = diveRollSpeed * Math.pow(DIVE_ROLL_DECAY, elapsed);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(diveRollDirection.x * speed, motion.y, diveRollDirection.z * speed);
    }

    // ¿Hizo un dash en el aire hace poco, en este vuelo? (Combat: con espada, el siguiente clic es el barrido horizontal)
    static boolean airDashedRecently() {
        return MovementController.now() - airDashAt <= AIR_DASH_ATTACK_TICKS;
    }

    static void consumeAirDash() {
        airDashAt = Long.MIN_VALUE / 2;
    }

    // ¿Está lo bastante alto para la zambullida? Debajo de los pies no hay nada sólido en "airDiveMinHeight" bloques (4). El agua no
    // cuenta como sólido: tirarse de cabeza a un lago desde lo alto también vale
    private static boolean isHighEnoughToDive(LocalPlayer player) {
        Vec3 start = player.position();
        Vec3 end = start.add(0.0, -Config.AIR_DIVE_MIN_HEIGHT.get(), 0.0);
        HitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    // Hay precipicio si, a 1,5 y a 3 bloques por delante, debajo hay al menos "cliffDiveHeight" bloques sin nada sólido.
    // El agua no cuenta como sólido: tirarse de cabeza a un lago desde lo alto también es un clavado
    private static boolean isCliffAhead(LocalPlayer player, Vec3 direction) {
        int height = Config.CLIFF_DIVE_HEIGHT.get();
        for (double distance : CLIFF_PROBES) {
            Vec3 start = player.position().add(direction.scale(distance));
            Vec3 end = start.add(0.0, -height, 0.0);
            HitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }

    // ¿Hay delante (hasta ~2,4 bloques: lo que recorre el dash antes de tocar el suelo) una valla, un muro o una puerta de valla contra la que
    // chocaría a la altura de los pies pero que se libra subiendo 1,05 bloques? Con la caja de colisión del propio jugador, así cuenta igual
    // que el movimiento (con Comfy's Behaviours, las vallas miden 1 para los jugadores)
    private static boolean lowObstacleAhead(LocalPlayer player, Vec3 direction) {
        AABB box = player.getBoundingBox();
        for (double d = 0.3; d <= 2.4; d += 0.3) {
            AABB ahead = box.move(direction.x * d, 0.0, direction.z * d);
            if (!player.level().noCollision(player, ahead)) {
                // (solo vallas, muros y puertas de valla: no bloques normales del terreno)
                return ObstacleMoves.fenceIn(player, ahead) && player.level().noCollision(player, ahead.move(0.0, 1.05, 0.0));
            }
        }
        return false;
    }
}
