package com.comfyghoster.comfystales.client;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfystales.ComfysTales;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Pone la carrera a saltitos a cada jugador (el tuyo y los de los demás) con Player Animator, la misma librería que
// usan Emotecraft y Comfy's Movements. Solo existe en el cliente.
public final class DeerStepAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "deer_step");
    // Prioridad de la capa: por DEBAJO de los movimientos de Comfy's Movements (900), los gestos de Companions (800) y
    // los bailes de Emotecraft (1000): si alguno de ellos anima al jugador, manda sobre los saltitos
    private static final int LAYER_PRIORITY = 700;

    private DeerStepAnimator() {
    }

    // Se llama una vez al arrancar: cada jugador que aparezca en el mundo tendrá su animación de saltitos (quieta
    // hasta que corra siendo elfo)
    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<IAnimation>(new DeerStepAnimation()));
    }

    // La animación de saltitos de un jugador (la guarda Player Animator con el propio jugador)
    @Nullable
    private static DeerStepAnimation animationOf(AbstractClientPlayer player) {
        Object layer = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
        if (layer instanceof ModifierLayer<?> modifierLayer && modifierLayer.getAnimation() instanceof DeerStepAnimation animation) {
            return animation;
        }
        return null;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : level.players()) {
            DeerStepAnimation animation = animationOf(player);
            if (animation != null) {
                animation.tickState(player);
            }
        }
    }

    // Solo para las capturas de prueba (DevPreview): cuánto está en el aire
    static float devAir(AbstractClientPlayer player) {
        DeerStepAnimation animation = animationOf(player);
        return animation == null ? -1.0f : animation.devAir();
    }

    // ¿Está corriendo a saltitos? (no cuenta el final al parar) Lo preguntan las hojas que le siguen
    static boolean isRunning(AbstractClientPlayer player) {
        DeerStepAnimation animation = animationOf(player);
        return animation != null && animation.isRunning();
    }

    // ¿Está brincando (o terminando de brincar) ahora mismo? Lo pregunta EmfCompat
    public static boolean isAnimating(AbstractClientPlayer player) {
        DeerStepAnimation animation = animationOf(player);
        return animation != null && animation.isActive();
    }
}
