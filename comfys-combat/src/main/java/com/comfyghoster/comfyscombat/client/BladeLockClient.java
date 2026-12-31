package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.comfyghoster.comfyscombat.BladeLockInputPayload;
import com.comfyghoster.comfyscombat.BladeLockPayload;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

// LAS HOJAS TRABADAS en tu pantalla (lo decide el servidor: BladeLock):
//  - a los dos combatientes (jugadores o mobs) se les pone la animación de hacer fuerza (BladeAnimations.lock) y, por encima, lo que va
//    ganando cada uno (adjust): el que gana avanza y se yergue, el que pierde se dobla hacia atrás. Chispas en el contacto
//  - si vas tú: no te mueves, miras al rival, tus clics de ataque (y A/D) cuentan como fuerza, y no se lanzan golpes
//  - EL FORCEJEO 1 CONTRA 1: la cámara se va de perfil (una cámara propia, una "entidad" invisible: así se ven los dos cuerpos también si
//    jugabas en primera persona), con franjas de cine finas, y una barra abajo: alternar A y D rápido empuja las hojas hacia el rival. Al
//    acabar vuelve tu cámara de antes
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class BladeLockClient {
    private static final class Lock {
        final int a;
        final int b;
        int state;
        float bar = 0.5f;
        float shown = 0.5f;
        int ticks;
        long lastUpdate;
        long eventStart = -1;

        Lock(int a, int b) {
            this.a = a;
            this.b = b;
        }
    }

    private static final Map<Integer, Lock> LOCKS = new HashMap<>();
    private static long clientTicks;
    // La cámara del forcejeo
    private static ArmorStand camera;
    private static CameraType typeBefore;
    private static Lock cameraLock;
    private static double cameraSide;
    private static long cameraStart;
    // El resultado (el aviso se queda un momento): 1 ganaste, 0 perdiste, 0,5 os separáis
    private static float result = -1.0f;
    private static long resultAt = Long.MIN_VALUE / 2;
    // La última tecla que pulsaste (para el aviso de cuál toca) y cuándo
    private static int lastKey = -1;
    private static long lastKeyAt;

    private BladeLockClient() {
    }

    public static boolean isLocked(int entityId) {
        for (Lock lock : LOCKS.values()) {
            if (lock.a == entityId || lock.b == entityId) {
                return true;
            }
        }
        return false;
    }

    public static boolean eventActive() {
        return camera != null;
    }

    private static Lock localLock() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        int id = mc.player.getId();
        for (Lock lock : LOCKS.values()) {
            if (lock.a == id || lock.b == id) {
                return lock;
            }
        }
        return null;
    }

    public static boolean localLocked() {
        return localLock() != null;
    }

    public static void onPayload(BladeLockPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (payload.state() == BladeLockPayload.END) {
            Lock lock = LOCKS.remove(payload.a());
            if (lock == null) {
                return;
            }
            end(mc, lock, payload.winner());
            return;
        }
        Lock lock = LOCKS.get(payload.a());
        boolean fresh = lock == null;
        if (fresh) {
            lock = new Lock(payload.a(), payload.b());
            LOCKS.put(payload.a(), lock);
        }
        lock.state = payload.state();
        lock.bar = payload.bar();
        lock.ticks = payload.ticks();
        lock.lastUpdate = clientTicks;
        if (fresh) {
            lock.shown = lock.bar;
            pose(mc, lock.a);
            pose(mc, lock.b);
            Entity ea = mc.level.getEntity(lock.a);
            Entity eb = mc.level.getEntity(lock.b);
            if (mc.player != null && (ea == mc.player || eb == mc.player)) {
                CameraShake.kick(3);
                HitImpactFrame.trigger(2);
            }
        }
        if (lock.state == BladeLockPayload.EVENT && lock.eventStart < 0) {
            lock.eventStart = clientTicks;
            Entity ea = mc.level.getEntity(lock.a);
            Entity eb = mc.level.getEntity(lock.b);
            if (mc.player != null && (ea == mc.player || eb == mc.player)) {
                CameraShake.kick(2);
                startCamera(mc, lock);
            }
        }
    }

    private static void pose(Minecraft mc, int id) {
        Entity entity = mc.level.getEntity(id);
        if (entity != null) {
            FencingClient.play(entity, BladeAnimations.lock(), 3, 0);
        }
    }

    private static void end(Minecraft mc, Lock lock, int winner) {
        if (cameraLock == lock) {
            stopCamera(mc);
        }
        Entity ea = mc.level.getEntity(lock.a);
        Entity eb = mc.level.getEntity(lock.b);
        for (Entity e : new Entity[] { ea, eb }) {
            if (e == null) {
                continue;
            }
            if (e.getId() == winner) {
                // El ganador rompe la guardia con un tajo
                if (e instanceof AbstractClientPlayer player) {
                    FistAnimator.playStrike(player, Strike.SLASH_R);
                } else if (e instanceof Mob mob && MobAnimator.available()) {
                    MobAnimator.play(mob, WeaponAnimations.of(Strike.SLASH_R, false, -1, 0), 1);
                }
            } else if (winner < 0) {
                if (e instanceof AbstractClientPlayer player) {
                    FistAnimator.playCustom(player, DuelClient.recoil(), 1);
                } else if (e instanceof Mob mob) {
                    MobAnimator.play(mob, DuelClient.recoil(), 1);
                }
            }
            // (el que pierde: le llega "abierto" (OPEN) y se tambalea, ver FencingClient)
        }
        if (mc.player != null && (ea == mc.player || eb == mc.player)) {
            CameraShake.kick(3);
            HitImpactFrame.trigger(3);
            result = winner < 0 ? 0.5f : winner == mc.player.getId() ? 1.0f : 0.0f;
            resultAt = System.currentTimeMillis();
        }
    }

    // ---- Lo que va ganando cada uno, encima de la animación (FistAnimator y MobAnimator lo piden por cada parte del cuerpo)
    // lean: de -1 (perdiendo del todo) a 1 (ganando del todo), desde el punto de vista de esa entidad
    static float leanOf(int entityId) {
        for (Lock lock : LOCKS.values()) {
            if (lock.a == entityId) {
                return Mth.clamp((lock.shown - 0.5f) * 2.0f, -1.0f, 1.0f);
            }
            if (lock.b == entityId) {
                return Mth.clamp((0.5f - lock.shown) * 2.0f, -1.0f, 1.0f);
            }
        }
        return Float.NaN;
    }

    // Grados que se dobla atrás el torso del que pierde del todo y que avanza el del que gana; lo que suben o bajan los brazos
    static final float BODY_LEAN_DEGREES = 20.0f;
    static final float ARM_LEAN_DEGREES = 16.0f;

    public static Optional<AdjustmentModifier.PartModifier> adjust(Entity entity, String part) {
        if (LOCKS.isEmpty()) {
            return Optional.empty();
        }
        float lean = leanOf(entity.getId());
        if (Float.isNaN(lean)) {
            return Optional.empty();
        }
        // (el temblor del esfuerzo, más fuerte en el forcejeo)
        float shake = (float) Math.sin((clientTicks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) * 2.3) * 0.02f;
        switch (part) {
            case "body" -> {
                // (en los ajustes, inclinarse hacia delante es pitch NEGATIVO; ver FistAnimator.adjust)
                float pitch = (float) Math.toRadians(-BODY_LEAN_DEGREES * lean) + shake;
                return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(pitch, 0.0f, 0.0f), new Vec3f(0.0f, 0.0f, 0.0f)));
            }
            case "rightArm", "leftArm" -> {
                float pitch = (float) Math.toRadians(-ARM_LEAN_DEGREES * lean) + shake * 1.5f;
                return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(pitch, 0.0f, 0.0f), new Vec3f(0.0f, 0.0f, 0.0f)));
            }
            default -> {
                return Optional.empty();
            }
        }
    }

    // ---- Cada tick
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            reset();
            return;
        }
        // (en pausa el servidor tampoco avisa: sin esto, a los dos segundos de pausa el forcejeo se soltaba)
        if (mc.isPaused()) {
            return;
        }
        clientTicks++;
        if (LOCKS.isEmpty()) {
            if (camera != null) {
                stopCamera(mc);
            }
            return;
        }
        LOCKS.values().removeIf(lock -> {
            // (si el servidor deja de avisar, se suelta solo)
            if (clientTicks - lock.lastUpdate > 40) {
                if (cameraLock == lock) {
                    stopCamera(mc);
                }
                return true;
            }
            lock.shown += (lock.bar - lock.shown) * 0.3f;
            Entity ea = mc.level.getEntity(lock.a);
            Entity eb = mc.level.getEntity(lock.b);
            for (Entity e : new Entity[] { ea, eb }) {
                // (que no se la quite otra animación mientras dura)
                if (e instanceof AbstractClientPlayer player && !FistAnimator.isAnimating(player)) {
                    FistAnimator.playCustom(player, BladeAnimations.lock(), 2);
                }
            }
            if (ea != null && eb != null) {
                Vec3 mid = ClashFx.weaponPoint(ea, 1.0f).add(ClashFx.weaponPoint(eb, 1.0f)).scale(0.5).add(0.0, 0.25, 0.0);
                if (clientTicks % 2 == 0) {
                    ClashFx.sparksAt(mid, lock.state == BladeLockPayload.EVENT ? 3 : 2, lock.state == BladeLockPayload.EVENT ? 1.3 : 1.0);
                }
                // Tú: mirando al rival
                LocalPlayer me = mc.player;
                if (me != null && (ea == me || eb == me)) {
                    Entity rival = ea == me ? eb : ea;
                    Vec3 to = rival.getEyePosition().subtract(me.getEyePosition());
                    float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
                    float pitch = (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())) + 6.0f;
                    me.setYRot(me.getYRot() + Mth.wrapDegrees(yaw - me.getYRot()) * 0.35f);
                    me.setXRot(me.getXRot() + (pitch - me.getXRot()) * 0.25f);
                    me.setYBodyRot(me.getYRot());
                    if (lock.state == BladeLockPayload.EVENT && clientTicks % 6 == 0) {
                        CameraShake.kick(0);
                    }
                }
            }
            return false;
        });
    }

    // ---- Lo que pulsas
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        Lock lock = localLock();
        if (lock == null) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isAttack() && lock.state == BladeLockPayload.LOCK) {
            press(BladeLockInputPayload.ATTACK);
        }
    }

    @SubscribeEvent
    static void onKey(InputEvent.Key event) {
        if (event.getAction() != GLFW.GLFW_PRESS || localLock() == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null) {
            return;
        }
        if (mc.options.keyLeft.matches(event.getKey(), event.getScanCode())) {
            press(BladeLockInputPayload.LEFT);
        } else if (mc.options.keyRight.matches(event.getKey(), event.getScanCode())) {
            press(BladeLockInputPayload.RIGHT);
        }
    }

    // (también para las pruebas: lo mismo que pulsar la tecla)
    public static void press(int key) {
        lastKey = key;
        lastKeyAt = System.currentTimeMillis();
        PacketDistributor.sendToServer(new BladeLockInputPayload(key));
        if (key != BladeLockInputPayload.ATTACK) {
            CameraShake.kick(0);
        }
    }

    // Trabado: sin moverse ni saltar (A y D solo empujan las hojas)
    @SubscribeEvent
    static void onMovement(MovementInputUpdateEvent event) {
        if (localLock() != null) {
            event.getInput().forwardImpulse = 0.0f;
            event.getInput().leftImpulse = 0.0f;
            event.getInput().jumping = false;
            event.getInput().up = false;
            event.getInput().down = false;
            event.getInput().left = false;
            event.getInput().right = false;
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
    }

    // (también al reaparecer o cambiar de dimensión: ClientReset)
    static void reset() {
        LOCKS.clear();
        if (camera != null) {
            stopCamera(Minecraft.getInstance());
        }
    }

    // Suelta los forcejeos de este jugador y devuelve su cámara (al reaparecer: ClientReset)
    static void release(int id) {
        LOCKS.values().removeIf(lock -> lock.a == id || lock.b == id);
        stopCamera(Minecraft.getInstance());
    }

    // ---- La cámara de perfil del forcejeo

    private static void startCamera(Minecraft mc, Lock lock) {
        if (!Config.BLADE_LOCK_SIDE_CAMERA.get() || mc.player == null || camera != null) {
            return;
        }
        Entity rival = rivalOf(mc, lock);
        if (rival == null) {
            return;
        }
        typeBefore = mc.options.getCameraType();
        camera = new ArmorStand(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        camera.setInvisible(true);
        camera.setNoGravity(true);
        cameraLock = lock;
        cameraStart = clientTicks;
        // El lado de la cámara: el que deja tu personaje a la IZQUIERDA de la pantalla y con menos bloques por medio
        Vec3 axis = horizontal(rival.position().subtract(mc.player.position()));
        Vec3 side = new Vec3(-axis.z, 0.0, axis.x);
        Vec3 mid = mc.player.position().add(rival.position()).scale(0.5).add(0.0, 1.1, 0.0);
        double free1 = freeDistance(mc, mid, side, 4.6);
        double free2 = freeDistance(mc, mid, side.scale(-1.0), 4.6);
        // Con la cámara en mid + side: mira hacia -side; su derecha es (side.z, 0, -side.x)... se elige el signo que deja al jugador a la
        // izquierda, salvo que ese lado esté tapado y el otro no
        Vec3 forward = side.scale(-1.0);
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        double playerOnRight = right.dot(mc.player.position().subtract(mid));
        cameraSide = playerOnRight > 0.0 ? -1.0 : 1.0;
        double preferred = cameraSide > 0.0 ? free1 : free2;
        double other = cameraSide > 0.0 ? free2 : free1;
        if (preferred < 2.4 && other > preferred + 0.8) {
            cameraSide = -cameraSide;
        }
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        mc.setCameraEntity(camera);
    }

    private static void stopCamera(Minecraft mc) {
        if (camera == null) {
            return;
        }
        camera = null;
        cameraLock = null;
        if (mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        if (typeBefore != null) {
            mc.options.setCameraType(typeBefore);
        }
        typeBefore = null;
    }

    private static Entity rivalOf(Minecraft mc, Lock lock) {
        int me = mc.player.getId();
        return mc.level.getEntity(lock.a == me ? lock.b : lock.a);
    }

    private static Vec3 horizontal(Vec3 v) {
        Vec3 flat = new Vec3(v.x, 0.0, v.z);
        return flat.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
    }

    // Cuánto se puede alejar la cámara desde "from" en "dir" sin meterse en un bloque
    private static double freeDistance(Minecraft mc, Vec3 from, Vec3 dir, double max) {
        Vec3 to = from.add(dir.scale(max));
        HitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, camera));
        return hit.getType() == HitResult.Type.MISS ? max : Math.max(0.5, hit.getLocation().distanceTo(from) - 0.3);
    }

    // La cámara de Minecraft en tercera persona se coloca 4 bloques DETRÁS de su entidad, mirando como ella: la entidad invisible se pone
    // 4 bloques por delante del sitio de la cámara, mirando a los dos combatientes (si hay un bloque por medio, Minecraft la acerca sola)
    private static final double ZOOM = 4.0;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (camera == null || mc.player == null || cameraLock == null || mc.level == null) {
            return;
        }
        Entity rival = rivalOf(mc, cameraLock);
        if (rival == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 me = mc.player.getPosition(partial);
        Vec3 them = rival.getPosition(partial);
        Vec3 axis = horizontal(them.subtract(me));
        Vec3 side = new Vec3(-axis.z, 0.0, axis.x).scale(cameraSide);
        Vec3 mid = me.add(them).scale(0.5).add(0.0, 1.05, 0.0);
        // Entra acercándose un poco (de 4,8 a 3,9 bloques) y se queda con un vaivén muy suave
        double age = clientTicks - cameraStart + partial;
        double in = 1.0 - Math.pow(1.0 - Mth.clamp(age / 14.0, 0.0, 1.0), 3.0);
        double distance = Mth.lerp(in, 4.8, 3.9) + Math.sin(age * 0.05) * 0.05;
        Vec3 eye = mid.add(side.scale(distance)).add(0.0, 0.35, 0.0);
        Vec3 look = mid.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)));
        Vec3 standEye = eye.add(look.scale(ZOOM));
        double y = standEye.y - camera.getEyeHeight();
        camera.setPos(standEye.x, y, standEye.z);
        camera.xo = camera.xOld = standEye.x;
        camera.yo = camera.yOld = y;
        camera.zo = camera.zOld = standEye.z;
        camera.setYRot(yaw);
        camera.yRotO = yaw;
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
        camera.setYBodyRot(yaw);
        camera.yBodyRotO = yaw;
        camera.setXRot(pitch);
        camera.xRotO = pitch;
    }

    // En el forcejeo, fuera la interfaz de Minecraft (barra de objetos, vida, mira...): solo la barra del forcejeo y las franjas
    @SubscribeEvent
    static void onGuiLayer(RenderGuiLayerEvent.Pre event) {
        if (camera != null && "minecraft".equals(event.getName().getNamespace())) {
            event.setCanceled(true);
        }
    }

    // Con la cámara de perfil, Minecraft te pondría tu propio nombre encima de la cabeza: fuera
    @SubscribeEvent
    static void onNameTag(net.neoforged.neoforge.client.event.RenderNameTagEvent event) {
        if (camera != null && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanRender(net.neoforged.neoforge.common.util.TriState.FALSE);
        }
    }

    // ---- Lo que se dibuja: las franjas, la barra del forcejeo y los avisos
    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        long nowMs = System.currentTimeMillis();
        Lock lock = localLock();
        float partial = delta.getGameTimeDeltaPartialTick(false);
        if (lock != null && lock.state == BladeLockPayload.EVENT) {
            double age = clientTicks - Math.max(0, lock.eventStart) + partial;
            float open = (float) Mth.clamp(age / 8.0, 0.0, 1.0);
            open = open * open * (3.0f - 2.0f * open);
            // Franjas de cine finas (7 % arriba y abajo)
            if (camera != null) {
                int bar = Math.round(h * 0.07f * open);
                g.fill(0, 0, w, bar, 0xFF000000);
                g.fill(0, h - bar, w, h, 0xFF000000);
            }
            renderStruggle(g, mc, lock, w, h, open, nowMs);
        } else if (lock != null) {
            // La traba normal: un aviso discreto bajo la mira
            float pulse = 0.65f + 0.35f * Mth.sin(nowMs / 90.0f);
            Component text = Component.translatable("comfyscombat.bladelock.lock");
            DuelName.draw(g, DuelName.BLADES, w / 2, h / 2 + 16, 1.0f);
            g.drawCenteredString(mc.font, text, w / 2, h / 2 + 32, FencingClient.argb(0.85f * pulse, 245, 226, 180));
            float v = mine(mc, lock);
            int bw = 46;
            int x0 = w / 2 - bw / 2;
            int y = h / 2 + 44;
            g.fill(x0, y, x0 + bw, y + 1, FencingClient.argb(0.25f, 255, 255, 255));
            int split = x0 + Math.round(bw * v);
            g.fill(x0, y, split, y + 1, FencingClient.argb(0.9f, 255, 214, 140));
            g.fill(split - 1, y - 1, split + 1, y + 2, FencingClient.argb(1.0f, 255, 250, 235));
        }
        // El resultado, un momento
        long since = nowMs - resultAt;
        if (lock == null && result >= 0.0f && since < 1800L) {
            float alpha = since < 1400L ? 1.0f : 1.0f - (since - 1400L) / 400.0f;
            String key = result >= 1.0f ? "comfyscombat.bladelock.won" : result <= 0.0f ? "comfyscombat.bladelock.lost" : "comfyscombat.bladelock.draw";
            int[] c = result >= 1.0f ? new int[] { 255, 226, 150 } : result <= 0.0f ? new int[] { 235, 110, 95 } : new int[] { 230, 230, 230 };
            g.pose().pushPose();
            g.pose().translate(w / 2.0f, h / 2.0f + 24.0f, 0.0f);
            float scale = 1.0f + 0.15f * (float) Math.max(0.0, 1.0 - since / 250.0);
            g.pose().scale(scale, scale, 1.0f);
            g.drawCenteredString(mc.font, Component.translatable(key), 0, 0, FencingClient.argb(alpha, c[0], c[1], c[2]));
            g.pose().popPose();
        }
    }

    // Cuánto vas ganando tú (0..1)
    private static float mine(Minecraft mc, Lock lock) {
        lock.shown += 0.0f;
        return mc.player.getId() == lock.a ? lock.shown : 1.0f - lock.shown;
    }

    // La barra del forcejeo: una línea fina dorada (lo tuyo) contra una rojiza (lo del rival), con el punto donde se cruzan las hojas que
    // brilla, y las teclas A y D a los lados (se ilumina la que toca)
    private static void renderStruggle(GuiGraphics g, Minecraft mc, Lock lock, int w, int h, float open, long nowMs) {
        float v = mine(mc, lock);
        int bw = Math.min(220, w / 2);
        int x0 = (w - bw) / 2;
        int y = h - Math.round(h * 0.07f) - 26;
        float a = open;
        // Línea de fondo y las dos mitades: la tuya (dorada, desde la izquierda) y la del rival (rojiza)
        int split = x0 + Math.round(bw * v);
        g.fill(x0 - 1, y - 1, x0 + bw + 1, y + 3, FencingClient.argb(0.18f * a, 0, 0, 0));
        g.fill(x0, y, split, y + 2, FencingClient.argb(0.95f * a, 255, 206, 120));
        g.fill(split, y, x0 + bw, y + 2, FencingClient.argb(0.8f * a, 200, 70, 60));
        // Brillo suave alrededor del cruce
        for (int i = 1; i <= 4; i++) {
            float glow = 0.22f * a * (1.0f - i / 5.0f);
            g.fill(split - i * 3, y - i, split + i * 3, y + 2 + i, FencingClient.argb(glow, 255, 240, 200));
        }
        // El cruce: un rombo pequeño (dos hojas cruzadas)
        int pulse = (int) Math.round(1.0 + Math.sin(nowMs / 60.0));
        for (int d = 0; d <= 3 + pulse; d++) {
            g.fill(split - (3 + pulse - d), y + 1 - d, split + (3 + pulse - d) + 1, y + 2 - d, FencingClient.argb(a, 255, 252, 240));
            g.fill(split - (3 + pulse - d), y + 1 + d, split + (3 + pulse - d) + 1, y + 2 + d, FencingClient.argb(a, 255, 252, 240));
        }
        // Las marcas de victoria en los extremos
        g.fill(x0 - 1, y - 4, x0, y + 6, FencingClient.argb(0.7f * a, 255, 206, 120));
        g.fill(x0 + bw, y - 4, x0 + bw + 1, y + 6, FencingClient.argb(0.7f * a, 200, 70, 60));
        // A y D: se ilumina la que toca ahora (la contraria a la última)
        int next = lastKey == BladeLockInputPayload.LEFT ? BladeLockInputPayload.RIGHT : BladeLockInputPayload.LEFT;
        boolean flash = nowMs - lastKeyAt < 120L;
        String left = mc.options.keyLeft.getTranslatedKeyMessage().getString();
        String right = mc.options.keyRight.getTranslatedKeyMessage().getString();
        int leftColor = next == BladeLockInputPayload.LEFT ? FencingClient.argb(a, 255, 236, 190) : FencingClient.argb(0.4f * a, 220, 220, 220);
        int rightColor = next == BladeLockInputPayload.RIGHT ? FencingClient.argb(a, 255, 236, 190) : FencingClient.argb(0.4f * a, 220, 220, 220);
        if (flash) {
            if (lastKey == BladeLockInputPayload.LEFT) {
                leftColor = FencingClient.argb(a, 255, 255, 255);
            } else if (lastKey == BladeLockInputPayload.RIGHT) {
                rightColor = FencingClient.argb(a, 255, 255, 255);
            }
        }
        g.drawCenteredString(mc.font, left, x0 - 14, y - 3, leftColor);
        g.drawCenteredString(mc.font, right, x0 + bw + 14, y - 3, rightColor);
        DuelName.draw(g, DuelName.STRUGGLE, w / 2, y - 32, a);
        float hint = 0.55f + 0.3f * Mth.sin(nowMs / 110.0f);
        g.drawCenteredString(mc.font, Component.translatable("comfyscombat.bladelock.event", left, right), w / 2, y - 16,
                FencingClient.argb(hint * a, 245, 230, 200));
    }
}
