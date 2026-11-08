package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.DeerStep;
import com.comfyghoster.comfystales.RunStreak;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// "Paso de ciervo": los brincos DE VERDAD del elfo al correr. Solo para el propio jugador (su ordenador es quien lo
// mueve; los demás lo ven moverse normalmente).
//
// - Corriendo hacia delante como elfo y con los pies en el suelo, cada vez que pisa (tras 1 tick en el suelo) da un
//   brinco. No es el salto de Minecraft: no gasta hambre ni da su empujón; Espacio sigue siendo el salto normal, y en el
//   aire, el doble salto de Comfy's Movements.
// - En el brinco la gravedad es más suave: sube ~1,25 bloques y pasa ~0,95 s en el aire (19 ticks), flotando como un
//   cervatillo.
// - En el aire sube solo los bordes bajos que se encuentre (losas del terreno), para no chocar con ellos.
// - Al despegar mantiene una velocidad mínima para que, de media, siga siendo ~+20 % más rápido que correr.
// - Si deja de correr en pleno brinco, cae deprisa (gravedad más fuerte) hasta tocar el suelo.
// - Si hay techo encima, no brinca (correría normal). Si se cae de un borde, la gravedad suave dura poco.
public final class DeerHopController {
    // Velocidad hacia arriba al despegar (bloques/tick; el salto normal es 0,42)
    static final double HOP_VELOCITY = 0.26;
    // Cuánta gravedad se quita en el brinco (la normal es 0,08 por tick)
    static final double GRAVITY_RELIEF = 0.052;
    // Ayuda para escalones en el aire: altura máxima que sube (bloques), de cuánto en cuánto lo prueba y cuánto mira
    // por delante (en ticks de movimiento)
    private static final double MAX_AIR_STEP = 0.6;
    private static final double STEP_INCREMENT = 0.0625;
    private static final double STEP_LOOKAHEAD = 1.2;
    // Gravedad de más al dejar de correr en el aire (cae deprisa)
    static final double FAST_FALL = 0.05;
    // Velocidad horizontal mínima al despegar (bloques/tick) con la velocidad normal de elfo corriendo
    static final double HOP_SPEED = 0.42;
    private static final double ELF_SPRINT_SPEED = 0.156;
    // La gravedad suave solo dura lo que dura un brinco (más, y es que se ha caído de un borde)
    private static final int MAX_FLOAT_TICKS = DeerStepMotion.EXPECTED_AIR_TICKS + 2;
    // Hueco libre encima necesario para brincar (bloques)
    private static final double HEADROOM = 1.3;

    private static int groundTicks;
    private static int airTicks;
    private static boolean hopping;

    private DeerHopController() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        // Los brincos empiezan tras 8 segundos corriendo seguidos (RunStreak): en un combate no se brinca todo el rato
        // (La racha se cuenta SIEMPRE, cada tick: si solo se mirara cuando ya corre, no se enteraría de que paraste)
        boolean streakReady = RunStreak.hopsReady(player);
        boolean boosted = DeerStep.boosted(player) && !MovementsCompat.isBusy(player) && streakReady;
        if (player.onGround()) {
            groundTicks++;
            airTicks = 0;
            hopping = false;
            if (boosted && groundTicks >= DeerStepMotion.GROUND_TICKS && player.input.forwardImpulse > 0.0f
                    && !player.input.jumping && !player.isCrouching() && hasHeadroom(player)) {
                hop(player);
            }
            return;
        }
        groundTicks = 0;
        if (!hopping) {
            return;
        }
        airTicks++;
        // Espacio en el aire (doble salto de Movements) o cualquier movimiento suyo: el brinco ya no manda
        if (player.input.jumping || MovementsCompat.isBusy(player) || !DeerStep.canUse(player)) {
            hopping = false;
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        if (!player.isSprinting()) {
            // Dejó de correr en pleno brinco: cae deprisa
            player.setDeltaMovement(motion.x, motion.y - FAST_FALL, motion.z);
            return;
        }
        if (airTicks <= MAX_FLOAT_TICKS) {
            player.setDeltaMovement(motion.x, motion.y + GRAVITY_RELIEF, motion.z);
        }
        airStep(player);
    }

    // Ayuda para escalones en el aire: si en este tick el brinco va a chocar de frente con un borde de hasta
    // MAX_AIR_STEP bloques (losas del terreno, un escalón...), sube al personaje justo lo necesario para pasar por encima,
    // como hace Minecraft al andar con los escalones. Sin esto, el choque le frena y Minecraft le quita el "correr".
    private static void airStep(LocalPlayer player) {
        Vec3 motion = player.getDeltaMovement();
        double dx = motion.x * STEP_LOOKAHEAD;
        double dz = motion.z * STEP_LOOKAHEAD;
        if (dx * dx + dz * dz < 1.0E-4) {
            return;
        }
        double dy = Math.min(motion.y, 0.0);
        Level level = player.level();
        AABB box = player.getBoundingBox();
        // Solo si lo que estorba está delante (no es el suelo de debajo al bajar)
        if (level.noCollision(player, box.move(dx, dy, dz)) || !level.noCollision(player, box.move(0.0, dy, 0.0))) {
            return;
        }
        for (double lift = STEP_INCREMENT; lift <= MAX_AIR_STEP + 1.0E-6; lift += STEP_INCREMENT) {
            if (level.noCollision(player, box.move(0.0, lift, 0.0)) && level.noCollision(player, box.move(dx, lift, dz))) {
                player.setPos(player.getX(), player.getY() + lift, player.getZ());
                if (motion.y < 0.0) {
                    // Que no siga cayendo contra el borde que acaba de subir
                    player.setDeltaMovement(motion.x, 0.0, motion.z);
                }
                return;
            }
        }
    }

    private static void hop(LocalPlayer player) {
        Vec3 motion = player.getDeltaMovement();
        double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        // Con pociones de velocidad (o lentitud) el brinco se estira o se encoge igual
        double speed = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double minimum = HOP_SPEED * Mth.clamp(speed / ELF_SPRINT_SPEED, 0.5, 2.0);
        double x = motion.x;
        double z = motion.z;
        if (horizontal < minimum) {
            if (horizontal < 1.0E-4) {
                float yaw = player.getYRot() * Mth.DEG_TO_RAD;
                x = -Mth.sin(yaw);
                z = Mth.cos(yaw);
                horizontal = 1.0;
            }
            x = x / horizontal * minimum;
            z = z / horizontal * minimum;
        }
        player.setDeltaMovement(x, HOP_VELOCITY, z);
        player.hasImpulse = true;
        hopping = true;
        groundTicks = 0;
        airTicks = 0;
    }

    private static boolean hasHeadroom(LocalPlayer player) {
        return player.level().noCollision(player, player.getBoundingBox().move(0.0, HEADROOM, 0.0));
    }
}
