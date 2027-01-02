package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// A quién alcanza un golpe a mano. El golpe sale del CUERPO del jugador, no de la mira: alcanza a lo que esté delante de él
// (en un cono hacia donde mira, sin contar si mira arriba o abajo) y a menos de "reach" bloques entre el borde de su cuerpo
// y el del enemigo. Lo usan el servidor (para golpear) y el cliente (para saber si un clic es un golpe o picar un bloque)
public final class FistTargets {
    // Ángulo a cada lado de donde se mira: golpes a un enemigo y golpes que dan a todos los de delante
    private static final double SINGLE_CONE_DEGREES = 62.0;
    private static final double WIDE_CONE_DEGREES = 85.0;
    // Bloques por encima de la cabeza y por debajo de los pies a los que aún llega
    private static final double VERTICAL_REACH = 1.5;
    // El golpe llega unos ticks después del clic y el enemigo se mueve: se perdona algo de distancia
    private static final double LAG_TOLERANCE = 0.45;
    // Si el cliente señala un objetivo, vale hasta esta distancia extra y hasta este ángulo respecto a donde mira el cuerpo
    private static final double HINT_EXTRA_REACH = 1.0;
    private static final double HINT_MAX_ANGLE_DEGREES = 110.0;
    // Martillazo en el aire: ángulo alrededor de la mirada (también arriba y abajo) y algo más de alcance (cayendo, cuesta
    // más acertar la distancia justa)
    private static final double AIR_CONE_DEGREES = 68.0;
    // (más alcance hacia delante: la pierna se estira hacia delante al caer, así que no hace falta estar justo encima)
    private static final double AIR_EXTRA_REACH = 1.8;
    // Estocada en picado: hasta dónde llega hacia delante, además de justo debajo (la espada también se estira hacia delante)
    public static final double PLUNGE_FORWARD = 2.2;
    // Ángulo a cada lado de los golpes de espada: a un enemigo, a todos los de delante, cada estocada de la ráfaga y la estocada
    // del salto (muy estrecha, recta hacia delante)
    private static final double SINGLE_SWORD_CONE_DEGREES = 62.0;
    private static final double WIDE_SWORD_CONE_DEGREES = 90.0;
    private static final double FLURRY_CONE_DEGREES = 20.0;
    private static final double JUMP_STAB_CONE_DEGREES = 24.0;

    private FistTargets() {
    }

    // A quién alcanza el impacto número "index" de un golpe, con el objetivo señalado "hint" (-1 = ninguno). Lo usan el servidor
    // (que es quien golpea de verdad) y tu pantalla (para hacer la pausa de impacto en el momento justo, sin esperar al servidor):
    // así los dos deciden con las mismas reglas
    public static List<LivingEntity> forStrike(Player player, Strike strike, int index, int hint) {
        // El martillazo, hacia donde mira (también abajo), con su propia regla
        if (strike.power == Strike.Power.AIR_SMASH) {
            LivingEntity target = findAir(player);
            return target == null ? List.of() : List.of(target);
        }
        // Las estocadas van a un enemigo concreto; las de varios pinchazos, por turnos (StabAim)
        if (StabAim.directed(strike)) {
            LivingEntity target = StabAim.target(player, strike, index, hint);
            return target == null ? List.of() : List.of(target);
        }
        // Solo los que pasan por la altura del golpe (StrikeShape): del torso arriba, a las piernas, al punto apuntado...
        double[] band = StrikeShape.band(player, strike, index, hint);
        // (los dos en el aire, en un combo aéreo: la altura exacta del golpe no cuenta, van flotando)
        if (hint >= 0 && !player.onGround() && player.level().getEntity(hint) instanceof LivingEntity flying && !flying.onGround()
                && Math.abs(flying.getY() - player.getY()) < 2.5) {
            band = null;
        }
        if (strike.kind == Strike.Kind.SWORD) {
            boolean flurry = strike.power == Strike.Power.FLURRY;
            boolean leap = strike.power == Strike.Power.LEAP;
            double cone = leap ? JUMP_STAB_CONE_DEGREES
                    : flurry ? FLURRY_CONE_DEGREES : strike.wide ? WIDE_SWORD_CONE_DEGREES : SINGLE_SWORD_CONE_DEGREES;
            double reach = Config.SWORD_REACH.get() + strike.reachBonus;
            int angle = strike.impactAngle(index);
            return strike.isSwordSweep()
                    // (la vuelta de la azada alcanza todo alrededor; el barrido con dash llega delante como una espada normal: sale lanzado hacia ellos, y el servidor ve al
                    // jugador un poco por detrás mientras dura el dash)
                    ? findSweep(player, hint, strike == Strike.HOE_SPIN ? 360.0 : Config.SWORD_SWEEP_CONE.get(), strike == Strike.DASH_SLASH
                            ? Math.max(Config.SWORD_SWEEP_FORWARD_REACH.get(), Config.SWORD_REACH.get())
                            : Config.SWORD_SWEEP_FORWARD_REACH.get(),
                            Config.SWORD_SWEEP_SIDE_REACH.get(), angle, band)
                    : findWithHint(player, hint, cone, reach, angle, strike.wide, band);
        }
        // Lo que tiene delante del cuerpo (uno, o todos en los golpes amplios). La patada voladora no usa el objetivo señalado
        boolean dropkick = strike.power == Strike.Power.DROPKICK;
        // (la barrida deslizándose y la patada en picado llegan algo más lejos que un golpe normal)
        double reach = Config.FIST_REACH.get() + (strike == Strike.SLIDE_KICK ? 1.2 : strike == Strike.DIVE_KICK ? 1.0 : 0.0);
        return findWithHint(player, dropkick ? -1 : hint, strike.wide ? WIDE_CONE_DEGREES : SINGLE_CONE_DEGREES, reach, 0.0,
                strike.wide, band);
    }

    // La estocada en picado: todo lo que haya justo debajo y alrededor de donde cae (un cilindro de "radius" bloques, desde
    // "depth" bloques por debajo de los pies hasta la cintura). Lo usan el servidor (para golpear) y tu pantalla (para saber si
    // ya hay algo debajo y clavar la espada antes de tocar el suelo)
    public static List<LivingEntity> findBelow(Player player, double radius, double depth) {
        AABB own = player.getBoundingBox();
        // Un "cilindro alargado" hacia delante: se mide la distancia al segmento que va de los pies a PLUNGE_FORWARD bloques delante
        Vec3 look = player.getLookAngle();
        Vec3 ahead = new Vec3(look.x, 0.0, look.z);
        ahead = ahead.lengthSqr() > 1.0E-4 ? ahead.normalize().scale(PLUNGE_FORWARD) : Vec3.ZERO;
        AABB area = new AABB(player.getX() - radius, own.minY - depth, player.getZ() - radius, player.getX() + radius,
                own.minY + 1.0, player.getZ() + radius).expandTowards(ahead.x, 0.0, ahead.z);
        List<LivingEntity> hits = new ArrayList<>();
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, area, target -> canHit(player, target))) {
            double rx = target.getX() - player.getX();
            double rz = target.getZ() - player.getZ();
            double len2 = ahead.x * ahead.x + ahead.z * ahead.z;
            double t = len2 < 1.0E-6 ? 0.0 : Math.max(0.0, Math.min(1.0, (rx * ahead.x + rz * ahead.z) / len2));
            double dx = rx - ahead.x * t;
            double dz = rz - ahead.z * t;
            double edge = radius + target.getBbWidth() / 2.0;
            // (y que se vea: no a través del suelo, a lo que esté en una cueva justo debajo)
            if (dx * dx + dz * dz <= edge * edge && canSee(player, target)) {
                hits.add(target);
            }
        }
        return hits;
    }

    // Los enemigos alcanzados, de mejor a peor (más en el centro y más cerca primero). Con wide = false, solo el mejor
    public static List<LivingEntity> find(Player player, boolean wide) {
        return find(player, wide ? WIDE_CONE_DEGREES : SINGLE_CONE_DEGREES, Config.FIST_REACH.get(), 0.0, wide);
    }

    // Lo mismo con el ángulo a cada lado, el alcance y la dirección elegidos (grados a la izquierda de donde se mira): las
    // espadas lo usan con su alcance y la ráfaga de esgrima, para apuntar cada estocada a una dirección distinta
    public static List<LivingEntity> find(Player player, double coneDegrees, double reach, double offsetLeftDegrees, boolean wide) {
        return find(player, coneDegrees, reach, offsetLeftDegrees, wide, null);
    }

    // Lo mismo, solo con los que pasan por la franja de alturas "band" (del mundo: {desde, hasta}; null = cualquier altura)
    public static List<LivingEntity> find(Player player, double coneDegrees, double reach, double offsetLeftDegrees, boolean wide,
            double[] band) {
        Vec3 body = player.position();
        Vec3 look = player.getViewVector(1.0f);
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() < 1.0E-6) {
            // Mirando justo arriba o abajo: vale hacia donde está girado el cuerpo
            forward = Vec3.directionFromRotation(0.0f, player.getYRot());
        }
        forward = forward.normalize();
        if (offsetLeftDegrees != 0.0) {
            // Girar hacia la izquierda es restar al "yaw" de Minecraft
            double turn = Math.toRadians(-offsetLeftDegrees);
            double cos = Math.cos(turn);
            double sin = Math.sin(turn);
            forward = new Vec3(forward.x * cos - forward.z * sin, 0.0, forward.x * sin + forward.z * cos);
        }
        double cone = Math.cos(Math.toRadians(coneDegrees));
        double ownRadius = player.getBbWidth() / 2.0;
        AABB own = player.getBoundingBox();
        reach += LAG_TOLERANCE;
        // Hasta dónde llega hacia arriba y hacia abajo: lo normal, o más si la franja del golpe sube más (el tajo al cielo)
        double up = band == null ? VERTICAL_REACH : Math.max(VERTICAL_REACH, band[1] - own.maxY);
        double down = band == null ? VERTICAL_REACH : Math.max(VERTICAL_REACH, own.minY - band[0]);
        AABB area = own.inflate(reach + 1.0, 0.0, reach + 1.0).expandTowards(0.0, up, 0.0).expandTowards(0.0, -down, 0.0);

        List<LivingEntity> hits = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, area, target -> canHit(player, target))) {
            AABB box = target.getBoundingBox();
            // A la altura del cuerpo (con un margen por arriba y por abajo)
            if (box.minY > own.maxY + up || box.maxY < own.minY - down || !StrikeShape.inBand(target, band)) {
                continue;
            }
            Vec3 flat = new Vec3(target.getX() - body.x, 0.0, target.getZ() - body.z);
            double gap = Math.max(0.0, flat.length() - target.getBbWidth() / 2.0 - ownRadius);
            if (gap > reach) {
                continue;
            }
            // Pegado al cuerpo cuenta siempre; si no, tiene que estar delante
            double alignment = flat.lengthSqr() < 1.0E-4 ? 1.0 : flat.normalize().dot(forward);
            if (gap > 0.15 && alignment < cone) {
                continue;
            }
            if (!canSee(player, target)) {
                continue;
            }
            double score = (1.0 - alignment) * 4.0 + gap;
            int at = 0;
            while (at < scores.size() && scores.get(at) <= score) {
                at++;
            }
            hits.add(at, target);
            scores.add(at, score);
        }
        return wide || hits.isEmpty() ? hits : List.of(hits.get(0));
    }

    // Los que alcanza un golpe cuando el cliente ha señalado un objetivo (el enemigo fijado o el más cercano delante). Si vale
    // (vivo, golpeable, a menos de "reach" + un margen, y no a la espalda), va primero y el golpe le llega aunque el cono no lo
    // alcance del todo; en los golpes amplios, además, los que ya alcanzaría el cono. Si no vale, solo cuenta el cono.
    public static List<LivingEntity> findWithHint(Player player, int hintId, double coneDegrees, double reach,
            double offsetLeftDegrees, boolean wide) {
        return findWithHint(player, hintId, coneDegrees, reach, offsetLeftDegrees, wide, null);
    }

    public static List<LivingEntity> findWithHint(Player player, int hintId, double coneDegrees, double reach,
            double offsetLeftDegrees, boolean wide, double[] band) {
        List<LivingEntity> hits = find(player, coneDegrees, reach, offsetLeftDegrees, wide, band);
        if (hintId < 0 || !(player.level().getEntity(hintId) instanceof LivingEntity hint) || !canHit(player, hint)
                || !StrikeShape.inBand(hint, band)) {
            return hits;
        }
        if (hits.contains(hint)) {
            // Ya le alcanzaba: que sea el primero
            List<LivingEntity> sorted = new ArrayList<>(hits);
            sorted.remove(hint);
            sorted.add(0, hint);
            return wide ? sorted : List.of(hint);
        }
        Vec3 flat = new Vec3(hint.getX() - player.getX(), 0.0, hint.getZ() - player.getZ());
        double gap = Math.max(0.0, flat.length() - hint.getBbWidth() / 2.0 - player.getBbWidth() / 2.0);
        AABB own = player.getBoundingBox();
        AABB box = hint.getBoundingBox();
        // (con franja de alturas, ya se comprobó arriba que pasa por ella: el tajo al cielo llega más alto que lo normal)
        boolean sameHeight = band != null || (box.minY <= own.maxY + VERTICAL_REACH && box.maxY >= own.minY - VERTICAL_REACH);
        if (gap > reach + LAG_TOLERANCE + HINT_EXTRA_REACH || !sameHeight || !canSee(player, hint)) {
            return hits;
        }
        Vec3 look = player.getViewVector(1.0f);
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() > 1.0E-6 && flat.lengthSqr() > 1.0E-4
                && flat.normalize().dot(forward.normalize()) < Math.cos(Math.toRadians(HINT_MAX_ANGLE_DEGREES))) {
            return hits;
        }
        List<LivingEntity> result = new ArrayList<>(wide ? hits : List.of());
        result.add(0, hint);
        return result;
    }

    // Barrido de espada: alcanza en una ELIPSE alrededor del cuerpo, corta hacia delante (forwardReach) y larga hacia los
    // costados (sideReach), dentro de un cono muy abierto. El objetivo señalado solo va primero si ya está dentro de la elipse
    // (así el barrido no gana alcance hacia delante)
    public static List<LivingEntity> findSweep(Player player, int hintId, double coneDegrees, double forwardReach,
            double sideReach, double offsetLeftDegrees, double[] band) {
        List<LivingEntity> candidates = find(player, coneDegrees, Math.max(sideReach, forwardReach), offsetLeftDegrees, true, band);
        Vec3 look = player.getViewVector(1.0f);
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() < 1.0E-6) {
            forward = Vec3.directionFromRotation(0.0f, player.getYRot());
        }
        forward = forward.normalize();
        double turn = Math.toRadians(-offsetLeftDegrees);
        forward = new Vec3(forward.x * Math.cos(turn) - forward.z * Math.sin(turn), 0.0,
                forward.x * Math.sin(turn) + forward.z * Math.cos(turn));
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        double ownRadius = player.getBbWidth() / 2.0;
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity target : candidates) {
            Vec3 flat = new Vec3(target.getX() - player.getX(), 0.0, target.getZ() - player.getZ());
            double distance = flat.length();
            double gap = Math.max(0.0, distance - target.getBbWidth() / 2.0 - ownRadius);
            double ellipse = sideReach;
            if (distance > 1.0E-4) {
                double f = flat.dot(forward) / distance;
                double s = flat.dot(right) / distance;
                // Radio de la elipse en esa dirección (si queda detrás, se usa el lado)
                double fr = Math.max(0.0, f) / forwardReach;
                double sr = s / sideReach;
                ellipse = 1.0 / Math.sqrt(fr * fr + sr * sr);
            }
            if (gap <= ellipse + LAG_TOLERANCE) {
                result.add(target);
            }
        }
        if (hintId >= 0 && player.level().getEntity(hintId) instanceof LivingEntity hint && result.remove(hint)) {
            result.add(0, hint);
        }
        return result;
    }

    // ¿Se ve al objetivo? Basta con ver su cabeza, su centro o sus pies (así no falla con losas, mobs bajos ni escalones)
    public static boolean canSee(Player player, LivingEntity target) {
        Vec3 from = player.getEyePosition();
        AABB box = target.getBoundingBox();
        double[] heights = { target.getEyeY(), box.getCenter().y, box.minY + 0.25 };
        for (double y : heights) {
            Vec3 to = new Vec3(target.getX(), y, target.getZ());
            if (player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                    .getType() == HitResult.Type.MISS) {
                return true;
            }
        }
        return false;
    }

    // El martillazo en el aire: el enemigo hacia donde se mira, contando arriba y abajo (para caer encima de él), con la
    // distancia de borde a borde de los cuerpos. Uno solo: el más en el centro y más cerca
    public static LivingEntity findAir(Player player) {
        double reach = Config.FIST_REACH.get() + AIR_EXTRA_REACH;
        AABB own = player.getBoundingBox();
        Vec3 center = own.getCenter();
        Vec3 look = player.getViewVector(1.0f);
        double cone = Math.cos(Math.toRadians(AIR_CONE_DEGREES));
        double ownRadius = player.getBbWidth() / 2.0;
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, own.inflate(reach + 1.0),
                target -> canHit(player, target))) {
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(center);
            double gap = Math.max(0.0, toTarget.length() - target.getBbWidth() / 2.0 - ownRadius);
            if (gap > reach) {
                continue;
            }
            double alignment = toTarget.lengthSqr() < 1.0E-4 ? 1.0 : toTarget.normalize().dot(look);
            if ((gap > 0.3 && alignment < cone) || !player.hasLineOfSight(target)) {
                continue;
            }
            double score = (1.0 - alignment) * 4.0 + gap;
            if (score < bestScore) {
                bestScore = score;
                best = target;
            }
        }
        return best;
    }

    // Como el barrido de Minecraft: nada de uno mismo, sus aliados, sus mascotas ni los soportes de armadura "marcador";
    // a otros jugadores solo si se les puede hacer daño (en el servidor, eso incluye si el PvP está activado)
    public static boolean canHit(Player player, LivingEntity target) {
        if (target == player || !target.isAlive() || !target.isAttackable() || target.isSpectator() || player.isAlliedTo(target)) {
            return false;
        }
        if (target instanceof ArmorStand stand && stand.isMarker()) {
            return false;
        }
        if (target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        return !(target instanceof Player other) || player.canHarmPlayer(other);
    }
}
