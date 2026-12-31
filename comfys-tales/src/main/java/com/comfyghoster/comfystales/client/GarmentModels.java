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
// cabeza. Cada prenda tiene su textura (textures/entity/garment/<id>.png, 64x64): lo que no está pintado es transparente. El relieve
// (los cubitos que sobresalen) lo dibuja GarmentRelief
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
        // (las cajas enteras por debajo de la rodilla o del codo van aparte: ver GarmentBend)
        Map<GarmentShapes.Part, CubeListBuilder> lower = new EnumMap<>(GarmentShapes.Part.class);
        for (GarmentShapes.Box box : shape.boxes()) {
            if (GarmentBend.isLower(box)) {
                add(lower.computeIfAbsent(box.part(), p -> CubeListBuilder.create()), GarmentBend.shifted(box));
            } else {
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
        // Las partes de debajo de la articulación: cuelgan de su pieza, con la bisagra en la rodilla o el codo. Brazos y piernas la llevan
        // siempre (aunque esté vacía): de ella cuelga también el relieve de debajo del codo o la rodilla de las mangas y perneras enteras
        // (GarmentRelief), para que se doble con ellas
        for (GarmentShapes.Part limb : new GarmentShapes.Part[] { GarmentShapes.Part.RIGHT_ARM, GarmentShapes.Part.LEFT_ARM,
                GarmentShapes.Part.RIGHT_LEG, GarmentShapes.Part.LEFT_LEG }) {
            lower.computeIfAbsent(limb, p -> CubeListBuilder.create());
        }
        for (Map.Entry<GarmentShapes.Part, CubeListBuilder> entry : lower.entrySet()) {
            parts.get(entry.getKey()).addOrReplaceChild(GarmentBend.LOWER, entry.getValue(),
                    PartPose.offset(0.0f, GarmentBend.joint(entry.getKey()), 0.0f));
        }
        // Si la primera caja (con relieve) se dobla por su centro y no por la articulación (botas a media pierna...), otra bisagra vacía
        // en ese centro, para su relieve
        for (Map.Entry<GarmentShapes.Part, GarmentShapes.Box> entry : GarmentBend.firstBoxes(shape).entrySet()) {
            GarmentShapes.Box box = entry.getValue();
            if (box.hasRelief() && GarmentBend.bendsOffJoint(box)) {
                parts.get(entry.getKey()).addOrReplaceChild(GarmentBend.CENTER, CubeListBuilder.create(),
                        PartPose.offset(0.0f, GarmentBend.bendCenter(box), 0.0f));
            }
        }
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
