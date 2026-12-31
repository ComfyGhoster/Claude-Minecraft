package com.comfyghoster.comfyscombat;

import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// PELEAR CON HAMBRE (3 muslos o menos: cuando Minecraft ya no deja correr y Comfy's Animations pone la cojera): todos los golpes cuerpo a
// cuerpo del jugador hacen menos daño, y se dan con un solo brazo (el otro no suelta la tripa: client.HungerHand)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Hunger {
    public static final int HUNGRY_FOOD = 6;

    private Hunger() {
    }

    // ¿Está débil por el hambre? (en creativo no hay hambre). En el cliente, solo vale para el jugador propio
    public static boolean isWeak(Player player) {
        return Config.HUNGRY_ATTACKS.get() && !player.getAbilities().instabuild && !player.isSpectator()
                && player.getFoodData().getFoodLevel() <= HUNGRY_FOOD;
    }

    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // (solo lo que golpea él mismo, o su mazo lanzado: las flechas las dispara el arco, no la fuerza del brazo)
        if (event.getSource().getEntity() instanceof Player player && event.getEntity() != player && !player.level().isClientSide
                && (event.getSource().getDirectEntity() == player || event.getSource().getDirectEntity() instanceof ThrownMace)
                && isWeak(player)) {
            event.setAmount(event.getAmount() * Config.HUNGRY_DAMAGE_MULTIPLIER.get().floatValue());
        }
    }
}
