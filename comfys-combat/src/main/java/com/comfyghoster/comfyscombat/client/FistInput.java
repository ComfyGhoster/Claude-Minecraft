package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.ModEffects;
import com.comfyghoster.comfyscombat.Strike;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

// Las teclas y el ratón del combate (parte de FistController): qué hace cada clic (golpe, guardia o lo normal de Minecraft:
// picar, usar objetos, abrir puertas...), los clics con escudo y el movimiento mientras se golpea
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
final class FistInput {
    private FistInput() {
    }

    static boolean betterCombatDisabled;
    // Tipos de objeto que hacen algo propio con el clic derecho (ver hasRightClickUse)
    static final Map<Class<?>, Boolean> USE_OVERRIDES = new HashMap<>();

    // Peleando a puñetazos, los golpes son de este mod: Better Combat no ataca (si algún paquete de datos le da ataques a la
    // mano vacía, al mantener el clic golpearía sin animación). Picar bloques sigue igual. Al coger un arma se le devuelve
    // el control
    static void updateBetterCombat(LocalPlayer player) {
        boolean disable = currentKind(player) != null;
        if (disable != betterCombatDisabled) {
            betterCombatDisabled = disable;
            BetterCombatCompat.setAttacksDisabled(player, disable);
        }
    }

    // Con el ESCUDO levantado (clic derecho de Minecraft) Minecraft se traga los clics de ataque: se leen aquí, ANTES de que lo haga,
    // y dan el combo de escudo (o su contraataque justo tras bloquear) y lo encadenan
    @SubscribeEvent
    static void onClientTickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null || mc.isPaused() || !Config.SHIELD_COMBOS.get()) {
            return;
        }
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof net.minecraft.world.item.ShieldItem)
                || currentKind(player) != Strike.Kind.SWORD || !canFight(player) || evading) {
            return;
        }
        boolean clicked = false;
        while (mc.options.keyAttack.consumeClick()) {
            clicked = true;
        }
        if (!clicked) {
            return;
        }
        if (state == State.IDLE && ticks >= recoveryUntil) {
            boolean riposte = riposteReady();
            riposteUntil = 0;
            startStep(player, riposte ? Combo.SHIELD_RIPOSTE.id : Combo.SHIELD_GUARD.id, 0);
        } else if (state == State.STRIKING && (combo == Combo.SHIELD_GUARD.id || combo == Combo.SHIELD_RIPOSTE.id)
                && !comboBroken && !Strike.isLast(combo, step)) {
            if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                startStep(player, combo, step + 1);
            } else {
                queued = true;
                queuedCombo = -1;
            }
        }
    }

    static boolean canFight(LocalPlayer player) {
        return currentKind(player) != null && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.isFallFlying() && !player.isSwimming() && !player.isSleeping()
                && !player.isUsingItem() && !player.hasEffect(ModEffects.STUNNED) && !MovementsCompat.isStunned()
                && !com.comfyghoster.comfyscombat.Downed.isDowned(player);
    }

    // ¿El clic izquierdo es un golpe? El golpe sale del cuerpo, no de la mira:
    // - al aire o a un ser vivo: sí
    // - a barcas, cuadros...: no (se rompen como siempre)
    // - a un bloque: solo si delante del cuerpo y al alcance hay un monstruo o un jugador, o algún otro ser vivo más cerca
    //   que el bloque (si no, se está picando)
    static boolean isPunch(Minecraft mc, LocalPlayer player) {
        HitResult hit = mc.hitResult;
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            return ((EntityHitResult) hit).getEntity() instanceof LivingEntity;
        }
        // Con la espada o el mazo, que no sirven para picar, mirando abajo o arriba el clic es un golpe aunque la mira dé en un bloque. Agachado
        // se pica, y lo que la espada corta bien (telarañas, plantas, bambú) se corta como siempre
        com.comfyghoster.comfyscombat.Weapons.Weapon held = com.comfyghoster.comfyscombat.Weapons.of(player.getMainHandItem());
        if ((held == com.comfyghoster.comfyscombat.Weapons.Weapon.SWORD || held == com.comfyghoster.comfyscombat.Weapons.Weapon.MACE
                || held == com.comfyghoster.comfyscombat.Weapons.Weapon.TRIDENT)
                && player.onGround() && !player.isShiftKeyDown() && lookDirection(player) != 0 && mc.level != null
                && player.getMainHandItem().getDestroySpeed(mc.level.getBlockState(((BlockHitResult) hit).getBlockPos())) <= 1.0f) {
            return true;
        }
        double blockDistance = hit.getLocation().distanceTo(player.getEyePosition());
        for (LivingEntity target : findInFront(player)) {
            if (target instanceof Enemy || target instanceof Player
                    || target.getBoundingBox().distanceToSqr(player.getEyePosition()) <= blockDistance * blockDistance) {
                return true;
            }
        }
        return false;
    }

    // ¿Es una compañera de Comfy's Companions (Asha)? Por el nombre de su mod: no hace falta tenerlo instalado
    static boolean isCompanion(Entity entity) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace().equals("comfyscompanions");
    }

    static boolean aimAllowsGuard(Minecraft mc, LocalPlayer player) {
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offhand = player.getOffhandItem();
        // Con el mazo, el botón derecho alza el mazo para lanzarlo (MaceThrowClient): no hay guardia
        if (MaceThrowClient.ownsRightClick(player)) {
            return false;
        }
        // Comida, pociones, perlas, arcos, escudos, armaduras...: el clic derecho es para usarlos
        // (el tridente, con un enemigo delante, cubre: tridentGuards)
        if (tridentGuards(player)) {
            return true;
        }
        if (hasRightClickUse(mainHand) || hasRightClickUse(offhand)) {
            return false;
        }
        HitResult hit = mc.hitResult;
        boolean aimingAtBlock = hit != null && hit.getType() == HitResult.Type.BLOCK;
        // En plena pelea (un monstruo o un jugador delante), cubrirse va primero. Salvo con un bloque en la mano apuntando a
        // otro bloque: se pone (para escapar subiendo, tapar un hueco...)
        boolean placingBlock = aimingAtBlock && (mainHand.getItem() instanceof BlockItem || offhand.getItem() instanceof BlockItem);
        if (!placingBlock && enemyInFront(player)) {
            return true;
        }
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        if (hit.getType() == HitResult.Type.ENTITY) {
            // A monstruos y jugadores, sí; a Asha, aldeanos, animales, caballos... el clic derecho es para ellos
            Entity entity = ((EntityHitResult) hit).getEntity();
            return entity instanceof Enemy || entity instanceof Player;
        }
        // Apuntando a un bloque con algo en las manos, eso se colocaría o se usaría sobre el bloque
        if (!mainHand.isEmpty() || !offhand.isEmpty() || mc.level == null) {
            return false;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        return !state.hasBlockEntity() && state.getMenuProvider(mc.level, pos) == null && !isInteractive(state.getBlock());
    }

    // Los que hay delante al alcance de lo que se lleva (los puños y la espada no llegan igual de lejos)
    static java.util.List<LivingEntity> findInFront(LocalPlayer player) {
        if (currentKind(player) == Strike.Kind.SWORD) {
            return FistTargets.find(player, 75.0, Config.SWORD_REACH.get(), 0.0, true);
        }
        return FistTargets.find(player, true);
    }

    // Con el TRIDENTE, a qué distancia (bloques, de cuerpo a cuerpo) y en qué ángulo a cada lado un enemigo hace que el clic derecho cubra. Más que el
    // alcance de los puños: pulsando a tiempo para el parry el enemigo aún venía de camino, y en vez de cubrir se ponía a apuntar
    private static final double TRIDENT_GUARD_REACH = 4.0;
    private static final double TRIDENT_GUARD_CONE = 60.0;

    // El clic derecho del TRIDENTE: con un enemigo cerca delante, cubre (guardia y parry, como las demás armas); si no, se lanza como en Minecraft. Con
    // Propulsión acuática y mojado, siempre la propulsión. Ya apuntando, se sigue apuntando
    // hasta que alguno se pega (aimingTooClose)
    static boolean tridentGuards(LocalPlayer player) {
        ItemStack trident = player.getMainHandItem();
        if (!com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(trident) || player.isUsingItem() || hasRightClickUse(player.getOffhandItem())) {
            return false;
        }
        boolean riptide = net.minecraft.world.item.enchantment.EnchantmentHelper.getTridentSpinAttackStrength(trident, player) > 0.0f;
        return !(riptide && player.isInWaterOrRain()) && (enemyInFront(player)
                || anyEnemy(FistTargets.find(player, TRIDENT_GUARD_CONE, TRIDENT_GUARD_REACH, 0.0, true)));
    }

    static boolean enemyInFront(LocalPlayer player) {
        return anyEnemy(FistTargets.find(player, true));
    }

    // ¿Apunta con el tridente a alguien que ya está al alcance de la mano? (con Propulsión acuática y mojado, no: se va a impulsar)
    static boolean aimingTooClose(LocalPlayer player) {
        return TridentAim.movesFreely(player) && player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && !(com.comfyghoster.comfyscombat.TridentThrow.riptide(player, player.getUseItem()) && player.isInWaterOrRain())
                && !player.isSwimming() && enemyInFront(player);
    }

    private static boolean anyEnemy(java.util.List<LivingEntity> targets) {
        for (LivingEntity target : targets) {
            if (target instanceof Enemy || target instanceof Player) {
                return true;
            }
        }
        return false;
    }

    // ¿Este objeto hace algo con el clic derecho al aire? Lo que se come, bebe o tensa (tiene animación de uso) y lo que
    // cambia lo que hace Minecraft al usar un objeto (perlas, bolas de nieve, cubos, armaduras...). Se mira una vez por tipo
    static boolean hasRightClickUse(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.getUseAnimation() != UseAnim.NONE) {
            return true;
        }
        return USE_OVERRIDES.computeIfAbsent(stack.getItem().getClass(), type -> {
            try {
                return type.getMethod("use", Level.class, Player.class, InteractionHand.class).getDeclaringClass() != Item.class;
            } catch (NoSuchMethodException | LinkageError e) {
                // (LinkageError: un objeto de otro mod que nombra clases que no están instaladas)
                return false;
            }
        });
    }

    // Bloques de Minecraft que hacen algo con el clic derecho sin tener inventario
    static boolean isInteractive(Block block) {
        return block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || block instanceof ButtonBlock || block instanceof LeverBlock || block instanceof BedBlock
                || block instanceof RepeaterBlock || block instanceof NoteBlock || block instanceof CakeBlock
                || block instanceof RespawnAnchorBlock || block instanceof ComposterBlock || block instanceof FlowerPotBlock
                || block instanceof RedStoneWireBlock || block instanceof CaveVines || block instanceof SweetBerryBushBlock;
    }

    // El clic izquierdo con las manos vacías golpea con el combo en vez del puñetazo normal; con la guardia levantada, ni
    // se golpea ni se usa nada con el clic derecho
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        handleInteraction(event);
        // Con Punchy Moves: si este mod se quedó con el clic de ataque, ese clic no empieza la animación de Punchy (la empieza el golpe,
        // cuando de verdad sale; ver PunchyCompat)
        if (event.isAttack() && event.isCanceled()) {
            PunchyCompat.swallowClick();
        }
    }

    static void handleInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        // El tridente con un enemigo delante: el clic derecho es la guardia, no lanzarlo
        if (event.isUseItem() && canFight(player) && tridentGuards(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        // El mazo alzado para lanzarlo: el clic izquierdo lo lanza (y no se usa nada con el derecho mientras)
        if (MaceThrowClient.intercept(event, player)) {
            return;
        }
        if ((state == State.GUARDING || boxing) && (event.isAttack() || event.isUseItem())) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // Cubierto con las manos: el clic izquierdo da un combo de boxeo (solo el primer golpe de cada pulsación)
            if (event.isAttack() && attackReleased && canFight(player) && !evading
                    && ((currentKind(player) == Strike.Kind.FIST && Config.BOXING.get())
                            || (currentKind(player) == Strike.Kind.SWORD && (Config.SWORD_GUARD_COMBOS.get() || SwordStyle.on(player))))) {
                attackReleased = false;
                boxingClick(player);
            }
            return;
        }
        // El clic derecho mirando a Asha (Comfy's Companions) abre su inventario, lleves lo que lleves. Solo con un enemigo delante es la guardia:
        // si no, en plena pelea con ella al lado se abriría su inventario en vez de cubrirse
        if (event.isUseItem() && !player.isShiftKeyDown() && currentKind(player) != null && !hasRightClickUse(player.getMainHandItem())
                && !hasRightClickUse(player.getOffhandItem()) && mc.hitResult instanceof EntityHitResult entityHit
                && isCompanion(entityHit.getEntity()) && enemyInFront(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        // HECHO UNA BOLA (saltar en pleno esquive, Comfy's Movements): el clic la corta, conservando el impulso, y sale el golpe que toque
        if (event.isAttack() && attackReleased && canFight(player) && MovementsCompat.isBall(player) && MovementsCompat.endBall()) {
            evadedAt = Long.MIN_VALUE / 2;
            evading = false;
            recoveryUntil = 0;
        }
        // Cayendo en picado o girando en el aire, los clics no hacen nada hasta llegar abajo; en la pirueta del rebote, hasta que acabe.
        // Tras un remate en el aire, tampoco: hasta tocar el suelo (el personaje parpadea)
        if (event.isAttack() && (PlungeController.isActive() || MaceDive.isBusy() || ticks < bounceFlipUntil || isAirLocked(player))) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        // Peleando en el aire, o a por el enemigo que se acaba de lanzar (AirComboClient): va antes que el picado y que picar bloques
        if (event.isAttack() && canFight(player) && AirComboClient.wants(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (attackReleased && !evading) {
                attackReleased = false;
                onClick(player);
            }
            return;
        }
        // Tras el rebote de la patada martillo (y su mortal): el clic en el aire es la patada en diagonal hacia abajo, mire donde mire (si
        // no, mirando abajo saldría otra estocada en picado)
        if (event.isAttack() && hammerFollowUp && !player.onGround() && canFight(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (attackReleased && !evading) {
                attackReleased = false;
                onClick(player);
            }
            return;
        }
        // Con espada en el aire mirando bastante abajo: estocada en picado. Va antes de mirar si el clic es un golpe o picar un
        // bloque: mirando al suelo desde poca altura, la mira da en un bloque y si no se tomaría por picar
        if (event.isAttack() && canFight(player) && PlungeController.wants(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (attackReleased && !evading) {
                attackReleased = false;
                startPlunge(player);
            }
            return;
        }
        // Con el mazo en el aire mirando abajo: el mazazo en picado, que rebota
        if (event.isAttack() && canFight(player) && MaceDive.wants(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            if (attackReleased && !evading) {
                attackReleased = false;
                MaceDive.start(player);
            }
            return;
        }
        // (cayendo con el mazo: el golpe aplastante de Minecraft, el de más daño cuanto más alto se cae; no se toca)
        if (event.isAttack() && canFight(player) && isPunch(mc, player) && !MaceThrowClient.vanillaSmash(player)) {
            event.setCanceled(true);
            event.setSwingHand(false);
            // Solo el primer golpe de cada pulsación: si llega otro "ataque" sin haber soltado el clic, se descarta
            if (attackReleased) {
                attackReleased = false;
                onClick(player);
            }
        }
    }

    // Golpeando se anda más despacio (la patada casi te para); con la guardia, más despacio aún y sin correr
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        float speed = 1.0f;
        if (state == State.GUARDING) {
            speed = Config.GUARD_WALK_SPEED.get().floatValue();
        } else if (state == State.STRIKING) {
            Strike strike = Strike.of(combo, step);
            if (ticks - stepStartedAt < strike.length) {
                speed = strike.power == Strike.Power.KICK ? KICK_WALK_SPEED : STRIKE_WALK_SPEED;
            }
        } else if (state == State.SPECIAL && (special == Strike.DROPKICK || special == Strike.DIVE_KICK)
                && ticks - specialStartedAt < special.length) {
            speed = DROPKICK_STEER;
        }
        // Durante la pausa de impacto de tu golpe te quedas clavado también (un instante)
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && HitStop.isFrozen(player.getId())) {
            speed = 0.0f;
        }
        if (speed < 1.0f) {
            event.getInput().forwardImpulse *= speed;
            event.getInput().leftImpulse *= speed;
        }
    }
}
