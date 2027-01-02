package com.comfyghoster.comfysscarymonsters.client;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.EscapePayload;
import com.comfyghoster.comfysscarymonsters.GrabStatePayload;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El agarre visto por el jugador agarrado (al estilo L4D):
// - no puede andar ni atacar ni usar nada; cada pulsación de la tecla de saltar se manda al servidor para soltarse
// - forcejea: el personaje se ve zarandeado rápidamente de lado a lado (y a veces un traspié hacia atrás)
// - cámara: tiembla y se balancea, con un golpe en cada mordisco, y el zombi te da tirones de la cabeza
// - en primera persona se ven los dos brazos arriba empujando al zombi
// - en pantalla: "¡Pulsa ESPACIO para soltarte!" parpadeando y una barra que se llena al pulsar y se vacía poco a poco
public final class GrabClient {
    private static final int BAR_WIDTH = 90;
    private static final int BAR_HEIGHT = 5;
    // Zarandeo: velocidad lateral (bloques/tick; andar normal ~0,22) y hacia atrás en los traspiés
    private static final double SIDE_SPEED = 0.2;
    private static final double STUMBLE_SPEED = 0.12;
    // Tirones de la cabeza: grados por tick de cada tirón (a un lado)
    private static final float JERK_MIN_YAW = 3.0F;
    private static final float JERK_MAX_YAW = 7.0F;

    private static final RandomSource RANDOM = RandomSource.create();

    // Zombi que nos tiene agarrados (-1 = ninguno)
    private static int zombieId = -1;
    // Ticks desde que empezó el agarre (para que los efectos entren suavemente)
    private static int grabTicks;
    // Progreso que dice el servidor (y lo que se dibuja, que lo persigue suavemente)
    private static float progress;
    private static float shown;
    private static float shownBefore;
    // Pequeña sacudida de la barra al pulsar
    private static int pressShake;
    // Zarandeo: hacia qué lado (+1/-1), cuánto le queda a este tirón, si es un traspié hacia atrás, y la velocidad lateral
    // actual (para inclinar la cámara hacia ese lado)
    private static int side = 1;
    private static int segmentTicks;
    private static boolean stumble;
    private static float sideAmount;
    private static float sideAmountBefore;
    // Tirones de la cabeza: cuánto falta para el siguiente, cuánto dura el actual y cuánto gira por tick
    private static int jerkWait;
    private static int jerkTicks;
    private static float jerkYaw;
    private static float jerkPitch;
    // Cuánto han movido la vista arriba/abajo los tirones en total (para que no se acumule hacia un lado)
    private static float jerkPitchTotal;

    private GrabClient() {
    }

    public static boolean isGrabbed() {
        return zombieId >= 0;
    }

    public static void onGrabState(GrabStatePayload payload) {
        boolean was = isGrabbed();
        zombieId = payload.zombieId();
        progress = payload.progress();
        if (!was && isGrabbed()) {
            // Las pulsaciones de antes del agarre no cuentan
            while (Minecraft.getInstance().options.keyJump.consumeClick()) {
                // vaciar
            }
            shown = 0.0F;
            shownBefore = 0.0F;
            grabTicks = 0;
            jerkPitchTotal = 0.0F;
            segmentTicks = 0;
            side = RANDOM.nextBoolean() ? 1 : -1;
        }
        if (!isGrabbed()) {
            sideAmount = 0.0F;
            sideAmountBefore = 0.0F;
        }
    }

    public static void reset() {
        zombieId = -1;
        progress = 0.0F;
        sideAmount = 0.0F;
        sideAmountBefore = 0.0F;
    }

    // Cada tick del cliente
    public static void tick() {
        if (!isGrabbed()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }
        grabTicks++;
        int presses = 0;
        while (mc.options.keyJump.consumeClick()) {
            presses++;
        }
        if (presses > 0) {
            PacketDistributor.sendToServer(new EscapePayload(presses));
            // Lo mostramos ya (el servidor confirmará o corregirá en el siguiente aviso)
            progress = Math.min(1.0F, progress + presses / (float) Config.GRAB_ESCAPE_PRESSES.get());
            pressShake = 4;
        }
        shownBefore = shown;
        shown += (progress - shown) * 0.5F;
        if (pressShake > 0) {
            pressShake--;
        }

        // (quitándoselo de encima ya no forcejea: el gesto es firme y va hacia donde mira)
        if (shakingOff(player)) {
            return;
        }
        struggle(player);
        if (ClientConfig.GRAB_HEAD_JERKS.get()) {
            headJerks(player);
        }
    }

    // ---- Zarandeo de lado a lado

    private static void struggle(LocalPlayer player) {
        sideAmountBefore = sideAmount;
        if (!Config.GRAB_STRUGGLE.get()) {
            sideAmount *= 0.7F;
            return;
        }
        // Hacia dónde miras (sin altura) y la perpendicular (los lados). El zombi va encima, así que los traspiés son
        // hacia atrás respecto a donde miras
        Vec3 toZombie = Vec3.directionFromRotation(0.0F, player.getYRot()).normalize();
        if (--segmentTicks <= 0) {
            // Nuevo tirón: casi siempre al otro lado; a veces un traspié hacia atrás (el zombi empuja)
            if (RANDOM.nextFloat() < 0.75F) {
                side = -side;
            }
            stumble = RANDOM.nextFloat() < 0.2F;
            segmentTicks = 5 + RANDOM.nextInt(5);
        }
        Vec3 sideways = new Vec3(-toZombie.z, 0.0, toZombie.x);
        Vec3 move = sideways.scale(side * SIDE_SPEED);
        if (stumble) {
            move = move.add(toZombie.scale(-STUMBLE_SPEED));
        }
        // Sin tirarse por precipicios ni a la lava: si ese lado no es seguro, al otro; si ninguno lo es, quieto
        if (!safeAhead(player.level(), player.position(), move)) {
            side = -side;
            move = sideways.scale(side * SIDE_SPEED);
            if (!safeAhead(player.level(), player.position(), move)) {
                move = Vec3.ZERO;
            }
        }
        Vec3 current = player.getDeltaMovement();
        player.setDeltaMovement(move.x, current.y, move.z);
        // Para la cámara: hacia qué lado vamos (con suavidad)
        float target = move == Vec3.ZERO ? 0.0F : side;
        sideAmount += (target - sideAmount) * 0.35F;
    }

    // ¿Hay suelo (a menos de 3 bloques de caída) y nada de lava hacia donde nos lleva el tirón?
    private static boolean safeAhead(Level level, Vec3 from, Vec3 move) {
        Vec3 ahead = from.add(move.scale(5.0));
        BlockPos feet = BlockPos.containing(ahead);
        for (int down = 0; down <= 3; down++) {
            BlockPos pos = feet.below(down);
            if (level.getFluidState(pos).is(FluidTags.LAVA)) {
                return false;
            }
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return down > 0 || level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
            }
        }
        return false;
    }

    // ---- Cámara

    // El zombi te sacude la cabeza: cada poco, un tirón de la vista hacia un lado (y algo arriba o abajo) durante unos
    // ticks. Es un giro de verdad de la vista: con el ratón puedes resistirte
    private static void headJerks(LocalPlayer player) {
        if (jerkTicks > 0) {
            jerkTicks--;
            player.setYRot(player.getYRot() + jerkYaw);
            player.setXRot(Mth.clamp(player.getXRot() + jerkPitch, -90.0F, 90.0F));
            jerkPitchTotal += jerkPitch;
            return;
        }
        if (--jerkWait <= 0) {
            jerkWait = 6 + RANDOM.nextInt(8);
            jerkTicks = 3 + RANDOM.nextInt(3);
            jerkYaw = (RANDOM.nextBoolean() ? 1.0F : -1.0F) * (JERK_MIN_YAW + RANDOM.nextFloat() * (JERK_MAX_YAW - JERK_MIN_YAW));
            // Arriba o abajo al azar, pero si los tirones ya han desviado la vista, el siguiente la devuelve hacia el
            // centro (si no, poco a poco acabarías mirando al suelo y no verías las manos del zombi en la cara)
            float size = 0.5F + RANDOM.nextFloat() * 1.5F;
            float direction = Math.abs(jerkPitchTotal) > 6.0F ? -Math.signum(jerkPitchTotal) : (RANDOM.nextBoolean() ? 1.0F : -1.0F);
            jerkPitch = direction * size;
        }
    }

    // Temblor y balanceo de la cámara mientras forcejeas
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!isGrabbed() || !ClientConfig.GRAB_CAMERA_SHAKE.get() || shakingOff(Minecraft.getInstance().player)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        float partial = (float) event.getPartialTick();
        float age = grabTicks + partial;
        float ramp = Math.min(1.0F, age / 5.0F);
        float lean = Mth.lerp(partial, sideAmountBefore, sideAmount);
        // Balanceo hacia el lado al que nos zarandea + temblor del forcejeo
        float roll = lean * 7.0F + 2.5F * Mth.sin(age * 0.9F);
        float pitch = 1.5F * Mth.sin(age * 1.3F);
        float yaw = 1.2F * Mth.sin(age * 0.7F + 1.0F);
        // Golpe al recibir un mordisco (o cualquier daño)
        if (mc.player.hurtTime > 0) {
            float hit = (mc.player.hurtTime - partial) / 10.0F;
            pitch += hit * 4.0F;
            roll += hit * 3.0F * Mth.sin(age * 3.0F);
        }
        event.setRoll(event.getRoll() + roll * ramp);
        event.setPitch(event.getPitch() + pitch * ramp);
        event.setYaw(event.getYaw() + yaw * ramp);
    }

    // ¿Ya se ha soltado y está quitándoselo de encima? (la barra llena y sin la pose de agarrado)
    private static boolean shakingOff(AbstractClientPlayer player) {
        return isGrabbed() && progress >= 1.0F && player != null && MobAnimClient.anim(player) != MobAnim.GRABBED;
    }

    // ---- Controles

    // Anula las teclas de movimiento mientras nos tiene agarrados
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!isGrabbed()) {
            return;
        }
        Input input = event.getInput();
        input.forwardImpulse = 0.0F;
        input.leftImpulse = 0.0F;
        input.up = false;
        input.down = false;
        input.left = false;
        input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    // Ni atacar, ni usar objetos, ni coger bloques con la rueda (el servidor también lo bloquea)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (isGrabbed()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    // ---- Brazos en primera persona: los dos arriba, empujando al zombi

    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        // ¿Está lanzando al zombi tras soltarse? (la animación THROW_OFF también le llega a él mismo)
        float throwT = player != null && MobAnimClient.anim(player) == MobAnim.THROW_OFF
                ? MobAnimClient.elapsed(player, event.getPartialTick())
                : -1.0F;
        if (!isGrabbed() && throwT < 0.0F) {
            return;
        }
        // (soltándose con el gesto de su arma, el de Comfy's Combat: las manos son las de ese golpe)
        if (shakingOff(player) && throwT < 0.0F) {
            return;
        }
        // No se dibuja lo normal (mano/objeto); en el turno de la mano principal dibujamos los dos brazos
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || player == null || player.isInvisible()) {
            return;
        }
        if (throwT >= 0.0F) {
            renderThrowArms(event, mc, player, throwT);
            return;
        }
        EntityRenderer<? super AbstractClientPlayer> renderer = mc.getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        float age = grabTicks + event.getPartialTick();
        float ramp = Math.min(1.0F, age / 4.0F);
        PoseStack poseStack = event.getPoseStack();
        for (int arm = 0; arm < 2; arm++) {
            float f = arm == 0 ? 1.0F : -1.0F; // 1 = derecho, -1 = izquierdo
            float phase = arm == 0 ? 0.0F : Mth.PI;
            poseStack.pushPose();
            // Partimos de cómo dibuja Minecraft la mano vacía, pero mucho más arriba y más al centro (las manos van a tu
            // cara, a quitarte las del zombi) y tirando arriba y abajo, cada brazo a destiempo, con un pequeño temblor
            float push = 0.06F * Mth.sin(age * 0.6F + phase);
            float shakeX = 0.02F * Mth.sin(age * 1.3F + f);
            float pull = 0.08F * Mth.sin(age * 0.7F + phase);
            poseStack.translate(f * (0.42F + shakeX), Mth.lerp(ramp, -0.6F, -0.2F + pull), -0.72F + push * ramp);
            // Un poco más girado hacia arriba que la mano normal
            poseStack.mulPose(Axis.XP.rotationDegrees(-15.0F * ramp));
            poseStack.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
            poseStack.translate(f * -1.0F, 3.6F, 3.5F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
            poseStack.translate(f * 5.6F, 0.0F, 0.0F);
            if (arm == 0) {
                playerRenderer.renderRightHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
            } else {
                playerRenderer.renderLeftHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
            }
            poseStack.popPose();
        }
    }

    // Primera persona al soltarse (mismos tiempos que AttackPoses.throwOff): las manos suben arriba del todo (agarran al
    // zombi), bajan de golpe empujando hacia delante (lo lanzan) y vuelven poco a poco a donde estaría la mano normal
    private static final float[] THROW_TIMES = { 0.0F, 3.0F, 5.0F, 8.0F, 16.0F };
    private static final float[] THROW_Y = { -0.2F, -0.02F, -0.02F, -0.5F, -0.6F };
    private static final float[] THROW_Z = { -0.72F, -0.68F, -0.66F, -1.05F, -0.72F };
    private static final float[] THROW_X = { 0.42F, 0.3F, 0.3F, 0.45F, 0.64F };
    private static final float[] THROW_TILT = { -15.0F, -30.0F, -30.0F, 10.0F, 0.0F };

    private static float keys(float t, float[] times, float[] values) {
        if (t <= times[0]) {
            return values[0];
        }
        for (int i = 1; i < times.length; i++) {
            if (t < times[i]) {
                float k = (t - times[i - 1]) / (times[i] - times[i - 1]);
                k = k * k * (3.0F - 2.0F * k);
                return Mth.lerp(k, values[i - 1], values[i]);
            }
        }
        return values[values.length - 1];
    }

    private static void renderThrowArms(RenderHandEvent event, Minecraft mc, AbstractClientPlayer player, float t) {
        EntityRenderer<? super AbstractClientPlayer> renderer = mc.getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        PoseStack poseStack = event.getPoseStack();
        for (int arm = 0; arm < 2; arm++) {
            float f = arm == 0 ? 1.0F : -1.0F; // 1 = derecho, -1 = izquierdo
            poseStack.pushPose();
            poseStack.translate(f * keys(t, THROW_TIMES, THROW_X), keys(t, THROW_TIMES, THROW_Y), keys(t, THROW_TIMES, THROW_Z));
            poseStack.mulPose(Axis.XP.rotationDegrees(keys(t, THROW_TIMES, THROW_TILT)));
            // El resto, igual que la mano vacía de Minecraft
            poseStack.mulPose(Axis.YP.rotationDegrees(f * 45.0F));
            poseStack.translate(f * -1.0F, 3.6F, 3.5F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(f * 120.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(f * -135.0F));
            poseStack.translate(f * 5.6F, 0.0F, 0.0F);
            if (arm == 0) {
                playerRenderer.renderRightHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
            } else {
                playerRenderer.renderLeftHand(poseStack, event.getMultiBufferSource(), event.getPackedLight(), player);
            }
            poseStack.popPose();
        }
    }

    // ---- Interfaz: texto y barra debajo de la mira

    public static void renderHud(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!isGrabbed() || mc.options.hideGui || mc.level == null || shakingOff(mc.player)) {
            return;
        }
        int cx = graphics.guiWidth() / 2;
        int y = graphics.guiHeight() / 2 + 22;
        // Texto parpadeando entre blanco y rojo, con el nombre de la tecla de saltar que tenga puesta el jugador
        boolean flash = (mc.level.getGameTime() / 5) % 2 == 0;
        Component text = Component.translatable("gui.comfysscarymonsters.escape", mc.options.keyJump.getTranslatedKeyMessage());
        graphics.drawCenteredString(mc.font, text, cx, y, flash ? 0xFFFFFFFF : 0xFFFF5555);

        float p = Mth.clamp(Mth.lerp(deltaTracker.getGameTimeDeltaPartialTick(false), shownBefore, shown), 0.0F, 1.0F);
        int shake = pressShake > 0 ? (mc.level.getGameTime() % 2 == 0 ? 1 : -1) : 0;
        int left = cx - BAR_WIDTH / 2 + shake;
        int top = y + 12;
        // Fondo y borde
        graphics.fill(left - 1, top - 1, left + BAR_WIDTH + 1, top + BAR_HEIGHT + 1, 0xAA000000);
        // Relleno: de rojo a blanco según se llena
        int fill = Math.round(BAR_WIDTH * p);
        int other = Math.round(0x40 + (0xFF - 0x40) * p);
        int color = 0xFF000000 | (0xFF << 16) | (other << 8) | other;
        graphics.fill(left, top, left + fill, top + BAR_HEIGHT, color);
    }
}
