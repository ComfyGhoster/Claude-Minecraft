package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// LA RÁFAGA ASCENDENTE (en el servidor, que decide los golpes). Con espada, soltando el giro o el gran giro mirando hacia arriba salen
// TRES TAJOS rápidos hacia arriba, en abanico sobre la cabeza, como el ataque aéreo hacia arriba de Link en Smash Bros:
//   1) de derecha a izquierda, 2) de izquierda a derecha, 3) uno vertical muy arriba con un saltito
// - golpea a lo que haya ENCIMA y DELANTE-ARRIBA (y también a lo que esté delante a la altura del pecho): sirve de antiaéreo
// - los dos primeros "ATRAPAN": el golpeado se queda clavado un instante y sube un poco hacia delante-arriba del jugador, así los tres
//   tajos conectan
// - el último remata: el normal lo empuja hacia arriba y atrás; el POTENTE (gran giro) lo LANZA por los aires (upFlurryLaunch). A un
//   jugador (PvP) lo derriba por los aires (Tumble.launchUp); a un mob tirado (Knockdown) lo levanta del suelo
// Los tiempos de cada tajo (SLASHES) los comparten la animación (client.SpinAnimations) y las estelas (client.SwingTrails)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class UpFlurry {
    // Ticks (desde que se suelta) en los que llega cada tajo, y lo que dura la animación entera
    private static final int[] SLASHES = { 3, 6, 10 };
    private static final int[] GREAT_SLASHES = { 3, 7, 12 };
    private static final int LENGTH = 17;
    private static final int GREAT_LENGTH = 20;
    // Alcance: de lado (bloques desde el centro del jugador hasta el borde del enemigo) y hacia arriba (sobre los pies). El último
    // tajo, vertical, llega más arriba pero menos de lado
    private static final double REACH = 2.9;
    private static final double GREAT_REACH = 3.9;
    private static final double HEIGHT = 4.2;
    private static final double GREAT_HEIGHT = 5.6;
    private static final double LAST_EXTRA_HEIGHT = 1.0;
    // Por debajo de esto (sobre los pies) no alcanza: los tajos van de la cintura para arriba
    private static final double LOW = 0.6;
    // Medio ángulo del abanico (grados a cada lado de donde mira): los dos primeros barren casi todo lo de delante y los lados; el vertical,
    // solo lo de delante. Lo que está casi encima (a menos de NEAR bloques de lado) cuenta siempre
    private static final double FAN_HALF_ANGLE = 110.0;
    private static final double LAST_HALF_ANGLE = 60.0;
    private static final double NEAR = 1.2;
    // El último tajo hace un 50 % más
    private static final float LAST_BONUS = 1.5f;
    // Pausa de impacto de los atrapados (y del que golpea) en los dos primeros tajos y en el último
    private static final int CATCH_STOP = 2;
    private static final int FINAL_STOP = 4;
    private static final int GREAT_FINAL_STOP = 5;

    // Una ráfaga en marcha. "start" se retrasa con cada pausa de impacto (como el giro), así los tajos siguientes llegan con la animación
    private static final class Flurry {
        int start;
        int next;
        final boolean great;
        final float facing;
        final ItemStack weapon;
        final float baseDamage;
        // Los que ya ha atrapado algún tajo (para no contarlos como "en el aire" por el empujón de la propia ráfaga)
        final Set<Integer> caught = new HashSet<>();

        Flurry(int start, boolean great, float facing, ItemStack weapon, float baseDamage) {
            this.start = start;
            this.great = great;
            this.facing = facing;
            this.weapon = weapon;
            this.baseDamage = baseDamage;
        }
    }

    private static final Map<ServerPlayer, Flurry> ACTIVE = new WeakHashMap<>();

    private UpFlurry() {
    }

    static void forget(ServerPlayer player) {
        ACTIVE.remove(player);
    }

    // Ticks en los que llega cada tajo (desde que se suelta)
    public static int[] slashTicks(boolean great) {
        return great ? GREAT_SLASHES : SLASHES;
    }

    // Lo que dura la animación entera (ticks)
    public static int lengthTicks(boolean great) {
        return great ? GREAT_LENGTH : LENGTH;
    }

    // ¿Sale la ráfaga en vez del giro? Espada (no hacha ni mazo, que tienen su golpe cargado; ni la patada), activada y mirando arriba (con
    // margen: la mirada que llega al servidor puede ir algo por detrás)
    static boolean wants(ServerPlayer player) {
        return Config.UP_FLURRY.get() && player.getXRot() <= -(Config.UP_ATTACK_DEGREES.get() - 12.0);
    }

    static void start(ServerPlayer player, boolean great) {
        ItemStack weapon = player.getMainHandItem();
        Flurry flurry = new Flurry(player.server.getTickCount(), great, player.getYRot(), weapon,
                (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        ACTIVE.put(player, flurry);
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        player.resetAttackStrengthTicker();
        // El grito del giro (Comfy's Voice, si está)
        VoiceCompat.spinAttack(player, great);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (ACTIVE.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Flurry flurry = ACTIVE.get(player);
        if (flurry == null) {
            return;
        }
        if (!player.isAlive() || Downed.isDowned(player)) {
            ACTIVE.remove(player);
            return;
        }
        int[] slashes = slashTicks(flurry.great);
        int elapsed = player.server.getTickCount() - flurry.start;
        while (flurry.next < slashes.length && elapsed >= slashes[flurry.next]) {
            slash(player, flurry, flurry.next);
            flurry.next++;
            // (la pausa de impacto de este tajo retrasa los siguientes)
            elapsed = player.server.getTickCount() - flurry.start;
        }
        if (flurry.next >= slashes.length) {
            ACTIVE.remove(player);
        }
    }

    // Un tajo: "index" 0 (derecha a izquierda), 1 (izquierda a derecha) o 2 (el vertical, que remata)
    private static void slash(ServerPlayer player, Flurry flurry, int index) {
        ServerLevel level = player.serverLevel();
        boolean last = index == 2;
        boolean great = flurry.great;
        double reach = (great ? GREAT_REACH : REACH) * (last ? 0.85 : 1.0);
        double top = (great ? GREAT_HEIGHT : HEIGHT) + (last ? LAST_EXTRA_HEIGHT : 0.0);
        double cosLimit = Math.cos(Math.toRadians(last ? LAST_HALF_ANGLE : FAN_HALF_ANGLE));
        double yaw = Math.toRadians(flurry.facing);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        float multiplier = Config.UP_FLURRY_DAMAGE_MULTIPLIER.get().floatValue() * (last ? LAST_BONUS : 1.0f);
        if (great) {
            // (el potente crece como el gran giro sobre el giro)
            multiplier *= (float) (Config.GREAT_SPIN_DAMAGE_MULTIPLIER.get() / Math.max(0.1, Config.SPIN_DAMAGE_MULTIPLIER.get()));
        }
        DamageSource source = player.damageSources().playerAttack(player);
        double feet = player.getY();
        AABB area = new AABB(player.getX() - reach - 1.0, feet + LOW - 1.0, player.getZ() - reach - 1.0, player.getX() + reach + 1.0,
                feet + top, player.getZ() + reach + 1.0);
        List<LivingEntity> landed = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, t -> ServerSpin.canHit(player, t))) {
            AABB box = target.getBoundingBox();
            // De la cintura para arriba (lo que tenga alguna parte por encima de LOW) y hasta "top"
            if (box.maxY < feet + LOW || box.minY > feet + top) {
                continue;
            }
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist - target.getBbWidth() * 0.5 > reach) {
                continue;
            }
            // Delante o a los lados (lo de casi encima, siempre)
            if (dist > NEAR && (dx * fx + dz * fz) / dist < cosLimit) {
                continue;
            }
            boolean wasDown = Knockdown.isDown(target);
            // Antiaéreo: más daño al que ya estaba en el aire (saltando, cayendo encima) antes de que la ráfaga lo subiera
            boolean airborne = !target.onGround() && !target.isInWater() && !wasDown && !flurry.caught.contains(target.getId());
            float damage = EnchantmentHelper.modifyDamage(level, flurry.weapon, target, source, flurry.baseDamage) * multiplier;
            if (airborne) {
                damage *= Config.LAUNCHER_ANTI_AIR_MULTIPLIER.get().floatValue();
            }
            // Los tajos llegan más rápido que la invulnerabilidad de medio segundo que da Minecraft tras un golpe
            target.invulnerableTime = 0;
            if (!target.hurt(source, damage)) {
                continue;
            }
            landed.add(target);
            flurry.caught.add(target.getId());
            if (last) {
                finish(player, flurry, target, dx, dz, dist, wasDown);
            } else {
                catchUp(player, flurry, target, index);
            }
            EnchantmentHelper.doPostAttackEffects(level, target, source);
        }
        // El "fiu" de cada tajo (cada uno algo más agudo) y, en el último, un golpe fuerte
        float pitch = last ? 0.85f : index == 0 ? 1.25f : 1.4f;
        level.playSound(null, player.getX(), player.getY() + 1.5, player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                last ? 1.0f : 0.85f, pitch);
        if (last) {
            level.playSound(null, player.getX(), player.getY() + 1.5, player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS,
                    1.0f, great ? 0.7f : 0.85f);
            if (great) {
                level.playSound(null, player.getX(), player.getY() + 1.5, player.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS,
                        1.0f, 0.8f);
            }
        }
        if (!landed.isEmpty()) {
            level.playSound(null, player.getX(), player.getY() + 1.5, player.getZ(),
                    last ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, last ? 1.0f : 0.7f,
                    last ? 0.75f : 1.2f);
            int stop = last ? (great ? GREAT_FINAL_STOP : FINAL_STOP) : CATCH_STOP;
            // Clavados un instante (y el que golpea también, con su animación y su estela): los siguientes tajos se retrasan lo mismo
            ServerHitStop.impact(player, landed, stop, last ? 3 : 2, true, last ? 2.4 : 1.9);
            flurry.start += stop;
            // 1 de durabilidad por cada enemigo golpeado (si sigue con esa espada en la mano)
            if (player.getMainHandItem() == flurry.weapon) {
                flurry.weapon.hurtAndBreak(landed.size(), player, EquipmentSlot.MAINHAND);
            }
        }
    }

    // Los dos primeros tajos lo ATRAPAN: sin empujón hacia fuera; sube un poco y se acerca al punto de delante-arriba del jugador, donde
    // llegará el siguiente tajo (la pausa de impacto lo deja clavado antes y sale con este movimiento)
    private static void catchUp(ServerPlayer player, Flurry flurry, LivingEntity target, int index) {
        if (target instanceof Player || ServerFists.isBoss(target)) {
            // (a un jugador o a un jefe no se le mueve: solo recibe el golpe)
            return;
        }
        double yaw = Math.toRadians(flurry.facing);
        Vec3 anchor = player.position().add(-Math.sin(yaw) * 1.4, 0.0, Math.cos(yaw) * 1.4);
        double ax = Math.max(-0.22, Math.min(0.22, (anchor.x - target.getX()) * 0.3));
        double az = Math.max(-0.22, Math.min(0.22, (anchor.z - target.getZ()) * 0.3));
        double rise = flurry.great ? 0.3 : 0.24;
        // (al que ya está más alto que la cabeza del jugador se le sube menos, para que no se escape por arriba)
        if (target.getY() > player.getY() + 2.5) {
            rise *= 0.5;
        }
        target.setDeltaMovement(ax, Math.max(rise, target.getDeltaMovement().y * 0.3), az);
        target.hasImpulse = true;
        target.hurtMarked = true;
        target.resetFallDistance();
    }

    // El último tajo REMATA: el normal lo empuja hacia arriba y atrás; el potente lo LANZA por los aires
    private static void finish(ServerPlayer player, Flurry flurry, LivingEntity target, double dx, double dz, double dist,
            boolean wasDown) {
        double launch = Config.UP_FLURRY_LAUNCH.get();
        boolean launches = flurry.great && launch > 0.0;
        double ux = dist > 1.0E-3 ? dx / dist : -Math.sin(Math.toRadians(flurry.facing));
        double uz = dist > 1.0E-3 ? dz / dist : Math.cos(Math.toRadians(flurry.facing));
        double up = launches ? 0.62 + 0.38 * launch : 0.5;
        double out = launches ? 0.22 : 0.45;
        if (target instanceof ServerPlayer victim) {
            // PvP: el potente lo derriba por los aires (si se puede: no en creativo, no recién levantado...)
            if (!(launches && Tumble.launchUp(victim, player.position(), out, Math.min(1.2, up)))) {
                victim.knockback(0.5f, -ux, -uz);
                victim.hurtMarked = true;
            }
            return;
        }
        if (ServerFists.isBoss(target)) {
            target.knockback(0.4f, -ux, -uz);
            return;
        }
        // Un mob tirado (barrida, mazazo): el lanzador lo levanta del suelo
        if (wasDown) {
            Knockdown.end(target);
        }
        // (los grandes y pesados suben bastante menos)
        double weight = Knockdown.tooBig(target) ? 0.35 : 1.0;
        double resist = 1.0 - Math.min(1.0, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        double scale = weight * Math.max(0.35, resist);
        target.setDeltaMovement(ux * out * scale, up * scale, uz * out * scale);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    // (para las pruebas)
    public static boolean devActive(ServerPlayer player) {
        return ACTIVE.containsKey(player);
    }
}
