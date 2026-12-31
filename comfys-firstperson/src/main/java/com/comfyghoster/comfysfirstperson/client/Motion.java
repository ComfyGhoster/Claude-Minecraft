package com.comfyghoster.comfysfirstperson.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// Lo que hace "vivir" a las manos en reposo, calculado cada tick: el retraso al girar la cámara (inercia), la velocidad vertical (saltar y
// caer), el rebote al aterrizar y lo agachado que está
final class Motion {
    // Inercia: lo que giró la cámara (grados por tick), suavizado; las manos se quedan un poco atrás y vuelven
    float lagYaw;
    float lagYawO;
    float lagPitch;
    float lagPitchO;
    private float lastYaw;
    private float lastPitch;
    private boolean started;
    private int lastTick;
    // Velocidad vertical suavizada
    float vy;
    float vyO;
    // Rebote al aterrizar: fuerza y ticks desde el aterrizaje
    float landAmp;
    int landTicks = 100;
    private boolean wasOnGround = true;
    private float fallSpeed;
    // Agachado (0 a 1)
    float crouch;
    float crouchO;
    // Con un arco en la mano (0 a 1): en la principal y en la otra
    float bowMain;
    float bowMainO;
    float bowOff;
    float bowOffO;
    int ticks;

    void tick(AbstractClientPlayer player) {
        ticks++;
        lagYawO = lagYaw;
        lagPitchO = lagPitch;
        vyO = vy;
        crouchO = crouch;
        bowMainO = bowMain;
        bowOffO = bowOff;
        bowMain += ((player.getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem ? 1.0f : 0.0f) - bowMain) * 0.45f;
        bowOff += ((player.getOffhandItem().getItem() instanceof net.minecraft.world.item.BowItem ? 1.0f : 0.0f) - bowOff) * 0.45f;
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        // (tras un rato sin contar, en tercera persona o con un mapa: sin tirón al volver)
        if (player.tickCount - lastTick > 5 || player.tickCount < lastTick) {
            started = false;
            wasOnGround = player.onGround();
            fallSpeed = 0.0f;
        }
        lastTick = player.tickCount;
        if (!started) {
            started = true;
            lastYaw = yaw;
            lastPitch = pitch;
        }
        float dYaw = Mth.wrapDegrees(yaw - lastYaw);
        float dPitch = pitch - lastPitch;
        lastYaw = yaw;
        lastPitch = pitch;
        // (se acumula el giro y vuelve solo: un muelle amortiguado)
        lagYaw = Mth.clamp(lagYaw * 0.55f + dYaw * 0.45f, -40.0f, 40.0f);
        lagPitch = Mth.clamp(lagPitch * 0.55f + dPitch * 0.45f, -40.0f, 40.0f);
        float v = (float) player.getDeltaMovement().y;
        vy += (Mth.clamp(v, -1.2f, 0.8f) - vy) * 0.4f;
        boolean onGround = player.onGround();
        if (!onGround) {
            fallSpeed = Math.min(fallSpeed, v);
        }
        if (onGround && !wasOnGround) {
            float speed = -fallSpeed;
            if (speed > 0.2f) {
                landAmp = Math.min(1.0f, speed * 1.3f);
                landTicks = 0;
            }
            fallSpeed = 0.0f;
        }
        wasOnGround = onGround;
        if (landTicks < 100) {
            landTicks++;
        }
        crouch += ((player.isCrouching() ? 1.0f : 0.0f) - crouch) * 0.35f;
    }

    // El rebote del aterrizaje ahora mismo (baja y vuelve oscilando un poco)
    float land(float tickDelta) {
        float t = landTicks + tickDelta;
        if (t > 30.0f) {
            return 0.0f;
        }
        return landAmp * (float) Math.exp(-t * 0.28f) * Mth.cos(t * 0.75f);
    }
}
