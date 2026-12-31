package com.comfyghoster.comfyscamera.client;

import com.comfyghoster.comfyscamera.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

// MODO ADAPTATIVO: la cámara elige sola entre primera y tercera persona según el sitio.
//  - ESTRECHO (techo bajo encima, a 3 bloques o menos, sobre ti y casi todo alrededor, como en una casa o una cueva pequeña; o paredes
//    muy cerca por casi todos lados, como un túnel): pasa a PRIMERA PERSONA
//  - al salir a un sitio abierto: vuelve a TERCERA PERSONA (solo si fue el modo adaptativo quien la quitó)
//  - en una CUEVA grande (sin luz del cielo) la tercera persona se acerca un poco (como pulsar Re Pág), ver Framing
// Si tú cambias la cámara a mano (F5) mientras el modo te tenía en primera persona, se respeta tu elección: no te la vuelve a cambiar
// hasta que salgas a un sitio abierto
public final class AdaptiveCamera {
    // Ticks seguidos en un sitio estrecho antes de cambiar a primera persona, y abiertos antes de volver (así no parpadea en las puertas)
    private static final int ENTER_TICKS = 8;
    private static final int LEAVE_TICKS = 16;
    private static final int CEILING = 3;
    private static final int[][] AROUND = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 2, 2 }, { -2, 2 }, { 2, -2 }, { -2, -2 } };

    // true = la primera persona la puso el modo adaptativo
    static boolean auto;
    // true = tú cambiaste la cámara estando dentro: no tocar hasta salir
    private static boolean userOverride;
    private static int tightTicks;
    private static int openTicks;
    // El tipo de cámara del tick anterior (para saber si acabas de pulsar F5 en primera persona)
    private static CameraType lastType;
    // ¿En una cueva? (lo lee Framing para acercar la cámara)
    static boolean inCave;

    private AdaptiveCamera() {
    }

    static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        // (durante el vuelo del traspaso, o con otra cámara puesta, como una cinemática, no se toca nada)
        if (CameraHandoff.active() || ViewTransition.holdingFirst() || (player != null && mc.getCameraEntity() != player)) {
            // (volando hacia la primera persona, el tipo de Minecraft aún es el de detrás)
            lastType = ViewTransition.holdingFirst() || CameraHandoff.holdingFirst() ? CameraType.FIRST_PERSON : mc.options.getCameraType();
            return;
        }
        if (player == null || !Config.ADAPTIVE_CAMERA.get() || player.isSpectator() || player.isPassenger() || player.isFallFlying()) {
            inCave = false;
            lastType = mc.options.getCameraType();
            if (auto && player != null && !Config.ADAPTIVE_CAMERA.get()) {
                // (al apagar la opción estando dentro, devuelve la tercera persona)
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                CameraEvents.markType(CameraType.THIRD_PERSON_BACK);
                auto = false;
            }
            return;
        }
        Level level = player.level();
        BlockPos head = BlockPos.containing(player.getEyePosition());
        inCave = level.getBrightness(LightLayer.SKY, head) <= 2 && !level.canSeeSky(head);

        boolean tight = tight(level, player);
        tightTicks = tight ? tightTicks + 1 : 0;
        openTicks = tight ? 0 : openTicks + 1;
        CameraType type = mc.options.getCameraType();

        if (auto && type != CameraType.FIRST_PERSON) {
            // La cambiaste tú a mano: se respeta
            auto = false;
            userOverride = true;
        } else if (!auto && tight && lastType == CameraType.FIRST_PERSON && type == CameraType.THIRD_PERSON_BACK) {
            // Estabas en primera persona porque quisiste y has pulsado F5 en un sitio estrecho: también es cosa tuya
            userOverride = true;
        }
        lastType = type;
        if (userOverride) {
            if (openTicks >= LEAVE_TICKS) {
                userOverride = false;
            }
            return;
        }
        if (!auto && type == CameraType.THIRD_PERSON_BACK && tightTicks >= ENTER_TICKS) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            lastType = CameraType.FIRST_PERSON;
            auto = true;
        } else if (auto && openTicks >= LEAVE_TICKS) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CameraEvents.markType(CameraType.THIRD_PERSON_BACK);
            lastType = CameraType.THIRD_PERSON_BACK;
            auto = false;
        }
    }

    // ¿Sitio estrecho? Techo bajo sobre la cabeza y sobre casi todo alrededor, o paredes pegadas por casi todos lados
    private static boolean tight(Level level, LocalPlayer player) {
        BlockPos head = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        if (roofed(level, head)) {
            int covered = 0;
            for (int[] d : AROUND) {
                if (roofed(level, head.offset(d[0], 0, d[1]))) {
                    covered++;
                }
            }
            if (covered >= 6) {
                return true;
            }
        }
        // Paredes: 8 direcciones a la altura de los ojos; muy cerca en 5 o más (un pasillo, un túnel)
        Vec3 eye = player.getEyePosition();
        int walls = 0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4.0;
            Vec3 to = eye.add(Math.cos(a) * 1.4, 0.0, Math.sin(a) * 1.4);
            if (level.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                walls++;
            }
        }
        return walls >= 5;
    }

    // ¿Hay un bloque sólido a CEILING bloques o menos por encima de esta posición?
    private static boolean roofed(Level level, BlockPos pos) {
        for (int y = 1; y <= CEILING; y++) {
            BlockPos above = pos.above(y);
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    // Al cambiar de dimensión: se cuenta de nuevo, pero sin olvidar que la primera persona la puso este modo (si no, te quedarías en ella)
    static void onLevelUnload() {
        tightTicks = openTicks = 0;
        inCave = false;
    }

    // Al salir del mundo: si la primera persona la había puesto este modo, se devuelve la tercera
    static void onLogout(Minecraft mc) {
        if (auto && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CameraEvents.markType(CameraType.THIRD_PERSON_BACK);
        }
        auto = false;
        userOverride = false;
        lastType = null;
        onLevelUnload();
    }
}
