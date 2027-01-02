package com.comfyghoster.comfysatlas.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.comfyghoster.comfysatlas.client.map.HandMap;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;

// EL ATLAS EN PRIMERA PERSONA (también con Comfy's First Person, que se aparta mientras lo llevas, como con un mapa de Minecraft): el libro va SUJETO A
// LA VISTA, casi en la mira, con un vaivén muy pequeño (mucho menos que el de Minecraft), para poder leer el mapa corriendo. Se dibuja con las manos, después
// de los desenfoques de Comfy's Atmosphere: siempre nítido. Son los brazos los que llegan hasta él: van de los hombros a
// las tapas y se estiran lo que haga falta. Al sacarlo aparece cerrado a la derecha; la otra mano lo abre y queda centrado.
// Con algo en la otra mano, se lleva con una sola, más pequeño, a un lado
public final class HandBook {
    private HandBook() {
    }

    public static boolean isAtlas(ItemStack stack) {
        return stack.is(ComfysAtlas.ATLAS.get());
    }

    // LA MIRA, escondida mientras se ve el libro abierto en las manos (se dibujaba encima del mapa). Con el libro contra el pecho, pegando con él o a un lado en una
    // sola mano, se ve como siempre
    public static void onGuiLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (!event.getName().getPath().equals("crosshair")) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !mc.options.getCameraType().isFirstPerson() || !isAtlas(player.getMainHandItem()) || !player.getOffhandItem().isEmpty()) {
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (BookHold.carried(BookHold.age(player, partial)) > 0.6f && BookHold.hugged(player, partial) < 0.35f && BookHold.shut(player, partial) < 0.5f) {
            event.setCanceled(true);
        }
    }

    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        ItemStack main = player.getMainHandItem(), off = player.getOffhandItem();
        boolean isMain = event.getHand() == InteractionHand.MAIN_HAND;
        if (!isAtlas(event.getItemStack())) {
            // (Minecraft aún está bajando lo que llevabas: en cuanto el libro sale del bolsillo, manda el libro)
            if (!BookReading.taking(player) || BookHold.age(player, mc.getTimer().getGameTimeDeltaPartialTick(false)) < BookHold.POCKET) {
                return;
            }
            if (!isMain) {
                event.setCanceled(true);
                return;
            }
        }
        // (con Comfy's First Person delante, el libro va en las manos del cuerpo: AtlasItemRenderer)
        if (FirstPersonCompat.active()) {
            event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        if (player.isScoping()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        if (isMain && off.isEmpty()) {
            twoHanded(mc, player, pose, event.getMultiBufferSource(), event.getPackedLight(), event.getEquipProgress(), event.getSwingProgress());
        } else {
            HumanoidArm arm = isMain ? player.getMainArm() : player.getMainArm().getOpposite();
            if (!isMain && isAtlas(main)) {
                pose.popPose();
                return;
            }
            oneHanded(mc, player, pose, event.getMultiBufferSource(), event.getPackedLight(), event.getEquipProgress(), arm, event.getSwingProgress());
        }
        pose.popPose();
    }

    // Dónde está el libro en la vista, en bloques desde los ojos: a qué distancia, cuánto por debajo de la mira, lo que mide cada página y lo inclinado que
    // está (grados). Públicos para poder ajustarlos en las pruebas
    public static float distance = 1.05f, below = 0.07f, pageSize = 0.58f, lean = 20.0f;
    // Pegado a la cara: a qué distancia de los ojos, y lo que se va a la izquierda (en la pantalla, los marcapáginas ocupan la derecha)
    public static float FACE_DISTANCE = 0.56f, FACE_X = -0.058f;
    // Los hombros (x a cada lado, y, z) y el sitio de la tapa que agarra cada mano, en unidades del libro
    // (los hombros, bajos y adelantados: así los brazos pasan por DEBAJO del libro y la tapa les tapa las manos, como al sostenerlo de verdad)
    private static final float SHOULDER_X = 0.45f, SHOULDER_Y = -1.05f, SHOULDER_Z = -0.86f;
    private static final float GRIP_X = 0.74f, GRIP_Z = 0.22f;
    private static final float ARM_LENGTH = 0.75f;
    // (true mientras se dibujan los brazos: entonces AtlasArmPose no los dobla)
    static boolean straightArms;

    private static void twoHanded(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float equip, float swing) {
        float age = BookHold.age(player, mc.getTimer().getGameTimeDeltaPartialTick(false));
        if (age < BookHold.POCKET) {
            return;
        }
        // Se empieza desde la vista limpia: fuera el vaivén de andar y el temblor del daño que ya lleva la pila
        Matrix4f view = RenderSystem.getModelViewMatrix().invert(new Matrix4f());
        pose.last().pose().set(view);
        pose.last().normal().set(view);
        // (al sacarlo manda su animación; después, el gesto normal de Minecraft al golpear o cambiar)
        float settled = Mth.clamp((age - BookHold.OPEN) / 4.0F, 0.0F, 1.0F);
        float root = Mth.sqrt(swing);
        pose.translate(0.0F, equip * settled * -1.2F + 0.1F * Mth.sin(swing * Mth.PI), -0.2F * Mth.sin(root * Mth.PI));
        // Del bolsillo (abajo a la derecha, de canto) hasta su sitio
        float away = 1.0F - BookHold.carried(age);
        // (tras pegar con él, vuelve de donde lo dejó el golpe)
        away = Math.max(away, 0.8F * BookHold.shut(player, mc.getTimer().getGameTimeDeltaPartialTick(false)));
        pose.translate(away * 0.75F, away * -1.3F, away * 0.25F);
        float open = BookHold.open(age);
        float size = pageSize * Config.BOOK_SIZE.get().floatValue();
        // El libro, respecto a los ojos
        PoseStack book = new PoseStack();
        // (agachado, baja hasta el pecho y se pega a él, con las páginas hacia dentro: la vista queda libre)
        // (con Comfy's First Person baja el doble de deprisa: a mitad de camino lo cogen las manos del cuerpo)
        float hug = BookHold.hugged(player, mc.getTimer().getGameTimeDeltaPartialTick(false));
        hug = FirstPersonCompat.hasBody() ? Math.min(1.0F, hug / FirstPersonCompat.ON_CHEST) : hug;
        // (al leerlo en grande se acerca a la cara, de frente, hasta medir lo que va a medir en la pantalla: FACE_*)
        float near = BookHold.near(player, mc.getTimer().getGameTimeDeltaPartialTick(false));
        book.translate(FACE_X * near, -below * (1.0F - near) - 0.86F * hug, Mth.lerp(near, -distance, -FACE_DISTANCE * Config.BOOK_SIZE.get().floatValue()) + 0.5F * hug);
        sway(mc, player, book);
        book.mulPose(Axis.ZP.rotationDegrees(away * -50.0F));
        book.mulPose(Axis.XP.rotationDegrees(90.0F - lean * (1.0F - near) + away * 30.0F + hug * 24.0F + Mth.sin(root * Mth.PI) * 14.0F));
        book.scale(size, size, size);
        Matrix4f placed = book.last().pose();
        if (!player.isInvisible()) {
            float missing = 1.0F - BookHold.reached(age);
            arm(mc, player, pose, buffers, light, HumanoidArm.RIGHT, placed.transformPosition(BookModel.grip(1, open, GRIP_X, GRIP_Z)));
            arm(mc, player, pose, buffers, light, HumanoidArm.LEFT,
                    placed.transformPosition(BookModel.grip(-1, open, GRIP_X, GRIP_Z)).add(missing * -0.7F, missing * -0.9F, missing * 0.3F));
        }
        pose.mulPose(placed);
        BookModel.render(pose, buffers, light, HandMap.texture(), arrowAngle(player), age, player, true);
    }

    // EL VAIVÉN del libro, poquito: los pasos, la respiración, lo que tarda en seguirte al girar y el peso al saltar y caer. Quieto del todo parecía pegado al
    // cristal. Los brazos van detrás, porque llegan hasta donde esté
    private static void sway(Minecraft mc, LocalPlayer player, PoseStack book) {
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        // Los pasos: la misma cuenta que el vaivén de la vista de Minecraft, a una cuarta parte (y sin él, si está apagado en las opciones)
        float steps = mc.options.bobView().get() ? Mth.lerp(partial, player.oBob, player.bob) : 0.0F;
        float walk = -(player.walkDist + (player.walkDist - player.walkDistO) * partial) * Mth.PI;
        float x = Mth.sin(walk) * steps * 0.16F;
        float y = -Math.abs(Mth.cos(walk)) * steps * 0.2F;
        float roll = Mth.sin(walk) * steps * 5.0F;
        // La respiración
        float time = player.tickCount + partial;
        y += Mth.sin(time * 0.075F) * 0.0045F;
        roll += Mth.sin(time * 0.047F) * 0.3F;
        // Al girar la vista, llega un poco después
        float turn = Mth.clamp(Mth.wrapDegrees(player.getViewYRot(partial) - Mth.lerp(partial, player.yBobO, player.yBob)), -40.0F, 40.0F);
        float nod = Mth.clamp(player.getViewXRot(partial) - Mth.lerp(partial, player.xBobO, player.xBob), -40.0F, 40.0F);
        x -= turn * 0.0011F;
        y += nod * 0.0011F;
        roll += turn * 0.05F;
        // Al saltar se queda un poco abajo, y al caer, arriba
        fall += (Mth.clamp((float) player.getDeltaMovement().y, -0.8F, 0.5F) - fall) * Math.min(1.0F, mc.getTimer().getRealtimeDeltaTicks() * 0.35F);
        y -= (fall + (player.onGround() ? 0.0784F : 0.0F)) * 0.045F;
        book.translate(x, y, 0.0F);
        book.mulPose(Axis.ZP.rotationDegrees(roll));
        book.mulPose(Axis.YP.rotationDegrees(turn * -0.06F));
    }

    private static float fall;

    // Un brazo, del hombro a "hand" (respecto a los ojos), estirado o encogido para llegar justo
    // (un dibujo que no va a ningún sitio)
    private static final VertexConsumer NOWHERE = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };

    private static void hand(PlayerRenderer renderer, PoseStack pose, MultiBufferSource buffers, int light, LocalPlayer player, HumanoidArm arm) {
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, light, player);
        } else {
            renderer.renderLeftHand(pose, buffers, light, player);
        }
    }

    private static void arm(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, HumanoidArm arm, Vector3f hand) {
        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(player);
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        Vector3f shoulder = new Vector3f(side * SHOULDER_X, SHOULDER_Y, SHOULDER_Z);
        Vector3f along = new Vector3f(hand).sub(shoulder);
        float length = along.length();
        pose.pushPose();
        pose.translate(shoulder.x, shoulder.y, shoulder.z);
        // (el brazo del modelo cuelga hacia +y)
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), along.normalize()));
        pose.scale(0.9F, length / ARM_LENGTH, 0.9F);
        boolean slim = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
        // (el brazo del modelo va de 2 píxeles por encima de su eje a 10 por debajo, y no está centrado en él)
        pose.translate(side * (slim ? 0.5F : 1.0F) / 16.0F, 2.0F / 16.0F, 0.0F);
        straightArms = true;
        try {
            // Otros mods mueven el brazo del modelo (al saltar, al correr...): primero se dibuja a ninguna parte, para ver dónde lo dejan, y luego se
            // deshace justo eso
            hand(renderer, new PoseStack(), type -> NOWHERE, light, player, arm);
            PoseStack moved = new PoseStack();
            (arm == HumanoidArm.RIGHT ? renderer.getModel().rightArm : renderer.getModel().leftArm).translateAndRotate(moved);
            pose.mulPose(moved.last().pose().invert(new Matrix4f()));
            hand(renderer, pose, buffers, light, player, arm);
        } finally {
            straightArms = false;
        }
        pose.popPose();
    }

    private static void oneHanded(Minecraft mc, LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float equip,
            HumanoidArm arm, float swing) {
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        pose.translate(side * 0.125F, -0.125F, 0.0F);
        pose.pushPose();
        pose.translate(side * 0.5F, -0.12F + equip * -1.2F, -0.75F);
        float f1 = Mth.sqrt(swing);
        float f2 = Mth.sin(f1 * (float) Math.PI);
        pose.translate(side * -0.5F * f2, 0.4F * Mth.sin(f1 * (float) (Math.PI * 2)) - 0.3F * f2, -0.3F * Mth.sin(swing * (float) Math.PI));
        pose.mulPose(Axis.XP.rotationDegrees(f2 * -45.0F + 50.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * -12.0F));
        pose.scale(0.24f, 0.24f, 0.24f);
        BookModel.render(pose, buffers, light, HandMap.texture(), arrowAngle(player), BookHold.age(player, mc.getTimer().getGameTimeDeltaPartialTick(false)), player, true);
        pose.popPose();
    }

    // Giro de la flecha: con el mapa girando, siempre arriba; con el norte fijo, hacia donde miras
    static float arrowAngle(AbstractClientPlayer player) {
        if (!Config.MAP_IN_HAND.get()) {
            return Float.NaN;
        }
        return Config.ROTATE_MAP.get() ? 0f : 180f - HandMap.drawnYaw;
    }

}
