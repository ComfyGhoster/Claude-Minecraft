package com.comfyghoster.comfyscombat.client;

import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

// El MODO COMBATE de cada jugador (el tuyo y los de los demás): al golpear o cubrirse (FistAnimator.markCombat) el personaje
// adopta la postura de pelea (StanceAnimations) durante unos segundos: quieto, balanceo de rodillas y cadera; andando, saltitos
// de pies. Correr, agacharse, nadar, ir montado, usar objetos o picar la apagan. Es solo animación (nada de esto cambia cómo se
// mueve de verdad), con Player Animator.
public final class StanceAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "stance");
    // Por DEBAJO de todo lo demás (carrera del elfo 700, Movements 900, Emotecraft 1000, golpes 1100): cualquiera de ellos manda
    // sobre la postura, y los golpes se ponen encima y al acabar se ve esta otra vez
    private static final int LAYER_PRIORITY = 600;
    private static final int FADE_IN_TICKS = 5;
    private static final int SWITCH_FADE_TICKS = 4;
    private static final int FADE_OUT_TICKS = 6;
    // Velocidad (bloques por tick) a partir de la cual se considera que anda; y ticks seguidos que hace falta para cambiar
    // entre quieto y andando (así un paso suelto no cambia la postura)
    private static final double WALK_SPEED = 0.03;
    private static final int SWITCH_TICKS = 3;
    // Ticks en el aire a partir de los cuales ya no es un saltito sino un salto o una caída
    private static final int MAX_AIR_TICKS = 6;

    private static final class Entry {
        long combatUntil;
        boolean active;
        StanceAnimations.Hands hands;
        StanceAnimations.Mode mode;
        int switchTicks;
        int airTicks;
    }

    private static final Map<AbstractClientPlayer, Entry> STATE = new WeakHashMap<>();
    private static long ticks;

    private StanceAnimator() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, player -> new ModifierLayer<>());
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Este jugador acaba de golpear, cubrirse o empujar: entra en modo combate (o lo alarga)
    static void markCombat(AbstractClientPlayer player) {
        STATE.computeIfAbsent(player, p -> new Entry()).combatUntil = ticks + Config.toTicks(Config.COMBAT_MODE_SECONDS.get());
    }

    // ¿Está ahora en modo combate? (con la postura puesta)
    public static boolean isInCombatMode(AbstractClientPlayer player) {
        Entry entry = STATE.get(player);
        return entry != null && entry.active;
    }

    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Una vez por tick de juego (lo llama FistController)
    static void tick() {
        ticks++;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (AbstractClientPlayer player : level.players()) {
            Entry entry = STATE.get(player);
            if (entry != null) {
                update(player, entry);
            }
        }
    }

    private static void update(AbstractClientPlayer player, Entry entry) {
        entry.airTicks = player.onGround() ? 0 : entry.airTicks + 1;
        // Picar, colocar o usar algo con las manos: se acaba el modo combate (la postura taparía esos movimientos)
        if (player.swinging || player.isUsingItem()) {
            entry.combatUntil = 0;
        }
        StanceAnimations.Hands hands = handsOf(player);
        boolean want = Config.COMBAT_STANCE.get() && ticks < entry.combatUntil && hands != null && eligible(player, entry);
        if (!want) {
            if (entry.active) {
                stop(player);
                entry.active = false;
                entry.hands = null;
                entry.mode = null;
            }
            return;
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        StanceAnimations.Mode wanted = Math.sqrt(dx * dx + dz * dz) > WALK_SPEED ? StanceAnimations.Mode.WALK : StanceAnimations.Mode.IDLE;
        if (!entry.active) {
            entry.active = true;
            play(player, entry, hands, wanted, FADE_IN_TICKS);
        } else if (hands != entry.hands) {
            play(player, entry, hands, wanted, SWITCH_FADE_TICKS);
        } else if (wanted != entry.mode) {
            if (++entry.switchTicks >= SWITCH_TICKS) {
                play(player, entry, hands, wanted, SWITCH_FADE_TICKS);
            }
        } else {
            entry.switchTicks = 0;
        }
    }

    private static void play(AbstractClientPlayer player, Entry entry, StanceAnimations.Hands hands, StanceAnimations.Mode mode, int fade) {
        entry.hands = hands;
        entry.mode = mode;
        entry.switchTicks = 0;
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.INOUTSINE),
                    new KeyframeAnimationPlayer(StanceAnimations.of(hands, mode)));
        }
    }

    private static void stop(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }

    // Qué lleva en las manos: puños (o un objeto que no es arma) o una espada en la mano principal; null = no pelea con nada
    private static StanceAnimations.Hands handsOf(AbstractClientPlayer player) {
        Strike.Kind kind = Fists.kindOf(player.getMainHandItem());
        if (kind == null) {
            return null;
        }
        if (kind == Strike.Kind.FIST) {
            return StanceAnimations.Hands.FISTS;
        }
        return player.getMainArm() == HumanoidArm.LEFT ? StanceAnimations.Hands.SWORD_LEFT : StanceAnimations.Hands.SWORD_RIGHT;
    }

    // La postura solo vale en el suelo y sin correr (los saltitos no cuentan como correr), y sin nada que ya anime el cuerpo
    private static boolean eligible(AbstractClientPlayer player, Entry entry) {
        return player.isAlive() && !player.isSpectator() && !player.isSprinting() && !player.isCrouching()
                && !player.isSwimming() && !player.isInWaterOrBubble() && !player.isPassenger() && !player.isSleeping()
                && !player.isFallFlying() && !player.onClimbable() && entry.airTicks <= MAX_AIR_TICKS
                && !MovementsCompat.isAnimating(player);
    }
}
