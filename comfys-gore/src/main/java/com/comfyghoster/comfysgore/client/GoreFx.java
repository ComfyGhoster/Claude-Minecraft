package com.comfyghoster.comfysgore.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfysgore.ComfysGore;
import com.comfyghoster.comfysgore.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

// El corazón de Comfy's Gore. Cada tick mira la vida de las criaturas cercanas (la vida de los seres vivos la manda el servidor a
// todos los jugadores, así que no hace falta red propia):
// - si alguien pierde vida: salpicadura en la dirección del golpe, más cuanto más daño
// - si muere: explosión de sangre (spray de gotitas, niebla roja y trozos), más grande cuanto más grande la criatura
// - si está muy herido: va dejando un rastro de gotas
// Las gotas son PROPIAS (no partículas de Minecraft): se mueven con gravedad, chocan con los bloques y al tocar el suelo o una pared
// dejan una mancha (Stains). Son muy ligeras: un cuadradito con textura de gota estirado según su velocidad
@EventBusSubscriber(modid = ComfysGore.MODID, value = Dist.CLIENT)
public final class GoreFx {
    private static final ResourceLocation CUBE_TEX = ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "textures/fx/blanco.png");
    private static final ResourceLocation MIST_TEX = ResourceLocation.fromNamespaceAndPath(ComfysGore.MODID, "textures/fx/niebla.png");
    // Ticks que tarda un cubito en encogerse hasta desaparecer
    private static final float SHRINK = 8.0f;
    // Hasta dónde se hace sangre (bloques desde la cámara)
    private static final double RANGE = 56.0;

    private enum Kind {
        DROP, MIST, CHUNK
    }

    // Una gota, una bocanada de niebla o un trocito
    private static final class Drop {
        Kind kind;
        double x;
        double y;
        double z;
        double px;
        double py;
        double pz;
        double vx;
        double vy;
        double vz;
        float size;
        float r;
        float g;
        float b;
        int age;
        int life;
        int light;
        // Tamaño de la mancha que deja al caer (0 = ninguna)
        float stain;
        // Trozos: giro y si ya están quietos en el suelo
        float spin;
        float rx;
        float ry;
        boolean resting;
        boolean bounced;
        boolean stained;
    }

    // Lo último que se vio de cada criatura
    private static final class Seen {
        float health = Float.NaN;
        int hurtTime;
        int pending = -1;
        boolean burst;
    }

    private static final List<Drop> DROPS = new ArrayList<>();
    private static final Map<LivingEntity, Seen> SEEN = new WeakHashMap<>();

    private GoreFx() {
    }

    public static int dropCount() {
        return DROPS.size();
    }

    private static double intensity() {
        return Config.INTENSITY.get();
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            DROPS.clear();
            SEEN.clear();
            Stains.clear();
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        ScreenBlood.tick(mc);
        tickDrops(level);
        Stains.tick(level);
        if (intensity() <= 0.0) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity living) || living.distanceToSqr(cam) > RANGE * RANGE) {
                continue;
            }
            BloodKind kind = BloodKind.of(living);
            if (kind.material() == BloodKind.Material.NONE) {
                continue;
            }
            watch(mc, level, living, kind);
        }
    }

    // Compara la vida con la del tick anterior para saber si le han dado, cuánto daño y si ha muerto
    private static void watch(Minecraft mc, ClientLevel level, LivingEntity living, BloodKind kind) {
        Seen seen = SEEN.computeIfAbsent(living, k -> new Seen());
        float health = living.getHealth();
        boolean newHurt = living.hurtTime > seen.hurtTime;
        if (newHurt) {
            // Llegó el aviso de golpe; la vida puede llegar en este tick o en el siguiente
            seen.pending = 2;
        }
        float lost = Float.isNaN(seen.health) ? 0.0f : seen.health - health;
        boolean self = living == mc.player;
        if (lost > 0.05f && !seen.burst) {
            seen.pending = -1;
            onHit(mc, level, living, kind, lost, self);
        } else if (seen.pending > 0 && --seen.pending == 0) {
            // Golpe sin perder vida a la vista (escudo, armadura...): una salpicadura pequeña
            seen.pending = -1;
            if (!living.isDeadOrDying()) {
                onHit(mc, level, living, kind, 1.0f, self);
            }
        }
        // Muere: explota una vez (los jugadores no se esconden, pero sangran igual)
        if (!seen.burst && living.isDeadOrDying()) {
            seen.burst = true;
            if (Config.DEATH_BURST.get() && !(self && mc.options.getCameraType() == CameraType.FIRST_PERSON)) {
                burst(mc, level, living, kind);
            }
        }
        // Muy herido: rastro de gotas
        if (Config.BLEEDING.get() && kind.bleeds() && !living.isDeadOrDying() && living.getMaxHealth() > 0.0f
                && health / living.getMaxHealth() < 0.4f && !(self && mc.options.getCameraType() == CameraType.FIRST_PERSON)) {
            float hurt = 1.0f - health / living.getMaxHealth() / 0.4f;
            if (level.random.nextFloat() < 0.18f + hurt * 0.35f) {
                RandomSource rnd = level.random;
                double w = living.getBbWidth() * 0.35;
                Drop d = drop(kind, living.getX() + (rnd.nextDouble() - 0.5) * w * 2, living.getY() + living.getBbHeight() * (0.3 + rnd.nextDouble() * 0.3),
                        living.getZ() + (rnd.nextDouble() - 0.5) * w * 2, (rnd.nextDouble() - 0.5) * 0.02, -0.02, (rnd.nextDouble() - 0.5) * 0.02,
                        0.035f + rnd.nextFloat() * 0.03f);
                if (d != null) {
                    d.stain = 0.18f + rnd.nextFloat() * 0.14f;
                }
            }
        }
        seen.health = health;
        seen.hurtTime = living.hurtTime;
    }

    // De dónde vino el golpe: del atacante (o del proyectil) si se sabe; si no, desde la cámara
    private static Vec3 hitDirection(Minecraft mc, LivingEntity living, Vec3 center) {
        DamageSource source = living.getLastDamageSource();
        Vec3 from = null;
        if (source != null) {
            Entity direct = source.getDirectEntity();
            if (direct != null && direct != living) {
                from = direct.getBoundingBox().getCenter();
                // Un proyectil vuela en su dirección: la sangre sale por detrás, hacia donde iba
                if (direct.getDeltaMovement().lengthSqr() > 0.04) {
                    from = center.subtract(direct.getDeltaMovement().normalize());
                }
            } else if (source.getSourcePosition() != null) {
                from = source.getSourcePosition();
            }
        }
        if (from == null) {
            from = mc.gameRenderer.getMainCamera().getPosition();
        }
        Vec3 dir = center.subtract(from);
        dir = new Vec3(dir.x, dir.y * 0.3, dir.z);
        if (dir.lengthSqr() < 1.0E-4) {
            float yaw = living.getRandom().nextFloat() * Mth.TWO_PI;
            dir = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
        }
        return dir.normalize();
    }

    // GOLPE: un spray denso de gotitas en la dirección del golpe, alguna gota gorda, y salpicadura hacia atrás (hacia el que pega)
    private static void onHit(Minecraft mc, ClientLevel level, LivingEntity living, BloodKind kind, float damage, boolean self) {
        if (!Config.HIT_BLOOD.get() || (self && mc.options.getCameraType() == CameraType.FIRST_PERSON)) {
            return;
        }
        RandomSource rnd = level.random;
        double k = intensity();
        Vec3 center = living.position().add(0.0, living.getBbHeight() * 0.62, 0.0);
        Vec3 dir = hitDirection(mc, living, center);
        // Sale de la cara del cuerpo que recibe el golpe
        Vec3 at = center.subtract(dir.scale(living.getBbWidth() * 0.35));
        float dmg = Mth.clamp(damage, 0.5f, 30.0f);
        int count = (int) Math.round((18 + dmg * 9) * k);
        count = Math.min(count, (int) (160 * k) + 10);
        boolean dust = kind.material() == BloodKind.Material.DUST;
        for (int i = 0; i < count; i++) {
            // Algo más de la mitad salta hacia atrás (hacia el que pega, por la herida) y el resto sale por el otro lado del cuerpo
            boolean back = rnd.nextFloat() < 0.55f;
            double spread = back ? 0.55 : 0.4;
            double speed = (back ? 0.08 : 0.14) + rnd.nextDouble() * (back ? 0.12 : 0.22) + dmg * 0.006;
            double sx = (back ? -dir.x : dir.x) + rnd.nextGaussian() * spread;
            double sy = rnd.nextGaussian() * spread * 0.7 + 0.25;
            double sz = (back ? -dir.z : dir.z) + rnd.nextGaussian() * spread;
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            float size = tinySize(rnd);
            Vec3 from = back ? at : center.add(dir.scale(living.getBbWidth() * 0.4));
            Drop d = drop(kind, from.x + rnd.nextGaussian() * 0.06, from.y + rnd.nextGaussian() * 0.08, from.z + rnd.nextGaussian() * 0.06,
                    sx / len * speed, sy / len * speed, sz / len * speed, size);
            if (d == null) {
                break;
            }
            if (dust) {
                d.kind = Kind.CHUNK;
                d.size = size * 0.9f;
                d.life = 30 + rnd.nextInt(30);
            } else if (rnd.nextFloat() < 0.22f) {
                d.stain = 0.16f + size * 3.0f;
            }
        }
        // Bocanada de niebla en golpes fuertes
        if (dmg >= 4.0f && !dust) {
            mist(kind, at.add(dir.scale(0.15)), 0.25f + dmg * 0.03f, dir.scale(0.04), 10 + rnd.nextInt(6), 0.45f);
        } else if (dust) {
            mist(kind, at, 0.3f, dir.scale(0.03), 12, 0.35f);
        }
        if (Config.SOUNDS.get() && dmg >= 3.0f && kind.bleeds()) {
            sound(level, center, SoundEvents.SLIME_SQUISH_SMALL, 0.25f + Math.min(0.35f, dmg * 0.03f), 0.55f + rnd.nextFloat() * 0.2f);
        }
        // Golpe muy cerca de la cámara: alguna gota salta a la pantalla
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (!self && kind.bleeds() && dmg >= 4.0f && cam.distanceToSqr(center) < 2.6 * 2.6) {
            ScreenBlood.splash(kind, 0.35f + dmg * 0.02f, 1);
        }
    }

    // MUERTE: estallido radial (spray de cientos de gotitas, chorros más gordos hacia arriba), niebla roja breve, trozos y un charco
    private static void burst(Minecraft mc, ClientLevel level, LivingEntity living, BloodKind kind) {
        RandomSource rnd = level.random;
        double k = intensity();
        if (k <= 0.0) {
            return;
        }
        float w = living.getBbWidth();
        float h = living.getBbHeight();
        // Lo "grande" de la criatura (una vaca ~1, un pollo ~0.35, una araña ~1.3, un golem ~2)
        double big = Mth.clamp(Math.sqrt(w * w * h), 0.3, 3.0);
        Vec3 center = living.position().add(0.0, h * 0.5, 0.0);
        boolean dust = kind.material() == BloodKind.Material.DUST;
        int sprays = (int) Math.round((180 + 260 * big) * k);
        for (int i = 0; i < sprays; i++) {
            double sx = rnd.nextGaussian();
            double sy = Math.abs(rnd.nextGaussian()) * 0.9 + 0.15;
            double sz = rnd.nextGaussian();
            double len = Math.sqrt(sx * sx + sy * sy + sz * sz);
            double speed = (0.08 + rnd.nextDouble() * rnd.nextDouble() * 0.5) * (0.85 + big * 0.15);
            Vec3 start = center.add(rnd.nextGaussian() * w * 0.25, rnd.nextGaussian() * h * 0.2, rnd.nextGaussian() * w * 0.25);
            float size = tinySize(rnd);
            Drop d = drop(kind, start.x, start.y, start.z, sx / len * speed, sy / len * speed, sz / len * speed, size);
            if (d == null) {
                break;
            }
            if (dust) {
                d.kind = Kind.CHUNK;
                d.life = 40 + rnd.nextInt(40);
            } else if (rnd.nextFloat() < 0.3f) {
                d.stain = 0.2f + size * 4.0f;
            }
        }
        // Chorros: gotas algo más gordas que suben y caen formando arcos
        if (!dust) {
            int jets = (int) Math.round((10 + 14 * big) * k);
            for (int i = 0; i < jets; i++) {
                float yaw = rnd.nextFloat() * Mth.TWO_PI;
                double out = 0.08 + rnd.nextDouble() * 0.18;
                Drop d = drop(kind, center.x, center.y + h * 0.15, center.z, Mth.cos(yaw) * out, 0.25 + rnd.nextDouble() * 0.2, Mth.sin(yaw) * out,
                        0.07f + rnd.nextFloat() * 0.05f);
                if (d == null) {
                    break;
                }
                d.stain = 0.35f + rnd.nextFloat() * 0.3f;
            }
        }
        // Niebla breve
        int puffs = (int) Math.round((3 + 3 * big) * Math.min(1.5, k));
        for (int i = 0; i < puffs; i++) {
            Vec3 at = center.add(rnd.nextGaussian() * w * 0.3, rnd.nextGaussian() * h * 0.25, rnd.nextGaussian() * w * 0.3);
            Vec3 v = new Vec3(rnd.nextGaussian() * 0.025, 0.01 + rnd.nextDouble() * 0.02, rnd.nextGaussian() * 0.025);
            mist(kind, at, (float) (0.5 + big * 0.45) * (0.7f + rnd.nextFloat() * 0.6f), v, 16 + rnd.nextInt(10), dust ? 0.5f : 0.6f);
        }
        // Trozos (carne o astillas) que rebotan y se quedan un rato en el suelo
        if (kind.material() != BloodKind.Material.GOO) {
            int chunks = (int) Math.round((4 + 6 * big) * k);
            for (int i = 0; i < chunks; i++) {
                double sx = rnd.nextGaussian();
                double sz = rnd.nextGaussian();
                double len = Math.max(0.3, Math.sqrt(sx * sx + sz * sz));
                double speed = 0.1 + rnd.nextDouble() * 0.2;
                Drop d = drop(kind, center.x, center.y, center.z, sx / len * speed, 0.2 + rnd.nextDouble() * 0.25, sz / len * speed,
                        (float) ((0.045 + rnd.nextFloat() * 0.06) * (0.8 + big * 0.25)));
                if (d == null) {
                    break;
                }
                d.kind = Kind.CHUNK;
                d.life = 90 + rnd.nextInt(80);
                d.stain = dust ? 0.0f : 0.3f;
                if (!dust) {
                    // La carne, más oscura y algo más rosada que la sangre
                    d.r = Math.min(1.0f, kind.r() * 0.9f + 0.12f);
                    d.g = kind.g() * 0.8f + 0.02f;
                    d.b = kind.b() * 0.8f + 0.02f;
                }
            }
        }
        // Charco debajo si estaba en el suelo
        if (!dust && Config.GROUND_STAINS.get()) {
            BlockPos below = BlockPos.containing(living.getX(), living.getY() - 0.2, living.getZ());
            float top = Stains.topOf(level, below);
            if (!Float.isNaN(top) && living.getY() - (below.getY() + top) < 0.6) {
                Stains.addGround(level, below, living.getX(), living.getZ(), (float) Mth.clamp(0.9 + big * 0.7, 0.8, 2.2), kind.r(), kind.g(), kind.b());
            }
        }
        if (Config.SOUNDS.get()) {
            float vol = (float) Math.min(1.0, 0.55 + big * 0.2);
            if (dust) {
                sound(level, center, SoundEvents.BONE_BLOCK_BREAK, vol, 0.8f + rnd.nextFloat() * 0.2f);
                sound(level, center, SoundEvents.GRAVEL_BREAK, vol * 0.6f, 0.7f);
            } else {
                sound(level, center, SoundEvents.SLIME_SQUISH, vol, 0.45f + rnd.nextFloat() * 0.15f);
                sound(level, center, SoundEvents.HONEY_BLOCK_BREAK, vol * 0.8f, 0.55f + rnd.nextFloat() * 0.1f);
                sound(level, center, SoundEvents.MUD_BREAK, vol * 0.7f, 0.6f);
            }
        }
        // Muere muy cerca de la cámara: la pantalla se mancha
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        if (kind.bleeds() && cam.distanceToSqr(center) < 3.0 * 3.0) {
            ScreenBlood.splash(kind, 0.55f, 2);
        }
    }

    // Tamaño de los cubitos: casi todos muy pequeños (medio píxel de bloque o menos), alguno mediano
    private static float tinySize(RandomSource rnd) {
        float t = rnd.nextFloat();
        return 0.024f + t * t * t * 0.05f + rnd.nextFloat() * 0.01f;
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch, false);
    }

    // Crea una gota (o null si ya hay demasiadas)
    private static Drop drop(BloodKind kind, double x, double y, double z, double vx, double vy, double vz, float size) {
        if (DROPS.size() >= Config.MAX_DROPS.get()) {
            return null;
        }
        Drop d = new Drop();
        d.kind = Kind.DROP;
        d.x = d.px = x;
        d.y = d.py = y;
        d.z = d.pz = z;
        d.vx = vx;
        d.vy = vy;
        d.vz = vz;
        d.size = size;
        // Un poco de variación de tono entre gotas
        // Dos tonos (como los píxeles de una textura): la mayoría del color base y algunos más oscuros
        float shade = (Math.random() < 0.35 ? 0.7f : 1.0f) + (float) (Math.random() - 0.5) * 0.08f;
        d.r = Math.min(1.0f, kind.r() * shade);
        d.g = Math.min(1.0f, kind.g() * shade);
        d.b = Math.min(1.0f, kind.b() * shade);
        d.life = 160;
        d.light = 0xF000F0;
        d.spin = (float) (Math.random() - 0.5) * 0.6f;
        d.rx = (float) Math.random() * 6.0f;
        d.ry = (float) Math.random() * 6.0f;
        DROPS.add(d);
        return d;
    }

    private static void mist(BloodKind kind, Vec3 at, float size, Vec3 v, int life, float alpha) {
        Drop d = drop(kind, at.x, at.y, at.z, v.x, v.y, v.z, size);
        if (d != null) {
            d.kind = Kind.MIST;
            d.life = life;
            // En la niebla, 'stain' guarda lo opaca que empieza
            d.stain = alpha;
        }
    }

    // Mueve todas las gotas: gravedad, rozamiento con el aire y choques con los bloques
    private static void tickDrops(ClientLevel level) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = DROPS.size() - 1; i >= 0; i--) {
            Drop d = DROPS.get(i);
            d.px = d.x;
            d.py = d.y;
            d.pz = d.z;
            d.age++;
            boolean dead = d.age > d.life;
            if (!dead) {
                dead = switch (d.kind) {
                    case MIST -> {
                        d.vx *= 0.88;
                        d.vy = d.vy * 0.88 - 0.0015;
                        d.vz *= 0.88;
                        d.x += d.vx;
                        d.y += d.vy;
                        d.z += d.vz;
                        yield false;
                    }
                    case DROP, CHUNK -> moveCube(level, d, at);
                };
            }
            if (!dead && (d.age & 3) == 1) {
                d.light = LevelRenderer.getLightColor(level, at.set(d.x, d.y, d.z));
            }
            if (dead) {
                // Se quita cambiándola por la última (más rápido que desplazar la lista)
                int last = DROPS.size() - 1;
                DROPS.set(i, DROPS.get(last));
                DROPS.remove(last);
            }
        }
    }

    // Mueve un cubito (gota o trozo). Devuelve true si se ha acabado (se cayó al agua o al vacío).
    // Al chocar con el suelo deja mancha, rebota un poco si venía rápido y se queda quieto un momento; luego se encoge y desaparece.
    // Al chocar con una pared la mancha y resbala hacia abajo
    private static boolean moveCube(ClientLevel level, Drop d, BlockPos.MutableBlockPos at) {
        if (d.resting) {
            return false;
        }
        d.vy -= d.kind == Kind.CHUNK ? 0.045 : 0.04;
        d.vx *= 0.97;
        d.vy *= 0.98;
        d.vz *= 0.97;
        d.rx += d.spin;
        d.ry += d.spin * 0.7f;
        double half = d.size * 0.5;
        double nx = d.x + d.vx;
        double ny = d.y + d.vy;
        double nz = d.z + d.vz;
        at.set(nx, ny - half, nz);
        if (!level.getFluidState(at).isEmpty()) {
            return true;
        }
        BlockState state = level.getBlockState(at);
        VoxelShape shape = state.isAir() ? null : state.getCollisionShape(level, at);
        if (shape != null && !shape.isEmpty() && inside(shape, nx - at.getX(), ny - half - at.getY(), nz - at.getZ())) {
            BlockPos pos = at.immutable();
            double top = pos.getY() + shape.max(Direction.Axis.Y);
            if (d.y - half >= top - 0.05 || (Mth.floor(d.x) == pos.getX() && Mth.floor(d.z) == pos.getZ())) {
                // Suelo
                d.x = nx;
                d.z = nz;
                d.y = top + half;
                if (!d.stained && d.stain > 0.0f) {
                    d.stained = true;
                    Stains.addGround(level, pos, nx, nz, d.stain, d.r, d.g, d.b);
                }
                if (d.vy < -0.18 && !d.bounced) {
                    // Primer golpe fuerte: rebote pequeño
                    d.bounced = true;
                    d.vy = -d.vy * 0.25;
                    d.vx *= 0.5;
                    d.vz *= 0.5;
                } else {
                    // Se queda tumbado en el suelo (sin girar) un ratito
                    d.resting = true;
                    d.vx = d.vy = d.vz = 0;
                    d.spin = 0;
                    d.rx = 0;
                    int rest = d.kind == Kind.CHUNK ? 60 + level.random.nextInt(60) : 8 + level.random.nextInt(22);
                    d.life = d.age + rest + (int) SHRINK;
                }
                return false;
            }
            // Pared: se mancha y la gota resbala hacia abajo
            Direction face;
            if (Mth.floor(d.x) != pos.getX()) {
                face = d.x < pos.getX() ? Direction.WEST : Direction.EAST;
            } else {
                face = d.z < pos.getZ() ? Direction.NORTH : Direction.SOUTH;
            }
            if (!d.stained && d.stain > 0.0f) {
                d.stained = true;
                double px = face == Direction.WEST ? pos.getX() : face == Direction.EAST ? pos.getX() + 1 : nx;
                double pz = face == Direction.NORTH ? pos.getZ() : face == Direction.SOUTH ? pos.getZ() + 1 : nz;
                Stains.addWall(level, pos, face, px, Mth.clamp(ny, pos.getY() + 0.1, pos.getY() + 0.9), pz, d.stain * 1.1f, d.r, d.g, d.b);
            }
            d.vx = 0;
            d.vz = 0;
            d.y = ny;
            return false;
        }
        d.x = nx;
        d.y = ny;
        d.z = nz;
        return d.y < level.getMinBuildHeight() - 8;
    }

    private static boolean inside(VoxelShape shape, double x, double y, double z) {
        for (AABB box : shape.toAabbs()) {
            if (box.minX <= x && x <= box.maxX && box.minY <= y && y <= box.maxY && box.minZ <= z && z <= box.maxZ) {
                return true;
            }
        }
        return false;
    }

    // ---------- Dibujo ----------

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Stains.render(level, poseStack, buffers, cam.x, cam.y, cam.z, partial);
        if (DROPS.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        PoseStack.Pose pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Vector3f left = event.getCamera().getLeftVector();
        Vector3f up = event.getCamera().getUpVector();

        // 1) Cubitos de sangre y trozos: todos en un solo lote
        RenderType cubeType = RenderType.entityTranslucent(CUBE_TEX);
        VertexConsumer buffer = buffers.getBuffer(cubeType);
        Quaternionf rot = new Quaternionf();
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();
        for (Drop d : DROPS) {
            if (d.kind != Kind.MIST) {
                drawCube(buffer, pose, matrix, d, cam, partial, rot, p, n);
            }
        }
        buffers.endBatch(cubeType);

        // 2) Niebla (la última: es semitransparente)
        RenderType mistType = RenderType.entityTranslucent(MIST_TEX);
        buffer = null;
        for (Drop d : DROPS) {
            if (d.kind == Kind.MIST) {
                if (buffer == null) {
                    buffer = buffers.getBuffer(mistType);
                }
                drawMist(buffer, pose, matrix, d, cam, partial, left, up);
            }
        }
        if (buffer != null) {
            buffers.endBatch(mistType);
        }
        poseStack.popPose();
    }

    private static float lerp(float t, double a, double b) {
        return (float) (a + (b - a) * t);
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Matrix4f matrix, float x, float y, float z, float u, float v,
            int r, int g, int b, int a, int light, Vector3f normal) {
        buffer.addVertex(matrix, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, normal.x, normal.y, normal.z);
    }

    // Bocanada de niebla (textura pixelada): crece, sube un poco y se desvanece
    private static void drawMist(VertexConsumer buffer, PoseStack.Pose pose, Matrix4f matrix, Drop d, Vec3 cam, float t, Vector3f left,
            Vector3f up) {
        float x = lerp(t, d.px, d.x) - (float) cam.x;
        float y = lerp(t, d.py, d.y) - (float) cam.y;
        float z = lerp(t, d.pz, d.z) - (float) cam.z;
        float life = (d.age + t) / d.life;
        float size = d.size * (0.6f + 0.9f * (1.0f - (1.0f - life) * (1.0f - life)));
        float alpha = d.stain * (life < 0.15f ? life / 0.15f : 1.0f - (life - 0.15f) / 0.85f);
        int a = Mth.clamp((int) (alpha * 255), 0, 255);
        int r = (int) (d.r * 255);
        int g = (int) (d.g * 255);
        int b = (int) (d.b * 255);
        float half = size * 0.5f;
        Vector3f nn = new Vector3f(0, 1, 0);
        vertex(buffer, pose, matrix, x + (left.x + up.x) * half, y + (left.y + up.y) * half, z + (left.z + up.z) * half, 0, 0, r, g, b, a,
                d.light, nn);
        vertex(buffer, pose, matrix, x + (left.x - up.x) * half, y + (left.y - up.y) * half, z + (left.z - up.z) * half, 0, 1, r, g, b, a,
                d.light, nn);
        vertex(buffer, pose, matrix, x + (-left.x - up.x) * half, y + (-left.y - up.y) * half, z + (-left.z - up.z) * half, 1, 1, r, g, b, a,
                d.light, nn);
        vertex(buffer, pose, matrix, x + (-left.x + up.x) * half, y + (-left.y + up.y) * half, z + (-left.z + up.z) * half, 1, 0, r, g, b, a,
                d.light, nn);
    }

    private static final float[][] CUBE = {
            // cara: normal, y 4 esquinas (-1/1)
            { 0, 1, 0, -1, 1, -1, -1, 1, 1, 1, 1, 1, 1, 1, -1 }, { 0, -1, 0, -1, -1, -1, 1, -1, -1, 1, -1, 1, -1, -1, 1 },
            { 0, 0, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1, -1 }, { 0, 0, 1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1 },
            { -1, 0, 0, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1 }, { 1, 0, 0, 1, -1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1 } };
    private static final float[][] CUBE_UV = { { 0, 0 }, { 0, 1 }, { 1, 1 }, { 1, 0 } };
    private static final Vector3f UP = new Vector3f(0, 1, 0);

    // Un cubito con caras sombreadas como los bloques de Minecraft (arriba claro, lados medios, abajo oscuro).
    // Solo se dibujan las caras que miran a la cámara (como mucho 3), así 3000 cubitos siguen siendo poca cosa
    private static void drawCube(VertexConsumer buffer, PoseStack.Pose pose, Matrix4f matrix, Drop d, Vec3 cam, float t, Quaternionf rot,
            Vector3f p, Vector3f n) {
        float x = lerp(t, d.px, d.x) - (float) cam.x;
        float y = lerp(t, d.py, d.y) - (float) cam.y;
        float z = lerp(t, d.pz, d.z) - (float) cam.z;
        if (x * x + y * y + z * z > 80 * 80) {
            return;
        }
        if (d.resting) {
            rot.identity().rotateY(d.ry);
        } else {
            float spinT = d.spin * t;
            rot.identity().rotateY(d.ry + spinT * 0.7f).rotateX(d.rx + spinT);
        }
        // Al final se encoge hasta desaparecer
        float left = d.life - d.age - t;
        float shrink = Mth.clamp(left / SHRINK, 0.0f, 1.0f);
        float h = d.size * 0.5f * shrink;
        if (h <= 0.001f) {
            return;
        }
        // Los trozos, algo aplastados; las gotas, cubos
        float flat = d.kind == Kind.CHUNK ? 0.55f : 1.0f;
        for (int f = 0; f < 6; f++) {
            float[] face = CUBE[f];
            n.set(face[0], face[1], face[2]);
            rot.transform(n);
            if (n.x * -x + n.y * -y + n.z * -z <= 0.0f) {
                continue;
            }
            float shade = n.y >= 0 ? 0.62f + 0.38f * n.y + 0.08f * Math.abs(n.z) : 0.62f + 0.17f * n.y;
            int r = (int) (Math.min(1.0f, d.r * shade) * 255);
            int g = (int) (Math.min(1.0f, d.g * shade) * 255);
            int b = (int) (Math.min(1.0f, d.b * shade) * 255);
            for (int c = 0; c < 4; c++) {
                p.set(face[3 + c * 3] * h, face[4 + c * 3] * h * flat, face[5 + c * 3] * h);
                rot.transform(p);
                // La normal "hacia arriba" para que la luz del juego sea igual en todas las caras (el sombreado ya va en el color)
                vertex(buffer, pose, matrix, x + p.x, y + p.y, z + p.z, CUBE_UV[c][0], CUBE_UV[c][1], r, g, b, 255, d.light, UP);
            }
        }
    }

    // Lo que explotó en sangre deja de dibujarse: desaparece en la nube (el juego lo quita al poco). Los jugadores no
    @SubscribeEvent
    static void onRenderLiving(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (entity instanceof Player || !Config.HIDE_CORPSE.get() || !Config.DEATH_BURST.get() || intensity() <= 0.0) {
            return;
        }
        Seen seen = SEEN.get(entity);
        if (seen != null && seen.burst) {
            event.setCanceled(true);
        }
    }
}
