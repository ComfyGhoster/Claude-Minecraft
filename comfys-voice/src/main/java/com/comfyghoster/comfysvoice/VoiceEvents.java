package com.comfyghoster.comfysvoice;

import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// @EventBusSubscriber hace que NeoForge llame automáticamente a los métodos @SubscribeEvent
// de esta clase cuando ocurre el evento correspondiente en el juego
@EventBusSubscriber(modid = ComfysVoice.MODID)
public class VoiceEvents {
    // Ticks que se perdona dejar de correr antes de considerar que la carrera terminó (15 ticks = 0,75 s)
    private static final int SPRINT_GRACE_TICKS = 15;
    // Aire por debajo del cual se considera que el jugador "se estaba quedando sin aire" (300 = lleno, 20 = 1 s)
    private static final int LOW_AIR = 100;
    // Margen extra (en ms) que se espera tras terminar un sonido antes de dejar que suene otro
    private static final long END_MARGIN_MS = 50;
    // A cuántos bloques se avisa para cortar un sonido que ya estaba sonando
    private static final double STOP_RADIUS = 64;
    // Tras una caída fuerte, cuánto tiempo (ms) se calla el quejido normal de caída (el daño llega justo después del aviso)
    private static final long HARD_LANDING_SUPPRESS_MS = 1000;

    // Resultado de intentar reproducir una voz
    private enum Result {
        PLAYED,        // sonó
        CHANCE_FAILED, // no tocó por la probabilidad configurada
        BLOCKED        // no pudo sonar ahora: otra voz suena, o falta tiempo de espera
    }

    // ---------------------------------------------------------------- ataque y salto

    // Lo llama el servidor cuando un jugador hace clic izquierdo (ver AttackPayload y ClientEvents).
    // Suena con la mano vacía o con cualquier objeto que dé daño de ataque, golpee algo o no. Con Comfy's Combat, también
    // peleando a puñetazos con algo en la mano que no es un arma
    static void onAttackClick(Player player) {
        if (player.isSpectator() || !player.isAlive()
                || !(canAttackWithMainHand(player) || CombatServerCompat.fightsWithFists(player.getMainHandItem()))) {
            return;
        }
        VoiceState state = player.getData(ModAttachments.STATE);
        long now = VoiceState.now();
        if (Config.ATTACK_SYNC.get()) {
            // La velocidad de ataque (golpes por segundo) incluye lo que aporta el arma en la mano: 4 con los puños,
            // 1,6 con una espada, ~1 con un hacha. Su inverso es lo que tarda en recargarse. Better Combat usa este
            // mismo atributo para la duración de su animación, así que el sonido va al ritmo del golpe.
            // Los clics hechos antes de que termine la recarga no son un ataque nuevo: no suenan
            double speed = Math.max(0.1, player.getAttributeValue(Attributes.ATTACK_SPEED));
            long rechargeMs = (long) (1000.0 / speed * Config.ATTACK_SYNC_FACTOR.get());
            if (now - state.lastAttackAcceptedMs < rechargeMs) {
                return;
            }
        }
        state.lastAttackAcceptedMs = now;
        playVoice(player, VoiceAction.ATTACK);
    }

    // Un golpe de Comfy's Combat que ha salido de verdad (ver StrikePayload): SIEMPRE suena. No espera a la recarga del arma ni al
    // cooldownMs, y corta el gruñido del golpe anterior si aún sonaba. Solo mandan más los quejidos de daño y la muerte
    private static final long STRIKE_MIN_GAP_MS = 120;

    static void onStrike(Player player) {
        if (player.isSpectator() || !player.isAlive()) {
            return;
        }
        VoiceState state = player.getData(ModAttachments.STATE);
        long now = VoiceState.now();
        // (ningún golpe sale tan seguido: es solo un tope por si llegan avisos en ráfaga)
        if (now - state.lastStrikeMs < STRIKE_MIN_GAP_MS) {
            return;
        }
        state.lastStrikeMs = now;
        state.lastAttackAcceptedMs = now;
        playVoice(player, VoiceAction.ATTACK, true);
    }

    // True si la mano está vacía o el objeto tiene el atributo "daño de ataque" en la mano principal.
    // Así cubre espadas, hachas, picos, palas, azadas, tridentes... y también las armas de otros mods,
    // porque casi todas declaran su daño con ese mismo atributo
    private static boolean canAttackWithMainHand(Player player) {
        ItemStack stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            return true;
        }
        for (ItemAttributeModifiers.Entry entry : stack.getAttributeModifiers().modifiers()) {
            if (entry.attribute().value() == Attributes.ATTACK_DAMAGE.value() && entry.slot().test(EquipmentSlot.MAINHAND)) {
                return true;
            }
        }
        return false;
    }

    // Se dispara cada vez que una entidad salta; nos interesan solo los jugadores
    @SubscribeEvent
    static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isSpectator()) {
            // Racha de saltos seguidos (como al hacer pilares): cuanto más larga, más probable es que este salto no suene.
            // Un salto en silencio también cuenta para la racha; esta se rompe al dejar de saltar un momento
            VoiceState state = player.getData(ModAttachments.STATE);
            long now = VoiceState.now();
            state.jumpStreak = now - state.lastJumpMs <= Config.JUMP_STREAK_WINDOW_MS.get() ? state.jumpStreak + 1 : 1;
            state.lastJumpMs = now;
            double skipChance = Math.min(Config.JUMP_SKIP_MAX.get(), (state.jumpStreak - 1) * Config.JUMP_SKIP_STEP.get());
            if (player.getRandom().nextDouble() < skipChance) {
                return;
            }
            // Con el efecto Salto mejorado el salto es más alto, así que usamos la voz de salto alto
            VoiceAction action = player.hasEffect(MobEffects.JUMP) ? VoiceAction.JUMP_HIGH : VoiceAction.JUMP;
            playVoice(player, action);
        }
    }

    // ---------------------------------------------------------------- daño y muerte

    // Se dispara DESPUÉS de que el jugador recibe daño
    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isDeadOrDying()) {
            return; // si el golpe es mortal, suena la voz de muerte en vez de la de daño
        }
        if (event.getNewDamage() <= 0) {
            return; // golpes que no hacen daño (bolas de nieve, huevos...) no merecen quejido
        }
        DamageSource source = event.getSource();
        VoiceAction action;
        if (source.getDirectEntity() instanceof Projectile) {
            // Proyectil (flecha, tridente, bola de fuego...): gruñido contenido si el tirador está cerca y grito si está lejos.
            // Sin tirador conocido (por ejemplo un dispensador) se trata como "cerca"
            Entity shooter = source.getEntity();
            boolean far = shooter != null && shooter.distanceTo(player) >= Config.PROJECTILE_FAR_DISTANCE.get();
            action = far ? VoiceAction.PROJECTILE_FAR : VoiceAction.PROJECTILE_NEAR;
        } else if (source.is(DamageTypes.IN_FIRE) || source.is(DamageTypes.ON_FIRE) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR)) {
            // El fuego hace daño cada segundo: suena al prenderse y luego cada burnIntervalSeconds,
            // y entre medias no suena nada (ni siquiera el quejido normal de daño)
            VoiceState state = player.getData(ModAttachments.STATE);
            long now = VoiceState.now();
            if (now - state.lastBurnMs >= Config.BURN_INTERVAL_SECONDS.get() * 1000L
                    && playVoice(player, VoiceAction.BURN) == Result.PLAYED) {
                state.lastBurnMs = now;
            }
            return;
        } else if (source.is(DamageTypes.FALL)) {
            // Si fue una caída fuerte ya sonó su propia voz (onHardLanding): no se repite con el quejido normal
            if (VoiceState.now() < player.getData(ModAttachments.STATE).hardLandingUntilMs) {
                return;
            }
            action = VoiceAction.FALL;
        } else if (source.is(DamageTypes.DROWN)) {
            action = VoiceAction.DROWN;
        } else if (source.is(DamageTypes.FREEZE)) {
            action = VoiceAction.COLD;
        } else if (event.getNewDamage() >= Config.HEAVY_DAMAGE.get()) {
            action = VoiceAction.HURT_HEAVY;
        } else {
            action = VoiceAction.HURT;
        }
        playVoice(player, action);
    }

    // Caída fuerte: la avisa Comfy's Movements (ver VoiceApi) justo al tocar el suelo, antes de que llegue el daño de la caída.
    // Suena su voz y durante un momento se calla el quejido normal de caída, para que no suenen los dos
    static void onHardLanding(ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        player.getData(ModAttachments.STATE).hardLandingUntilMs = VoiceState.now() + HARD_LANDING_SUPPRESS_MS;
        playVoice(player, VoiceAction.HARD_LANDING);
    }

    // Comfy's Cinematics: el jugador grita mientras cae del cielo en la cinemática de la primera vez (el grito fuerte de los proyectiles
    // lejanos; el servidor lo pide varias veces mientras dura la caída)
    static void onFallScream(ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        playVoice(player, VoiceAction.PROJECTILE_FAR);
    }

    // Golpes a un bloque al picarlo a mano (puñetazos del humano, patadas del elfo): lo avisa Comfy's Combat en cada golpe (ver
    // VoiceApi). Es un esfuerzo suelto de vez en cuando: entre uno y otro pasa un rato
    // AL AZAR (entre BLOCK_STRIKE_MIN_MS y BLOCK_STRIKE_MAX_MS), para que no se oiga constante ni con un ritmo fijo. Al empezar a picar
    // (tras BLOCK_STRIKE_REST_MS sin hacerlo) tampoco suena enseguida: romper un par de bloques sueltos es silencioso
    private static final int BLOCK_STRIKE_MIN_MS = 6000;
    private static final int BLOCK_STRIKE_MAX_MS = 12000;
    private static final int BLOCK_STRIKE_FIRST_MS = 2500;
    private static final long BLOCK_STRIKE_REST_MS = 3000L;

    static void onBlockStrike(ServerPlayer player) {
        if (player.isSpectator()) {
            return;
        }
        VoiceState state = player.getData(ModAttachments.STATE);
        long now = VoiceState.now();
        if (now - state.lastBlockStrikeMs > BLOCK_STRIKE_REST_MS) {
            state.nextBlockStrikeMs = Math.max(state.nextBlockStrikeMs, now + BLOCK_STRIKE_FIRST_MS + player.getRandom().nextInt(2000));
        }
        state.lastBlockStrikeMs = now;
        if (now < state.nextBlockStrikeMs) {
            return;
        }
        state.nextBlockStrikeMs = now + BLOCK_STRIKE_MIN_MS + player.getRandom().nextInt(BLOCK_STRIKE_MAX_MS - BLOCK_STRIKE_MIN_MS);
        state.lastAttackAcceptedMs = now;
        playVoice(player, VoiceAction.ATTACK);
    }

    // Giro de espada: lo avisa Comfy's Combat al soltarlo (ver VoiceApi). Es un grito de ataque: corta voces normales
    static void onSpinAttack(ServerPlayer player, boolean great) {
        if (!player.isSpectator()) {
            playVoice(player, great ? VoiceAction.GREAT_SPIN : VoiceAction.SPIN);
        }
    }

    // Va el último (LOWEST): si otro mod evita la muerte cancelando el evento, no debe oírse el grito de muerte
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            playVoice(player, VoiceAction.DEATH);
        }
    }

    // ---------------------------------------------------------------- pociones

    // Se dispara cuando aparece una entidad nueva en el mundo. Nos interesa el objeto arrojadizo lanzado por un jugador:
    // - la poción arrojadiza o persistente de Minecraft
    // - cualquier objeto arrojadizo de OTROS mods (pociones de vida, granadas...). Estos no son una ThrownPotion, sino
    //   un "ThrowableItemProjectile" propio de cada mod, por eso no bastaba con mirar solo las pociones.
    // Las bolas de nieve, huevos, perlas de ender y botellas de experiencia de Minecraft NO cuentan (suenan demasiado a menudo)
    @SubscribeEvent
    static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk()) {
            return;
        }
        Entity entity = event.getEntity();
        if (isThrownItem(entity) && ((Projectile) entity).getOwner() instanceof ServerPlayer player && !player.isSpectator()) {
            playVoice(player, VoiceAction.THROW_POTION);
        }
    }

    private static boolean isThrownItem(Entity entity) {
        if (entity instanceof ThrownPotion) {
            return true;
        }
        return entity instanceof ThrowableItemProjectile
                && !BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("minecraft");
    }

    // ---------------------------------------------------------------- comer y dormir

    @SubscribeEvent
    static void onFinishUsingItem(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UseAnim animation = event.getItem().getUseAnimation();
            if (animation == UseAnim.EAT || animation == UseAnim.DRINK) {
                playVoice(player, VoiceAction.EAT);
            }
        }
    }

    @SubscribeEvent
    static void onWakeUp(PlayerWakeUpEvent event) {
        // Si se despierta de golpe (por daño, por ejemplo) no hay bostezo
        if (event.getEntity() instanceof ServerPlayer player && !event.wakeImmediately()) {
            playVoice(player, VoiceAction.YAWN);
        }
    }

    // ---------------------------------------------------------------- correr y respirar

    // EL SALTO ATASCADO (fallo de Minecraft): el servidor solo se entera de la tecla de saltar cuando vas MONTADO. Si te bajas (o te tiran) con ella
    // pulsada, nadie le dice que la has soltado: "salta" cada medio segundo sin moverse, suena la voz de salto sin parar y hasta gasta hambre.
    // A pie, el servidor nunca debe saltar por su cuenta (el salto de verdad le llega con el movimiento)
    @SubscribeEvent
    static void onPlayerTickStart(PlayerTickEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isPassenger()) {
            player.setJumping(false);
        }
    }

    // Se ejecuta cada tick (20 veces por segundo) para cada jugador
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            return;
        }
        VoiceState state = player.getData(ModAttachments.STATE);
        tickSprint(player, state);
        tickAir(player, state);
        tickHunger(player, state);
    }

    // Tarareo de hambre una sola vez al bajar de cierta cantidad de comida; se reactiva cuando se recupera comida
    private static void tickHunger(ServerPlayer player, VoiceState state) {
        if (player.isCreative()) {
            return;
        }
        if (player.getFoodData().getFoodLevel() > Config.HUNGER_FOOD_LEVEL.get()) {
            state.hungerWarned = false;
        } else if (!state.hungerWarned) {
            // Si ahora suena otra voz (BLOCKED) se vuelve a intentar en el siguiente tick, hasta que pueda sonar
            if (playVoice(player, VoiceAction.HUNGER) != Result.BLOCKED) {
                state.hungerWarned = true;
            }
        }
    }

    // Jadeo tras correr un buen rato seguido y exhalación al parar
    private static void tickSprint(ServerPlayer player, VoiceState state) {
        boolean running = player.isSprinting() && !player.isInWater() && !player.isPassenger() && !player.getAbilities().flying;
        if (running) {
            if (state.sprintTicks == 0) {
                state.ticksSincePant = Integer.MAX_VALUE / 2; // el primer jadeo no espera el intervalo
            }
            state.notSprintingTicks = 0;
            state.sprintTicks++;
            state.ticksSincePant++;
            if (state.sprintTicks >= Config.PANT_START_SECONDS.get() * 20 && state.ticksSincePant >= Config.PANT_INTERVAL_SECONDS.get() * 20) {
                // Si otra voz está sonando (por ejemplo un salto), el jadeo NO se cancela ni se pisa:
                // espera y se vuelve a intentar en el siguiente tick, hasta que termine esa voz
                Result result = playVoice(player, VoiceAction.PANT);
                if (result == Result.PLAYED) {
                    state.panted = true;
                }
                if (result != Result.BLOCKED) {
                    state.ticksSincePant = 0;
                }
            }
        } else if (state.sprintTicks > 0) {
            state.notSprintingTicks++;
            if (state.notSprintingTicks >= SPRINT_GRACE_TICKS) {
                if (state.panted) {
                    playVoice(player, VoiceAction.RECOVER);
                }
                state.sprintTicks = 0;
                state.notSprintingTicks = 0;
                state.panted = false;
            }
        }
    }

    // Bocanada de aire al volver a la superficie después de quedarse con poco aire
    private static void tickAir(ServerPlayer player, VoiceState state) {
        int air = player.getAirSupply();
        if (air < LOW_AIR) {
            state.lowAir = true;
        }
        // El aire sube cuando respiras de nuevo (y la cabeza ya no está en el agua)
        if (state.lowAir && air > state.lastAir && !player.isEyeInFluid(FluidTags.WATER)) {
            state.lowAir = false;
            playVoice(player, VoiceAction.GASP);
        }
        state.lastAir = air;
    }

    // ---------------------------------------------------------------- comandos y sonido

    @SubscribeEvent
    static void onRegisterCommands(RegisterCommandsEvent event) {
        VoiceCommand.register(event.getDispatcher());
    }

    // Reproduce la voz de esa acción si toca, respetando las prioridades (ver VoiceAction.Kind):
    //  - Si ya suena otra voz:
    //      * la muerte la corta siempre;
    //      * el daño la corta, salvo que lo que suene sea ya daño o muerte (eso no se interrumpe);
    //      * el ataque la corta, salvo que suene daño, muerte u otro ataque;
    //      * cualquier otra voz NO corta nada: se descarta (el jadeo, en cambio, espera: ver tickSprint).
    //  - Si no suena nada, las voces normales respetan el tiempo de espera (cooldownMs) desde la última voz;
    //    el ataque solo lo respeta respecto al ataque anterior; el daño y la muerte no lo necesitan.
    private static Result playVoice(Player player, VoiceAction action) {
        return playVoice(player, action, false);
    }

    // "strike" = el gruñido de un golpe de Combat: corta al gruñido anterior y no espera entre uno y otro
    private static Result playVoice(Player player, VoiceAction action, boolean strike) {
        // Solo el servidor reproduce el sonido; así lo oyen todos los jugadores cercanos
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.BLOCKED;
        }

        VoiceType voice = player.getData(ModAttachments.VOICE);
        int count = ModSounds.count(voice, action);
        // Si esta voz aún no tiene audio para esa acción, suena el de su voz de respaldo (el elfo usa la del hombre)
        if (count == 0 && voice.fallback() != null) {
            voice = voice.fallback();
            count = ModSounds.count(voice, action);
        }
        if (count == 0) {
            return Result.BLOCKED;
        }

        VoiceState state = player.getData(ModAttachments.STATE);
        long now = VoiceState.now();
        VoiceAction.Kind kind = action.kind();

        boolean interrupt = false;
        if (state.currentAction != null && now < state.playingUntilMs) {
            VoiceAction.Kind current = state.currentAction.kind();
            boolean currentIsProtected = current == VoiceAction.Kind.PAIN || current == VoiceAction.Kind.DEATH;
            switch (kind) {
                case DEATH -> interrupt = true;
                case PAIN -> {
                    if (currentIsProtected) {
                        return Result.BLOCKED;
                    }
                    interrupt = true;
                }
                case ATTACK -> {
                    // Un gruñido de ataque no corta a otro, pero los gritos especiales (giro, patada...) sí lo cortan
                    if (currentIsProtected || (!strike && state.currentAction == VoiceAction.ATTACK && action == VoiceAction.ATTACK)) {
                        return Result.BLOCKED;
                    }
                    interrupt = true;
                }
                default -> {
                    return Result.BLOCKED;
                }
            }
        }

        // Tiempo de espera en milisegundos
        int cooldown = Config.COOLDOWN_MS.get();
        if (kind == VoiceAction.Kind.NORMAL && now - state.lastStartMs < cooldown) {
            return Result.BLOCKED;
        }
        if (!strike && action == VoiceAction.ATTACK && state.lastAction == VoiceAction.ATTACK && now - state.lastStartMs < cooldown) {
            return Result.BLOCKED;
        }

        if (player.getRandom().nextDouble() >= Config.CHANCES.get(action).get()) {
            return Result.CHANCE_FAILED;
        }

        // Elegimos una variante al azar, pero nunca la misma que sonó la vez anterior en esta acción:
        // sorteamos entre (count - 1) y saltamos el índice anterior
        Map<VoiceAction, Integer> lastVariants = player.getData(ModAttachments.LAST_VARIANT);
        int index = player.getRandom().nextInt(count);
        Integer last = lastVariants.get(action);
        if (count > 1 && last != null && last < count) {
            index = player.getRandom().nextInt(count - 1);
            if (index >= last) {
                index++;
            }
        }
        lastVariants.put(action, index);
        SoundEvent sound = ModSounds.get(voice, action, index);

        // Si hay que cortar la voz que sonaba, avisamos a los jugadores cercanos para que la dejen de oír
        if (interrupt && state.currentSound != null) {
            level.getServer().getPlayerList().broadcast(null, player.getX(), player.getY(), player.getZ(), STOP_RADIUS,
                    level.dimension(), new ClientboundStopSoundPacket(state.currentSound, SoundSource.PLAYERS));
        }

        // Un tono ligeramente distinto cada vez para que no suene repetitivo
        float pitch = 0.9F + player.getRandom().nextFloat() * 0.2F;
        // El primer argumento null significa "enviar a todos los cercanos, incluido el propio jugador". El sonido va LIGADO
        // al jugador (el cliente lo reproduce siguiéndolo), así no se queda atrás al correr y suena siempre desde él
        level.playSound(null, player, sound, SoundSource.PLAYERS, Config.VOLUME.get().floatValue(), pitch);

        // Anotamos qué suena ahora y hasta cuándo (a más tono, el sonido dura menos)
        double seconds = ModSounds.durationSeconds(voice, action, index) / pitch;
        state.currentAction = action;
        state.currentSound = sound.getLocation();
        state.playingUntilMs = now + (long) (seconds * 1000) + END_MARGIN_MS;
        state.lastAction = action;
        state.lastStartMs = now;

        // Si el jugador ya había dejado de correr y solo esperaba soltar la exhalación de recuperación,
        // esta voz la cancela: el ataque, el daño o la muerte son más importantes y no deben sonar junto a ella
        if (kind != VoiceAction.Kind.NORMAL && state.notSprintingTicks > 0) {
            state.panted = false;
        }
        return Result.PLAYED;
    }
}
