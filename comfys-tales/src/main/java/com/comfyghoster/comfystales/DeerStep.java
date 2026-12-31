package com.comfyghoster.comfystales;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// Las pasivas del Elfo que cambian números del jugador:
// - "Paso de ciervo": al correr va un 5 % más rápido que un humano y, tras correr un rato seguido (cuando empieza a dar los
//   brincos de cervatillo, client/DeerHopController), un 20 %. "Alma ligera": con armadura pesada, nada.
// - "Caída de hoja": no se hace daño al caer hasta 7 bloques (lo normal son 3) y, desde más alto, un 25 % menos.
//
// La velocidad se calcula igual en el servidor y en el ordenador del propio jugador (el movimiento del jugador lo lleva
// su ordenador; si solo lo pusiera el servidor, llegaría tarde). Es lo mismo que hace Minecraft con su propio "correr".
// La caída solo importa en el servidor (es quien hace el daño), pero se pone en los dos lados igual.
public final class DeerStep {
    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "deer_step");
    private static final ResourceLocation SAFE_FALL_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "leaf_fall_distance");
    private static final ResourceLocation FALL_DAMAGE_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "leaf_fall_damage");
    private static final ResourceLocation RACE_HEALTH_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "race_health");
    // Vida normal de un jugador (10 corazones)
    private static final double BASE_HEALTH = 20.0;
    // Los brincos (los que se ven y los reales) solo empiezan tras tantos ticks corriendo seguidos: 8 segundos
    public static final int HOP_AFTER_TICKS = 8 * 20;
    // Velocidad extra al correr (se multiplica: correr ya es ×1,3): +5 % desde el primer momento y +20 % ya dando brincos
    public static final double SPEED_BONUS = 0.05;
    public static final double HOP_SPEED_BONUS = 0.2;
    // Caída de hoja: +4 bloques sin daño (3 -> 7) y el daño de más arriba ×0,75
    public static final double SAFE_FALL_BONUS = 4.0;
    public static final double FALL_DAMAGE_REDUCTION = -0.25;
    // Armaduras "pesadas": data/comfystales/tags/item/heavy_armor.json (hierro, diamante y netherita; se puede ampliar
    // con un datapack para armaduras de otros mods)
    public static final TagKey<Item> HEAVY_ARMOR = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "heavy_armor"));
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private DeerStep() {
    }

    public static boolean wearsHeavyArmor(Player player) {
        for (EquipmentSlot slot : ARMOR) {
            if (player.getItemBySlot(slot).is(HEAVY_ARMOR)) {
                return true;
            }
        }
        return false;
    }

    // ¿Puede usar el Paso de ciervo ahora mismo? (sin mirar si está corriendo)
    public static boolean canUse(Player player) {
        return PlayerRaces.is(player, Races.ELF) && !wearsHeavyArmor(player) && !player.isSwimming() && !player.isInWater()
                && !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying && !player.isSpectator()
                && !player.onClimbable();
    }

    public static boolean boosted(Player player) {
        return player.isSprinting() && canUse(player);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        // En el cliente, solo el propio jugador (a los demás los mueve el servidor)
        if (player.level().isClientSide && !player.isLocalPlayer()) {
            return;
        }
        boolean elf = PlayerRaces.is(player, Races.ELF);
        // La racha de correr seguido (para los brincos y su velocidad), contada cada tick pase lo que pase, en los dos lados: la
        // velocidad tiene que ser la misma en el servidor y en el ordenador del jugador
        boolean hopping = RunStreak.hopsReady(player);
        setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, hopping ? HOP_SPEED_BONUS : SPEED_BONUS,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, boosted(player));
        setModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), SAFE_FALL_ID, SAFE_FALL_BONUS,
                AttributeModifier.Operation.ADD_VALUE, elf);
        setModifier(player.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER), FALL_DAMAGE_ID, FALL_DAMAGE_REDUCTION,
                AttributeModifier.Operation.ADD_VALUE, elf);
        // La vida máxima de la raza (el Elfo, 9 corazones). Solo en el servidor: la vida máxima la manda él y Minecraft
        // se la pasa al jugador, así que la barra de corazones se ajusta sola. Si tenía más vida que el nuevo máximo,
        // Minecraft la recorta
        if (!player.level().isClientSide) {
            Race race = PlayerRaces.raceOf(player);
            double extraHealth = race == null ? 0.0 : race.hearts() * 2.0 - BASE_HEALTH;
            setModifier(player.getAttribute(Attributes.MAX_HEALTH), RACE_HEALTH_ID, extraHealth,
                    AttributeModifier.Operation.ADD_VALUE, extraHealth != 0.0);
        }
    }

    // Pone, cambia o quita un modificador temporal (no se guarda en el mundo: se vuelve a poner en cada tick si toca)
    private static void setModifier(AttributeInstance attribute, ResourceLocation id, double amount,
            AttributeModifier.Operation operation, boolean want) {
        if (attribute == null) {
            return;
        }
        AttributeModifier current = attribute.getModifier(id);
        if (want && (current == null || current.amount() != amount)) {
            if (current != null) {
                attribute.removeModifier(id);
            }
            attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
        } else if (!want && current != null) {
            attribute.removeModifier(id);
        }
    }
}
