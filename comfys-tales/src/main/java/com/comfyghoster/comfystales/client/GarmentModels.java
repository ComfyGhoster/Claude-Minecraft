package com.comfyghoster.comfystales.client;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.GarmentShapes;
import com.comfyghoster.comfystales.Garments;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

// Los modelos 3D de las prendas, hechos con las medidas de GarmentShapes (las mismas que usa el generador de sus texturas). Cada uno
// tiene las mismas piezas que un humanoide (cabeza, cuerpo, brazos, piernas) para copiar la postura del jugador o del zombi que la
// lleva (como hace Minecraft con la armadura); los sombreros con la punta doblada llevan además sus piezas giradas colgando de la
// cabeza. Cada prenda tiene su textura (textures/entity/garment/<id>.png, 64x64): lo que no está pintado es transparente. Aquí solo van las
// cajas de la cabeza: las del torso, los brazos y las piernas, y el relieve (los cubitos que sobresalen), los dibuja GarmentMesh
public final class GarmentModels {
    // Las prendas que se dibujan con un modelo de aquí (la capa del elfo la dibuja ElfLayer, con su tela simulada)
    private static final Map<String, ModelLayerLocation> LAYERS = new LinkedHashMap<>();

    static {
        for (Garments.Garment garment : Garments.ALL) {
            if (garment != Garments.ELF_MANTLE && GarmentShapes.of(garment.id()) != null) {
                LAYERS.put(garment.id(), new ModelLayerLocation(
                        ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "garment_" + garment.id()), "main"));
            }
        }
    }

    private GarmentModels() {
    }

    public static ResourceLocation texture(Garments.Garment garment) {
        return ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/entity/garment/" + garment.id() + ".png");
    }

    public static boolean hasModel(Garments.Garment garment) {
        return LAYERS.containsKey(garment.id());
    }

    // Se registran las formas de todas las prendas (una vez, al arrancar)
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Map.Entry<String, ModelLayerLocation> entry : LAYERS.entrySet()) {
            event.registerLayerDefinition(entry.getValue(), () -> create(entry.getKey()));
        }
    }

    // Un modelo listo para dibujar de cada prenda, para una capa (de jugadores o de zombis)
    public static <T extends LivingEntity> Map<String, HumanoidModel<T>> bake(EntityModelSet models) {
        Map<String, HumanoidModel<T>> baked = new LinkedHashMap<>();
        for (Map.Entry<String, ModelLayerLocation> entry : LAYERS.entrySet()) {
            baked.put(entry.getKey(), new HumanoidModel<>(models.bakeLayer(entry.getValue())));
        }
        return baked;
    }

    private static LayerDefinition create(String id) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        GarmentShapes.Shape shape = GarmentShapes.of(id);
        // Las cajas de cada pieza del cuerpo
        Map<GarmentShapes.Part, CubeListBuilder> cubes = new EnumMap<>(GarmentShapes.Part.class);
        for (GarmentShapes.Part part : GarmentShapes.Part.values()) {
            cubes.put(part, CubeListBuilder.create());
        }
        // (las del torso, los brazos y las piernas las dibuja GarmentMesh, que las dobla con el cuerpo)
        for (GarmentShapes.Box box : shape.boxes()) {
            if (box.part() == GarmentShapes.Part.HEAD) {
                add(cubes.get(box.part()), box);
            }
        }
        // Las mismas posiciones que las piezas de un humanoide normal (HumanoidModel.createMesh)
        Map<GarmentShapes.Part, PartDefinition> parts = new EnumMap<>(GarmentShapes.Part.class);
        parts.put(GarmentShapes.Part.HEAD, root.addOrReplaceChild("head", cubes.get(GarmentShapes.Part.HEAD), PartPose.offset(0.0f, 0.0f, 0.0f)));
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.offset(0.0f, 0.0f, 0.0f));
        parts.put(GarmentShapes.Part.BODY, root.addOrReplaceChild("body", cubes.get(GarmentShapes.Part.BODY), PartPose.offset(0.0f, 0.0f, 0.0f)));
        parts.put(GarmentShapes.Part.RIGHT_ARM, root.addOrReplaceChild("right_arm", cubes.get(GarmentShapes.Part.RIGHT_ARM),
                PartPose.offset(-5.0f, 2.0f, 0.0f)));
        parts.put(GarmentShapes.Part.LEFT_ARM, root.addOrReplaceChild("left_arm", cubes.get(GarmentShapes.Part.LEFT_ARM),
                PartPose.offset(5.0f, 2.0f, 0.0f)));
        parts.put(GarmentShapes.Part.RIGHT_LEG, root.addOrReplaceChild("right_leg", cubes.get(GarmentShapes.Part.RIGHT_LEG),
                PartPose.offset(-1.9f, 12.0f, 0.0f)));
        parts.put(GarmentShapes.Part.LEFT_LEG, root.addOrReplaceChild("left_leg", cubes.get(GarmentShapes.Part.LEFT_LEG),
                PartPose.offset(1.9f, 12.0f, 0.0f)));
        // Las piezas giradas (en orden: una pieza puede colgar de otra anterior)
        Map<String, PartDefinition> pieces = new HashMap<>();
        for (GarmentShapes.Piece piece : shape.pieces()) {
            PartDefinition parent = piece.parent() != null ? pieces.get(piece.parent()) : parts.get(piece.part());
            CubeListBuilder builder = CubeListBuilder.create();
            for (GarmentShapes.Box box : piece.boxes()) {
                add(builder, box);
            }
            pieces.put(piece.name(), parent.addOrReplaceChild(piece.name(), builder, PartPose.offsetAndRotation(piece.px(), piece.py(), piece.pz(),
                    piece.rx() * Mth.DEG_TO_RAD, piece.ry() * Mth.DEG_TO_RAD, piece.rz() * Mth.DEG_TO_RAD)));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void add(CubeListBuilder builder, GarmentShapes.Box box) {
        builder.texOffs(box.u(), box.v()).addBox(box.x(), box.y(), box.z(), box.w(), box.h(), box.d(), new CubeDeformation(box.grow()));
    }
}
