package com.comfyghoster.comfystales.client;

import java.util.List;

import com.comfyghoster.comfystales.Races;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.state.BlockState;

// El personaje en 3D de la pantalla de elección, de pie sobre un pedestal de piedra con musgo y plantas.
// Igual que en Comfy's HUD, usa su propio modelo de jugador con la skin (así no lo tocan las animaciones de otros
// mods como Fresh Animations) y las posturas se calculan aquí mismo, en cada fotograma. La carrera a saltitos sale de
// DeerStepMotion, lo mismo que usa el personaje en el mundo.
//
// Medidas del modelo: "píxeles de la skin", con la Y hacia abajo; el personaje mira hacia -Z y su derecha está en -X.
// Ángulos en radianes: xRot negativo = la pieza va hacia delante.
final class RacePreview {
    // Visto un poco desde arriba, para que se vea la parte de arriba del pedestal (grados)
    private static final float VIEW_PITCH = 12.0f;
    // Vistas de los botones (grados): de frente, de perfil y de espaldas
    static final float FRONT = 0.0f;
    static final float PROFILE = 90.0f;
    static final float BACK = 180.0f;
    // Al enseñar la carrera se gira a tres cuartos para que se vean bien las piernas
    private static final float RUN_YAW = 62.0f;

    private static Parts wide;
    private static Parts slim;

    // Giro actual y al que va (grados). Mientras se arrastra con el ratón, el giro lo pone el ratón
    float yaw = -18.0f;
    float targetYaw = FRONT;
    boolean dragging;
    // Animación que se enseña (por ahora solo "run": correr a saltitos)
    String preview;
    // Con orejas y manto (la raza elegida en la lista es el Elfo)
    boolean elfLook = true;
    // Con las orejas puntiagudas (false = solo el manto; el menú principal)
    boolean showEars = true;
    // Con el pedestal de piedra bajo los pies (la pantalla actual dibuja su propio disco de musgo y no lo usa)
    boolean showPedestal = true;
    // Sentado en una roca de bloques (el menú principal antiguo): piernas colgando, una mano en la rodilla y la otra apoyada
    boolean sitting;
    // El manto con tela simulada que se mueve con el viento (el menú principal). windDirection = hacia dónde sopla, en el espacio
    // del torso (+x = el lado izquierdo del personaje, +z = su espalda); windSpeed = velocidad media en bloques/s
    boolean windyCape;
    // Sopla sobre todo de lado (se ve mucho más desde atrás, con la capa cabeceando de un lado a otro) y algo hacia atrás. 11 b/s de
    // media con rachas: la tela se despega y ondea unos 20-35° (la del mundo es mucho más suave)
    final org.joml.Vector3f windDirection = new org.joml.Vector3f(0.55f, 0.0f, 0.83f);
    double windSpeed = 14.0;
    // Cuánto sube el cuerpo al sentarse (bloques): roca de 1 de alto menos las caderas (0,75) y un poco que se hunde
    private static final float SIT_RAISE = 0.28f;
    private final DeerStepMotion run = new DeerStepMotion();
    private float time;
    private float bowStart = -10.0f;
    // true en cada "aterrizaje" de un saltito (la pantalla saca unas hojas de los pies)
    boolean landed;

    // Las piezas del modelo, buscadas una sola vez
    private record Parts(ModelPart head, ModelPart hat, ModelPart body, ModelPart jacket, ModelPart rightArm,
            ModelPart leftArm, ModelPart rightSleeve, ModelPart leftSleeve, ModelPart rightLeg, ModelPart leftLeg,
            ModelPart rightPants, ModelPart leftPants) {
        static Parts build(boolean slimArms) {
            ModelPart root = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slimArms), 64, 64).bakeRoot();
            return new Parts(root.getChild("head"), root.getChild("hat"), root.getChild("body"), root.getChild("jacket"),
                    root.getChild("right_arm"), root.getChild("left_arm"), root.getChild("right_sleeve"),
                    root.getChild("left_sleeve"), root.getChild("right_leg"), root.getChild("left_leg"),
                    root.getChild("right_pants"), root.getChild("left_pants"));
        }

        List<ModelPart> all() {
            return List.of(head, hat, body, jacket, rightArm, leftArm, rightSleeve, leftSleeve, rightLeg, leftLeg,
                    rightPants, leftPants);
        }
    }

    private static Parts parts(boolean slimArms) {
        if (slimArms) {
            if (slim == null) {
                slim = Parts.build(true);
            }
            return slim;
        }
        if (wide == null) {
            wide = Parts.build(false);
        }
        return wide;
    }

    // Una reverencia élfica (al abrir la pantalla y al elegir la raza en la lista)
    void bow() {
        bowStart = time;
    }

    void update(float dt) {
        time += dt;
        boolean running = Races.PREVIEW_RUN.equals(preview);
        run.update(running, false, dt, DeerStepMotion.BOUNDS_PER_SECOND);
        landed = run.landed;
        if (!dragging) {
            float goal = running ? nearest(RUN_YAW) : targetYaw;
            yaw += (goal - yaw) * (1.0f - (float) Math.exp(-dt * 6.0f));
        }
    }

    // Para las capturas de prueba: cuánto está en el aire
    float devAir() {
        return run.blend > 0.0f ? DeerStepMotion.air(run.phase) : 0.0f;
    }

    // El ángulo equivalente (sumando o restando vueltas enteras) más cercano al giro actual, para no dar vueltas de más
    // si antes se ha girado mucho con el ratón
    float nearest(float angle) {
        return angle + 360.0f * Math.round((yaw - angle) / 360.0f);
    }

    // cx, feetY: dónde van los pies en la pantalla. scale: píxeles por bloque. z: profundidad en la pantalla
    void render(GuiGraphics graphics, float cx, float feetY, float scale, float z) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        PlayerSkin skin = player != null ? player.getSkin() : minecraft.getSkinManager().getInsecureSkin(minecraft.getGameProfile());
        Parts parts = parts(skin.model() == PlayerSkin.Model.SLIM);

        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(cx, feetY, z);
        // Como en el inventario de Minecraft: la Z al revés para que no salga como en un espejo
        pose.scale(scale, scale, -scale);
        pose.mulPose(Axis.XP.rotationDegrees(VIEW_PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(yaw + Mth.sin(time * 0.55f) * 3.0f * (dragging ? 0.0f : 1.0f)));
        Lighting.setupForEntityInInventory();

        if (showPedestal) {
            renderPedestal(pose, graphics, minecraft.getBlockRenderer());
        }
        if (sitting) {
            renderRock(pose, graphics, minecraft.getBlockRenderer());
        }

        float bow = bowAmount();
        float landing = DeerStepMotion.landCrouch(run.landTimer);
        pose.pushPose();
        // Del suelo a la "altura de los hombros" del modelo (24 píxeles = 1,5 bloques); la Y del modelo va hacia abajo.
        // Al agacharse (reverencia o aterrizaje de golpe) todo el cuerpo baja un poco, como en el juego. Sentado en la roca,
        // las caderas (0,75 sobre los pies) quedan sobre su cara de arriba (1 bloque): todo sube SIT_RAISE
        float hop = DeerStepMotion.hop(run.phase) * run.blend;
        pose.translate(0.0f, -1.5f - hop + DeerStepMotion.CROUCH_DROP * (bow + landing) - (sitting ? SIT_RAISE : 0.0f), 0.0f);
        tiltWhileRunning(pose);
        pose(parts, bow, landing);
        VertexConsumer consumer = graphics.bufferSource().getBuffer(RenderType.entityTranslucent(skin.texture()));
        int light = LightTexture.FULL_BRIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;
        parts.head().render(pose, consumer, light, overlay);
        parts.body().render(pose, consumer, light, overlay);
        parts.rightArm().render(pose, consumer, light, overlay);
        parts.leftArm().render(pose, consumer, light, overlay);
        // (el elfo lleva patas de ciervo en vez de piernas: van en renderElfLook)
        if (!elfLook) {
            parts.rightLeg().render(pose, consumer, light, overlay);
            parts.leftLeg().render(pose, consumer, light, overlay);
        }
        renderIfShown(player, PlayerModelPart.HAT, parts.hat(), pose, consumer);
        renderIfShown(player, PlayerModelPart.JACKET, parts.jacket(), pose, consumer);
        renderIfShown(player, PlayerModelPart.RIGHT_SLEEVE, parts.rightSleeve(), pose, consumer);
        renderIfShown(player, PlayerModelPart.LEFT_SLEEVE, parts.leftSleeve(), pose, consumer);
        if (!elfLook) {
            renderIfShown(player, PlayerModelPart.RIGHT_PANTS_LEG, parts.rightPants(), pose, consumer);
            renderIfShown(player, PlayerModelPart.LEFT_PANTS_LEG, parts.leftPants(), pose, consumer);
        }
        // El aspecto del Elfo: orejas puntiagudas y manto (el faldón se mece más al correr y en lo alto del brinco)
        if (elfLook) {
            renderElfLook(graphics, pose, parts, skin, light, overlay);
        }
        pose.popPose();

        graphics.flush();
        // La luz de siempre para los objetos de los menús
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    private void renderElfLook(GuiGraphics graphics, PoseStack pose, Parts parts, PlayerSkin skin, int light, int overlay) {
        // Las orejas de elfo (el menú principal las quita: solo lleva la capa)
        if (showEars) {
            pose.pushPose();
            parts.head().translateAndRotate(pose);
            ElfCosmetics.renderEars(pose, graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(skin.texture())), light, overlay);
            ElfDeer.renderAntlers(pose, graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(ElfDeer.TEXTURE)), light, overlay);
            pose.popPose();
        }
        // Medio ciervo: patas, cola, cinturón y los paños del taparrabos (aquí rígidos, meciéndose con el brinco)
        VertexConsumer deer = graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(ElfDeer.TEXTURE));
        for (boolean left : new boolean[] { false, true }) {
            pose.pushPose();
            (left ? parts.leftLeg() : parts.rightLeg()).translateAndRotate(pose);
            ElfDeer.renderLeg(pose, deer, light, overlay, left, 0.0f);
            pose.popPose();
        }
        pose.pushPose();
        parts.body().translateAndRotate(pose);
        ElfTail.drawRest(pose, deer, light, overlay, time * 20.0f, run.blend);
        ElfDeer.renderBelt(pose, deer, light, overlay);
        float clothSwing = (3.0f + run.blend * 18.0f + Mth.sin(time * 1.3f) * 2.0f) * Mth.DEG_TO_RAD;
        VertexConsumer clothBuffer = graphics.bufferSource().getBuffer(RenderType.entityCutoutNoCull(ElfDeer.TEXTURE));
        // (los paños se apoyan sobre la pierna más adelantada o más atrasada, para no quedar tapados por el muslo)
        float legForward = Math.max(0.0f, -Math.min(parts.rightLeg().xRot, parts.leftLeg().xRot));
        float legBack = Math.max(0.0f, Math.max(parts.rightLeg().xRot, parts.leftLeg().xRot));
        pose.pushPose();
        pose.translate(0.0f, 0.0f, ElfDeer.frontShift(parts.rightLeg(), parts.leftLeg()));
        // (aquí un poco más separado del cuerpo y algo inclinado hacia delante: en reposo, si no, lo tapan las ancas)
        pose.translate(0.0f, 0.0f, -2.4f / 16.0f);
        ElfDeer.FRONT_CLOTH.drawRest(pose, clothBuffer, light, overlay, Math.max(0.22f, legForward + 0.15f));
        pose.popPose();
        pose.pushPose();
        pose.translate(0.0f, 0.0f, ElfDeer.backShift(parts.rightLeg(), parts.leftLeg()));
        ElfDeer.BACK_CLOTH.drawRest(pose, clothBuffer, light, overlay, Math.max(clothSwing, legBack + 0.08f));
        pose.popPose();
        pose.popPose();
        // El manto: solo en el menú principal (el del viento). El elfo ya no lo trae de serie: es una prenda que se fabrica
        if (!windyCape) {
            return;
        }
        pose.pushPose();
        parts.body().translateAndRotate(pose);
        float swing = 4.0f + run.blend * (14.0f + 16.0f * DeerStepMotion.air(run.phase)) + run.flail * 12.0f
                + Mth.sin(time * 1.1f) * 1.5f;
        VertexConsumer mantle = graphics.bufferSource().getBuffer(RenderType.entityCutout(ElfCosmetics.MANTLE_TEXTURE));
        // El menú principal: el faldón es una tela simulada que se mueve con el viento (la misma de MantleCloth del mundo)
        boolean cloth = windyCape && MantleCloth.updateMenu(this, windDirection, windSpeed);
        ElfCosmetics.renderMantle(pose, mantle, light, overlay, swing * Mth.DEG_TO_RAD, !cloth);
        if (cloth) {
            MantleCloth.draw(this, pose, mantle, light, overlay);
        }
        pose.popPose();
    }

    // Las capas de fuera de la skin (gorro, chaqueta, mangas, pantalón) solo si el jugador las tiene activadas
    private static void renderIfShown(LocalPlayer player, PlayerModelPart part, ModelPart model, PoseStack pose,
            VertexConsumer consumer) {
        if (player == null || player.isModelPartShown(part)) {
            model.render(pose, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    // Todo el cuerpo va un poco echado hacia atrás (más en lo alto del brinco) y se balancea de lado a lado. Gira desde
    // la cadera, que está a 0,75 bloques del suelo (en el modelo: 12 píxeles bajo los hombros). Aquí el giro en X
    // positivo inclina hacia delante, por eso va con signo menos
    private void tiltWhileRunning(PoseStack pose) {
        if (run.blend <= 0.0f) {
            return;
        }
        float pitch = -DeerStepMotion.leanBack(run.phase) * run.blend - DeerStepMotion.LAUNCH_LEAN * run.launch();
        float roll = 0.05f * Mth.sin(run.phase) * run.blend;
        pose.translate(0.0f, 0.75f, 0.0f);
        pose.mulPose(new org.joml.Quaternionf().rotationZYX(roll, 0.0f, pitch));
        pose.translate(0.0f, -0.75f, 0.0f);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Posturas

    private float bowAmount() {
        float p = (time - bowStart) / 1.9f;
        if (p < 0.0f || p > 1.0f) {
            return 0.0f;
        }
        if (p < 0.25f) {
            return DeerStepMotion.smooth(p / 0.25f);
        }
        if (p < 0.62f) {
            return 1.0f;
        }
        return 1.0f - DeerStepMotion.smooth((p - 0.62f) / 0.38f);
    }

    private void pose(Parts p, float bow, float landing) {
        for (ModelPart part : p.all()) {
            part.resetPose();
        }
        float blend = run.blend;
        float idle = 1.0f - blend;
        float age = time * 20.0f;

        // Reposo: respira (los brazos se mecen como en el juego) y mira tranquilo a su alrededor
        float armSway = (Mth.cos(age * 0.09f) * 0.05f + 0.05f) * idle;
        float armSwing = Mth.sin(age * 0.067f) * 0.05f * idle;
        p.head().yRot = 0.32f * Mth.sin(time * 0.5f) * idle;
        p.head().xRot = (0.05f * Mth.sin(time * 0.37f) + 0.03f) * idle;
        p.rightArm().zRot = armSway + 0.04f * idle;
        p.leftArm().zRot = -armSway - 0.04f * idle;
        p.rightArm().xRot = armSwing;
        p.leftArm().xRot = -armSwing - 0.12f * idle;

        // Sentado en la roca: las piernas cuelgan algo hacia delante (una se balancea despacio), la mano derecha reposa sobre
        // el muslo, la izquierda se apoya en la roca y la cabeza mira tranquila hacia el menú
        if (sitting) {
            p.rightLeg().xRot = -0.42f;
            p.rightLeg().zRot = 0.04f;
            p.leftLeg().xRot = -0.12f + Mth.sin(time * 0.9f) * 0.07f;
            p.leftLeg().zRot = -0.05f;
            p.body().xRot = 0.06f;
            p.rightArm().xRot = -0.78f;
            p.rightArm().yRot = -0.12f;
            p.rightArm().zRot = 0.05f;
            p.leftArm().xRot = 0.18f;
            p.leftArm().zRot = -0.3f;
            p.head().yRot = 0.22f + 0.16f * Mth.sin(time * 0.35f);
            p.head().xRot = -0.04f + 0.04f * Mth.sin(time * 0.5f);
        }

        // Carrera a saltitos (ver DeerStepMotion). s < 0 = pierna derecha delante
        if (blend > 0.0f) {
            float s = Mth.sin(run.phase);
            p.rightLeg().xRot += DeerStepMotion.legSwing(s) * blend;
            p.leftLeg().xRot += DeerStepMotion.legSwing(-s) * blend;
            float armBack = DeerStepMotion.armBack(run.phase);
            float armOpen = DeerStepMotion.armOpen(run.phase);
            p.rightArm().xRot += (armBack + DeerStepMotion.ARM_SWING * s) * blend;
            p.leftArm().xRot += (armBack - DeerStepMotion.ARM_SWING * s) * blend;
            p.rightArm().zRot += armOpen * blend;
            p.leftArm().zRot += -armOpen * blend;
            // La cabeza ladeándose un poco, juguetona; y algo hacia delante para seguir mirando al frente
            p.head().xRot += DeerStepMotion.leanBack(run.phase) * 0.8f * blend;
            p.head().zRot += 0.08f * s * blend;
        }

        // Arranque (al empezar a correr): pecho hacia delante y arriba, brazos echados hacia atrás y abiertos
        float launch = run.launch();
        if (launch > 0.0f) {
            launchPose(p, launch);
        }

        // Brazos arriba al parar en el aire, con la cabeza mirando algo hacia arriba
        if (run.flail > 0.0f) {
            float f = DeerStepMotion.smooth(run.flail);
            float wiggle = DeerStepMotion.flailWiggle(time);
            p.rightArm().xRot = Mth.lerp(f, p.rightArm().xRot, DeerStepMotion.FLAIL_ARM_X + wiggle);
            p.leftArm().xRot = Mth.lerp(f, p.leftArm().xRot, DeerStepMotion.FLAIL_ARM_X - wiggle);
            p.rightArm().zRot = Mth.lerp(f, p.rightArm().zRot, -DeerStepMotion.FLAIL_ARM_OPEN);
            p.leftArm().zRot = Mth.lerp(f, p.leftArm().zRot, DeerStepMotion.FLAIL_ARM_OPEN);
            p.head().xRot += -0.15f * f;
        }

        // Agachado al aterrizar de golpe tras parar en el aire
        if (landing > 0.0f) {
            crouch(p, landing);
        }

        // Reverencia: el cuerpo se dobla hacia delante como al agacharse, la cabeza baja y la mano derecha va al pecho
        if (bow > 0.0f) {
            crouch(p, bow);
            p.head().xRot += 0.35f * bow;
            p.head().yRot *= 1.0f - bow;
            p.rightArm().xRot += -1.05f * bow;
            p.rightArm().yRot += -0.55f * bow;
            p.leftArm().xRot += 0.35f * bow;
        }

        p.hat().copyFrom(p.head());
        p.jacket().copyFrom(p.body());
        p.rightSleeve().copyFrom(p.rightArm());
        p.leftSleeve().copyFrom(p.leftArm());
        p.rightPants().copyFrom(p.rightLeg());
        p.leftPants().copyFrom(p.leftLeg());
    }

    // Pose del arranque, mezclada con lo que ya hubiera (amount 0..1). El torso gira desde el cuello: arquearlo hacia
    // atrás (xRot negativo) adelanta la cadera, así que las piernas se adelantan lo mismo (z negativo = delante) para que
    // no se separen del cuerpo
    private static void launchPose(Parts p, float amount) {
        float arch = DeerStepMotion.LAUNCH_TORSO_ARCH * amount;
        p.body().xRot -= arch;
        float hipForward = 12.0f * Mth.sin(arch);
        p.rightLeg().z -= hipForward;
        p.leftLeg().z -= hipForward;
        p.rightArm().xRot = Mth.lerp(amount, p.rightArm().xRot, DeerStepMotion.LAUNCH_ARM_BACK);
        p.leftArm().xRot = Mth.lerp(amount, p.leftArm().xRot, DeerStepMotion.LAUNCH_ARM_BACK);
        p.rightArm().yRot = Mth.lerp(amount, p.rightArm().yRot, -DeerStepMotion.LAUNCH_ARM_SPREAD);
        p.leftArm().yRot = Mth.lerp(amount, p.leftArm().yRot, DeerStepMotion.LAUNCH_ARM_SPREAD);
        p.rightArm().zRot = Mth.lerp(amount, p.rightArm().zRot, DeerStepMotion.LAUNCH_ARM_OPEN);
        p.leftArm().zRot = Mth.lerp(amount, p.leftArm().zRot, -DeerStepMotion.LAUNCH_ARM_OPEN);
        p.head().xRot -= DeerStepMotion.LAUNCH_HEAD_UP * amount;
    }

    // Agacharse como en el juego (amount 1 = del todo): el tronco se inclina, la cabeza y los brazos bajan con él y las
    // piernas se quedan algo atrás. Además todo el cuerpo baja CROUCH_DROP bloques (ver render)
    private static void crouch(Parts p, float amount) {
        p.body().xRot += 0.5f * amount;
        p.body().y += 3.2f * amount;
        p.head().y += 4.2f * amount;
        p.rightArm().y += 3.2f * amount;
        p.leftArm().y += 3.2f * amount;
        p.rightLeg().z += 4.0f * amount;
        p.leftLeg().z += 4.0f * amount;
        p.rightLeg().y += 0.2f * amount;
        p.leftLeg().y += 0.2f * amount;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // El pedestal: una losa de piedra cincelada bajo los pies, rodeada de losas con musgo y unas plantas

    private record Placed(BlockState state, float x, float y, float z) {
    }

    private static List<Placed> pedestal;

    private static List<Placed> pedestal() {
        if (pedestal == null) {
            BlockState slab = Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState();
            BlockState base = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            BlockState cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            java.util.ArrayList<Placed> list = new java.util.ArrayList<>();
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    // Abajo, un zócalo de ladrillos (algunos agrietados)
                    list.add(new Placed((x + z) % 2 == 0 && x != 0 ? cracked : base, x, -2.0f, z));
                    // Arriba, la piedra cincelada en el centro y losas alrededor
                    list.add(new Placed(x == 0 && z == 0 ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : slab, x, -1.0f, z));
                }
            }
            // Plantas encima de las losas (la losa acaba a media altura)
            list.add(new Placed(Blocks.FERN.defaultBlockState(), 1, -0.5f, 1));
            list.add(new Placed(Blocks.LILY_OF_THE_VALLEY.defaultBlockState(), -1, -0.5f, -1));
            list.add(new Placed(Blocks.BROWN_MUSHROOM.defaultBlockState(), 1, -0.5f, -1));
            list.add(new Placed(Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 4), -1, -0.5f, 1));
            list.add(new Placed(Blocks.MOSS_CARPET.defaultBlockState(), 1, -0.5f, 0));
            list.add(new Placed(Blocks.MOSS_CARPET.defaultBlockState(), 0, -0.5f, 1));
            list.add(new Placed(Blocks.FERN.defaultBlockState(), -1, -0.5f, 0));
            pedestal = list;
        }
        return pedestal;
    }

    // La roca: bloques de verdad (adoquín, adoquín musgoso, andesita, piedra) amontonados, con un asiento de 1 bloque de alto
    // justo debajo del personaje, un respaldo detrás y un lado más alto, con musgo y plantas. Su cara de delante queda un
    // poco por detrás del cuerpo para que las piernas cuelguen por fuera. Y positiva = hacia arriba (sobre el suelo, que es
    // donde estarían los pies de pie); la z positiva es hacia atrás
    private static List<Placed> rock;

    private static List<Placed> rock() {
        if (rock == null) {
            BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
            BlockState mossy = Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            BlockState andesite = Blocks.ANDESITE.defaultBlockState();
            BlockState stone = Blocks.STONE.defaultBlockState();
            float front = 0.64f;
            float back = 1.64f;
            java.util.ArrayList<Placed> list = new java.util.ArrayList<>();
            // Base de 2x2 (el asiento queda justo en el centro, sobre la unión de los dos bloques de delante)
            list.add(new Placed(mossy, -0.5f, 0, front));
            list.add(new Placed(cobble, 0.5f, 0, front));
            list.add(new Placed(andesite, -0.5f, 0, back));
            list.add(new Placed(stone, 0.5f, 0, back));
            // El respaldo, más alto, solo detrás
            list.add(new Placed(cobble, -0.5f, 1, back));
            list.add(new Placed(mossy, 0.5f, 1, back));
            // Musgo y plantas
            list.add(new Placed(Blocks.MOSS_CARPET.defaultBlockState(), -0.5f, 2, back));
            list.add(new Placed(Blocks.FERN.defaultBlockState(), 0.5f, 2, back));
            list.add(new Placed(Blocks.MOSS_CARPET.defaultBlockState(), -0.5f, 1, front));
            // Y en el suelo, a sus pies, hierba y helechos que tapan el borde
            list.add(new Placed(Blocks.FERN.defaultBlockState(), -1.5f, 0, front));
            list.add(new Placed(Blocks.SHORT_GRASS.defaultBlockState(), 1.5f, 0, front));
            list.add(new Placed(Blocks.SHORT_GRASS.defaultBlockState(), -1.5f, 0, back));
            list.add(new Placed(Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 3), 0.0f, 0, front - 1.0f));
            rock = list;
        }
        return rock;
    }

    private static void renderRock(PoseStack pose, GuiGraphics graphics, BlockRenderDispatcher blocks) {
        pose.pushPose();
        // Los bloques se dibujan con la Y hacia arriba (al revés que el modelo): media vuelta en Z, como el pedestal
        pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
        for (Placed placed : rock()) {
            pose.pushPose();
            pose.translate(placed.x() - 0.5f, placed.y(), placed.z() - 0.5f);
            blocks.renderSingleBlock(placed.state(), pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void renderPedestal(PoseStack pose, GuiGraphics graphics, BlockRenderDispatcher blocks) {
        pose.pushPose();
        // Los bloques se dibujan con la Y hacia arriba (al revés que el modelo): media vuelta en Z
        pose.mulPose(Axis.ZP.rotationDegrees(180.0f));
        for (Placed placed : pedestal()) {
            pose.pushPose();
            pose.translate(placed.x() - 0.5f, placed.y(), placed.z() - 0.5f);
            blocks.renderSingleBlock(placed.state(), pose, graphics.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }
}
