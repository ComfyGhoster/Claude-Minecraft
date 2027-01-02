package com.comfyghoster.comfystales.client;

import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

// PRIMERA PERSONA CON EL CUERPO DE TALES (lo usa Comfy's First Person, por reflexión): en la vista desde los ojos, Player Animator dibuja los
// brazos (y en las patadas, las piernas) del modelo del jugador, pero sin las capas de Tales: se veía la SKIN en las manos. Esto dibuja,
// solo en las piezas visibles, el cuerpo de Tales (la piel en ropa interior, NakedLayer) y la ropa del guardarropa (GarmentLayer)
public final class FirstPersonBody {
    static final Map<PlayerRenderer, NakedLayer> NAKED = new IdentityHashMap<>();
    static final Map<PlayerRenderer, GarmentLayer<?, ?>> GARMENTS = new IdentityHashMap<>();

    private FirstPersonBody() {
    }

    // ¿Tapa Tales la skin con su cuerpo? (entonces las mangas y perneras de la skin no deben dibujarse)
    public static boolean hidesSkin() {
        // (con la ropa de su skin a la vista, no: PersonalizeScreen)
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return player == null ? TalesClientConfig.underwearBody() : ClientLooks.naked(player);
    }

    // ¿Tapa el cuerpo de Tales también las piernas de la skin? (el elfo no: lleva patas de ciervo, que dibuja otra capa)
    public static boolean coversLegs(AbstractClientPlayer player) {
        return !com.comfyghoster.comfystales.PlayerRaces.is(player, com.comfyghoster.comfystales.Races.ELF);
    }

    // Con el modelo ya colocado (piezas visibles = las que se ven en primera persona) y la pose del modelo
    public static void render(PlayerRenderer renderer, AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffers, int light) {
        NakedLayer naked = NAKED.get(renderer);
        if (naked != null) {
            naked.renderLimbs(pose, buffers, light, player);
        }
        GarmentLayer<?, ?> garments = GARMENTS.get(renderer);
        if (garments != null) {
            garments.renderLimbs(pose, buffers, light, player);
        }
    }
}
