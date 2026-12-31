package com.comfyghoster.comfyscompanions.client;

import javax.annotation.Nullable;

import com.comfyghoster.comfyscompanions.CompanionEntity;
import com.comfyghoster.comfyscompanions.ComfysCompanions;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;

// Cómo se ve la compañera: el modelo de una jugadora (brazos anchos, con la skin de Asha) con armadura, objetos en
// las manos y casco. El desvanecido hace transparente el cuerpo de verdad; la armadura y los objetos aparecen/desaparecen
// a mitad del desvanecido (un render translúcido de armaduras de cualquier mod no es fiable).
public class CompanionRenderer extends LivingEntityRenderer<CompanionEntity, PlayerModel<CompanionEntity>> {
    // La skin de Asha (64x64, brazos anchos como Steve). Un resource pack puede sustituirla
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "textures/entity/asha.png");
    // Por debajo de esta opacidad no se dibujan ni la armadura ni los objetos de las manos
    private static final float GEAR_MIN_ALPHA = 0.55f;

    // Opacidad del render en curso. El render va en un solo hilo, así que un campo estático es seguro
    private static float currentAlpha = 1.0f;

    public CompanionRenderer(EntityRendererProvider.Context context) {
        super(context, new FadingPlayerModel(context.bakeLayer(ModelLayers.PLAYER), context.bakeLayer(LimbModels.KNEES),
                context.bakeLayer(LimbModels.ARMS_WIDE)), 0.5f);
        addLayer(new GatedArmorLayer(this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context));
        addLayer(new GatedItemLayer(this, context));
        addLayer(new GatedHeadLayer(this, context));
    }

    @Override
    public void render(CompanionEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        currentAlpha = entity.alpha();
        FadingPlayerModel fading = (FadingPlayerModel) model;
        fading.alpha = currentAlpha;
        // Cuánto está sentada (0 a 1). La armadura no tiene rodilla ni codo, así que con ella puesta se sienta con las
        // piernas estiradas (si lleva grebas o botas) y con los brazos rectos (si lleva peto)
        fading.sit = entity.restProgress(partialTicks);
        fading.swing = entity.swingProgress(partialTicks);
        fading.straightLegs = !LimbBends.enabled() || !entity.getItemBySlot(EquipmentSlot.LEGS).isEmpty() || !entity.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        fading.straightArms = !LimbBends.enabled() || !entity.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        setPose(entity);
        poseStack.pushPose();
        if (fading.sit > 0.001f) {
            // Sentada: el cuerpo baja hasta que los pies (o las caderas, con las piernas estiradas) quedan a ras de suelo
            poseStack.translate(0.0, -fading.seatDrop(), 0.0);
        }
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        poseStack.popPose();
        currentAlpha = 1.0f;
    }

    // Nadando se tumba como un jugador (la misma rotación que usa PlayerRenderer)
    @Override
    protected void setupRotations(CompanionEntity entity, PoseStack poseStack, float bob, float yBodyRot, float partialTick, float scale) {
        float swim = entity.getSwimAmount(partialTick);
        if (swim > 0.0f) {
            super.setupRotations(entity, poseStack, bob, yBodyRot, partialTick, scale);
            float target = entity.isInWater() ? -90.0f - entity.getViewXRot(partialTick) : -90.0f;
            poseStack.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0.0f, target)));
            if (entity.isVisuallySwimming()) {
                poseStack.translate(0.0f, -1.0f, 0.3f);
            }
        } else {
            super.setupRotations(entity, poseStack, bob, yBodyRot, partialTick, scale);
        }
    }

    // Con un objeto en la mano el brazo lo sostiene; con la mano vacía queda colgando; con el arco tensado apunta
    private void setPose(CompanionEntity entity) {
        boolean drawingBow = entity.isUsingItem() && entity.getUseItem().getItem() instanceof BowItem;
        if (drawingBow) {
            model.rightArmPose = HumanoidModel.ArmPose.BOW_AND_ARROW;
        } else {
            model.rightArmPose = entity.getMainHandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        }
        model.leftArmPose = entity.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        // Agachada (imitando a su dueño): el modelo se inclina como el de un jugador agachado
        model.crouching = entity.getPose() == Pose.CROUCHING;
    }

    // Igual que PlayerRenderer: agachada, el cuerpo baja 2 píxeles
    @Override
    public Vec3 getRenderOffset(CompanionEntity entity, float partialTick) {
        return entity.getPose() == Pose.CROUCHING ? new Vec3(0.0, -0.125 * entity.getScale(), 0.0) : super.getRenderOffset(entity, partialTick);
    }

    @Override
    public ResourceLocation getTextureLocation(CompanionEntity entity) {
        return TEXTURE;
    }

    // Mientras se desvanece se dibuja con un tipo de render que admite transparencia
    @Nullable
    @Override
    protected RenderType getRenderType(CompanionEntity entity, boolean bodyVisible, boolean translucent, boolean glowing) {
        if (entity.alpha() < 1.0f) {
            return RenderType.entityTranslucent(getTextureLocation(entity));
        }
        return super.getRenderType(entity, bodyVisible, translucent, glowing);
    }

    @Override
    protected boolean shouldShowName(CompanionEntity entity) {
        return entity.hasCustomName() && super.shouldShowName(entity);
    }

    // El modelo de jugadora, pero multiplicando la opacidad de todo lo que dibuja
    private static class FadingPlayerModel extends PlayerModel<CompanionEntity> {
        // Sentada relajada, con las piernas en "V invertida" (Λ) vistas de lado: el muslo sube hacia delante hasta la rodilla
        // (-2,0 rad) y la pantorrilla baja hacia delante hasta el pie (-0,55 rad respecto a la vertical), así que los pies
        // quedan bastante más adelantados que las caderas (no en cuclillas). Las caderas quedan a ~2,6 píxeles del suelo
        private static final float SIT_THIGH_ANGLE = -2.0f;
        private static final float SIT_SHIN_ANGLE = -0.55f;
        // Con las piernas estiradas hacia delante (por la armadura): muslos casi horizontales
        private static final float STRAIGHT_LEG_ANGLE = -1.5f;
        // Altura de las caderas sobre el suelo con las piernas estiradas (grosor de la pierna / 2 + margen)
        private static final float STRAIGHT_LEG_HIP_PX = 2.5f;
        // Antebrazos apoyados sobre las rodillas: codo doblado (rad) y giro hacia dentro (rad)
        // Brazo de arriba un poco adelantado (-0,5 rad) y antebrazo tumbado en horizontal hacia delante sobre las rodillas
        // (1,1 rad de codo: -0,5 - 1,1 ≈ -1,6 rad, casi horizontal), con las manos algo hacia dentro
        private static final float SIT_ARM_PITCH = -0.5f;
        private static final float SIT_ELBOW_FLEX = 1.1f;
        private static final float SIT_ELBOW_INWARD = 0.18f;

        float alpha = 1.0f;
        float sit;
        // Progreso del golpe (0 = sin golpe; de ~0 a 1 mientras dura). Lo dibuja el propio modelo (ver poseSwing)
        float swing;
        boolean straightLegs;
        boolean straightArms;
        private boolean eatingNow;
        // Qué brazo se dibuja con codo (el derecho no, si está comiendo o tensando el arco)
        private boolean rightElbowOn;
        private boolean leftElbowOn;

        private final ModelPart knees;
        private final ModelPart rightThigh;
        private final ModelPart leftThigh;
        private final ModelPart rightPantsThigh;
        private final ModelPart leftPantsThigh;
        private final ElbowArm rightElbow;
        private final ElbowArm leftElbow;

        FadingPlayerModel(ModelPart root, ModelPart knees, ModelPart arms) {
            super(root, false);
            this.knees = knees;
            this.rightThigh = knees.getChild("right_thigh");
            this.leftThigh = knees.getChild("left_thigh");
            this.rightPantsThigh = knees.getChild("right_pants_thigh");
            this.leftPantsThigh = knees.getChild("left_pants_thigh");
            this.rightElbow = new ElbowArm(arms, true);
            this.leftElbow = new ElbowArm(arms, false);
        }

        private boolean kneePose() {
            return sit > 0.001f && !straightLegs;
        }

        // Cuánto baja el cuerpo (en bloques) para que quede apoyada en el suelo
        float seatDrop() {
            if (straightLegs) {
                return (12.0f - STRAIGHT_LEG_HIP_PX) / 16.0f * sit;
            }
            // Los pies están a (6·cos del muslo + 6·cos de la pantorrilla) píxeles bajo las caderas: se baja justo lo que
            // falta para que lleguen al suelo, en cada momento de la animación
            float thigh = SIT_THIGH_ANGLE * sit;
            float shin = SIT_SHIN_ANGLE * sit;
            return (12.0f - 6.0f * Mth.cos(thigh) - 6.0f * Mth.cos(shin)) / 16.0f;
        }

        @Override
        public void setupAnim(CompanionEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
            this.riding = false;
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            eatingNow = poseEating(entity, ageInTicks);
            poseSitting();
            poseSwing();
        }

        // El golpe: el brazo derecho sube (preparación), baja con fuerza hacia delante y vuelve. Es propio porque el balanceo
        // de Minecraft puede no verse en mobs con arma (Better Mob Combat). No se hace sentada, comiendo ni con el arco
        private void poseSwing() {
            if (swing <= 0.0f || sit > 0.001f || eatingNow || this.rightArmPose == ArmPose.BOW_AND_ARROW) {
                if (swing > 0.0f && swingSkipLogs < 6) {
                    swingSkipLogs++;
                    com.comfyghoster.comfyscompanions.ComfysCompanions.LOGGER.info(
                            "[cliente] Asha: golpe NO dibujado (sit={}, comiendo={}, arco={})", sit, eatingNow, this.rightArmPose == ArmPose.BOW_AND_ARROW);
                }
                return;
            }
            swingBase = this.rightArm.xRot;
            applySwing();
        }

        // Guarda la pose de reposo del brazo para poder volver a aplicar el golpe justo antes de dibujar
        private float swingBase;
        private static int swingSkipLogs;

        private void applySwing() {
            float base = swingBase;
            float angle;
            float twist;
            if (swing < 0.25f) {
                float t = smooth(swing / 0.25f);
                angle = Mth.lerp(t, base, -2.4f);
                twist = Mth.lerp(t, 0.0f, 0.35f);
            } else if (swing < 0.55f) {
                float t = smooth((swing - 0.25f) / 0.30f);
                angle = Mth.lerp(t, -2.4f, -0.6f);
                twist = Mth.lerp(t, 0.35f, -0.4f);
            } else {
                float t = smooth((swing - 0.55f) / 0.45f);
                angle = Mth.lerp(t, -0.6f, base);
                twist = Mth.lerp(t, -0.4f, 0.0f);
            }
            this.rightArm.xRot = angle;
            this.rightArm.yRot = twist * 0.5f;
            this.rightSleeve.copyFrom(this.rightArm);
        }

        private static float smooth(float t) {
            return t * t * (3.0f - 2.0f * t);
        }

        private void poseSitting() {
            boolean knees = kneePose();
            // Las piernas de serie solo se ven de pie (o sentada con las piernas estiradas); con rodillas se dibujan las otras
            this.rightLeg.visible = !knees;
            this.leftLeg.visible = !knees;
            this.rightPants.visible = !knees;
            this.leftPants.visible = !knees;
            // Los brazos de serie solo se esconden si se dibujan los brazos con codo
            boolean elbowsAllowed = sit > 0.001f && !straightArms;
            leftElbowOn = elbowsAllowed;
            rightElbowOn = elbowsAllowed && !eatingNow && this.rightArmPose != ArmPose.BOW_AND_ARROW;
            this.rightArm.visible = !rightElbowOn;
            this.rightSleeve.visible = !rightElbowOn;
            this.leftArm.visible = !leftElbowOn;
            this.leftSleeve.visible = !leftElbowOn;
            if (sit <= 0.001f) {
                return;
            }

            // --- Piernas ---
            float thighAngle = straightLegs ? STRAIGHT_LEG_ANGLE * sit : SIT_THIGH_ANGLE * sit;
            this.rightLeg.xRot = Mth.lerp(sit, this.rightLeg.xRot, thighAngle);
            this.leftLeg.xRot = Mth.lerp(sit, this.leftLeg.xRot, thighAngle);
            this.rightLeg.yRot = Mth.lerp(sit, this.rightLeg.yRot, 0.25f);
            this.leftLeg.yRot = Mth.lerp(sit, this.leftLeg.yRot, -0.25f);
            this.rightLeg.zRot = Mth.lerp(sit, this.rightLeg.zRot, 0.05f);
            this.leftLeg.zRot = Mth.lerp(sit, this.leftLeg.zRot, -0.05f);
            this.rightPants.copyFrom(this.rightLeg);
            this.leftPants.copyFrom(this.leftLeg);
            if (knees) {
                float shinRelative = (SIT_SHIN_ANGLE - SIT_THIGH_ANGLE) * sit;
                poseThigh(this.rightThigh, this.rightLeg, shinRelative);
                poseThigh(this.leftThigh, this.leftLeg, shinRelative);
                poseThigh(this.rightPantsThigh, this.rightLeg, shinRelative);
                poseThigh(this.leftPantsThigh, this.leftLeg, shinRelative);
            }

            // --- Brazos ---
            if (rightElbowOn) {
                // Los antebrazos tumbados en horizontal sobre las rodillas, los codos cerca del cuerpo
                this.rightArm.xRot = Mth.lerp(sit, this.rightArm.xRot, SIT_ARM_PITCH);
                this.rightArm.yRot = Mth.lerp(sit, this.rightArm.yRot, 0.0f);
                this.rightArm.zRot = Mth.lerp(sit, this.rightArm.zRot, 0.05f);
                this.rightElbow.pose(this.rightArm, SIT_ELBOW_FLEX * sit, -SIT_ELBOW_INWARD * sit);
            }
            if (leftElbowOn) {
                this.leftArm.xRot = Mth.lerp(sit, this.leftArm.xRot, SIT_ARM_PITCH);
                this.leftArm.yRot = Mth.lerp(sit, this.leftArm.yRot, 0.0f);
                this.leftArm.zRot = Mth.lerp(sit, this.leftArm.zRot, -0.05f);
                this.leftElbow.pose(this.leftArm, SIT_ELBOW_FLEX * sit, SIT_ELBOW_INWARD * sit);
            }
            if (straightArms && this.rightArmPose != ArmPose.BOW_AND_ARROW && !eatingNow) {
                // Con peto (brazos rectos): descansan hacia delante
                this.rightArm.xRot = Mth.lerp(sit, this.rightArm.xRot, -0.7f);
                this.rightArm.zRot = Mth.lerp(sit, this.rightArm.zRot, 0.12f);
                if (this.leftArmPose == ArmPose.EMPTY) {
                    this.leftArm.xRot = Mth.lerp(sit, this.leftArm.xRot, -0.7f);
                    this.leftArm.zRot = Mth.lerp(sit, this.leftArm.zRot, -0.12f);
                }
            }
        }

        // El muslo copia la postura de la pierna de serie; la pantorrilla se dobla "relative" radianes respecto al muslo
        private void poseThigh(ModelPart thigh, ModelPart leg, float relative) {
            thigh.setPos(leg.x, leg.y, leg.z);
            thigh.xRot = leg.xRot;
            thigh.yRot = leg.yRot;
            thigh.zRot = leg.zRot;
            thigh.getChild("shin").xRot = relative;
        }

        // Comiendo o bebiendo: el brazo que sujeta la comida sube hasta la cara y se mueve como dando bocados.
        // Minecraft solo hace esta animación con los jugadores (y mods como Not Enough Animations la mejoran para ellos),
        // así que Asha lleva la suya propia
        private boolean poseEating(CompanionEntity entity, float ageInTicks) {
            if (!entity.isUsingItem() || entity.getUseItemRemainingTicks() <= 0) {
                return false;
            }
            UseAnim animation = entity.getUseItem().getUseAnimation();
            if (animation != UseAnim.EAT && animation != UseAnim.DRINK) {
                return false;
            }
            float bite = Mth.sin(ageInTicks * 1.1f) * 0.07f;
            boolean rightHanded = entity.getMainArm() == HumanoidArm.RIGHT;
            ModelPart arm = rightHanded ? this.rightArm : this.leftArm;
            arm.xRot = -1.3f + bite;
            arm.yRot = rightHanded ? -0.45f : 0.45f;
            arm.zRot = rightHanded ? 0.05f : -0.05f;
            return true;
        }

        @Override
        public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, int color) {
            // Otros mods de animación pueden retocar los brazos después de setupAnim: el golpe se reaplica al dibujar
            if (swing > 0.0f && sit <= 0.001f && !eatingNow && this.rightArmPose != ArmPose.BOW_AND_ARROW) {
                applySwing();
            }
            int a = Math.round(FastColor.ARGB32.alpha(color) * alpha);
            int faded = FastColor.ARGB32.color(a, FastColor.ARGB32.red(color), FastColor.ARGB32.green(color), FastColor.ARGB32.blue(color));
            super.renderToBuffer(poseStack, consumer, packedLight, packedOverlay, faded);
            if (kneePose()) {
                this.knees.render(poseStack, consumer, packedLight, packedOverlay, faded);
            }
            if (rightElbowOn) {
                this.rightElbow.render(poseStack, consumer, packedLight, packedOverlay, faded, true);
            }
            if (leftElbowOn) {
                this.leftElbow.render(poseStack, consumer, packedLight, packedOverlay, faded, true);
            }
        }
    }

    // Las tres capas siguientes son las normales de Minecraft, pero no dibujan nada mientras la compañera está casi invisible
    private static class GatedArmorLayer extends HumanoidArmorLayer<CompanionEntity, PlayerModel<CompanionEntity>, HumanoidArmorModel<CompanionEntity>> {
        GatedArmorLayer(CompanionRenderer parent, HumanoidArmorModel<CompanionEntity> inner, HumanoidArmorModel<CompanionEntity> outer,
                EntityRendererProvider.Context context) {
            super(parent, inner, outer, context.getModelManager());
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, CompanionEntity entity, float limbSwing,
                float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (currentAlpha >= GEAR_MIN_ALPHA) {
                super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch);
            }
        }
    }

    private static class GatedItemLayer extends ItemInHandLayer<CompanionEntity, PlayerModel<CompanionEntity>> {
        GatedItemLayer(CompanionRenderer parent, EntityRendererProvider.Context context) {
            super(parent, context.getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, CompanionEntity entity, float limbSwing,
                float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (currentAlpha >= GEAR_MIN_ALPHA) {
                super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch);
            }
        }
    }

    private static class GatedHeadLayer extends CustomHeadLayer<CompanionEntity, PlayerModel<CompanionEntity>> {
        GatedHeadLayer(CompanionRenderer parent, EntityRendererProvider.Context context) {
            super(parent, context.getModelSet(), context.getItemInHandRenderer());
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, CompanionEntity entity, float limbSwing,
                float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
            if (currentAlpha >= GEAR_MIN_ALPHA) {
                super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch);
            }
        }
    }
}
