package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El escudo con aguante limitado. Cada golpe que el escudo bloquea de verdad se cuenta; al llegar al máximo (2 por defecto) el
// escudo se "agota": se baja, entra en cooldown (el mismo de Minecraft, como cuando un hacha lo desactiva) y el personaje
// empuja con él a los enemigos de delante. Todo lo decide el servidor
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerShield {
    // Ticks entre que se agota el escudo y el empujón: lo que tarda la animación en llegar al barrido
    private static final int BASH_DELAY_TICKS = 4;
    // Altura (bloques) por encima y por debajo de los pies en la que alcanza el empujón
    private static final double VERTICAL_REACH = 1.5;
    // El empujón alcanza hasta este coseno respecto a hacia dónde mira (0,2 = unos 78° a cada lado)
    private static final double CONE_COS = 0.2;

    private static final Map<ServerPlayer, State> STATES = new WeakHashMap<>();

    private ServerShield() {
    }

    static void forget(ServerPlayer player) {
        STATES.remove(player);
    }

    private static final class State {
        int blocks;
        int lastBlockTick;
        // El escudo acaba de agotarse: en el siguiente tick se baja y empieza el empujón
        boolean exhausted;
        // Cuándo hay que empujar (ticks del servidor), o -1
        int bashAt = -1;
    }

    // Se dispara en cada golpe que le llega a alguien, esté o no con escudo; "getBlocked" dice si Minecraft lo considera bloqueado
    @SubscribeEvent
    static void onShieldBlock(LivingShieldBlockEvent event) {
        // (bloquear con el escudo también abre la ventana del contraataque)
        if (event.getBlocked() && event.getEntity() instanceof ServerPlayer blocker) {
            ServerFists.noteBlocked(blocker);
        }
        if (!Config.SHIELD_LIMIT.get() || !(event.getEntity() instanceof ServerPlayer player) || !event.getBlocked()) {
            return;
        }
        int now = player.server.getTickCount();
        State state = STATES.computeIfAbsent(player, p -> new State());
        // Si pasó mucho desde el último bloqueo, el escudo "se recupera" y la cuenta vuelve a cero
        if (now - state.lastBlockTick > Config.toTicks(Config.SHIELD_RESET_SECONDS.get())) {
            state.blocks = 0;
        }
        state.lastBlockTick = now;
        state.blocks++;
        // (para shieldBlocks golpes; el siguiente lo rompe)
        if (state.blocks > Config.SHIELD_BLOCKS.get()) {
            // Aún no se baja el escudo: Minecraft todavía tiene que gastarle durabilidad a este golpe. Se hace en el siguiente tick
            state.blocks = 0;
            state.exhausted = true;
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        State state = STATES.get(player);
        if (state == null) {
            return;
        }
        if (!player.isAlive()) {
            STATES.remove(player);
            return;
        }
        int now = player.server.getTickCount();
        if (state.exhausted) {
            state.exhausted = false;
            exhaust(player, state, now);
        }
        if (state.bashAt >= 0 && now >= state.bashAt) {
            state.bashAt = -1;
            bash(player);
        }
    }

    // El empujón a lo de alrededor (también lo usa la guardia con los brazos cuando cede)
    static void pushAround(ServerPlayer player) {
        bash(player);
    }

    // Baja el escudo, lo deja en cooldown y avisa a todos de la animación
    private static void exhaust(ServerPlayer player, State state, int now) {
        InteractionHand hand = player.isUsingItem() ? player.getUsedItemHand() : InteractionHand.OFF_HAND;
        ItemStack shield = player.getItemInHand(hand);
        if (shield.isEmpty() || !shield.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK)) {
            // El escudo ya no está en esa mano (lo cambió en ese tick): se prueba la otra
            hand = hand == InteractionHand.OFF_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            shield = player.getItemInHand(hand);
            // (en ninguna de las dos: no hay nada que agotar; si no, se quedaba en espera la espada o lo que llevara)
            if (shield.isEmpty() || !shield.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK)) {
                return;
            }
        }
        player.getCooldowns().addCooldown(shield.getItem(), Config.toTicks(Config.SHIELD_COOLDOWN_SECONDS.get()));
        player.stopUsingItem();
        state.bashAt = now + BASH_DELAY_TICKS;
        // Brazo del escudo: la mano secundaria es el brazo contrario al principal
        boolean leftArm = hand == InteractionHand.OFF_HAND ? player.getMainArm() == HumanoidArm.RIGHT : player.getMainArm() == HumanoidArm.LEFT;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new ShieldBashPayload(player.getId(), leftArm));
        ServerLevel level = player.serverLevel();
        CombatFx.guardBreak(level, player.position().add(0.0, player.getBbHeight() * 0.65, 0.0), null, player, false);
    }

    // El empujón: lanza lejos a todo lo que haya delante, en un abanico de unos 156°, y lo aturde un momento
    private static void bash(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double radius = Config.SHIELD_BASH_RADIUS.get();
        Vec3 look = player.getViewVector(1.0f);
        double lookX = look.x;
        double lookZ = look.z;
        double lookLength = Math.sqrt(lookX * lookX + lookZ * lookZ);
        if (lookLength < 1.0E-4) {
            // Mirando recto arriba o abajo: se usa hacia dónde mira el cuerpo
            lookX = -Math.sin(Math.toRadians(player.getYRot()));
            lookZ = Math.cos(Math.toRadians(player.getYRot()));
            lookLength = 1.0;
        }
        lookX /= lookLength;
        lookZ /= lookLength;

        float damage = Config.SHIELD_BASH_DAMAGE.get().floatValue();
        java.util.List<LivingEntity> pushed = new java.util.ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius, VERTICAL_REACH, radius), target -> ServerSpin.canHit(player, target))) {
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            // Cuenta desde el borde de su cuerpo, no desde el centro
            if (distance - target.getBbWidth() * 0.5 > radius) {
                continue;
            }
            if (distance > 1.0E-4 && (dx * lookX + dz * lookZ) / distance < CONE_COS) {
                continue;
            }
            if (damage > 0.0f) {
                target.hurt(player.damageSources().playerAttack(player), damage);
            }
            // knockback empuja en dirección contraria a la que se le pasa: se le pasa la que va hacia quien empuja
            target.knockback(Config.SHIELD_BASH_KNOCKBACK.get().floatValue(), -dx, -dz);
            target.hurtMarked = true;
            pushed.add(target);
        }
        // Pausa de impacto: los empujados se quedan clavados un instante antes de salir volando
        ServerHitStop.impact(player, pushed, HitStopTimes.bash(), 2, true, 1.1);

        // Barrido en abanico delante, de un lado al otro, como el movimiento del escudo
        for (int i = -2; i <= 2; i++) {
            double angle = Math.toRadians(i * 30.0);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            double dirX = lookX * cos - lookZ * sin;
            double dirZ = lookX * sin + lookZ * cos;
            level.sendParticles(ParticleTypes.CLOUD, player.getX() + dirX * 1.2, player.getY() + 1.1, player.getZ() + dirZ * 1.2,
                    2, 0.05, 0.05, 0.05, 0.08);
        }
        // (Sin el barrido de partículas de Minecraft: el empujón dibuja su estela HD en los clientes, que enseña su alcance)
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.2f, 0.6f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 0.9f);
    }
}
