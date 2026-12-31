package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

// Las partículas del teletransporte (solo cliente). Dos clases de partícula en una:
// - HOJA: una hojita pixelada (textures/particle/teleport_leaf_0..2.png, dibujadas para este mod en grises), teñida de verde (o
//   dorado, alguna), que gira sobre sí misma. Minecraft mete solo en su "atlas" de partículas todo lo que hay en textures/particle.
// - LUZ: una motita brillante (con la textura de destello del juego), que brilla también de noche.
// Y dos formas de moverse:
// - REMOLINO: da vueltas alrededor de un eje vertical mientras su radio y su altura cambian (se calcula su sitio en cada tick: así la
//   espiral es perfecta y no se desordena).
// - LIBRE: sale disparada con una velocidad y la frena el aire (para las explosiones de hojas al llegar).
// No hace falta registrarlas: se crean aquí y se añaden directamente al motor de partículas de Minecraft
final class TeleportParticle extends TextureSheetParticle {
    private final boolean leaf;
    // El remolino: eje (cx, cz), altura base cy, radio de r0 a r1, altura de h0 a h1, ángulo inicial y vueltas por tick (radianes)
    private boolean swirl;
    private double cx;
    private double cy;
    private double cz;
    private double r0;
    private double r1;
    private double h0;
    private double h1;
    private double angle0;
    private double turn;
    // El aleteo de la hoja (sube y baja un poco, a su ritmo)
    private final double flutterPhase;
    private final float spin;
    private final float baseSize;

    private TeleportParticle(ClientLevel level, double x, double y, double z, boolean leaf) {
        super(level, x, y, z);
        this.leaf = leaf;
        this.hasPhysics = false;
        this.gravity = 0.0f;
        this.friction = 0.92f;
        this.flutterPhase = random.nextDouble() * Math.PI * 2.0;
        this.spin = (random.nextFloat() - 0.5f) * 0.5f;
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
        if (leaf) {
            setSprite(particleSprite(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "teleport_leaf_" + random.nextInt(3))));
            baseSize = 0.055f + random.nextFloat() * 0.04f;
        } else {
            String name = random.nextFloat() < 0.35f ? "glow" : "glitter_4";
            setSprite(particleSprite(ResourceLocation.withDefaultNamespace(name)));
            baseSize = 0.035f + random.nextFloat() * 0.05f;
        }
        this.quadSize = baseSize;
    }

    // Una textura del atlas de partículas (las hojas del mod y los destellos del juego)
    private static TextureAtlasSprite particleSprite(ResourceLocation name) {
        var texture = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        if (texture instanceof TextureAtlas atlas) {
            return atlas.getSprite(name);
        }
        return Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(Blocks.GLOWSTONE.defaultBlockState());
    }

    // ---- Para crearlas

    // Una que da vueltas alrededor del eje que pasa por "center": de radio r0 a r1 y de altura h0 a h1 (sobre center), empezando en
    // "angle" y girando "turn" radianes por tick, durante "life" ticks
    static TeleportParticle swirl(ClientLevel level, boolean leaf, Vec3 center, double r0, double r1, double h0, double h1, double angle,
            double turn, int life) {
        double x = center.x + Math.cos(angle) * r0;
        double z = center.z + Math.sin(angle) * r0;
        TeleportParticle p = new TeleportParticle(level, x, center.y + h0, z, leaf);
        p.swirl = true;
        p.cx = center.x;
        p.cy = center.y;
        p.cz = center.z;
        p.r0 = r0;
        p.r1 = r1;
        p.h0 = h0;
        p.h1 = h1;
        p.angle0 = angle;
        p.turn = turn;
        p.lifetime = life;
        return p;
    }

    // Una suelta, con una velocidad (bloques por tick) que el aire va frenando. "fall" = lo que cae por tick (las hojas planean)
    static TeleportParticle free(ClientLevel level, boolean leaf, Vec3 pos, Vec3 velocity, float fall, int life) {
        TeleportParticle p = new TeleportParticle(level, pos.x, pos.y, pos.z, leaf);
        p.xd = velocity.x;
        p.yd = velocity.y;
        p.zd = velocity.z;
        p.gravity = fall;
        p.lifetime = life;
        // (las hojas sueltas chocan con el suelo y se quedan en él; las luces lo atraviesan)
        p.hasPhysics = leaf;
        return p;
    }

    // Color (0..1) y opacidad
    TeleportParticle tint(float r, float g, float b, float a) {
        setColor(r, g, b);
        setAlpha(a);
        return this;
    }

    // Más grande o más pequeña
    TeleportParticle size(float factor) {
        quadSize *= factor;
        return this;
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
        double s = (double) age / lifetime;
        if (swirl) {
            // el remolino: se calcula dónde toca estar ahora (con un suavizado para que arranque y frene sin tirones)
            double e = s * s * (3.0 - 2.0 * s);
            double radius = Mth.lerp(e, r0, r1);
            double angle = angle0 + turn * age;
            double flutter = leaf ? Math.sin(age * 0.35 + flutterPhase) * 0.12 : 0.0;
            setPos(cx + Math.cos(angle) * radius, cy + Mth.lerp(e, h0, h1) + flutter, cz + Math.sin(angle) * radius);
        } else {
            // suelta: el aire la frena y cae despacio; las hojas además se mecen de lado a lado
            xd *= friction;
            yd = yd * friction - gravity;
            zd *= friction;
            double sway = leaf ? Math.sin(age * 0.3 + flutterPhase) * 0.02 : 0.0;
            move(xd + sway, yd, zd - sway);
        }
        roll += spin * (leaf ? 1.0f : 0.3f);
        // aparece creciendo y se va encogiendo al final (las hojas no pueden ser transparentes del todo)
        float grow = (float) Mth.clamp(age / 4.0, 0.0, 1.0);
        float shrink = (float) Mth.clamp((1.0 - s) / 0.3, 0.0, 1.0);
        quadSize = baseSize * grow * shrink;
        if (!leaf) {
            // las luces titilan
            alpha = Mth.clamp(0.55f + 0.45f * (float) Math.sin(age * 0.8 + flutterPhase), 0.0f, 1.0f) * shrink;
        }
    }

    // Las hojas son "recortadas" (cada píxel se ve o no, sin transparencias: más baratas); las luces, translúcidas
    @Override
    public ParticleRenderType getRenderType() {
        return leaf ? ParticleRenderType.PARTICLE_SHEET_OPAQUE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    // Las luces brillan siempre (como si tuvieran luz propia); las hojas, con la luz del sitio
    @Override
    protected int getLightColor(float partialTick) {
        return leaf ? super.getLightColor(partialTick) : 0xF000F0;
    }
}
