package com.comfyghoster.comfyscombat;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// A qué ALTURA golpea cada golpe (en bloques sobre los pies de quien golpea): solo alcanza a los enemigos cuyo cuerpo pasa por
// esa franja. Así cada golpe tiene su sitio:
// - los tajos de espada, del torso hacia arriba (por encima de un mob pequeño pasan de largo)
// - los barridos bajos del estilo ágil, a las piernas (y a los mobs pequeños)
// - el tajo desde arriba y el ascendente, de arriba abajo (casi todo el alto)
// - los golpes RECTOS (estocadas, la ráfaga, jab, directo, palma) APUNTAN: al enemigo señalado (el fijado o el que tienes
//   delante) o, si no hay, hacia donde miras. Su franja es estrecha, alrededor de ese punto; mirando abajo se golpea abajo
// Lo usan el servidor (para golpear) y tu pantalla (la pausa de impacto, el destello, la estela y hacia dónde apunta el brazo)
public final class StrikeShape {
    // Altura de los hombros (de donde salen los golpes rectos) y de los ojos
    public static final double SHOULDER = 1.4;
    private static final double EYES = 1.62;
    // Medio alto de la franja de los golpes rectos (la ráfaga, más estrecha: cada estocada a su punto)
    private static final double AIMED_HALF = 0.45;
    private static final double FLURRY_HALF = 0.35;
    // Cada estocada de la ráfaga va a un punto distinto: arriba, abajo... (bloques respecto al punto apuntado)
    private static final double[] FLURRY_OFFSETS = { 0.3, -0.05, -0.3, 0.15, -0.15, 0.0 };
    // Hasta dónde se puede apuntar (sobre los pies)
    private static final double AIM_MIN = 0.15;
    private static final double AIM_MAX = 2.5;

    private StrikeShape() {
    }

    // ¿Es un golpe recto que apunta a un punto?
    public static boolean isAimed(Strike strike) {
        return switch (strike) {
            case THRUST, LUNGE_STAB, FLURRY, JAB, CROSS, PALM, GUARD_THRUST, RIPOSTE, FLOW_PALM, TIDE_THRUST, TIDE_STAB, TIDE_STAB_DOUBLE -> true;
            default -> false;
        };
    }

    // La franja de los golpes que NO apuntan: {desde, hasta} sobre los pies
    private static double[] fixedBand(Strike strike, int index) {
        return switch (strike) {
            // Espada: los tajos de lado, del torso hacia arriba; los de arriba abajo, casi todo el alto
            case SLASH_R, SLASH_L -> new double[] { 0.8, 2.4 };
            // Según la postura: los tajos a dos manos, del muslo a la cabeza; el remate vertical y el ascendente, casi todo el alto; los cortes
            // rápidos a una mano, del torso a la cabeza (como los tajos); el tajo al pasar corriendo, de la cintura arriba
            case TWO_HAND_DIAGONAL -> new double[] { 0.3, 2.6 };
            case TWO_HAND_SWEEP, QUICK_CUT_IN, QUICK_CUT_OUT -> new double[] { 0.6, 2.4 };
            case TWO_HAND_CLEAVE -> new double[] { 0.0, 2.8 };
            case TWO_HAND_RISING, QUICK_RISE -> new double[] { 0.1, 2.8 };
            case RUNNING_CUT -> new double[] { 0.3, 2.4 };
            // Hacha: los barridos y el torbellino, del cuerpo a la cabeza; los de arriba abajo, casi todo el alto; el golpe al suelo, bajo
            case AXE_SWING_R, AXE_SWING_L, AXE_WHIRL -> new double[] { 0.5, 2.4 };
            case AXE_CHOP, AXE_LEAP, AXE_RISING, AXE_AIR -> new double[] { 0.0, 2.8 };
            case AXE_SMASH -> new double[] { -0.4, 1.6 };
            case HAFT_BASH -> new double[] { 0.4, 2.2 };
            // Pico: los picotazos, del pecho a la cabeza; el de arriba abajo y el clavado, casi todo el alto
            case PICK_PECK, PICK_PECK_BACK -> new double[] { 0.6, 2.4 };
            case PICK_OVERHEAD, PICK_IMPALE -> new double[] { 0.0, 2.8 };
            // Pala: el paletazo y el empujón, al cuerpo; el barrido bajo, a las piernas; la palada, de abajo hasta la cabeza
            case SHOVEL_SLAP, SHOVEL_THRUST -> new double[] { 0.4, 2.2 };
            case SHOVEL_SWEEP -> new double[] { -0.3, 1.0 };
            case SHOVEL_SCOOP -> new double[] { -0.2, 2.4 };
            // Azada: las siegas y la vuelta, del muslo a la cabeza; el gancho, más bajo (engancha piernas y cintura)
            case HOE_REAP, HOE_REAP_BACK, HOE_SPIN -> new double[] { 0.3, 2.4 };
            case HOE_HOOK -> new double[] { 0.0, 1.9 };
            // Tridente: los barridos y el remolino, de la cintura a la cabeza; los de arriba abajo, casi todo el alto
            case TIDE_SWEEP_R, TIDE_SWEEP_L, TIDE_TWIRL -> new double[] { 0.3, 2.4 };
            case TIDE_STAB_LOW -> new double[] { -0.4, 1.3 };
            case TIDE_STAB_HIGH -> new double[] { 1.0, 3.3 };
            case TIDE_RISE -> new double[] { 0.1, 3.4 };
            case TIDE_CRASH -> new double[] { -0.4, 2.8 };
            case TIDE_AIR -> new double[] { -0.6, 2.4 };
            case TIDE_SLIDE -> index == 0 ? new double[] { -0.4, 1.4 } : new double[] { 0.2, 2.2 };
            case TIDE_GROUND_STAB -> new double[] { -0.6, 1.1 };
            // Escudo en la mano: los empujones, al cuerpo; la puerta, a la cabeza (y a lo que haya debajo)
            case SHIELD_EDGE, SHIELD_BACKHAND -> new double[] { 0.4, 2.2 };
            case SHIELD_DOOR -> new double[] { 0.2, 2.9 };
            case X_SLASH -> new double[] { 0.7, 2.4 };
            case OVERHEAD -> new double[] { 0.2, 2.8 };
            case RISING_SLASH -> new double[] { 0.1, 2.8 };
            // Desde la guardia y con escudo: el corte bajo a las piernas; el rompeguardias y el escudo, del cuerpo a la cabeza
            case LOW_CUT -> new double[] { -0.2, 1.1 };
            case GUARD_BREAKER, SHIELD_UPPER -> new double[] { 0.2, 2.6 };
            case POMMEL_STRIKE, SHIELD_BASH_HIT, SHIELD_CHARGE -> new double[] { 0.4, 2.2 };
            case JUMP_STAB -> new double[] { -0.2, 1.1 };
            // A mano: ganchos y codazo a la cabeza y el pecho; el uppercut y la patada alta suben desde abajo
            case HOOK, RIGHT_HOOK -> new double[] { 1.0, 2.0 };
            case ELBOW -> new double[] { 1.0, 1.9 };
            case DOUBLE_PALM -> new double[] { 0.6, 1.8 };
            case UPPERCUT -> new double[] { 0.6, 2.3 };
            case RISING_KICK -> new double[] { 0.2, 2.3 };
            case DROPKICK -> new double[] { 0.1, 1.4 };
            // La barrida deslizándose, a las piernas y la cintura; la patada en picado, de los pies hacia abajo hasta el pecho
            case SLIDE_KICK -> new double[] { -0.4, 1.1 };
            case DIVE_KICK -> new double[] { -0.6, 2.6 };
            // Estilo ágil: la frontal al cuerpo, la circular a la cintura, los barridos a las piernas
            case FRONT_KICK -> new double[] { 0.4, 1.5 };
            case ROUNDHOUSE -> new double[] { 0.5, 1.6 };
            case LOW_SWEEP -> new double[] { -0.2, 0.7 };
            case SPIN_SWEEP -> new double[] { -0.1, 0.9 };
            // La voltereta: primero la patada hacia arriba y, al caer, el barrido
            case BACKFLIP_KICK -> index == 0 ? new double[] { 0.8, 2.5 } : new double[] { 0.1, 1.2 };
            case AIR_SPIN_KICK -> new double[] { 0.4, 1.9 };
            // El estilo que fluye: el revés, del pecho a la cabeza; las patadas, de la cintura a la cabeza
            case BODY_SHOT -> new double[] { 0.3, 1.5 };
            case FLOW_BACKFIST -> new double[] { 0.8, 2.1 };
            case FLOW_CRESCENT, FLOW_HEEL -> new double[] { 0.6, 2.4 };
            case FLOW_SIDE_KICK -> new double[] { 0.4, 1.8 };
            case FLOW_BUTTERFLY -> new double[] { 0.2, 2.4 };
            // Según hacia dónde se mira: hacia arriba, por encima de la cabeza (enemigos altos o voladores); hacia abajo, a ras de
            // suelo (enemigos pequeños, piernas). El tajo en el aire, en diagonal: casi todo el alto
            case SKY_SLASH -> new double[] { 1.0, 4.2 };
            case SKY_UPPERCUT -> new double[] { 1.0, 3.6 };
            // El barrido al cielo en el aire: desde la cintura hasta bien por encima de la cabeza (lo que vuela o salta encima)
            case AIR_RISING -> new double[] { 0.6, 5.0 };
            case GROUND_SLASH, HAMMER_FIST -> new double[] { -0.4, 1.0 };
            case AIR_SLASH -> new double[] { 0.0, 2.6 };
            // El barrido con dash: a media altura (de la cintura al cuello). Un mob pequeño o uno tirado en el suelo apenas
            // llega a la franja
            case DASH_SLASH -> new double[] { 1.0, 2.0 };
            // Los remates al suelo (a un derribado o tirado): a ras de suelo; la palada, algo más alta (levanta). Los lanzadores de las
            // herramientas, del pecho hasta bien por encima de la cabeza (también lo que salta)
            case GROUND_STOMP, GROUND_POUND, JUMP_STOMP -> new double[] { -0.6, 0.9 };
            case GROUND_TOE_KICK, GROUND_PUNT -> new double[] { -0.5, 1.0 };
            case GROUND_STAB, AXE_GROUND_CHOP, PICK_GROUND_STRIKE, HOE_GROUND_STRIKE, SHIELD_CRUSH -> new double[] { -0.6, 1.1 };
            case SHOVEL_GROUND_SCOOP -> new double[] { -0.6, 1.4 };
            case PICK_UPPER, HOE_UPPER, SHIELD_UPPERCUT -> new double[] { 0.6, 3.6 };
            case SHOVEL_UPPER -> new double[] { 0.4, 3.6 };
            // La estocada en picado: lo que haya debajo (FistTargets.findBelow)
            case PLUNGE -> new double[] { -2.0, 1.0 };
            // (el martillazo y el pisotón van hacia donde se mira, con su propia regla: FistTargets.findAir)
            default -> new double[] { -0.5, 2.8 };
        };
    }

    // El punto al que apunta un golpe recto (bloques sobre los pies de quien golpea): el pecho del enemigo señalado o, si no
    // hay, el punto hacia el que mira a un poco menos de su alcance
    public static double aimHeight(LivingEntity player, Strike strike, int hint) {
        if (hint >= 0 && player.level().getEntity(hint) instanceof LivingEntity target) {
            double chest = target.getY() + target.getBbHeight() * 0.62;
            return Mth.clamp(chest - player.getY(), AIM_MIN, AIM_MAX);
        }
        double reach = strike.kind == Strike.Kind.SWORD ? Config.SWORD_REACH.get() : Config.FIST_REACH.get();
        double distance = reach * 0.8;
        // (en Minecraft, pitch positivo = mirando hacia abajo)
        double y = EYES - Math.tan(Math.toRadians(Mth.clamp(player.getXRot(), -60.0f, 60.0f))) * distance;
        return Mth.clamp(y, AIM_MIN, AIM_MAX);
    }

    // Altura de cada estocada de la ráfaga respecto al punto apuntado
    public static double flurryOffset(int index) {
        return FLURRY_OFFSETS[Mth.clamp(index, 0, FLURRY_OFFSETS.length - 1)];
    }

    // La franja del impacto número "index", en alturas del MUNDO: {desde, hasta}
    public static double[] band(LivingEntity player, Strike strike, int index, int hint) {
        double low;
        double high;
        if (isAimed(strike)) {
            double center = aimHeight(player, strike, hint) + (strike == Strike.FLURRY ? flurryOffset(index) : 0.0);
            double half = strike == Strike.FLURRY ? FLURRY_HALF : AIMED_HALF;
            low = center - half;
            high = center + half;
        } else {
            double[] fixed = fixedBand(strike, index);
            low = fixed[0];
            high = fixed[1];
        }
        return new double[] { player.getY() + low, player.getY() + high };
    }

    // Altura del golpe (sobre los pies): el centro de su franja. Es donde sale el destello del impacto
    public static double impactHeight(LivingEntity player, Strike strike, int index, int hint) {
        double[] band = band(player, strike, index, hint);
        return (band[0] + band[1]) * 0.5 - player.getY();
    }

    // ¿El cuerpo de "target" pasa por la franja?
    public static boolean inBand(Entity target, double[] band) {
        return band == null || (target.getBoundingBox().maxY >= band[0] && target.getBoundingBox().minY <= band[1]);
    }
}
