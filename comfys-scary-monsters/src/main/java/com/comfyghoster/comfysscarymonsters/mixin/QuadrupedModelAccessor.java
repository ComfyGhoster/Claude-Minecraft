package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelPart;

// Las piezas de los cuadrúpedos (vacas, cerdos, ovejas, osos...) son privadas: esto deja leerlas para sus reacciones a los golpes
@Mixin(QuadrupedModel.class)
public interface QuadrupedModelAccessor {
    @Accessor("head")
    ModelPart comfysscarymonsters$head();

    @Accessor("rightHindLeg")
    ModelPart comfysscarymonsters$rightHindLeg();

    @Accessor("leftHindLeg")
    ModelPart comfysscarymonsters$leftHindLeg();

    @Accessor("rightFrontLeg")
    ModelPart comfysscarymonsters$rightFrontLeg();

    @Accessor("leftFrontLeg")
    ModelPart comfysscarymonsters$leftFrontLeg();
}
