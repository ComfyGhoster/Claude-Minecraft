package com.comfyghoster.comfystales.client;

import java.lang.ref.WeakReference;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// Una hojita que sigue al elfo mientras corre: cada una da vueltas a su alrededor a su propia distancia, altura, velocidad
// y sentido, subiendo y bajando, con un poco de temblor; como va "tirando" hacia su sitio, se queda un poco atrás y se
// arremolina detrás del jugador. Cuando deja de correr (o desaparece), cae revoloteando al suelo y se encoge.
//
// Usa un trocito de la textura de un bloque de hojas (como las partículas al romper un bloque), teñido con el color de
// las hojas del bioma, así que no hace falta ninguna textura nueva.
final class ElfLeafParticle extends TextureSheetParticle {
    // Cuánto "tira" hacia su sitio alrededor del jugador y cuánto frena cada tick (juntos hacen que le siga con retraso)
    private static final double STEER = 0.11;
    private static final double DAMPING = 0.8;
    // Temblor (como el viento)
    private static final double JITTER = 0.025;
    // Ticks que tarda en caer y desaparecer cuando el jugador deja de correr
    private static final int FALL_TICKS = 40;

    private final WeakReference<AbstractClientPlayer> owner;
    private final int[] counter;
    private final float uo;
    private final float vo;
    private final float radius;
    private final float angularSpeed;
    private final float height;
    private final float phase;
    private final float rollSpeed;
    private final float baseSize;
    private float angle;
    private boolean falling;

    ElfLeafParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
            AbstractClientPlayer owner, TextureAtlasSprite sprite, int color, int[] counter) {
        super(level, x, y, z);
        this.owner = new WeakReference<>(owner);
        this.counter = counter;
        counter[0]++;
        setSprite(sprite);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        // Un poco de variación de tono en cada hoja
        float shade = 0.82f + random.nextFloat() * 0.25f;
        setColor(Math.min(1.0f, ((color >> 16) & 255) / 255.0f * shade), Math.min(1.0f, ((color >> 8) & 255) / 255.0f * shade),
                Math.min(1.0f, (color & 255) / 255.0f * shade));
        this.gravity = 0.0f;
        this.hasPhysics = false;
        this.lifetime = 70 + random.nextInt(50);
        this.baseSize = 0.06f + random.nextFloat() * 0.05f;
        this.quadSize = baseSize;
        this.uo = random.nextFloat() * 3.0f;
        this.vo = random.nextFloat() * 3.0f;
        this.radius = 0.55f + random.nextFloat() * 0.8f;
        this.angle = random.nextFloat() * Mth.TWO_PI;
        this.angularSpeed = (0.07f + random.nextFloat() * 0.12f) * (random.nextBoolean() ? 1.0f : -1.0f);
        this.height = 0.15f + random.nextFloat() * 1.5f;
        this.phase = random.nextFloat() * 10.0f;
        this.rollSpeed = (random.nextFloat() - 0.5f) * 0.5f;
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        oRoll = roll;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        AbstractClientPlayer player = owner.get();
        boolean follow = !falling && player != null && !player.isRemoved() && player.level() == level
                && DeerStepAnimator.isRunning(player);
        if (follow) {
            angle += angularSpeed;
            Vec3 motion = player.getDeltaMovement();
            // Su sitio: en su órbita alrededor del jugador, un poco por delante de donde va (si no, se quedaría muy atrás)
            double targetX = player.getX() + Mth.cos(angle) * radius + motion.x * 2.0;
            double targetZ = player.getZ() + Mth.sin(angle) * radius + motion.z * 2.0;
            double targetY = player.getY() + height + Mth.sin((age + phase) * 0.18f) * 0.3;
            xd = (xd + (targetX - x) * STEER) * DAMPING + (random.nextFloat() - 0.5f) * JITTER;
            yd = (yd + (targetY - y) * STEER) * DAMPING + (random.nextFloat() - 0.5f) * JITTER;
            zd = (zd + (targetZ - z) * STEER) * DAMPING + (random.nextFloat() - 0.5f) * JITTER;
        } else {
            if (!falling) {
                // Se acabó: cae revoloteando y desaparece en poco tiempo
                falling = true;
                hasPhysics = true;
                age = Math.max(age, lifetime - FALL_TICKS);
            }
            xd = xd * 0.9 + Mth.sin(age * 0.25f + phase) * 0.008;
            yd = yd * 0.9 - 0.006;
            zd = zd * 0.9 + Mth.cos(age * 0.25f + phase) * 0.008;
        }
        move(xd, yd, zd);
        roll += rollSpeed;
        // Se encoge al final de su vida
        quadSize = baseSize * Math.min(1.0f, (lifetime - age) / 10.0f);
    }

    @Override
    public void remove() {
        if (!removed) {
            counter[0]--;
        }
        super.remove();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }

    // Un trocito (1/4) de la textura del bloque, como las partículas al romper bloques
    @Override
    protected float getU0() {
        return sprite.getU((uo + 1.0f) / 4.0f);
    }

    @Override
    protected float getU1() {
        return sprite.getU(uo / 4.0f);
    }

    @Override
    protected float getV0() {
        return sprite.getV(vo / 4.0f);
    }

    @Override
    protected float getV1() {
        return sprite.getV((vo + 1.0f) / 4.0f);
    }
}
