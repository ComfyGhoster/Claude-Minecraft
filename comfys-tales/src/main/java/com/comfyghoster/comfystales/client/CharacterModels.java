package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

// Las piezas 3D del personaje creado: la cabeza (con su cara pintada, CharacterTextures), los peinados y barbas en 3D y el pecho.
// Todas RECTAS, como el resto de modelos del modpack. Medidas en píxeles de la skin, Y hacia abajo, el personaje mira hacia -Z y su
// derecha está en -X. La cabeza va de (-4,-8,-4) a (4,0,4) desde el cuello; el torso de (-4,0,-2) a (4,12,2).
// El pelo y la barba usan la textura de mechones en grises (CharacterTextures.hair) y se tiñen del color elegido al dibujarlos.
// Cada pieza coge un trozo distinto de esa textura, para que no se vean todas iguales
final class CharacterModels {
    private static ModelPart head;
    private static ModelPart chestSkin;
    private static ModelPart chestArmor;
    private static ModelPart chestCloth;
    private static final Map<Integer, ModelPart> HAIR = new HashMap<>();
    private static final Map<Integer, ModelPart> BEARD = new HashMap<>();

    private CharacterModels() {
    }

    // La capa pintada sobre la cabeza (pelo pintado, cabeza rapada, barba pintada): la caja de la cabeza un pelín más grande que la de
    // la skin (que sigue debajo, con su cara) y más pequeña que su segunda capa
    static ModelPart head() {
        if (head == null) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8,
                    new CubeDeformation(0.3f)), PartPose.ZERO);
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

    // ---------------------------------------------------------------- peinados 3D (Appearance.HAIR_STYLES, desde FIRST_3D_HAIR)
    static ModelPart hair(int style) {
        return HAIR.computeIfAbsent(style, CharacterModels::buildHair);
    }

    private static ModelPart buildHair(int style) {
        Pieces p = new Pieces();
        switch (style) {
            // Corto: un casquete por arriba que baja por detrás
            case 4 -> shortCap(p);
            // Despeinado: el corto con mechones de punta por arriba
            case 5 -> {
                shortCap(p);
                p.tilted(-2.4f, -8.4f, -2.2f, 0.25f, 0.0f, 0.3f, -0.8f, -1.6f, -0.8f, 1.6f, 1.6f, 1.6f, 0.0f);
                p.tilted(1.2f, -8.5f, -1.4f, -0.2f, 0.0f, -0.35f, -0.8f, -1.7f, -0.8f, 1.6f, 1.7f, 1.6f, 0.0f);
                p.tilted(-0.6f, -8.5f, 1.4f, -0.3f, 0.0f, 0.15f, -0.8f, -1.5f, -0.8f, 1.6f, 1.5f, 1.6f, 0.0f);
                p.tilted(2.4f, -8.4f, 2.2f, -0.25f, 0.0f, -0.3f, -0.8f, -1.4f, -0.8f, 1.6f, 1.4f, 1.6f, 0.0f);
                p.tilted(-3.0f, -8.3f, 1.0f, 0.1f, 0.0f, 0.45f, -0.7f, -1.3f, -0.7f, 1.4f, 1.3f, 1.4f, 0.0f);
            }
            // Media melena: hasta la barbilla, con flequillo
            case 6 -> {
                top(p);
                p.box(3.7f, -7.4f, -4.0f, 1.2f, 6.6f, 8.2f, 0.0f);
                p.box(-4.9f, -7.4f, -4.0f, 1.2f, 6.6f, 8.2f, 0.0f);
                p.box(-4.2f, -7.4f, 3.6f, 8.4f, 7.0f, 1.2f, 0.0f);
                p.box(-4.2f, -8.2f, -4.7f, 8.4f, 2.0f, 1.0f, 0.0f);
            }
            // Larga: lisa hasta los hombros, con la raya en medio
            case 7 -> {
                top(p);
                p.box(3.7f, -7.4f, -3.6f, 1.2f, 9.6f, 7.8f, 0.0f);
                p.box(-4.9f, -7.4f, -3.6f, 1.2f, 9.6f, 7.8f, 0.0f);
                p.box(-4.3f, -7.4f, 3.6f, 8.6f, 11.4f, 1.3f, 0.0f);
                p.box(-4.2f, -8.2f, -4.7f, 3.8f, 1.6f, 1.0f, 0.0f);
                p.box(0.4f, -8.2f, -4.7f, 3.8f, 1.6f, 1.0f, 0.0f);
            }
            // Coleta: el corto y una coleta que cae por detrás, con su goma
            case 8 -> {
                shortCap(p);
                p.tilted(0.0f, -6.6f, 4.3f, 0.35f, 0.0f, 0.0f, -1.0f, 0.0f, -0.8f, 2.0f, 7.0f, 1.6f, 0.0f);
                p.tilted(0.0f, -6.6f, 4.3f, 0.35f, 0.0f, 0.0f, -1.2f, 0.0f, -1.0f, 2.4f, 0.9f, 2.0f, 0.0f);
            }
            // Moño: el corto con un moño arriba y atrás
            case 9 -> {
                shortCap(p);
                p.box(-1.7f, -10.6f, 0.4f, 3.4f, 2.8f, 3.4f, 0.0f);
            }
            // Cresta: una franja de pelo de delante atrás (los lados van rapados, pintados)
            case 10 -> {
                p.box(-1.0f, -10.4f, -4.3f, 2.0f, 2.8f, 8.6f, 0.0f);
                p.tilted(0.0f, -9.6f, -4.3f, -0.5f, 0.0f, 0.0f, -1.0f, -1.2f, -1.6f, 2.0f, 1.6f, 1.6f, 0.0f);
            }
            // Trenzas: el corto y dos trenzas que caen por delante de los hombros, con sus nudos
            case 11 -> {
                shortCap(p);
                for (int s = -1; s <= 1; s += 2) {
                    float x = 3.6f * s;
                    p.tilted(x, -3.0f, -1.6f, 0.0f, 0.0f, 0.12f * s, -0.7f, 0.0f, -0.7f, 1.4f, 8.0f, 1.4f, 0.0f);
                    p.tilted(x, -3.0f, -1.6f, 0.0f, 0.0f, 0.12f * s, -0.9f, 2.0f, -0.9f, 1.8f, 1.0f, 1.8f, 0.0f);
                    p.tilted(x, -3.0f, -1.6f, 0.0f, 0.0f, 0.12f * s, -0.9f, 4.4f, -0.9f, 1.8f, 1.0f, 1.8f, 0.0f);
                    p.tilted(x, -3.0f, -1.6f, 0.0f, 0.0f, 0.12f * s, -0.8f, 7.6f, -0.8f, 1.6f, 1.2f, 1.6f, 0.0f);
                }
            }
            // Rizado: mucho volumen alrededor de toda la cabeza, con bultos de rizos
            case 12 -> {
                p.box(-4.8f, -9.8f, -4.8f, 9.6f, 3.2f, 9.6f, 0.0f);
                p.box(4.0f, -7.6f, -4.4f, 1.6f, 5.4f, 8.8f, 0.0f);
                p.box(-5.6f, -7.6f, -4.4f, 1.6f, 5.4f, 8.8f, 0.0f);
                p.box(-4.8f, -7.6f, 3.9f, 9.6f, 6.0f, 1.7f, 0.0f);
                p.box(-4.6f, -8.4f, -5.1f, 9.2f, 1.6f, 1.0f, 0.0f);
                p.box(-3.6f, -10.8f, -2.6f, 2.4f, 1.2f, 2.4f, 0.0f);
                p.box(1.0f, -10.9f, -1.4f, 2.6f, 1.3f, 2.6f, 0.0f);
                p.box(-1.4f, -10.7f, 1.6f, 2.4f, 1.1f, 2.4f, 0.0f);
            }
            // De punta: el corto con pinchos hacia arriba y hacia fuera
            case 13 -> {
                shortCap(p);
                float[][] spikes = { { -2.5f, -2.5f, 0.35f, 0.4f }, { 2.5f, -2.5f, 0.35f, -0.4f }, { -2.5f, 2.0f, -0.3f, 0.4f },
                        { 2.5f, 2.0f, -0.3f, -0.4f }, { 0.0f, -0.3f, 0.0f, 0.0f }, { 0.0f, -3.4f, 0.55f, 0.0f } };
                for (float[] s : spikes) {
                    p.tilted(s[0], -8.6f, s[1], s[2], 0.0f, s[3], -0.8f, -3.0f, -0.8f, 1.6f, 3.0f, 1.6f, 0.0f);
                }
            }
            default -> shortCap(p);
        }
        return p.bake();
    }

    // El casquete de arriba (pegado al cuero cabelludo, que ya va pintado del mismo color)
    private static void top(Pieces p) {
        p.box(-4.0f, -8.0f, -4.0f, 8.0f, 2.2f, 8.0f, 0.45f);
    }

    private static void shortCap(Pieces p) {
        top(p);
        p.box(-4.0f, -6.0f, -0.4f, 8.0f, 3.4f, 4.4f, 0.42f);
    }

    // ---------------------------------------------------------------- barbas 3D (Appearance.BEARD_STYLES, desde el bigote)
    static ModelPart beard(int style) {
        return BEARD.computeIfAbsent(style, CharacterModels::buildBeard);
    }

    private static ModelPart buildBeard(int style) {
        Pieces p = new Pieces();
        switch (style) {
            // Bigote, con las puntas caídas
            case 2 -> mustache(p);
            // Perilla: bigote y la barbilla
            case 3 -> {
                mustache(p);
                p.box(-1.3f, -1.6f, -4.7f, 2.6f, 2.4f, 0.8f, 0.0f);
                p.box(-1.3f, -0.4f, -4.4f, 2.6f, 0.8f, 1.6f, 0.0f);
            }
            // Corta: mejillas, bigote, barbilla y la mandíbula por los lados (la boca queda al aire)
            case 4 -> shortBeard(p, 0.0f);
            // Completa: la corta, más larga por abajo
            case 5 -> shortBeard(p, 1.4f);
            // Larga: la completa con una barba que cae sobre el pecho
            case 6 -> {
                shortBeard(p, 1.4f);
                p.box(-3.2f, 0.8f, -4.9f, 6.4f, 4.8f, 1.3f, 0.0f);
                p.box(-2.0f, 5.4f, -4.8f, 4.0f, 1.8f, 1.1f, 0.0f);
            }
            default -> {
            }
        }
        return p.bake();
    }

    private static void mustache(Pieces p) {
        p.box(-2.6f, -2.7f, -4.6f, 5.2f, 0.9f, 0.7f, 0.0f);
        p.box(-2.9f, -2.2f, -4.55f, 0.8f, 1.3f, 0.6f, 0.0f);
        p.box(2.1f, -2.2f, -4.55f, 0.8f, 1.3f, 0.6f, 0.0f);
    }

    private static void shortBeard(Pieces p, float longer) {
        mustache(p);
        // Barbilla, mejillas y los lados de la mandíbula
        p.box(-4.1f, -1.2f, -4.65f, 8.2f, 1.6f + longer, 0.9f, 0.0f);
        p.box(2.2f, -3.6f, -4.6f, 1.9f, 2.6f, 0.8f, 0.0f);
        p.box(-4.1f, -3.6f, -4.6f, 1.9f, 2.6f, 0.8f, 0.0f);
        p.box(3.95f, -3.8f, -4.2f, 0.8f, 3.6f + longer * 0.6f, 4.4f, 0.0f);
        p.box(-4.75f, -3.8f, -4.2f, 0.8f, 3.6f + longer * 0.6f, 4.4f, 0.0f);
        // Por debajo de la barbilla
        p.box(-4.0f, -0.2f + longer * 0.5f, -4.5f, 8.0f, 0.8f, 4.2f, 0.0f);
    }

    // ---------------------------------------------------------------- piezas
    // Una lista de cajas (rectas o giradas desde un punto) que se hornea en un ModelPart, cada una con su trozo de la textura de mechones
    private static final class Pieces {
        private final MeshDefinition mesh = new MeshDefinition();
        private final PartDefinition root = mesh.getRoot();
        private int count;

        void box(float x, float y, float z, float w, float h, float d, float grow) {
            tilted(0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, x, y, z, w, h, d, grow);
        }

        // Una caja girada (rx, ry, rz en radianes) desde el punto (px, py, pz); x, y, z: su esquina, desde ese punto
        void tilted(float px, float py, float pz, float rx, float ry, float rz, float x, float y, float z, float w, float h, float d,
                float grow) {
            int width = (int) Math.ceil(2.0f * (w + d));
            int height = (int) Math.ceil(h + d);
            int u = Math.max(0, Math.min((count * 9) % 28, 64 - width));
            int v = Math.max(0, Math.min((count * 7) % 24, 64 - height));
            root.addOrReplaceChild("piece" + count++, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d, new CubeDeformation(grow)),
                    PartPose.offsetAndRotation(px, py, pz, rx, ry, rz));
        }

        ModelPart bake() {
            return LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
    }
}
