package com.comfyghoster.comfyscombat.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

// COMPATIBILIDAD CON AFTERSWING (mod de otro autor que dibuja estelas detrás de la hoja de las armas). Sin tocar su código y sin
// depender de él: si no está instalado, aquí no pasa nada.
// AfterSwing dibuja la estela siguiendo la hoja TAL COMO SE VE (la captura al dibujar el objeto en la mano), pero solo mientras cree que
// el jugador está atacando: con el golpe de brazo de Minecraft o cuando otro mod de combate le avisa por su punto de entrada público
// (TrailManager.onBetterCombatAttack). Nuestros golpes no usan el golpe de brazo de Minecraft (lo anulamos: la animación es nuestra), así
// que sin aviso AfterSwing no se enteraba de nada. Aquí, al empezar cada golpe con arma, le avisamos de cuánto dura y cuándo empieza el tajo
// de verdad: así su estela sigue a la espada animada por Player Animator (en tercera y en primera persona).
// Para no ver dos estelas a la vez (opción afterSwingTrails): en AUTO, si AfterSwing va a dibujar la de ese golpe, la nuestra de espada no
// sale (la de los puños, las piernas, el viento del giro y los aros que enseñan el alcance siguen siendo nuestros)
public final class AfterSwingCompat {
    // (los ticks de AfterSwing van a 20 por segundo, como los del juego)
    private static boolean loaded;
    private static MethodHandle attack;
    private static MethodHandle isTrailItem;
    private static MethodHandle stateFor;
    private static boolean failed;

    private AfterSwingCompat() {
    }

    // Una vez, al arrancar el cliente
    public static void init() {
        if (!ModList.get().isLoaded("afterswing")) {
            return;
        }
        try {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            Class<?> manager = Class.forName("dev.afterswing.trail.TrailManager");
            Class<?> items = Class.forName("dev.afterswing.trail.TrailItems");
            Class<?> state = Class.forName("dev.afterswing.trail.PlayerTrailState");
            attack = lookup.findStatic(manager, "onBetterCombatAttack",
                    MethodType.methodType(void.class, AbstractClientPlayer.class, float.class, float.class));
            isTrailItem = lookup.findStatic(items, "isTrailItem", MethodType.methodType(boolean.class, ItemStack.class));
            stateFor = lookup.findStatic(manager, "stateFor", MethodType.methodType(state, int.class));
            loaded = true;
            ComfysCombat.LOGGER.info("AfterSwing found: its trails will follow the Comfy's Combat attacks");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            ComfysCombat.LOGGER.warn("AfterSwing is installed but its trail API was not found (another version?): no trail sync", e);
        }
    }

    // ¿Está AfterSwing y hay que avisarle? (con OURS, no)
    private static boolean active() {
        return loaded && !failed && Config.AFTERSWING_TRAILS.get() != Config.AfterSwingTrails.OURS;
    }

    // ¿AfterSwing dibuja la estela de este jugador con lo que lleva en la mano? (su configuración decide qué objetos dejan estela y si se ven
    // las de los demás jugadores)
    private static boolean drawsFor(LivingEntity entity) {
        if (!active() || !(entity instanceof AbstractClientPlayer player)) {
            return false;
        }
        try {
            if (!(boolean) isTrailItem.invoke(player.getMainHandItem())) {
                return false;
            }
            return player == Minecraft.getInstance().player || stateFor.invoke(player.getId()) != null;
        } catch (Throwable e) {
            fail(e);
            return false;
        }
    }

    // Empieza un golpe con arma: se avisa a AfterSwing. "swing" = ticks hasta que la hoja empieza a cortar; "until" = ticks hasta que acaba
    // la estela (un poco después del último impacto)
    public static void strike(LivingEntity entity, int swing, int until) {
        if (!drawsFor(entity)) {
            return;
        }
        float length = Math.max(2, until);
        // (AfterSwing empieza la estela en length * upswing * 0,5: de ahí sale el "upswing" que la hace empezar en "swing")
        float upswing = Math.min(1.0f, Math.max(0.0f, 2.0f * Math.max(0, swing) / length));
        try {
            attack.invoke((AbstractClientPlayer) entity, length, upswing);
        } catch (Throwable e) {
            fail(e);
        }
    }

    // Un golpe de Strike: la estela, del tick antes del primer impacto hasta dos ticks después del último
    public static void strike(LivingEntity entity, Strike strike) {
        if (strike.kind != Strike.Kind.SWORD) {
            return;
        }
        int first = strike.impactTick(0);
        int last = strike.impactTick(strike.impactCount() - 1);
        // (las estocadas casi no barren: su estela empieza justo antes de llegar; los tajos, un poco antes)
        int lead = StrikeShapeLead.of(strike);
        strike(entity, Math.max(0, first - lead), Math.min(strike.length, last + 3));
    }

    // ¿Nuestra estela de espada de este golpe se quita porque la dibuja AfterSwing? (opción AUTO)
    public static boolean replacesSwordTrail(LivingEntity entity, Strike strike) {
        return strike.kind == Strike.Kind.SWORD && Config.AFTERSWING_TRAILS.get() == Config.AfterSwingTrails.AUTO && drawsFor(entity);
    }

    private static void fail(Throwable e) {
        if (!failed) {
            failed = true;
            ComfysCombat.LOGGER.warn("AfterSwing trail sync stopped working (another version?): turned off", e);
        }
    }

    // Cuántos ticks antes del impacto empieza a cortar la hoja
    private static final class StrikeShapeLead {
        static int of(Strike strike) {
            return switch (strike.power) {
                case STAB, FLURRY -> 1;
                case HEAVY -> 3;
                default -> 2;
            };
        }
    }
}
