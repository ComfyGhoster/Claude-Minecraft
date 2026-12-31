package com.comfyghoster.comfysscarymonsters.client;

import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

// Postura del creeper al correr / abalanzarse (MobAnim.CREEPER_RUN): el torso derecho (no se inclina) y las patas tiradas
// hacia delante, como una persona sentada o derrapando con los pies por delante: la misma postura que el jugador con
// salto + dash. Las cuatro patas se levantan ~83° hacia delante (en el modelo, X negativo = hacia delante) y las de atrás se
// abren un poco hacia los lados. Entra suave en unos 3 ticks para que no sea un salto brusco.
// Las piezas se buscan por su nombre en el modelo (CreeperModel las tiene privadas); si un pack/mod las cambia de nombre, se
// ignora y el creeper se ve normal
final class CreeperPoses {
    // Lo que tarda en ponerse la postura (ticks)
    private static final float BLEND_TICKS = 3.0F;
    // ~83° hacia delante
    private static final float LEG_X = -1.45F;

    private CreeperPoses() {
    }

    static void run(CreeperModel<?> model, float t) {
        float w = Mth.clamp(t / BLEND_TICKS, 0.0F, 1.0F);
        ModelPart root = model.root();
        blend(root, "right_hind_leg", w, LEG_X, -0.12F);
        blend(root, "left_hind_leg", w, LEG_X, 0.12F);
        blend(root, "right_front_leg", w, LEG_X, 0.0F);
        blend(root, "left_front_leg", w, LEG_X, 0.0F);
    }

    private static void blend(ModelPart root, String name, float w, float x, float z) {
        if (root.hasChild(name)) {
            CrawlClient.blend(root.getChild(name), w, x, 0.0F, z);
        }
    }
}
