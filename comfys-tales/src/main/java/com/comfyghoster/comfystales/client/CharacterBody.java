package com.comfyghoster.comfystales.client;

import javax.annotation.Nullable;

import com.comfyghoster.comfystales.Appearance;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;

// Las proporciones del personaje creado: el músculo (brazos, piernas y torso más gruesos) y la contextura (la mujer, más delgada). Se
// hacen con la escala de cada pieza del modelo (la armadura y la ropa la copian, así que le quedan igual). Lo llama el mixin de PlayerModel:
// al empezar a colocar las piezas se vuelve todo a 1 (el modelo es el mismo para todos los jugadores) y al terminar se aplica lo de este
// jugador. Con el torso más estrecho o más ancho, los brazos se acercan o se apartan para seguir pegados a él
public final class CharacterBody {
    private CharacterBody() {
    }

    public static void reset(PlayerModel<?> model) {
        for (ModelPart part : new ModelPart[] { model.body, model.jacket, model.rightArm, model.rightSleeve, model.leftArm,
                model.leftSleeve, model.rightLeg, model.rightPants, model.leftLeg, model.leftPants }) {
            part.xScale = 1.0f;
            part.yScale = 1.0f;
            part.zScale = 1.0f;
        }
    }

    public static void apply(PlayerModel<?> model, AbstractClientPlayer player) {
        Appearance look = ClientAppearance.of(player);
        if (look == null) {
            return;
        }
        float m = look.muscle();
        float bodyX;
        float bodyZ;
        float arm;
        float legX;
        float legZ;
        if (look.female()) {
            bodyX = 0.9f + 0.08f * m;
            bodyZ = 0.94f + 0.1f * m;
            arm = 0.92f + 0.16f * m;
            legX = 0.94f + 0.06f * m;
            legZ = 0.94f + 0.08f * m;
        } else {
            bodyX = 0.96f + 0.12f * m;
            bodyZ = 0.96f + 0.16f * m;
            arm = 0.94f + 0.24f * m;
            legX = 0.97f + 0.1f * m;
            legZ = 0.97f + 0.1f * m;
        }
        scale(model.body, bodyX, 1.0f, bodyZ);
        scale(model.jacket, bodyX, 1.0f, bodyZ);
        for (ModelPart part : new ModelPart[] { model.rightArm, model.rightSleeve, model.leftArm, model.leftSleeve }) {
            scale(part, arm, 1.0f, arm);
        }
        for (ModelPart part : new ModelPart[] { model.rightLeg, model.rightPants, model.leftLeg, model.leftPants }) {
            scale(part, legX, 1.0f, legZ);
        }
        // Los brazos, pegados al torso: el borde de dentro del brazo (1 píxel hacia dentro desde su eje, en cualquier tipo de brazo) en el
        // borde del torso
        float shift = 5.0f - 4.0f * bodyX - arm;
        model.rightArm.x += shift;
        model.rightSleeve.x += shift;
        model.leftArm.x -= shift;
        model.leftSleeve.x -= shift;
    }

    private static void scale(ModelPart part, float x, float y, float z) {
        part.xScale *= x;
        part.yScale *= y;
        part.zScale *= z;
    }

    // Brazos finos o normales según el personaje creado (null = los de su skin, como siempre)
    @Nullable
    public static PlayerSkin.Model armsOf(AbstractClientPlayer player) {
        // (con la ropa de su skin a la vista, los de esa skin)
        PlayerSkin.Model ofSkin = ClientLooks.model(player);
        if (ofSkin != null) {
            return ofSkin;
        }
        Appearance look = ClientAppearance.of(player);
        if (look == null) {
            return null;
        }
        return look.slimArms() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
    }
}
