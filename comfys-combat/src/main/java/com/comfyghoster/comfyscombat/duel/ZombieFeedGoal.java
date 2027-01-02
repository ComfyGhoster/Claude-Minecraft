package com.comfyghoster.comfyscombat.duel;

import java.util.Comparator;
import java.util.EnumSet;

import com.comfyghoster.comfyscombat.AirCombo;
import com.comfyghoster.comfyscombat.BladeLock;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

// EL ZOMBI HERIDO QUIERE VIVIR. Con poca vida (mobWoundedHealth):
//  - si lleva COMIDA (algunos nacen con ella) se la come: o se aparta unos pasos, se para y come mirándote, o sale corriendo y come por el camino. Si le
//    pegas mientras come parado, le interrumpes el bocado
//  - si no, a veces deja de pelear para CAZAR un animal cercano (cerdo, vaca, oveja, gallina, conejo): lo mata, recoge su carne y se la come
// Después vuelve a por ti. (Que esquive y se cubra más estando herido: ZombieDuelGoal)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ZombieFeedGoal extends Goal {
    private static final String FOOD = ComfysCombat.MODID + "_food";
    private static final int BITE_TICKS = 32;
    private static final double HUNT_RANGE = 16.0;
    private static final int HUNT_TICKS = 240;
    private static final int RUN_TICKS = 140;
    private static final Item[] PACKED = { Items.BREAD, Items.BREAD, Items.APPLE, Items.CARROT, Items.BAKED_POTATO, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN };

    private enum Phase { BACK_OFF, EAT, RUN, HUNT }

    // Para las pruebas: {bocados acabados, cacerías empezadas, animales cazados, bocados interrumpidos}
    public static final int[] STATS = new int[4];

    private final Zombie mob;
    private Phase phase;
    private int phaseTicks;
    private int bite;
    private int nextLook;
    private Animal prey;
    private ItemStack heldBefore = ItemStack.EMPTY;
    private boolean holding;

    public ZombieFeedGoal(Zombie mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    static boolean eats(Zombie zombie) {
        return !(zombie instanceof ZombifiedPiglin) && !(zombie instanceof ZombieVillager) && !(zombie instanceof Drowned);
    }

    // ¿Está malherido? (también lo mira ZombieDuelGoal para defenderse más)
    static boolean wounded(Zombie zombie) {
        return Config.MOB_SURVIVAL.get() && zombie.getHealth() <= zombie.getMaxHealth() * Config.MOB_WOUNDED_HEALTH.get();
    }

    // ---- La comida que lleva (se guarda con el zombi)
    public static ItemStack food(Zombie zombie) {
        CompoundTag data = zombie.getPersistentData();
        return data.contains(FOOD, Tag.TAG_COMPOUND) ? ItemStack.parseOptional(zombie.registryAccess(), data.getCompound(FOOD)) : ItemStack.EMPTY;
    }

    public static void setFood(Zombie zombie, ItemStack stack) {
        if (stack.isEmpty()) {
            zombie.getPersistentData().remove(FOOD);
        } else {
            zombie.getPersistentData().put(FOOD, stack.save(zombie.registryAccess()));
        }
    }

    // ---- El objetivo

    private boolean busy() {
        return mob.isPassenger() || AirCombo.helpless(mob) || Duel.isTangled(mob) || BladeLock.involved(mob) || Duel.isCommitted(mob);
    }

    @Override
    public boolean canUse() {
        if (mob.tickCount < nextLook || !wounded(mob) || busy()) {
            return false;
        }
        nextLook = mob.tickCount + 30 + mob.getRandom().nextInt(20);
        boolean fighting = mob.getTarget() != null && mob.getTarget().isAlive() && mob.distanceTo(mob.getTarget()) < 14.0f;
        if (!food(mob).isEmpty()) {
            // (peleando no siempre se acuerda a la primera)
            if (fighting && mob.getRandom().nextFloat() > 0.7f) {
                return false;
            }
            begin(!fighting ? Phase.EAT : mob.getRandom().nextBoolean() ? Phase.BACK_OFF : Phase.RUN);
            return true;
        }
        if (mob.getRandom().nextDouble() >= Config.MOB_HUNT_CHANCE.get()) {
            return false;
        }
        prey = mob.level().getEntitiesOfClass(Animal.class, mob.getBoundingBox().inflate(HUNT_RANGE, 5.0, HUNT_RANGE), ZombieFeedGoal::edible).stream()
                .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        if (prey == null || mob.getNavigation().createPath(prey, 1) == null) {
            prey = null;
            return false;
        }
        begin(Phase.HUNT);
        STATS[1]++;
        return true;
    }

    // Animales de carne, salvo los que son de alguien: con nombre, atados, montados o domesticados
    private static boolean edible(Animal animal) {
        return (animal instanceof Pig || animal instanceof Cow || animal instanceof Sheep || animal instanceof Chicken || animal instanceof Rabbit) && animal.isAlive()
                && !animal.isBaby() && !animal.hasCustomName() && !animal.isLeashed() && !animal.isVehicle() && !(animal instanceof TamableAnimal tame && tame.isTame());
    }

    private void begin(Phase next) {
        phase = next;
        phaseTicks = 0;
        bite = 0;
    }

    @Override
    public boolean canContinueToUse() {
        return phase != null && !busy();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        putAway();
        phase = null;
        prey = null;
        mob.getNavigation().stop();
        nextLook = mob.tickCount + 60;
    }

    @Override
    public void tick() {
        // (Minecraft solo mira cada dos ticks si hay que parar: puede llegar aquí con todo ya acabado)
        if (phase == null) {
            return;
        }
        phaseTicks++;
        LivingEntity target = mob.getTarget();
        switch (phase) {
            case BACK_OFF -> {
                // Unos pasos atrás (2 o 3 segundos), y a comer
                if (target == null || mob.distanceTo(target) > 7.5f || phaseTicks > 50) {
                    mob.getNavigation().stop();
                    begin(Phase.EAT);
                } else {
                    flee(target, 10, 1.45);
                }
            }
            case RUN -> {
                if (target != null) {
                    flee(target, 18, 1.55);
                }
                // (empieza a comer en cuanto ha cogido algo de distancia, sin dejar de correr)
                if (target == null || phaseTicks > 15 && mob.distanceTo(target) > 4.0f || phaseTicks > 50) {
                    eat();
                }
                if (phaseTicks > RUN_TICKS) {
                    phase = null;
                }
            }
            case EAT -> {
                mob.getNavigation().stop();
                if (target != null) {
                    mob.getLookControl().setLookAt(target, 30.0f, 30.0f);
                    // (si te le echas encima, sale corriendo sin soltar la comida)
                    if (mob.distanceTo(target) < 2.5f) {
                        int had = bite;
                        begin(Phase.RUN);
                        bite = had;
                        return;
                    }
                }
                eat();
            }
            case HUNT -> hunt();
            default -> {
            }
        }
    }

    private void flee(LivingEntity from, int far, double speed) {
        if (phaseTicks % 15 == 1 || mob.getNavigation().isDone()) {
            Vec3 away = DefaultRandomPos.getPosAway(mob, far, 5, from.position());
            if (away != null) {
                mob.getNavigation().moveTo(away.x, away.y, away.z, speed);
            }
        }
    }

    private void hunt() {
        if (prey == null || !prey.isAlive() || phaseTicks > HUNT_TICKS || mob.distanceToSqr(prey) > 30.0 * 30.0) {
            // (la carne la apunta onDrops al morir el animal)
            begin(Phase.EAT);
            if (food(mob).isEmpty()) {
                phase = null;
            }
            return;
        }
        mob.getLookControl().setLookAt(prey, 30.0f, 30.0f);
        if (phaseTicks % 5 == 0) {
            mob.getNavigation().moveTo(prey, 1.35);
        }
        double reach = mob.getBbWidth() * 0.5 + prey.getBbWidth() * 0.5 + 0.9;
        if (phaseTicks % 14 == 0 && mob.distanceToSqr(prey) < reach * reach + 0.5) {
            mob.swing(InteractionHand.MAIN_HAND);
            prey.hurt(mob.damageSources().mobAttack(mob), Math.max(3.0f, (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE)));
        }
    }

    // ---- Comer

    private void eat() {
        ItemStack food = food(mob);
        if (food.isEmpty()) {
            phase = null;
            return;
        }
        if (!holding) {
            // La saca en la otra mano (lo que llevara ahí vuelve luego)
            heldBefore = mob.getOffhandItem().copy();
            mob.setItemSlot(EquipmentSlot.OFFHAND, food.copyWithCount(1));
            holding = true;
        }
        bite++;
        ServerLevel level = (ServerLevel) mob.level();
        if (bite % 4 == 0) {
            Vec3 mouth = mob.getEyePosition().add(mob.getLookAngle().scale(0.35)).add(0.0, -0.15, 0.0);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food), mouth.x, mouth.y, mouth.z, 4, 0.08, 0.06, 0.08, 0.04);
            level.playSound(null, mob.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 0.7f, 0.75f + mob.getRandom().nextFloat() * 0.2f);
            mob.swing(InteractionHand.OFF_HAND);
        }
        if (bite < BITE_TICKS) {
            return;
        }
        FoodProperties properties = food.get(DataComponents.FOOD);
        mob.heal(Math.max(4.0f, (properties == null ? 3 : properties.nutrition()) * 1.3f));
        level.playSound(null, mob.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.HOSTILE, 0.5f, 0.7f);
        level.sendParticles(ParticleTypes.HEART, mob.getX(), mob.getEyeY() + 0.4, mob.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
        food.shrink(1);
        setFood(mob, food);
        STATS[0]++;
        bite = 0;
        putAway();
        if (food.isEmpty() || !wounded(mob)) {
            phase = null;
        }
    }

    private void putAway() {
        if (holding) {
            mob.setItemSlot(EquipmentSlot.OFFHAND, heldBefore);
            heldBefore = ItemStack.EMPTY;
            holding = false;
        }
    }

    // ---- Eventos

    // Algunos nacen con comida
    @SubscribeEvent
    static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        if (event.getEntity() instanceof Zombie zombie && eats(zombie) && Config.MOB_SURVIVAL.get() && zombie.getRandom().nextDouble() < Config.MOB_FOOD_CHANCE.get()) {
            setFood(zombie, new ItemStack(PACKED[zombie.getRandom().nextInt(PACKED.length)], 1 + zombie.getRandom().nextInt(2)));
        }
    }

    // Un golpe mientras come parado: pierde el bocado (no la comida)
    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Zombie zombie && event.getSource().getEntity() instanceof LivingEntity) {
            zombie.goalSelector.getAvailableGoals().forEach(wrapped -> {
                if (wrapped.getGoal() instanceof ZombieFeedGoal feed && feed.phase == Phase.EAT && feed.bite > 0) {
                    feed.bite = 0;
                    STATS[3]++;
                }
            });
        }
    }

    // La carne del animal que ha cazado un zombi herido es para él; y si muere un zombi con comida, la suelta
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (event.getEntity() instanceof Zombie dead) {
            ItemStack food = food(dead);
            if (!food.isEmpty()) {
                event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY() + 0.3, dead.getZ(), food));
            }
            return;
        }
        if (!(event.getEntity() instanceof Animal) || !(event.getSource().getEntity() instanceof Zombie hunter) || !eats(hunter) || !wounded(hunter)
                || !food(hunter).isEmpty()) {
            return;
        }
        for (ItemEntity drop : event.getDrops()) {
            if (drop.getItem().has(DataComponents.FOOD)) {
                setFood(hunter, drop.getItem().split(Math.min(2, drop.getItem().getCount())));
                STATS[2]++;
                break;
            }
        }
        event.getDrops().removeIf(drop -> drop.getItem().isEmpty());
    }
}
