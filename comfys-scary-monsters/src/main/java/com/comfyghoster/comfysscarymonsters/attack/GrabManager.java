package com.comfyghoster.comfysscarymonsters.attack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.GrabStatePayload;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El agarre (lado del servidor). Un zombi que acierta su salto se te engancha:
// - no puedes andar ni saltar (velocidad y salto a 0 con un modificador de atributos, que el juego manda solo a tu cliente)
// - el zombi queda pegado delante de donde vino, mirándote, y te muerde cada pocos segundos
// - otros zombis SÍ pueden pegarte; tú NO puedes atacar ni usar nada (solo forcejear)
// - el zombi va MONTADO encima de tu cabeza (es tu "jinete" de verdad: así se mueve contigo sin tirones), tapándote la cara
// - tu cliente añade el resto (GrabClient): cámara que tiembla, sacudidas de la cabeza, te zarandea de lado a lado, brazos arriba
// - pulsando saltar MUY rápido llenas una barra; si paras un momento se vacía deprisa. Al llenarla te lo quitas de encima
// - también te suelta si alguien (otro jugador, Asha...) le da un buen golpe
public final class GrabManager {
    private static final ResourceLocation HOLD_ID = ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "grabbed");
    // Si no se pudiera montar (otro mod lo impide), se queda delante a esta distancia como antes
    private static final double HOLD_DISTANCE = 0.65;
    // La barra se vacía despacio mientras pulsas seguido (0,006/tick ≈ 12 %/s) y deprisa si llevas un momento sin pulsar
    // (más de FAST_DECAY_AFTER ticks = 0,2 s: 0,03/tick ≈ 60 %/s)
    private static final float SLOW_DECAY_PER_TICK = 0.006F;
    private static final float FAST_DECAY_PER_TICK = 0.03F;
    private static final int FAST_DECAY_AFTER = 4;
    // Pulsaciones como mucho por tick de agarre, sumando todos los mensajes que lleguen (nadie pulsa más rápido que eso)
    private static final int MAX_PRESSES_PER_TICK = 3;
    // Por seguridad, ningún agarre dura más de esto (30 s)
    private static final int MAX_TICKS = 20 * 30;
    // Tras soltarte, este tiempo sin que te puedan volver a agarrar (3 s)
    private static final int IMMUNITY_TICKS = 60;
    public static final int STAGGER_TICKS = 20;
    // Al soltarse: animación del jugador (MobAnim.THROW_OFF) y el tick de esa animación en que sale volando el zombi
    public static final int THROW_ANIM_TICKS = 16;
    public static final int THROW_AT_TICK = 5;
    // Fuerza del lanzamiento: hacia delante y hacia arriba (≈ 6 bloques; con 1,1 llegaba a 10, medido en una prueba)
    private static final double THROW_SPEED = 0.65;
    private static final double THROW_LIFT = 0.4;
    // Un golpe de otro de al menos esto le hace soltarte
    private static final float SHOVE_DAMAGE = 3.0F;

    private static final class Grab {
        ServerPlayer player;
        Mob zombie;
        // Dirección horizontal de ti hacia el zombi (por dónde te agarró)
        Vec3 dir;
        long start;
        float progress;
        int biteTicks;
        float sentProgress = -1.0F;
        long lastPress;
        // Pulsaciones ya contadas en este agarre (para que un cliente tramposo no se suelte mandando muchos mensajes)
        int presses;
        // ¿Va montado encima del jugador?
        boolean riding;
        // Cuándo lo lanza el jugador tras soltarse (0 = todavía no se ha soltado)
        long throwAt;
        // Con Comfy's Combat: cómo se lo quita según su arma (ver CombatCompat.shakeOff); null = el gesto de siempre
        double[] shake;
    }

    // Agarres en curso, por jugador
    private static final Map<UUID, Grab> GRABS = new HashMap<>();
    private static final Map<UUID, Long> IMMUNE_UNTIL = new HashMap<>();

    private GrabManager() {
    }

    public static boolean isGrabbed(Player player) {
        return GRABS.containsKey(player.getUUID());
    }

    public static boolean isGrabbing(Mob zombie) {
        for (Grab grab : GRABS.values()) {
            if (grab.zombie == zombie) {
                return true;
            }
        }
        return false;
    }

    // ¿Se puede agarrar a este jugador ahora?
    public static boolean canGrab(ServerPlayer player) {
        if (!Config.GRAB_ENABLED.get() || isGrabbed(player) || !player.isAlive() || player.isCreative() || player.isSpectator()
                || player.isPassenger() || player.isVehicle() || player.isFallFlying() || CombatCompat.inDuel(player)) {
            return false;
        }
        Long immune = IMMUNE_UNTIL.get(player.getUUID());
        return immune == null || player.level().getGameTime() >= immune;
    }

    public static void start(ServerPlayer player, Mob zombie) {
        Vec3 dir = new Vec3(zombie.getX() - player.getX(), 0.0, zombie.getZ() - player.getZ());
        if (dir.lengthSqr() < 1.0E-4) {
            Vec3 look = player.getViewVector(1.0F);
            dir = new Vec3(look.x, 0.0, look.z);
        }
        Grab grab = new Grab();
        grab.player = player;
        grab.zombie = zombie;
        grab.dir = dir.normalize();
        grab.start = player.level().getGameTime();
        // El primer mordisco llega rápido
        grab.biteTicks = 12;
        grab.lastPress = grab.start;
        GRABS.put(player.getUUID(), grab);

        holdPlayer(player, true);
        player.setSprinting(false);
        // Si estaba comiendo, tensando el arco, con el escudo... lo suelta
        player.stopUsingItem();
        // Se te sube encima: pasa a ser tu "jinete" (dónde exactamente lo dice mixin/EntityRiderSeatMixin)
        grab.riding = zombie.startRiding(player, true);
        if (grab.riding) {
            tellRiderToSelf(player);
        } else {
            placeZombie(grab);
        }
        MobAnimPayload.send(zombie, MobAnim.GRAB, MAX_TICKS);
        MobAnimPayload.send(player, MobAnim.GRABBED, MAX_TICKS);
        sync(grab, true);
        zombie.playSound(ModSounds.ZOMBIE_GROWL.get(), 1.8F, 1.1F);
    }

    // Cada tick del servidor: mantiene pegado al zombi, vacía la barra poco a poco y muerde
    public static void onServerTick(ServerTickEvent.Post event) {
        if (GRABS.isEmpty()) {
            return;
        }
        for (Grab grab : new ArrayList<>(GRABS.values())) {
            if (!stillValid(grab)) {
                release(grab, false);
                continue;
            }
            if (grab.riding) {
                if (grab.zombie.getVehicle() != grab.player) {
                    // Algo lo ha bajado de encima (otro mod, un portal...): se acabó el agarre
                    release(grab, false);
                    continue;
                }
            } else {
                placeZombie(grab);
            }
            long now = grab.player.level().getGameTime();
            if (grab.throwAt > 0) {
                // Ya se ha soltado: está agarrándolo de la cabeza para lanzarlo (sin mordiscos ni barra)
                if (now >= grab.throwAt) {
                    release(grab, true, true);
                }
                continue;
            }
            float decay = now - grab.lastPress > FAST_DECAY_AFTER ? FAST_DECAY_PER_TICK : SLOW_DECAY_PER_TICK;
            grab.progress = Math.max(0.0F, grab.progress - decay);
            if (--grab.biteTicks <= 0) {
                grab.biteTicks = Math.max(5, Mth.floor(Config.GRAB_BITE_SECONDS.get() * 20.0));
                bite(grab);
            }
            sync(grab, false);
        }
    }

    // El cliente avisa de que has pulsado saltar N veces
    public static void onEscapePresses(ServerPlayer player, int presses) {
        Grab grab = GRABS.get(player.getUUID());
        if (grab == null || grab.throwAt > 0) {
            return;
        }
        // (se cuenta desde que empezó el agarre, no en este tick: con mala conexión llegan varios mensajes juntos y son legítimos)
        long ticks = Math.max(0L, player.level().getGameTime() - grab.start) + 1L;
        int allowed = (int) Math.min(MAX_PRESSES_PER_TICK * ticks, Integer.MAX_VALUE) - grab.presses;
        int count = Math.min(Mth.clamp(presses, 0, MAX_PRESSES_PER_TICK), allowed);
        if (count <= 0) {
            return;
        }
        grab.presses += count;
        grab.lastPress = player.level().getGameTime();
        grab.progress += count / (float) Config.GRAB_ESCAPE_PRESSES.get();
        if (grab.progress >= 1.0F) {
            startThrow(grab);
        } else {
            sync(grab, true);
        }
    }

    // ¡Se ha soltado! El jugador sube los brazos, agarra al zombi de la cabeza y, THROW_AT_TICK después, lo lanza lejos.
    // Mientras tanto sigue quieto (los brazos están ocupados) pero el zombi ya no muerde
    private static void startThrow(Grab grab) {
        grab.progress = 1.0F;
        grab.shake = CombatCompat.shakeOff(grab.player);
        grab.throwAt = grab.player.level().getGameTime() + (grab.shake != null ? Math.max(1, (int) grab.shake[0]) : THROW_AT_TICK);
        sync(grab, true);
        // (con Combat, el gesto es suyo: cada arma a su manera)
        MobAnimPayload.send(grab.player, grab.shake != null ? MobAnim.NONE : MobAnim.THROW_OFF, grab.shake != null ? 0 : THROW_ANIM_TICKS);
        grab.zombie.playSound(SoundEvents.ZOMBIE_HURT, 1.0F, 1.2F);
    }

    // Lo llama LungeGoal si su tarea se corta por otra cosa (p. ej. el zombi muere)
    public static void releaseZombie(Mob zombie) {
        for (Grab grab : new ArrayList<>(GRABS.values())) {
            if (grab.zombie == zombie) {
                release(grab, false);
            }
        }
    }

    // Mientras te agarra, nada te empuja (ni sus mordiscos ni los golpes de otros): te tiene sujeto
    public static void onKnockback(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide() && isGrabbed(player)) {
            event.setCanceled(true);
        }
    }

    // Si alguien que no eres tú le da un buen golpe al zombi que te agarra, te suelta
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity hurt = event.getEntity();
        if (hurt.level().isClientSide() || !(hurt instanceof Mob mob) || event.getNewDamage() < SHOVE_DAMAGE) {
            return;
        }
        for (Grab grab : new ArrayList<>(GRABS.values())) {
            if (grab.zombie == mob && event.getSource().getEntity() != grab.player) {
                release(grab, true);
            }
        }
    }

    // Agarrado no puedes atacar, romper, usar objetos ni interactuar: solo forcejear (pulsar saltar)
    public static void register(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(net.neoforged.neoforge.event.entity.player.AttackEntityEvent.class, event -> blockIfGrabbed(event.getEntity(), event));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.class, event -> blockIfGrabbed(event.getEntity(), event));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, event -> blockIfGrabbed(event.getEntity(), event));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem.class, event -> blockIfGrabbed(event.getEntity(), event));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract.class, event -> blockIfGrabbed(event.getEntity(), event));
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific.class, event -> blockIfGrabbed(event.getEntity(), event));
        // Con un zombi encima, el daño que te hace CUALQUIER entidad (otros zombis, esqueletos, el propio mordisco...) es menor
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, GrabManager::reduceDamageWhileGrabbed);
    }

    // Agarrado, el daño que viene de una entidad se reduce grabDamageReduction (40 % por defecto). No el del entorno (caídas, fuego,
    // lava...): solo el de entidades
    private static void reduceDamageWhileGrabbed(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && !player.level().isClientSide() && isGrabbed(player)
                && event.getSource().getEntity() != null) {
            event.setAmount(event.getAmount() * (1.0f - Config.GRAB_DAMAGE_REDUCTION.get().floatValue()));
        }
    }

    private static void blockIfGrabbed(Player player, net.neoforged.bus.api.ICancellableEvent event) {
        if (!player.level().isClientSide() && isGrabbed(player)) {
            event.setCanceled(true);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Grab grab = GRABS.get(event.getEntity().getUUID());
        if (grab != null) {
            release(grab, false);
        }
        IMMUNE_UNTIL.remove(event.getEntity().getUUID());
    }

    // Al cerrar el mundo
    public static void clear() {
        GRABS.clear();
        IMMUNE_UNTIL.clear();
    }

    // ---- Interno

    private static boolean stillValid(Grab grab) {
        ServerPlayer player = grab.player;
        Mob zombie = grab.zombie;
        return Config.GRAB_ENABLED.get() && zombie.isAlive() && !zombie.isRemoved() && player.isAlive() && !player.isRemoved()
                && !player.isCreative() && !player.isSpectator() && zombie.level() == player.level()
                && zombie.distanceToSqr(player) < 3.0 * 3.0 && player.level().getGameTime() - grab.start < MAX_TICKS;
    }

    // Coloca al zombi delante de ti (por donde te agarró), mirándote
    private static void placeZombie(Grab grab) {
        Vec3 pos = grab.player.position().add(grab.dir.scale(HOLD_DISTANCE));
        // Mira en la dirección contraria a "dir" (hacia ti). En Minecraft, mirar hacia (x, z) es yaw = atan2(-x, z)
        float yaw = (float) (Mth.atan2(grab.dir.x, -grab.dir.z) * Mth.RAD_TO_DEG);
        Mob zombie = grab.zombie;
        zombie.moveTo(pos.x, pos.y, pos.z, yaw, 0.0F);
        zombie.setYHeadRot(yaw);
        zombie.setYBodyRot(yaw);
        zombie.setDeltaMovement(Vec3.ZERO);
        zombie.getNavigation().stop();
    }

    private static void bite(Grab grab) {
        double damage = Config.GRAB_DAMAGE.get();
        if (damage > 0.0) {
            grab.player.hurt(grab.player.damageSources().mobAttack(grab.zombie), (float) damage);
        }
        grab.zombie.playSound(ModSounds.ZOMBIE_BITE.get(), 1.0F, 0.9F + grab.zombie.getRandom().nextFloat() * 0.2F);
    }

    // Le cuenta a tu cliente cómo va la barra (si ha cambiado, o siempre con force)
    private static void sync(Grab grab, boolean force) {
        if (force || Math.abs(grab.progress - grab.sentProgress) > 0.02F) {
            grab.sentProgress = grab.progress;
            PacketDistributor.sendToPlayer(grab.player, new GrabStatePayload(grab.zombie.getId(), grab.progress));
        }
    }

    private static void release(Grab grab, boolean shove) {
        release(grab, shove, false);
    }

    // Fin del agarre.
    // - shove = alguien te lo ha quitado de encima (otro jugador, Asha...): sale despedido hacia atrás y se tambalea
    // - thrown = te lo has quitado TÚ: lo lanzas hacia delante por encima de tu cabeza, lejos (≈ 5-6 bloques)
    private static void release(Grab grab, boolean shove, boolean thrown) {
        ServerPlayer player = grab.player;
        Mob zombie = grab.zombie;
        GRABS.remove(player.getUUID());
        holdPlayer(player, false);
        PacketDistributor.sendToPlayer(player, new GrabStatePayload(-1, 0.0F));
        // Si lo has lanzado tú, tu animación de lanzarlo sigue hasta el final; si no, se corta
        if (!player.isRemoved() && !thrown) {
            MobAnimPayload.send(player, MobAnim.NONE, 0);
        }
        IMMUNE_UNTIL.put(player.getUUID(), player.level().getGameTime() + IMMUNITY_TICKS);
        if (zombie.getVehicle() == player) {
            zombie.stopRiding();
        }
        // (siempre, también si lo bajó otra cosa: si no, en tu pantalla se quedaría sentado en tu cabeza sin hacer nada)
        if (grab.riding) {
            tellRiderToSelf(player);
        }
        if (zombie.isAlive() && !zombie.isRemoved()) {
            Vec3 look = player.getViewVector(1.0F);
            Vec3 forward = new Vec3(look.x, 0.0, look.z);
            forward = forward.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : forward.normalize();
            if (thrown) {
                // Sale de encima de tu cabeza, por delante, y vuela agitando los brazos
                zombie.moveTo(player.getX() + forward.x * 0.6, player.getY() + 1.3, player.getZ() + forward.z * 0.6,
                        zombie.getYRot(), 0.0F);
                if (grab.shake != null) {
                    // Hacia donde va el golpe de su arma (la izquierda de "forward" es (z, -x))
                    double ahead = grab.shake[1];
                    double left = grab.shake[3];
                    zombie.setDeltaMovement(forward.x * ahead + forward.z * left, grab.shake[2], forward.z * ahead - forward.x * left);
                    CombatCompat.shakeImpact(player, zombie);
                } else {
                    zombie.setDeltaMovement(forward.x * THROW_SPEED, THROW_LIFT, forward.z * THROW_SPEED);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                            player.getSoundSource(), 1.0F, 0.8F);
                }
                zombie.hurtMarked = true;
                MobAnimPayload.send(zombie, MobAnim.STAGGER, STAGGER_TICKS + 8);
            } else if (shove) {
                // Te lo quitan de encima: sale despedido hacia atrás (detrás de ti) y se tambalea
                Vec3 back = forward.scale(-1.0);
                if (grab.riding) {
                    zombie.moveTo(player.getX() + back.x * 0.7, player.getY() + 0.6, player.getZ() + back.z * 0.7,
                            zombie.getYRot(), 0.0F);
                }
                zombie.setDeltaMovement(back.x * 0.6, 0.35, back.z * 0.6);
                zombie.hurtMarked = true;
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                        player.getSoundSource(), 1.0F, 0.9F);
                MobAnimPayload.send(zombie, MobAnim.STAGGER, STAGGER_TICKS);
            } else {
                MobAnimPayload.send(zombie, MobAnim.NONE, 0);
            }
        }
    }

    // Cuando cambia quién va montado en quién, Minecraft se lo cuenta solo a los DEMÁS jugadores que te ven, nunca a ti
    // (en vanilla un jugador nunca lleva jinetes). Y a un mob que va montado el servidor ya no le manda posiciones: tu
    // cliente lo dejaría congelado donde te agarró. Así que te lo contamos también a ti
    private static void tellRiderToSelf(ServerPlayer player) {
        if (player.connection != null) {
            player.connection.send(new ClientboundSetPassengersPacket(player));
        }
    }

    // Sin moverse ni saltar (o devolverle el movimiento)
    private static void holdPlayer(ServerPlayer player, boolean hold) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance jump = player.getAttribute(Attributes.JUMP_STRENGTH);
        for (AttributeInstance attribute : new AttributeInstance[] { speed, jump }) {
            if (attribute == null) {
                continue;
            }
            if (hold) {
                attribute.addOrUpdateTransientModifier(new AttributeModifier(HOLD_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            } else {
                attribute.removeModifier(HOLD_ID);
            }
        }
    }
}
