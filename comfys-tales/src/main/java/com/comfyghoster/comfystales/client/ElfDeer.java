package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// El Elfo es medio ciervo (como un fauno): patas de ciervo en vez de piernas, cuernos, cola y un taparrabos que no se quita.
// Lo usan el personaje del mundo (ElfLayer) y el de los menús (RacePreview). Todo son piezas RECTAS (sin doblar), como el resto
// de las animaciones del modpack. Textura: textures/entity/elf_deer.png (la pinta herramientas/GenerarCiervo.java).
// Medidas en píxeles de la skin, Y hacia abajo, el personaje mira hacia -Z y su derecha está en -X:
// - cada pata (en el espacio de la pierna, que va de y=0 en la cadera a y=12 en el suelo): un muslo grueso con pelo, una caña fina
//   un poco más atrás (así parece la pata de un ciervo aunque no se doble), un mechón claro sobre la pezuña y la pezuña oscura con su
//   hendidura; y mechones de pelo que cuelgan por detrás y por fuera del muslo
// - los cuernos salen de lo alto de la cabeza hacia arriba, hacia fuera y algo atrás, con dos puntas cada uno
// - la cola, corta, marrón por fuera y blanca por debajo, sale de la parte de atrás de la cadera y se mueve un poco
// - el taparrabos: un cinturón de cuero y dos paños de tela simulada (Cloth), delante y detrás, que se mecen como el manto
final class ElfDeer {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/entity/elf_deer.png");

    // Los paños del taparrabos: cuelgan de la cintura (y = 11,5) hasta medio muslo, delante y detrás del cuerpo
    static final Cloth FRONT_CLOTH = new Cloth(new Cloth.Spec(5, 7, 3.0f, 9.0f, 11.5f, 3.3f, -1, 3.4f, 5.5f, 11.0f, 26.0f,
            32.0f, 16.0f, 12.0f, 18.0f));
    static final Cloth BACK_CLOTH = new Cloth(new Cloth.Spec(5, 7, 3.0f, 9.0f, 11.5f, 4.5f, 1, 4.8f, 5.5f, 11.0f, 26.0f,
            48.0f, 16.0f, 12.0f, 18.0f));

    private static ModelPart rightLeg;
    private static ModelPart leftLeg;
    private static ModelPart antlers;

    private static ModelPart belt;

    private ElfDeer() {
    }

    private static ModelPart leg(boolean left) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        float out = left ? 1.0f : -1.0f;
        // El anca (glúteo y parte alta del muslo): ancha y honda, sale bastante por detrás (el glúteo) y algo por fuera; empieza por encima
        // de la cadera para tapar la unión con el cuerpo
        root.addOrReplaceChild("haunch", CubeListBuilder.create().texOffs(0, 48).addBox(-2.6f, -1.0f, -2.6f, 5, 5, 6,
                new net.minecraft.client.model.geom.builders.CubeDeformation(0.15f)), PartPose.ZERO);
        // El glúteo, más redondo: un bulto detrás del anca
        root.addOrReplaceChild("glute", CubeListBuilder.create().texOffs(0, 0).addBox(-2.2f, -0.3f, 2.6f, 5, 4, 2,
                new net.minecraft.client.model.geom.builders.CubeDeformation(-0.1f)), PartPose.offset(-0.3f * out, 0.0f, 0.0f));
        // El muslo, que se va estrechando hacia el corvejón
        root.addOrReplaceChild("thigh", CubeListBuilder.create().texOffs(22, 48).addBox(-2.5f, 3.6f, -2.3f, 5, 3, 5,
                new net.minecraft.client.model.geom.builders.CubeDeformation(-0.2f)), PartPose.ZERO);
        root.addOrReplaceChild("hock", CubeListBuilder.create().texOffs(42, 48).addBox(-2.0f, 6.0f, -1.6f, 4, 1, 4,
                new net.minecraft.client.model.geom.builders.CubeDeformation(-0.15f)), PartPose.ZERO);
        // La caña fina (algo hacia atrás), el mechón y la pezuña: van juntos en "lower", que gira por el corvejón (y = 6,5) cuando la
        // animación dobla la rodilla (2026-11-19: antes la pata era rígida)
        PartDefinition lower = root.addOrReplaceChild("lower", CubeListBuilder.create(), PartPose.offset(0.0f, 6.5f, 0.0f));
        lower.addOrReplaceChild("shank", CubeListBuilder.create().texOffs(0, 12).addBox(-1.5f, 0.0f, -1.0f, 3, 4, 3), PartPose.ZERO);
        lower.addOrReplaceChild("tuft", CubeListBuilder.create().texOffs(0, 19).addBox(-2.0f, 3.1f, -1.6f, 4, 1, 4), PartPose.ZERO);
        lower.addOrReplaceChild("hoof", CubeListBuilder.create().texOffs(0, 24).addBox(-2.0f, 3.5f, -2.2f, 4, 2, 4), PartPose.ZERO);
        // Mechones de pelo: por detrás (bajo el glúteo) y por fuera del muslo (láminas con las puntas recortadas en la textura)
        root.addOrReplaceChild("back_fur", CubeListBuilder.create().texOffs(20, 0).addBox(-2.5f, 0.5f, 0.0f, 5, 8, 0),
                PartPose.offset(0.0f, 2.0f, 3.2f));
        root.addOrReplaceChild("side_fur", CubeListBuilder.create().texOffs(30, 0).addBox(0.0f, 0.5f, -2.5f, 0, 8, 5),
                PartPose.offset(2.6f * out, 0.0f, 0.0f));
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    // Los cuernos: grandes y gruesos, en ESPIRAL (como los de un carnero o un diablo). Cada cuerno es una cadena de segmentos, cada uno
    // más fino y más corto que el anterior y girado siempre lo mismo respecto a él: así la cadena se va enroscando sola. Salen de los lados
    // de lo alto de la cabeza, primero hacia fuera y arriba, y se curvan hacia atrás y hacia abajo. Claros en la base y oscuros en la punta
    // texOffs / tamaño / largo de cada segmento (en la textura, fila 40)
    private static final int[][] HORN_SEGMENTS = {
            // u, v, ancho (= fondo), largo
            { 0, 40, 3, 3 },
            { 12, 40, 3, 3 },
            { 24, 40, 2, 3 },
            { 32, 40, 2, 2 },
            { 40, 40, 1, 2 },
            { 44, 40, 1, 2 } };
    // Cuánto se dobla cada segmento respecto al anterior (radianes): hacia atrás, hacia arriba/dentro y enroscándose
    private static final float HORN_BEND_BACK = -0.5f;
    private static final float HORN_BEND_UP = -0.42f;
    private static final float HORN_TWIST = 0.3f;

    private static ModelPart antlers() {
        if (antlers == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            for (int s = -1; s <= 1; s += 2) {
                String name = s < 0 ? "right" : "left";
                // La base: de lo alto de la cabeza, hacia fuera (casi en horizontal) y algo hacia atrás
                PartDefinition parent = root;
                for (int n = 0; n < HORN_SEGMENTS.length; n++) {
                    int[] seg = HORN_SEGMENTS[n];
                    float half = seg[2] / 2.0f;
                    // (cada segmento algo más estrecho que su caja, para que el paso de uno a otro sea suave)
                    CubeListBuilder cube = CubeListBuilder.create().texOffs(seg[0], seg[1]).addBox(-half, -seg[3], -half, seg[2], seg[3],
                            seg[2], new net.minecraft.client.model.geom.builders.CubeDeformation(n % 2 == 1 ? -0.2f : 0.0f));
                    PartPose partPose = n == 0
                            ? PartPose.offsetAndRotation(3.0f * s, -7.0f, -0.5f, -0.25f, 0.0f, 1.0f * s)
                            : PartPose.offsetAndRotation(0.0f, -HORN_SEGMENTS[n - 1][3] + 0.4f, 0.0f, HORN_BEND_BACK, HORN_TWIST * s,
                                    HORN_BEND_UP * -s);
                    parent = parent.addOrReplaceChild(name + "_horn_" + n, cube, partPose);
                }
            }
            antlers = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return antlers;
    }


    private static ModelPart belt() {
        if (belt == null) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("belt", CubeListBuilder.create().texOffs(0, 32).addBox(-4.5f, 10.2f, -2.1f, 9, 2, 5,
                    new net.minecraft.client.model.geom.builders.CubeDeformation(0.25f, 0.1f, 0.9f)),
                    PartPose.ZERO);
            belt = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return belt;
    }

    // Una pata, con la pose ya puesta en esa pierna (model.rightLeg/leftLeg.translateAndRotate). consumer: con TEXTURE. knee: cuánto se
    // dobla el corvejón (radianes; positivo = la caña hacia atrás), la doblez que la animación le pone a esa pierna (ver bendOf)
    static void renderLeg(PoseStack pose, VertexConsumer consumer, int light, int overlay, boolean left, float knee) {
        if (rightLeg == null) {
            rightLeg = leg(false);
            leftLeg = leg(true);
        }
        ModelPart leg = left ? leftLeg : rightLeg;
        leg.getChild("lower").xRot = net.minecraft.util.Mth.clamp(knee, -0.3f, 2.4f);
        leg.render(pose, consumer, light, overlay);
    }

    // La doblez de la rodilla que una animación de Player Animator le pone ahora a esta pierna ("rightLeg" o "leftLeg"; en radianes, 0 si
    // ninguna la dobla): la de los golpes de Comfy's Combat, los saltos de Comfy's Movements...
    static float bendOf(net.minecraft.client.player.AbstractClientPlayer player, String part) {
        if (player instanceof dev.kosmx.playerAnim.impl.IAnimatedPlayer animated) {
            var animation = animated.playerAnimator_getAnimation();
            if (animation != null && animation.isActive()) {
                Float bend = animation.getBend(part).getRight();
                return bend != null ? bend : 0.0f;
            }
        }
        return 0.0f;
    }

    // Los cuernos, con la pose ya puesta en la cabeza
    static void renderAntlers(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        antlers().render(pose, consumer, light, overlay);
    }

    static void renderBelt(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        belt().render(pose, consumer, light, overlay);
    }

    // Cuánto (en bloques) se adelantan las patas respecto al torso (el brinco del trote echa las caderas hacia delante): el paño de delante
    // se adelanta igual para no quedar tapado por los muslos. Y cuánto se atrasan (agachado), para el de detrás
    static float frontShift(ModelPart rightLeg, ModelPart leftLeg) {
        return Math.min(0.0f, Math.min(rightLeg.z, leftLeg.z)) / 16.0f;
    }

    static float backShift(ModelPart rightLeg, ModelPart leftLeg) {
        return Math.max(0.0f, Math.max(rightLeg.z, leftLeg.z)) / 16.0f;
    }

}
