package com.comfyghoster.comfysmovements.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Saltos, caídas y aterrizajes normales (los que no son movimientos especiales). Solo existe en el cliente; los demás jugadores ven lo
// mismo porque cada animación se avisa al servidor (MovementController.perform). Inspirado en cómo se siente el mod Jump Animation,
// pero escrito aquí desde cero:
// - cada salto tiene su animación según cómo se salta: parado, andando o corriendo y, a veces, una voltereta hacia delante
// - cayendo desde muy alto (6+ bloques), agita brazos y piernas
// - al aterrizar desde 3+ bloques amortigua (y va algo más lento un momento); desde 6+, casi a ras de suelo. Las caídas que ya trata
//   Movements (voltereta de aterrizaje con E, la de la zambullida y la caída fuerte del servidor) mandan sobre estas
// - la bomba (bola de cañón): sale SOLA al caer de lugares altos; al agua, una gran salpicadura. Con Espacio (doble salto ya gastado) se
//   hace en cualquier caída, y esa además cae más deprisa
// - en una bala de heno desde 3+ bloques: se deja caer de espaldas, rebota y se incorpora (sin daño: ver HardLanding)
final class JumpController {
    private static final double SOFT_FALL = 3.0;
    private static final double HEAVY_FALL = 6.0;
    // Caída total (lo caído más lo que queda) a partir de la que se hace bola él solo (o agita los brazos, si la bomba está apagada)
    private static final double FLAIL_TOTAL_FALL = 8.0;
    // Caídas a partir de las que se pone la pose de caer (brazos en V invertida) y se aterriza con rebote: lo caído hasta ahora y lo que
    // cae en total (lo caído más lo que le queda hasta el suelo). Un salto normal en llano cae unos 1,25 bloques
    private static final double GLIDE_MIN_FALL = 0.5;
    private static final double GLIDE_MIN_TOTAL_FALL = 1.6;
    private static final double LIGHT_LANDING_FALL = 0.9;
    // Por debajo de esto (velocidad horizontal al cuadrado, bloques/tick) se considera que salta parado
    private static final double STILL_SPEED_SQR = 0.0025;
    // Lo que tiene que haber caído para poder hacerse bomba (para que sea a propósito)
    private static final double CANNONBALL_MIN_FALL = 1.0;
    private static final int SOFT_SLOW_TICKS = 10;
    private static final double SOFT_SLOW = 0.8;
    private static final int HEAVY_SLOW_TICKS = 20;
    private static final double HEAVY_SLOW = 0.6;
    private static final int HAY_LOCK_TICKS = 40;

    private static boolean wasOnGround = true;
    private static boolean wasInWater;
    // Lo caído hasta el tick anterior (al tocar el suelo Minecraft ya lo ha puesto a 0)
    private static float lastFall;
    private static boolean fallingShown;
    // ¿Ya se puso la pose de caer (V invertida) en esta caída?
    private static boolean glideShown;
    // El aterrizaje anticipado de esta caída (null si no) y el tick en que se puso
    private static Move anticipated;
    private static int anticipatedAt;
    // La bomba con Espacio, y la que sale sola en las caídas altas (esa es solo la pose: no cambia cómo caes)
    private static boolean cannonball;
    private static boolean autoBall;
    private static boolean lastWasFlip;
    private static boolean leftFootNext;
    private static int slowTicks;
    private static double slowFactor = 1.0;

    private JumpController() {
    }

    static void reset() {
        anticipated = null;
        glideShown = false;
        wasOnGround = true;
        wasInWater = false;
        lastFall = 0.0f;
        fallingShown = false;
        cannonball = false;
        autoBall = false;
        slowTicks = 0;
    }

    // ¿Se puede poner una animación de salto o caída ahora? (no con otra de Movements puesta, salvo otra de salto o la de caer)
    private static boolean free(LocalPlayer player) {
        Move current = MoveAnimator.current(player);
        return MovementController.canMove(player) && (current == null || current.isJump() || current == Move.FALLING || current == Move.FALL_GLIDE);
    }

    // Cada tick (lo llama MovementController, después de las volteretas de aterrizaje, que mandan sobre los aterrizajes de aquí)
    static void tick(LocalPlayer player) {
        boolean onGround = player.onGround();
        boolean inWater = player.isInWater();
        if (GroundPound.isActive()) {
            // (el trasero al suelo tiene su propia caída y su propio aterrizaje)
            reset();
            wasOnGround = onGround;
            wasInWater = inWater;
            return;
        }
        Vec3 motion = player.getDeltaMovement();

        // Acaba de saltar: dejó el suelo hacia arriba con la tecla de saltar pulsada
        if (wasOnGround && !onGround && motion.y > 0.2 && player.input.jumping && Config.JUMP_ANIMATIONS.get()
                && (free(player) || MovementController.canMove(player) && TridentJump.chains(player, MoveAnimator.current(player)))) {
            startJump(player, motion);
        }

        if (!onGround && !inWater) {
            lastFall = player.fallDistance;
            // Si otro movimiento (doble salto, dash...) quitó la bola a media caída, podrá volver a salir cuando ese acabe
            if (autoBall && MoveAnimator.current(player) != Move.CANNONBALL) {
                autoBall = false;
                fallingShown = false;
            }
            // Cayendo desde muy alto: se hace bola (una vez por caída). Empieza pronto si lo que le queda hasta el suelo hace
            // que la caída vaya a ser alta (si no, en una caída de 10 bloques solo se vería el último instante)
            if (!fallingShown && Config.FALL_ANIMATIONS.get() && motion.y < -0.25 && lastFall >= 1.5 && !cannonball
                    && !player.hasEffect(MobEffects.SLOW_FALLING) && free(player)
                    && (lastFall >= HEAVY_FALL || lastFall + distanceToGround(player) >= FLAIL_TOTAL_FALL)) {
                fallingShown = true;
                boolean ball = Config.CANNONBALL.get() && Config.animationEnabled(Move.CANNONBALL);
                MovementController.perform(player, ball ? Move.CANNONBALL : Move.FALLING);
                autoBall = ball && MoveAnimator.current(player) == Move.CANNONBALL;
            }
            // Cayendo desde cualquier altura (también al bajar de un salto, cuando su animación ya terminó): la pose de caer, con los brazos en
            // V invertida. Desde muy alto la sustituye la bola (arriba)
            if (!glideShown && !fallingShown && Config.FALL_ANIMATIONS.get() && motion.y < -0.15 && lastFall >= GLIDE_MIN_FALL && !cannonball
                    && MoveAnimator.current(player) == null && MovementController.canMove(player) && !player.onClimbable()
                    && !player.isFallFlying() && lastFall + distanceToGround(player) >= GLIDE_MIN_TOTAL_FALL) {
                glideShown = true;
                MovementController.perform(player, Move.FALL_GLIDE);
            }
            // A punto de tocar el suelo: empieza ya el aterrizaje (se prepara para recibir el suelo), así el golpe es su continuación
            if (anticipated == null && !cannonball && motion.y < 0.0) {
                anticipate(player, motion);
            }
            // La bomba cae algo más deprisa y apenas avanza
            if (cannonball && MovementController.canMove(player)) {
                player.setDeltaMovement(motion.x * 0.97, motion.y - 0.02, motion.z * 0.97);
            }
        }

        // Al agua
        if (inWater && !wasInWater) {
            if ((cannonball || autoBall) && Config.CANNONBALL.get()) {
                MovementController.perform(player, Move.CANNONBALL_SPLASH);
            }
            anticipated = null;
            cannonball = false;
            autoBall = false;
            fallingShown = false;
            glideShown = false;
            lastFall = 0.0f;
        }

        // Al suelo
        if (onGround && !wasOnGround) {
            land(player);
        }
        if (player.onClimbable() || player.isFallFlying() || player.getAbilities().flying) {
            cannonball = false;
            autoBall = false;
            fallingShown = false;
            glideShown = false;
        }

        // Tras aterrizar desde alto, un momento más lento
        if (slowTicks > 0) {
            slowTicks--;
            if (onGround && MovementController.canMove(player)) {
                Vec3 now = player.getDeltaMovement();
                player.setDeltaMovement(now.x * slowFactor, now.y, now.z * slowFactor);
            }
        }
        wasOnGround = onGround;
        wasInWater = inWater;
    }

    // ATERRIZAJE ANTICIPADO: cuántos ticks faltan para tocar el suelo (con la física de Minecraft: cada tick baja lo que diga su velocidad y
    // luego la gravedad la aumenta). Si faltan PREP_TICKS o menos, se pone ya el aterrizaje "temprano" que toque por la altura: los
    // primeros ticks se prepara para recibir el suelo y el golpe llega justo al tocarlo. Va por perform(), así los demás lo ven igual
    private static void anticipate(LocalPlayer player, Vec3 motion) {
        if (!Config.FALL_ANIMATIONS.get() || !MovementController.canMove(player) || player.onClimbable() || player.isFallFlying()
                || player.getAbilities().flying || player.hasEffect(MobEffects.SLOW_FALLING) || MovementController.isBreakfallPending()) {
            return;
        }
        Move current = MoveAnimator.current(player);
        if (current != null && !current.isJump() && current != Move.FALLING && current != Move.FALL_GLIDE && current != Move.CANNONBALL) {
            return;
        }
        // (una voltereta en el aire no se puede fundir a medio giro: pasaría por ángulos raros. Esa aterriza como antes, al tocar el suelo)
        if (current != null && MoveAnimations.startsWithSpin(current)) {
            return;
        }
        Vec3 from = player.position();
        BlockHitResult hit = player.level().clip(new ClipContext(from, from.add(0.0, -12.0, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.ANY, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return;
        }
        // (al agua no se aterriza; en el slime se rebota; el heno tiene su animación)
        BlockPos pos = hit.getBlockPos();
        if (!player.level().getFluidState(pos).isEmpty() || player.level().getBlockState(pos).is(Blocks.SLIME_BLOCK)
                || player.level().getBlockState(pos).is(Blocks.HAY_BLOCK)) {
            return;
        }
        double distance = from.y - hit.getLocation().y;
        int ticksLeft = ticksToFall(motion.y, distance);
        // (+1: este cálculo va un tick por detrás del movimiento; medido, así el golpe del aterrizaje cae justo en el tick en que toca suelo)
        if (ticksLeft > MoveAnimations.PREP_TICKS + 1) {
            return;
        }
        float total = (float) (player.fallDistance + distance);
        if (total < LIGHT_LANDING_FALL || (Config.HARD_LANDING.get() && total >= Config.HARD_LANDING_BLOCKS.get())) {
            return;
        }
        Move move = total < SOFT_FALL ? Move.LAND_LIGHT_EARLY : total < HEAVY_FALL ? Move.LAND_SOFT_EARLY : Move.LAND_HEAVY_EARLY;
        anticipated = move;
        anticipatedAt = player.tickCount;
        MovementController.perform(player, move);
    }

    // Ticks hasta caer "distance" bloques empezando con velocidad vertical vy (como mucho 20; más = lejos todavía)
    private static int ticksToFall(double vy, double distance) {
        double dropped = 0.0;
        for (int tick = 1; tick <= 20; tick++) {
            dropped -= vy;
            if (dropped >= distance) {
                return tick;
            }
            vy = (vy - 0.08) * 0.98;
        }
        return 21;
    }

    // Lo que le queda hasta el suelo (o el agua) debajo, como mucho 48 bloques. Se mira desde el centro y desde las 4 esquinas de sus pies
    // y vale lo más cercano: al caer en el borde de un bloque, el centro puede quedar sobre el vacío mientras una esquina ya pisa
    private static double distanceToGround(LocalPlayer player) {
        Vec3 center = player.position();
        double half = player.getBbWidth() * 0.5 - 0.05;
        double best = 48.0;
        for (int i = 0; i < 5; i++) {
            double ox = i == 0 ? 0.0 : (i % 2 == 0 ? half : -half);
            double oz = i == 0 ? 0.0 : (i < 3 ? half : -half);
            Vec3 from = center.add(ox, 0.0, oz);
            HitResult hit = player.level().clip(new ClipContext(from, from.add(0.0, -48.0, 0.0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, player));
            if (hit.getType() != HitResult.Type.MISS) {
                best = Math.min(best, from.y - hit.getLocation().y);
            }
        }
        return best;
    }

    private static void startJump(LocalPlayer player, Vec3 motion) {
        double speedSqr = motion.x * motion.x + motion.z * motion.z;
        Move move;
        if (TridentJump.holds(player) && TridentJump.findPlant(player) != null) {
            // (con el tridente, siempre su salto: el aspecto lo pone MoveAnimator.lookOf)
            move = Move.JUMP_STAND;
            TridentJump.push(player);
        } else if (!lastWasFlip && ThreadLocalRandom.current().nextDouble() < Config.JUMP_FLIP_CHANCE.get() && !player.isUsingItem()) {
            move = Move.JUMP_FLIP;
        } else {
            // Al azar entre el salto Naruto (el doble de probable) y los otros (Mario, estrella, celebración), sin repetir el último.
            // Usando algo (comer, el escudo...) solo el Naruto, que no levanta los brazos
            List<Move> options = new ArrayList<>();
            options.add(null);
            options.add(null);
            if (!player.isUsingItem()) {
                for (Move extra : EXTRA_JUMPS) {
                    if (extra != lastJump) {
                        options.add(extra);
                    }
                }
            }
            // Con Punchy Moves: su propio salto es una variante más (tan probable como el Naruto, y nunca dos veces seguidas). Para que se
            // vea, aquí no se pone ninguna animación: Punchy anima el salto cuando nadie más mueve el cuerpo. (Su animación es de su paquete,
            // Fluid & Foolish; no se copia: solo se le deja sitio)
            boolean punchyAllowed = Config.JUMP_PUNCHY_VARIANT.get() && PunchyCompat.present() && !lastWasPunchy && !player.isUsingItem();
            int roll = ThreadLocalRandom.current().nextInt(options.size() + (punchyAllowed ? 2 : 0));
            if (roll >= options.size()) {
                lastWasFlip = false;
                lastWasPunchy = true;
                lastJump = null;
                return;
            }
            move = options.get(roll);
            if (move == null) {
                // Naruto: un pie delante y el otro detrás, alternando el de delante en cada salto (las "MIRROR", el izquierdo delante)
                leftFootNext = !leftFootNext;
                if (player.isSprinting()) {
                    move = leftFootNext ? Move.JUMP_RUN_MIRROR : Move.JUMP_RUN;
                } else if (speedSqr < STILL_SPEED_SQR) {
                    move = leftFootNext ? Move.JUMP_STAND_MIRROR : Move.JUMP_STAND;
                } else {
                    move = leftFootNext ? Move.JUMP_WALK_MIRROR : Move.JUMP_WALK;
                }
            }
        }
        lastWasFlip = move == Move.JUMP_FLIP;
        lastWasPunchy = false;
        lastJump = move;
        MovementController.perform(player, move);
    }

    // El último salto fue el de Punchy Moves (no se repite seguido)
    private static boolean lastWasPunchy;

    // Los saltos que se sortean con el Naruto, y el último que salió (para no repetirlo)
    private static final Move[] EXTRA_JUMPS = { Move.JUMP_MARIO, Move.JUMP_STAR, Move.JUMP_CHEER };
    private static Move lastJump;

    private static void land(LocalPlayer player) {
        float fall = lastFall;
        boolean ball = cannonball;
        lastFall = 0.0f;
        fallingShown = false;
        glideShown = false;
        cannonball = false;
        autoBall = false;
        Move early = anticipated;
        anticipated = null;
        Move current = MoveAnimator.current(player);
        // El aterrizaje ya empezó antes de tocar el suelo (anticipado) y va a tiempo: sigue él solo (el golpe es su continuación). Solo se
        // aplica lo demás del aterrizaje (ir más lento un momento)
        if (early != null && current == early && MoveAnimator.elapsed(player) >= MoveAnimations.PREP_TICKS - 2) {
            if (early != Move.LAND_LIGHT_EARLY && Config.LANDING_SLOWDOWN.get()) {
                boolean heavy = early == Move.LAND_HEAVY_EARLY;
                slowTicks = heavy ? HEAVY_SLOW_TICKS : SOFT_SLOW_TICKS;
                slowFactor = heavy ? HEAVY_SLOW : SOFT_SLOW;
            }
            return;
        }
        // (si tocó el suelo mucho antes de lo previsto, el anticipado se cambia por el aterrizaje normal de abajo)
        if (current != null && current.isEarlyLanding()) {
            MoveAnimator.stop(player);
            current = null;
        }
        if (current == Move.FALLING || current == Move.CANNONBALL || current == Move.FALL_GLIDE) {
            MoveAnimator.stop(player);
            current = null;
        }
        if (fall < LIGHT_LANDING_FALL || !MovementController.canMove(player)) {
            return;
        }
        // Un salto o una caída pequeña: flexiona un poco las rodillas con un rebote suave (solo si no hay otra animación de Movements que no
        // sea un salto; el salto se corta al aterrizar)
        if (fall < SOFT_FALL) {
            if (Config.FALL_ANIMATIONS.get() && (current == null || current.isJump()) && !MovementController.isBreakfallPending()
                    && !player.getBlockStateOn().is(Blocks.SLIME_BLOCK)) {
                MovementController.perform(player, Move.LAND_LIGHT);
            }
            return;
        }
        // Las volteretas (la de aterrizaje con E y la de la zambullida) y la caída fuerte (la decide el servidor) mandan
        if (current == Move.BREAKFALL || current == Move.DIVE_ROLL || current == Move.HARD_LANDING || MovementController.isBreakfallPending()
                || (Config.HARD_LANDING.get() && fall >= Config.HARD_LANDING_BLOCKS.get())) {
            return;
        }
        // En un bloque de slime se rebota: no hay aterrizaje
        if (player.getBlockStateOn().is(Blocks.SLIME_BLOCK)) {
            return;
        }
        if (Config.HAY_LANDING.get() && player.getBlockStateOn().is(Blocks.HAY_BLOCK)) {
            MovementController.perform(player, Move.HAY_LANDING);
            MovementController.lockFor(player, HAY_LOCK_TICKS);
            return;
        }
        boolean heavy = fall >= HEAVY_FALL || ball;
        if (Config.FALL_ANIMATIONS.get()) {
            MovementController.perform(player, heavy ? Move.LAND_HEAVY : Move.LAND_SOFT);
        }
        if (Config.LANDING_SLOWDOWN.get()) {
            slowTicks = heavy ? HEAVY_SLOW_TICKS : SOFT_SLOW_TICKS;
            slowFactor = heavy ? HEAVY_SLOW : SOFT_SLOW;
        }
    }

    // Espacio en el aire con el doble salto ya gastado (o desactivado): la bomba, si va cayendo
    static void tryCannonball(LocalPlayer player) {
        if (!Config.CANNONBALL.get() || cannonball || player.onGround() || player.getDeltaMovement().y >= 0.0
                || player.fallDistance < CANNONBALL_MIN_FALL || !MovementController.canMove(player)) {
            return;
        }
        Move current = MoveAnimator.current(player);
        if (current != null && !current.isJump() && current != Move.CANNONBALL && current != Move.FALLING && current != Move.FALL_GLIDE
                && current != Move.DOUBLE_JUMP && current != Move.WALL_BACKFLIP) {
            return;
        }
        cannonball = true;
        autoBall = false;
        // (si ya iba hecho una bola por la altura, no se repite la animación)
        if (current != Move.CANNONBALL) {
            MovementController.perform(player, Move.CANNONBALL);
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x * 0.6, Math.min(motion.y, -0.4), motion.z * 0.6);
    }
}
