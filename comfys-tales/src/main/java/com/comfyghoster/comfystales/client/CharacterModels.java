package com.comfyghoster.comfystales.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

// Las piezas 3D del personaje creado: la capa pintada de la cabeza (CharacterTextures) y el pecho. El pelo y la barba van aparte
// (HairStyles y HairRenderer). Medidas en píxeles de la skin, Y hacia abajo, el personaje mira hacia -Z y su derecha está en -X. La
// cabeza va de (-4,-8,-4) a (4,0,4) desde el cuello; el torso de (-4,0,-2) a (4,12,2)
final class CharacterModels {
    private static ModelPart head;
    private static ModelPart chestSkin;
    private static ModelPart chestArmor;
    private static ModelPart chestCloth;

    private CharacterModels() {
    }

    // La capa pintada sobre la cabeza (cuero cabelludo, frente despejada y barba de tres días): las caras de la cabeza, pegadas a las de la
    // skin (que sigue debajo, con su cara): más separadas, de lado asomaría una raya de su pelo entre las dos
    static ModelPart head() {
        if (head == null) {
            MeshDefinition mesh = new MeshDefinition();
            CubeListBuilder faces = CubeListBuilder.create().texOffs(0, 0).addBox(-4.0f, -8.0f, -4.0f, 8.0f, 8.0f, 8.0f, new CubeDeformation(0.035f));
            mesh.getRoot().addOrReplaceChild("head", faces, PartPose.ZERO);
            head = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return head;
    }

    // El pecho: una caja de 7x3x2 en el pecho, inclinada un poco (la parte de abajo sale más). La de piel usa la textura de la apariencia;
    // con armadura o camisa, la misma caja algo más grande con la textura de la armadura o de la prenda, cogiendo la parte del pecho
    // (en las dos, el torso empieza en (16,16): su cara de delante en (20,20))
    private static final float CHEST_TILT = -0.22f;

    static ModelPart chestSkin() {
        if (chestSkin == null) {
            chestSkin = chest(32, 0, 64, 64, 0.0f);
        }
        return chestSkin;
    }

    static ModelPart chestArmor() {
        if (chestArmor == null) {
            chestArmor = chest(18, 19, 64, 32, 0.7f);
        }
        return chestArmor;
    }

    static ModelPart chestCloth() {
        if (chestCloth == null) {
            chestCloth = chest(18, 19, 64, 64, 0.34f);
        }
        return chestCloth;
    }

    private static ModelPart chest(int u, int v, int texW, int texH, float grow) {
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("chest", CubeListBuilder.create().texOffs(u, v).addBox(-3.5f, 0.0f, -1.8f, 7, 3, 2,
                new CubeDeformation(grow)), PartPose.offsetAndRotation(0.0f, 2.2f, -2.0f, CHEST_TILT, 0.0f, 0.0f));
        return LayerDefinition.create(mesh, texW, texH).bakeRoot();
    }
}
