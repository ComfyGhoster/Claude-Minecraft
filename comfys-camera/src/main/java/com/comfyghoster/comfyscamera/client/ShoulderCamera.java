package com.comfyghoster.comfyscamera.client;

import java.lang.reflect.Method;

import org.joml.Vector3f;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// LA CÁMARA AL HOMBRO. Funciona así:
// - Posición (CameraMixin, al terminar Camera.setup): detrás de la cabeza, a un lado y algo por encima; sigue al jugador con un poco de
//   retraso suave; si choca con bloques, se acerca (como la cámara de Minecraft, pero desde los ojos hasta su sitio)
// - Rotación propia (movimiento libre): el ratón gira la CÁMARA (EntityTurnMixin), no al personaje. Al andar, el personaje se gira
//   hacia donde camina (relativo a la cámara); al atacar, usar algo o apuntar, mira hacia lo que hay en el centro de la pantalla
// - Mira centrada (GameRendererPickMixin): lo que apuntas es lo que hay en el centro de la pantalla visto DESDE la cámara; desde los ojos
//   del jugador se busca eso mismo, con su alcance normal (así el servidor lo acepta igual que siempre)
// - Si la cámara queda muy cerca del personaje (contra una pared), el personaje se vuelve semitransparente (LivingEntityRendererMixin)
//
// También lleva las otras dos vistas de tercera persona, con el mismo seguimiento suave, choque con bloques y transparencia:
// - CENITAL (topOn): en lo alto y un poco por detrás. La cámara siempre gira por su cuenta; el centro de la pantalla cae en el suelo delante
//   del personaje, y subir o bajar el ratón lo aleja o lo acerca
// - FRONTAL: delante, mirándole a la cara. La cámara va con el personaje (el ratón lo gira a él) y no hay mira
public final class ShoulderCamera {
    enum View {
        NONE, SHOULDER, TOP, FRONT
    }

    // ¿Está puesta la vista cenital? (para Minecraft es la misma cámara de detrás: se distingue aquí)
    static boolean topOn;
    // Lo que puede inclinarse la cámara cenital con el ratón (grados)
    private static final float TOP_MIN_PITCH = 45.0f;
    private static final float TOP_MAX_PITCH = 85.0f;
    // Desde esta inclinación se apunta a los propios pies: solo entonces el personaje mira abajo de verdad al atacar
    private static final float TOP_FEET_PITCH = 78.0f;
    // Hasta dónde baja o sube la cabeza al atacar en la cenital (si no, Comfy's Combat creería que siempre quieres un golpe hacia abajo)
    private static final float TOP_ATTACK_PITCH = 30.0f;
    private static final float TOP_IDLE_PITCH = 10.0f;
    // Hasta dónde llega ahora la cámara cenital (bajo un techo o un árbol baja enseguida y vuelve a subir despacio)
    private static double topReach = -1.0;
    private static boolean wasTop;
    // Modo "uno más en F5": ¿está puesta la del hombro? (si no, la de detrás de Minecraft)
    static boolean shoulderOn;
    // La rotación de la cámara (con movimiento libre es distinta de la del personaje)
    private static float camYaw;
    private static float camPitch;
    private static boolean wasDecoupled;
    // El hombro: 1 = derecho, -1 = izquierdo; "side" va de uno a otro suavemente
    private static float shoulder = 1.0f;
    private static float side = 1.0f;
    // Apuntando con arco, ballesta o tridente: 0 = normal, 1 = cámara centrada detrás del personaje (con la mira sobre él) y algo más cerca
    private static float aim;
    // Mirando hacia abajo: 0 = normal, 1 = centrada sobre el jugador (la mira queda encima de él, para poner bloques bajo los pies)
    private static float down;
    // El punto que sigue la cámara (los ojos con un poco de retraso), cuánto se ha quedado atrás y los ojos del fotograma anterior
    private static Vec3 followEye;
    private static Vec3 lag = Vec3.ZERO;
    private static Vec3 lastEye;
    // El retraso es libre hasta aquí (andando y corriendo) y nunca pasa de LAG_MAX (bloques), por muy rápido que se vuele
    private static final double LAG_FREE = 0.4;
    private static final double LAG_MAX = 0.75;
    private static long lastNanos;
    // Lo visible que es el personaje (1 = entero)
    private static float alpha = 1.0f;
    // Lo que hay en el centro de la pantalla (para que el personaje mire ahí al atacar o apuntar)
    private static Vec3 aimPoint;
    // Cuánto vuela (0 a 1, suave)
    private static float air;
    // Ticks que aún mira hacia la mira tras atacar o usar algo
    static int aimTicks;

    private ShoulderCamera() {
    }

    // ---- Estado

    // Qué vista de este mod está puesta ahora mismo (NONE = primera persona, o una cámara que no es nuestra)
    static View view() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Config.SPEC.isLoaded() || OtherCameras.present() || mc.getCameraEntity() != mc.player || mc.player.isSleeping()) {
            return View.NONE;
        }
        // (volando hacia la primera persona, el traspaso manda: CameraHandoff)
        if (CameraHandoff.holdingFirst() || ViewTransition.holdingFirst()) {
            return View.NONE;
        }
        return switch (mc.options.getCameraType()) {
            case FIRST_PERSON -> View.NONE;
            case THIRD_PERSON_FRONT -> Config.FRONT_VIEW.get() ? View.FRONT : View.NONE;
            case THIRD_PERSON_BACK -> {
                if (topOn && Config.TOP_VIEW.get()) {
                    yield View.TOP;
                }
                yield Config.ENABLED.get() && (!Config.EXTRA_F5_MODE.get() || shoulderOn) ? View.SHOULDER : View.NONE;
            }
        };
    }

    // ¿Coloca este mod la cámara? (cualquiera de sus tres vistas)
    public static boolean isManaged() {
        return view() != View.NONE;
    }

    // ¿Está puesta la cámara al hombro o la cenital? (las que tienen mira en el centro)
    public static boolean isActive() {
        View view = view();
        return view == View.SHOULDER || view == View.TOP;
    }

    public static boolean isTop() {
        return view() == View.TOP;
    }

    // ¿La cámara gira por su cuenta (movimiento libre)? Montado o volando con élitros, no: ahí manda la dirección del personaje
    public static boolean isDecoupled() {
        Minecraft mc = Minecraft.getInstance();
        // (la cenital siempre: si no, mirar al suelo inclinaría la cabeza del personaje)
        View view = view();
        return (view == View.TOP || view == View.SHOULDER && Config.FREE_MOVEMENT.get()) && !mc.player.isPassenger() && !mc.player.isFallFlying();
    }

    // Pone la cámara mirando hacia ahí (para las pruebas y para otros mods, como las cinemáticas)
    public static void setView(float yaw, float pitch) {
        camYaw = yaw;
        camPitch = Mth.clamp(pitch, -90.0f, 90.0f);
    }

    // Entra en la vista cenital mirando hacia el mismo lado que ahora
    static void startTop(float yaw) {
        setView(yaw, Config.TOP_ANGLE.get().floatValue());
        wasTop = true;
        wasDecoupled = true;
    }

    public static float yaw() {
        return camYaw;
    }

    public static float pitch() {
        return camPitch;
    }

    public static float alpha() {
        return alpha;
    }

    // ¿Se está dibujando el mundo? (la transparencia es solo para el personaje del mundo, no para el muñeco del inventario)
    private static boolean inLevel;

    public static void setInLevel(boolean value) {
        inLevel = value;
    }

    public static boolean inLevel() {
        return inLevel;
    }

    // Con el cuerpo ya desvanecido del todo no se dibuja el jugador (la armadura y lo que lleva en la mano no saben ser transparentes y
    // taparían la pantalla)
    static boolean hidesBody() {
        return isManaged() && alpha < 0.05f;
    }

    // ---- Ratón

    // El ratón gira la cámara (lo llama EntityTurnMixin en vez de girar al personaje)
    public static void turn(double yRot, double xRot) {
        float sens = Config.SENSITIVITY.get().floatValue();
        camYaw += (float) yRot * 0.15f * sens;
        boolean top = isTop();
        camPitch = Mth.clamp(camPitch + (float) xRot * 0.15f * sens, top ? TOP_MIN_PITCH : -90.0f, top ? TOP_MAX_PITCH : 90.0f);
    }

    // Cada fotograma, antes de dibujar: sin movimiento libre la cámara copia al personaje; con él, si está apuntando, el personaje mira
    // hacia la mira (cada fotograma, para que no vaya a saltos)
    static void frame(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        boolean decoupled = isDecoupled();
        boolean top = isTop();
        if (top && !wasTop) {
            startTop(wasDecoupled ? camYaw : player.getYRot());
        } else if (!top && wasTop) {
            // (al salir de la cenital, la inclinación vuelve a ser la del personaje)
            camPitch = player.getXRot();
        }
        wasTop = top;
        if (!decoupled) {
            camYaw = player.getYRot();
            // (montado o con élitros en la cenital: gira con el personaje, pero sigue mirando desde arriba)
            if (!top) {
                camPitch = player.getXRot();
            }
            wasDecoupled = false;
            return;
        }
        if (top) {
            wasDecoupled = true;
        } else if (!wasDecoupled) {
            camYaw = player.getYRot();
            camPitch = player.getXRot();
            wasDecoupled = true;
        }
        if (isAiming(player)) {
            Vec3 target = lockTarget();
            Vec3 point = target != null ? target : aimPoint;
            if (point != null) {
                face(player, point, partialTick);
                // Cenital, atacando o picando: la cabeza no se inclina del todo (lo que se golpea lo decide la mira, no esto). Al usar cosas
                // sí: cubos, arcos y lanzables salen hacia donde mira el personaje
                if (top && target == null && camPitch < TOP_FEET_PITCH && !player.isUsingItem() && !mc.options.keyUse.isDown()) {
                    player.setXRot(Mth.clamp(player.getXRot(), -TOP_ATTACK_PITCH, TOP_ATTACK_PITCH));
                    player.xRotO = player.getXRot();
                }
            } else {
                setRotation(player, camYaw, top ? TOP_IDLE_PITCH : camPitch);
            }
        }
    }

    // ¿Está atacando, usando algo o apuntando (o lo acaba de hacer)?
    static boolean isAiming(LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        return player.isUsingItem() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown() || aimTicks > 0;
    }

    private static void face(LocalPlayer player, Vec3 point, float partialTick) {
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 d = point.subtract(eye);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        if (d.lengthSqr() < 1.0e-4) {
            return;
        }
        float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Mth.atan2(d.y, flat) * Mth.RAD_TO_DEG);
        // (el ángulo más cercano al actual, para que no dé una vuelta entera)
        yaw = player.getYRot() + Mth.wrapDegrees(yaw - player.getYRot());
        setRotation(player, yaw, pitch);
    }

    private static void setRotation(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(Mth.clamp(pitch, -90.0f, 90.0f));
        player.xRotO = player.getXRot();
        player.setYHeadRot(yaw);
        player.yHeadRotO = yaw;
    }

    // ---- Movimiento libre (lo llama MovementInputUpdateEvent, tras leer las teclas)

    static void movement(LocalPlayer player, Input input) {
        if (!isDecoupled()) {
            return;
        }
        float forward = input.forwardImpulse;
        float left = input.leftImpulse;
        // Hacia dónde quiere ir, en el mundo, según la cámara (W = hacia donde mira la cámara)
        float cy = camYaw * Mth.DEG_TO_RAD;
        double mx = -Mth.sin(cy) * forward + Mth.cos(cy) * left;
        double mz = Mth.cos(cy) * forward + Mth.sin(cy) * left;
        double length = Math.sqrt(mx * mx + mz * mz);
        if (!isAiming(player)) {
            if (length > 0.01) {
                // Se gira poco a poco hacia donde anda
                float target = (float) (Mth.atan2(-mx, mz) * Mth.RAD_TO_DEG);
                // (nadando hacia atrás no se da la vuelta: sigue mirando al frente y nada de espaldas. Desde arriba, como siempre)
                if (forward < 0.0f && !isTop() && player.isInWater() && !player.onGround() && !player.getAbilities().flying) {
                    target = camYaw;
                }
                float now = player.getYRot();
                float turned = now + Mth.wrapDegrees(target - now) * Config.TURN_SPEED.get().floatValue();
                player.setYRot(turned);
                player.setYHeadRot(turned);
            }
            if (isTop()) {
                // Desde arriba la cámara siempre mira al suelo: el personaje mira al frente. Bajo el agua, subir o bajar el ratón sigue
                // sirviendo para nadar hacia arriba o hacia abajo
                float want = player.isInWater() ? Mth.clamp((camPitch - 60.0f) * 1.8f, -45.0f, 45.0f) : TOP_IDLE_PITCH;
                player.setXRot(player.getXRot() + (want - player.getXRot()) * 0.35f);
            } else {
                // La cabeza mira arriba o abajo como la cámara
                player.setXRot(camPitch);
            }
        }
        // Las teclas, pasadas a "relativas al personaje" (así andar va hacia donde dice la cámara, mire hacia donde mire el personaje;
        // y los mods que leen estas teclas, como el dash de Comfy's Movements, van en la misma dirección)
        float py = player.getYRot() * Mth.DEG_TO_RAD;
        input.forwardImpulse = (float) (mx * -Mth.sin(py) + mz * Mth.cos(py));
        input.leftImpulse = (float) (mx * Mth.cos(py) + mz * Mth.sin(py));
    }

    // ¿Está apuntando con un arma de tiro? (tensando el arco o el tridente, con el mazo alzado para lanzarlo o con la ballesta cargada en la mano)
    private static boolean aiming(Entity entity) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (living.isUsingItem()) {
            net.minecraft.world.item.Item item = living.getUseItem().getItem();
            if (item instanceof net.minecraft.world.item.BowItem || item instanceof net.minecraft.world.item.CrossbowItem) {
                return Config.AIM_CENTER.get();
            }
            // Tridente y lanzas de otros mods (las que se tensan como el tridente): su propio ajuste
            return Config.TRIDENT_CAMERA.get() && (item instanceof net.minecraft.world.item.TridentItem
                    || living.getUseItem().getUseAnimation() == net.minecraft.world.item.UseAnim.SPEAR);
        }
        if (Config.TRIDENT_CAMERA.get() && maceRaised()) {
            return true;
        }
        for (net.minecraft.world.item.ItemStack stack : new net.minecraft.world.item.ItemStack[] { living.getMainHandItem(), living.getOffhandItem() }) {
            if (stack.getItem() instanceof net.minecraft.world.item.CrossbowItem && net.minecraft.world.item.CrossbowItem.isCharged(stack)) {
                return Config.AIM_CENTER.get();
            }
        }
        return false;
    }

    // ---- Posición (lo llama CameraMixin al terminar Camera.setup; eye = los ojos del jugador en este fotograma)

    public static Vec3 position(Camera camera, Entity entity, Vec3 eye) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.05f : Math.min(0.1f, (now - lastNanos) / 1.0e9f);
        lastNanos = now;
        return switch (view()) {
            case TOP -> topPosition(entity, eye, dt);
            case FRONT -> frontPosition(camera, entity, eye, dt);
            default -> shoulderPosition(camera, entity, eye, dt);
        };
    }

    // Los ojos con algo de retraso (suave); con un salto grande de un fotograma a otro (teletransporte), de golpe.
    // El retraso se calcula como si los ojos fueran a velocidad constante durante el fotograma: así, a la misma velocidad sale siempre el mismo,
    // dure lo que dure cada fotograma (antes cambiaba con ellos y, volando rápido, el personaje temblaba en la pantalla)
    private static void follow(Vec3 eye, float dt) {
        double smoothing = Config.SMOOTHING.get();
        if (lastEye == null || lastEye.distanceToSqr(eye) > 64.0 || smoothing <= 0.0) {
            lag = Vec3.ZERO;
        } else {
            double rate = -20.0 * Math.log(smoothing) * dt;
            double keep = Math.exp(-rate);
            double moved = rate < 1.0e-6 ? 1.0 : (1.0 - keep) / rate;
            lag = lag.scale(keep).add(eye.subtract(lastEye).scale(moved));
        }
        lastEye = eye;
        double length = lag.length();
        double room = LAG_MAX - LAG_FREE;
        double shown = length <= LAG_FREE ? length : LAG_FREE + room * (1.0 - Math.exp(-(length - LAG_FREE) / room));
        followEye = length < 1.0e-6 ? eye : eye.subtract(lag.scale(shown / length));
    }

    private static float scaleOf(Entity entity) {
        return entity instanceof LivingEntity living ? living.getScale() : 1.0f;
    }

    // Cenital: en lo alto y un poco por detrás según hacia dónde gira la cámara (la inclinación no la mueve de sitio, solo cambia dónde apunta)
    private static Vec3 topPosition(Entity entity, Vec3 eye, float dt) {
        follow(eye, dt);
        double scale = scaleOf(entity);
        float yaw = camYaw * Mth.DEG_TO_RAD;
        double back = Config.TOP_BACK.get() * scale;
        Vec3 desired = followEye.add(Mth.sin(yaw) * back, Config.TOP_HEIGHT.get() * scale, -Mth.cos(yaw) * back);
        Vec3 toward = desired.subtract(eye);
        double allowed = allowed(entity, eye, toward);
        // Bajo un techo o las ramas baja enseguida (para no quedar dentro de un bloque) y vuelve a subir despacio: así no da botes en el bosque
        if (topReach < 0.0 || allowed < topReach) {
            topReach = allowed;
        } else {
            topReach += (allowed - topReach) * (1.0 - Math.pow(0.12, dt));
        }
        return place(eye, toward, topReach);
    }

    // (pruebas) Lo que se queda atrás la cámara, sin corregir
    static Vec3 devLag() {
        return lag;
    }

    // Frontal: delante de la cara (Camera.setup ya le ha dado la vuelta: "look" apunta hacia el personaje)
    private static Vec3 frontPosition(Camera camera, Entity entity, Vec3 eye, float dt) {
        follow(eye, dt);
        Vec3 look = new Vec3(camera.getLookVector());
        Vec3 up = new Vec3(camera.getUpVector());
        Vec3 leftV = new Vec3(camera.getLeftVector());
        Vec3 desired = followEye.add(look.scale(-Config.FRONT_DISTANCE.get() * scaleOf(entity))).add(up.scale(Config.FRONT_HEIGHT.get()))
                .add(leftV.scale(-Config.FRONT_SIDE.get()));
        Vec3 toward = desired.subtract(eye);
        return place(eye, toward, allowed(entity, eye, toward));
    }

    private static Vec3 shoulderPosition(Camera camera, Entity entity, Vec3 eye, float dt) {
        // El hombro, de un lado a otro en unas décimas de segundo
        side += (shoulder - side) * (1.0f - (float) Math.pow(0.0005, dt));
        // Al tensar el arco (o la ballesta, o el tridente), la cámara se centra poco a poco; al soltarlo vuelve al hombro
        float aimTarget = aiming(entity) ? 1.0f : 0.0f;
        aim += (aimTarget - aim) * (1.0f - (float) Math.pow(0.002, dt));
        // Mirando hacia abajo, el hombro se va quitando poco a poco: empieza a unos 45 grados y a unos 75 ya está centrada del todo
        float downTarget = Config.LOOK_DOWN_CENTER.get() ? Mth.clamp((camera.getXRot() - 45.0f) / 30.0f, 0.0f, 1.0f) : 0.0f;
        downTarget = downTarget * downTarget * (3.0f - 2.0f * downTarget);
        down += (downTarget - down) * (1.0f - (float) Math.pow(0.002, dt));
        // Los encuadres según la situación (valla, escalera, élitros, bloque cerca, mapa), por debajo de apuntar y de mirar abajo
        Framing.update(entity, camera.getXRot(), dt, Math.max(aim, down));
        // VOLANDO (en creativo o con élitros), a cualquier velocidad, el personaje va justo debajo de la mira: centrado y sin quedarse la cámara
        // atrás hacia los lados ni en vertical (volando de lado iba hasta 0,75 bloques por delante de la mira). Solo se nota la velocidad en lo que se
        // aleja o se acerca
        boolean flying = entity instanceof LivingEntity flyer && (flyer.isFallFlying()
                || flyer instanceof net.minecraft.world.entity.player.Player pilot && pilot.getAbilities().flying);
        air += ((flying ? 1.0f : 0.0f) - air) * (1.0f - (float) Math.pow(0.01, dt));
        float center = Math.max(Math.max(Math.max(aim, down), Framing.center), air);
        follow(eye, dt);
        Vector3f look = camera.getLookVector();
        Vector3f up = camera.getUpVector();
        Vector3f leftV = camera.getLeftVector();
        if (air > 0.001f) {
            Vec3 behind = followEye.subtract(eye);
            Vec3 ahead = new Vec3(look);
            followEye = eye.add(behind.lerp(ahead.scale(behind.dot(ahead)), air));
        }
        double dist = Config.DISTANCE.get() * scaleOf(entity) * (1.0 - 0.3 * aim) * Framing.distanceScale + Framing.extraDistance;
        double sideOffset = Config.SIDE.get() * side * (1.0 - center);
        // Apuntando, la cámara sube un poco para que la cabeza no tape la mira ("aim" ya va de 0 a 1 suavemente al tensar y al soltar);
        // se suma a la altura del jugador solo mientras dura, sin tocar la guardada
        double raise = Config.AIM_RAISE.get() ? Config.AIM_RAISE_AMOUNT.get() * aim : 0.0;
        double height = Config.HEIGHT.get() + Framing.extraHeight + raise;
        Vec3 offset = new Vec3(-look.x() * dist - leftV.x() * sideOffset + up.x() * height,
                -look.y() * dist - leftV.y() * sideOffset + up.y() * height,
                -look.z() * dist - leftV.z() * sideOffset + up.z() * height);
        Vec3 desired = followEye.add(offset);
        Vec3 toward = desired.subtract(eye);
        return place(eye, toward, allowed(entity, eye, toward));
    }

    // Choque con bloques: cuánto puede alejarse, desde los ojos de verdad (con 8 rayos en las esquinas de una cajita, como Minecraft)
    static double allowed(Entity entity, Vec3 eye, Vec3 toward) {
        Minecraft mc = Minecraft.getInstance();
        double allowed = toward.length();
        for (int i = 0; i < 8; i++) {
            double ox = ((i & 1) * 2 - 1) * 0.1;
            double oy = ((i >> 1 & 1) * 2 - 1) * 0.1;
            double oz = ((i >> 2 & 1) * 2 - 1) * 0.1;
            Vec3 from = eye.add(ox, oy, oz);
            HitResult hit = mc.level.clip(new ClipContext(from, from.add(toward), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
            if (hit.getType() != HitResult.Type.MISS) {
                allowed = Math.min(allowed, hit.getLocation().distanceTo(from));
            }
        }
        return allowed;
    }

    // El sitio definitivo, a esa distancia de los ojos, y lo visible que queda el personaje
    private static Vec3 place(Vec3 eye, Vec3 toward, double allowed) {
        double length = toward.length();
        if (length < 1.0e-4) {
            alpha = Config.MIN_ALPHA.get().floatValue();
            return eye;
        }
        Vec3 result = eye.add(toward.scale(Math.min(allowed, length) / length));
        // Lo visible del personaje según lo cerca que queda la cámara de su cabeza
        double fade = Config.FADE_DISTANCE.get();
        double near = result.distanceTo(eye);
        float min = Config.MIN_ALPHA.get().floatValue();
        alpha = fade <= 0.0 ? 1.0f : (float) Mth.clamp(min + (1.0 - min) * (near - 0.6) / Math.max(0.05, fade - 0.6), min, 1.0);
        // Con la cámara prácticamente dentro de la cabeza, el cuerpo taparía toda la pantalla aunque sea transparente: se desvanece del todo
        if (fade > 0.0 && near < 0.6) {
            alpha *= (float) Mth.clamp((near - 0.25) / 0.35, 0.0, 1.0);
        }
        return result;
    }

    // ---- Sin movimiento libre (montado, con élitros o con la opción apagada) la mirada del personaje va en paralelo a la de la cámara, y lo que
    // lanza caería a un lado de la mira. Al usar un objeto o soltar el arco mira un instante hacia la mira y vuelve (MultiPlayerGameModeMixin)

    private static float[] kept;

    public static boolean lookAtCrosshair(LocalPlayer player) {
        kept = null;
        if (aimPoint == null || !isActive() || isDecoupled()) {
            return false;
        }
        kept = new float[] { player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.getYHeadRot(), player.yHeadRotO };
        face(player, aimPoint, 1.0f);
        return true;
    }

    public static boolean lookBack(LocalPlayer player) {
        if (kept == null) {
            return false;
        }
        player.setYRot(kept[0]);
        player.yRotO = kept[1];
        player.setXRot(kept[2]);
        player.xRotO = kept[3];
        player.setYHeadRot(kept[4]);
        player.yHeadRotO = kept[5];
        kept = null;
        return true;
    }

    // Al salir del mundo: en el siguiente, la cámara empieza mirando hacia donde mire el personaje
    static void onLogout() {
        wasDecoupled = false;
        wasTop = false;
        aimTicks = 0;
        kept = null;
        reset();
    }

    // Al quitarse la cámara (o cambiar de mundo): todo de nuevo
    static void reset() {
        followEye = null;
        lastEye = null;
        lag = Vec3.ZERO;
        air = 0.0f;
        topReach = -1.0;
        Framing.reset();
        lastNanos = 0L;
        alpha = 1.0f;
        aimPoint = null;
    }

    static void switchShoulder() {
        shoulder = -shoulder;
    }

    public static boolean rightShoulder() {
        return shoulder > 0.0f;
    }

    // ---- Mira centrada (lo llama GameRendererPickMixin, después de que Minecraft elija lo apuntado)

    public static void pick(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!isActive() || player == null || mc.level == null) {
            aimPoint = null;
            return;
        }
        Camera camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized()) {
            return;
        }
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 camPos = camera.getPosition();
        Vec3 look = new Vec3(camera.getLookVector());
        // El rayo del centro de la pantalla empieza a la altura del jugador (lo que queda entre la cámara y él no cuenta)
        double start = Math.max(0.0, eye.subtract(camPos).dot(look));
        if (isTop() && look.y < -0.05) {
            // Desde arriba, empieza a la altura de la cabeza: las ramas o un tejado que haya entre medias no estorban para apuntar
            start = Math.max(0.0, (camPos.y - eye.y - 0.5) / -look.y);
        }
        Vec3 from = camPos.add(look.scale(start));
        double far = 64.0;
        Vec3 to = from.add(look.scale(far));
        HitResult block = mc.level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        Vec3 end = block.getType() != HitResult.Type.MISS ? block.getLocation() : to;
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, from, end, new AABB(from, end).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && e != player && !player.isPassengerOfSameVehicle(e), from.distanceToSqr(end));
        Vec3 target = entity != null ? entity.getLocation() : end;
        aimPoint = target;

        // Desde los ojos hacia ese punto, con el alcance normal del jugador
        double blockRange = player.blockInteractionRange();
        double entityRange = player.entityInteractionRange();
        Vec3 dir = target.subtract(eye);
        if (dir.lengthSqr() < 1.0e-6) {
            return;
        }
        dir = dir.normalize();
        double reach = Math.max(blockRange, entityRange);
        Vec3 reachEnd = eye.add(dir.scale(reach));
        HitResult blockHit = mc.level.clip(new ClipContext(eye, reachEnd, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDistSqr = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation().distanceToSqr(eye) : reach * reach;
        Vec3 entityEnd = eye.add(dir.scale(Math.sqrt(blockDistSqr)));
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(player, eye, entityEnd,
                player.getBoundingBox().expandTowards(dir.scale(reach)).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && !player.isPassengerOfSameVehicle(e), blockDistSqr);
        HitResult result;
        if (entityHit != null && entityHit.getLocation().distanceToSqr(eye) < blockDistSqr) {
            result = filter(entityHit, eye, entityRange, dir);
        } else {
            result = filter(blockHit, eye, blockRange, dir);
        }
        mc.hitResult = result;
        mc.crosshairPickEntity = result instanceof EntityHitResult hit ? hit.getEntity() : null;
    }

    // Fuera del alcance: nada (como hace Minecraft)
    private static HitResult filter(HitResult hit, Vec3 eye, double range, Vec3 dir) {
        Vec3 at = hit.getLocation();
        if (!at.closerThan(eye, range)) {
            return BlockHitResult.miss(at, Direction.getNearest(dir.x, dir.y, dir.z), BlockPos.containing(at));
        }
        return hit;
    }

    // ---- Comfy's Combat (por reflexión, sin depender de él): el enemigo fijado, para mirar hacia él en vez de hacia la mira

    // El mazo alzado para lanzarlo (no cuenta como "usar un objeto": solo lo sabe Combat)
    private static boolean lookedMace;
    private static Method maceRaised;

    private static boolean maceRaised() {
        if (!lookedMace) {
            lookedMace = true;
            try {
                maceRaised = Class.forName("com.comfyghoster.comfyscombat.client.MaceThrowClient").getMethod("isRaised");
            } catch (ReflectiveOperationException | LinkageError e) {
                maceRaised = null;
            }
        }
        if (maceRaised == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(maceRaised.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            maceRaised = null;
            return false;
        }
    }

    private static boolean lookedLock;
    private static Method lockTarget;

    private static Vec3 lockTarget() {
        if (!lookedLock) {
            lookedLock = true;
            try {
                lockTarget = Class.forName("com.comfyghoster.comfyscombat.client.LockOn").getMethod("target");
            } catch (ReflectiveOperationException | LinkageError e) {
                lockTarget = null;
            }
        }
        if (lockTarget == null) {
            return null;
        }
        try {
            Object target = lockTarget.invoke(null);
            if (target instanceof LivingEntity living && living.isAlive()) {
                return living.getBoundingBox().getCenter();
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            lockTarget = null;
        }
        return null;
    }
}
