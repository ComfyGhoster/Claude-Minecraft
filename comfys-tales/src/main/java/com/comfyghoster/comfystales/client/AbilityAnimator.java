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

// Pone la animación de lanzar habilidades a cada jugador (el tuyo y los de los demás). El servidor avisa con
// RacePayloads.Cast a todos los que ven al jugador
public final class AbilityAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "ability");
    // Por encima de los saltitos (700): si corre y lanza las raíces, manda el lanzamiento. Por debajo de Movements (900)
    private static final int LAYER_PRIORITY = 750;

    private AbilityAnimator() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<IAnimation>(new AbilityCastAnimation()));
    }

    @Nullable
    private static AbilityCastAnimation animationOf(AbstractClientPlayer player) {
        Object layer = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
        if (layer instanceof ModifierLayer<?> modifierLayer && modifierLayer.getAnimation() instanceof AbilityCastAnimation animation) {
            return animation;
        }
        return null;
    }

    public static void onCast(int entityId, String ability) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(entityId) instanceof AbstractClientPlayer player) {
            AbilityCastAnimation animation = animationOf(player);
            if (animation != null) {
                animation.start();
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : minecraft.level.players()) {
            AbilityCastAnimation animation = animationOf(player);
            if (animation != null) {
                animation.tickState();
            }
        }
    }

    // ¿Está lanzando una habilidad ahora mismo? Lo pregunta EmfCompat
    public static boolean isAnimating(AbstractClientPlayer player) {
        AbilityCastAnimation animation = animationOf(player);
        return animation != null && animation.isActive();
    }
}
