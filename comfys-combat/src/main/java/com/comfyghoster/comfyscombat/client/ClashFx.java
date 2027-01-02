package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.comfyghoster.comfyscombat.ClashFxPayload;
import com.comfyghoster.comfyscombat.ComfysCombat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Los efectos en pantalla de los PARRY, BLOQUEOS, GUARDIAS ROTAS y CHOQUES de armas (CombatFx los avisa desde el servidor), en HD:
// - parry perfecto: rayos de luz blanca en X que se abren y se apagan, un destello en estrella, un aro dorado que se abre, chispas
//   doradas que salen disparadas (con su estela) y una onda de polvo por el suelo
// - parry bueno: lo mismo en pequeño y PLATEADO (aro y chispas de plata fría, rayos más cortos, menos polvo): se distingue a la primera
// - choque de armas: igual de fuerte pero blanco (rayos en cruz y en X), más chispas y la onda de polvo
// - bloqueo: un destello pequeño y unas chispas (metálicas con arma; con los puños, un poco de polvo)
// - guardia rota: un destello rojo, esquirlas que caen y polvo
// Además: el que te ataca sale rebotado al pararle (Comfy's Scary Monsters: su reacción a los golpes) y la cámara se sacude si va contigo
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class ClashFx {
    private static final ResourceLocation LINE = FxRenderTypes.texture("hilo");
    private static final ResourceLocation FLASH = FxRenderTypes.texture("impacto");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation MIST = FxRenderTypes.texture("niebla");
    private static final ResourceLocation SPARK = FxRenderTypes.texture("chispa");
    private static final int[] WHITE = { 255, 255, 255 };
    private static final int[] GOLD = { 255, 200, 90 };
    private static final int[] PINK = { 255, 210, 235 };
    private static final int[] RED = { 255, 70, 60 };
    private static final int[] DUST = { 190, 185, 178 };
    private static final int[] SHARD = { 220, 222, 230 };
    // El parry BUENO: plata fría (el perfecto es dorado y rosado)
    private static final int[] SILVER = { 200, 222, 255 };

    // Un efecto: dónde, cuándo y de qué tipo (con su giro al azar). "ground" = la altura del suelo bajo el choque (para la onda de polvo)
    private record Burst(int kind, boolean sword, Vec3 at, double ground, double start, float roll) {
    }

    // Una chispa (o esquirla): sale de "from" con su velocidad; se frena con el aire y cae
    private record Spark(Vec3 from, Vec3 velocity, double start, double life, float width, int[] color, boolean streak) {
    }

    private static final List<Burst> BURSTS = new ArrayList<>();
    private static final List<Spark> SPARKS = new ArrayList<>();
    // Los avisos del parry perfecto: un destello PIXELADO junto al arma de "entityId" (o en la flecha) con un "clink". Sale en "at": lo justo
    // antes del golpe para que, si levantas la guardia al verlo, el parry sea el PERFECTO (antes crecía durante toda la ventana, sin sonido)
    private static final class Cue {
        final int entityId;
        final double at;
        boolean sounded;

        Cue(int entityId, double at) {
            this.entityId = entityId;
            this.at = at;
        }
    }

    private static final List<Cue> CUES = new ArrayList<>();
    private static final double CUE_FRAME_TICKS = 1.3;
    private static final ResourceLocation[] CLINK = { FxRenderTypes.texture("clink_0"), FxRenderTypes.texture("clink_1"),
            FxRenderTypes.texture("clink_2"), FxRenderTypes.texture("clink_3"), FxRenderTypes.texture("clink_4") };
    private static final net.minecraft.sounds.SoundEvent CLINK_SOUND = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(com.comfyghoster.comfyscombat.ComfysCombat.MODID, "parry_cue"));
    // Para las pruebas: cuántos destellos han salido
    public static int cuesShown;

    // (al salir del mundo o cambiar de dimensión: ClientReset)
    static void clear() {
        BURSTS.clear();
        SPARKS.clear();
        CUES.clear();
    }

    // El aviso del parry (FencingClient)
    static void cue(int entityId, int ticks) {
        if (DuelHold.active()) {
            return;
        }
        CUES.removeIf(c -> c.entityId == entityId);
        CUES.add(new Cue(entityId, FxClock.now() + Math.max(0, ticks - com.comfyghoster.comfyscombat.Parry.cueLead())));
    }

    // El "clink" sale del que te ataca: también dice por dónde viene
    private static void clink(Minecraft mc, Vec3 at) {
        cuesShown++;
        if (com.comfyghoster.comfyscombat.Config.PARRY_CUE_SOUND.get()) {
            mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(CLINK_SOUND, net.minecraft.sounds.SoundSource.HOSTILE,
                    1.0f, 0.97f + 0.06f * ThreadLocalRandom.current().nextFloat(), net.minecraft.util.RandomSource.create(), at.x, at.y, at.z));
        }
    }

    // Chispas sueltas en un punto (las hojas trabadas, FencingClient / BladeLockClient): pocas y cortas, que saltan del contacto
    static void sparksAt(Vec3 at, int count, double power) {
        double now = FxClock.now();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            Vec3 dir = new Vec3(random.nextDouble() - 0.5, random.nextDouble() * 0.8, random.nextDouble() - 0.5).normalize();
            SPARKS.add(new Spark(at, dir.scale((0.12 + 0.2 * random.nextDouble()) * power), now, 4.0 + 5.0 * random.nextDouble(),
                    0.02f + 0.02f * random.nextFloat(), random.nextFloat() < 0.5f ? GOLD : WHITE, true));
        }
    }

    // Dónde lleva el arma un combatiente (la mano de su brazo principal, algo por delante); en un proyectil, él mismo
    static Vec3 weaponPoint(Entity entity, float partial) {
        Vec3 pos = entity.getPosition(partial);
        if (!(entity instanceof net.minecraft.world.entity.LivingEntity living)) {
            return pos;
        }
        double yaw = Math.toRadians(Mth.lerp(partial, living.yBodyRotO, living.yBodyRot));
        double side = living.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1.0 : -1.0;
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        // (la derecha de quien mira hacia (fx, fz))
        double rx = -fz * side;
        double rz = fx * side;
        return pos.add(fx * 0.55 + rx * 0.35, living.getBbHeight() * 0.62, fz * 0.55 + rz * 0.35);
    }

    private ClashFx() {
    }

    // Delante de tu cámara, un poco abajo y hacia el lado de la mano de la espada (donde se ve tu hoja en primera persona); se queda algo
    // inclinado hacia de donde vino el golpe
    static Vec3 firstPersonPoint(Minecraft mc, Vec3 serverPoint) {
        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        right = right.lengthSqr() > 1.0E-4 ? right.normalize() : new Vec3(1.0, 0.0, 0.0);
        double side = mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1.0 : -1.0;
        Vec3 view = eye.add(look.scale(1.3)).add(right.scale(0.2 * side)).add(0.0, -0.22, 0.0);
        Vec3 toHit = serverPoint.subtract(eye);
        if (toHit.lengthSqr() > 1.0E-4) {
            view = view.add(toHit.normalize().scale(0.12));
        }
        return view;
    }

    // El aviso del servidor
    public static void onPayload(ClashFxPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        double now = FxClock.now();
        Vec3 at = new Vec3(payload.x(), payload.y(), payload.z());
        Entity attacker = payload.attackerId() >= 0 ? mc.level.getEntity(payload.attackerId()) : null;
        Entity defender = payload.defenderId() >= 0 ? mc.level.getEntity(payload.defenderId()) : null;
        // En PRIMERA PERSONA, si eres tú quien para: el choque se pasa delante de tu cámara, donde se ve tu hoja (el punto del servidor,
        // a la altura del pecho, queda por debajo de lo que se ve en pantalla)
        if (defender == mc.player && mc.player != null && mc.options.getCameraType().isFirstPerson() && payload.kind() != ClashFxPayload.CLASH) {
            at = firstPersonPoint(mc, at);
        }
        double ground = defender != null ? defender.getY() : attacker != null ? attacker.getY() : at.y - 1.2;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        BURSTS.add(new Burst(payload.kind(), payload.sword(), at, ground, now, random.nextFloat() * 0.6f - 0.3f));
        // Las chispas: salen hacia el lado del que atacó (rebote) y hacia arriba, en abanico
        Vec3 away = attacker != null ? new Vec3(attacker.getX() - at.x, 0.0, attacker.getZ() - at.z) : Vec3.ZERO;
        away = away.lengthSqr() > 1.0E-4 ? away.normalize() : Vec3.ZERO;
        int count;
        int[] color;
        switch (payload.kind()) {
            case ClashFxPayload.PARRY -> {
                count = 20;
                color = GOLD;
            }
            case ClashFxPayload.GOOD_PARRY -> {
                count = 11;
                color = SILVER;
            }
            case ClashFxPayload.CLASH -> {
                count = 30;
                color = WHITE;
            }
            case ClashFxPayload.GUARD_BREAK -> {
                count = 0;
                color = SHARD;
            }
            default -> {
                count = payload.sword() ? 9 : 0;
                color = GOLD;
            }
        }
        for (int i = 0; i < count; i++) {
            Vec3 dir = new Vec3(random.nextDouble() - 0.5, random.nextDouble() * 0.9 - 0.2, random.nextDouble() - 0.5).normalize();
            dir = dir.add(away.scale(0.8)).normalize();
            double speed = payload.kind() == ClashFxPayload.BLOCK ? 0.18 + 0.18 * random.nextDouble()
                    : payload.kind() == ClashFxPayload.GOOD_PARRY ? 0.2 + 0.24 * random.nextDouble() : 0.25 + 0.35 * random.nextDouble();
            int[] c = payload.kind() == ClashFxPayload.CLASH && random.nextFloat() < 0.4f ? GOLD
                    : payload.kind() == ClashFxPayload.GOOD_PARRY && random.nextFloat() < 0.35f ? WHITE : color;
            SPARKS.add(new Spark(at, dir.scale(speed), now, 7.0 + 8.0 * random.nextDouble(), 0.03f + 0.025f * random.nextFloat(), c, true));
        }
        // Esquirlas de la guardia rota: trocitos que saltan y caen
        if (payload.kind() == ClashFxPayload.GUARD_BREAK) {
            for (int i = 0; i < 12; i++) {
                Vec3 dir = new Vec3(random.nextDouble() - 0.5, 0.3 + random.nextDouble() * 0.6, random.nextDouble() - 0.5).normalize();
                SPARKS.add(new Spark(at, dir.scale(0.15 + 0.15 * random.nextDouble()), now, 14.0 + 8.0 * random.nextDouble(),
                        0.05f + 0.04f * random.nextFloat(), SHARD, false));
            }
        }
        // El que atacó sale rebotado (parry) y en un choque, los dos
        if (attacker != null && defender != null && payload.kind() != ClashFxPayload.BLOCK) {
            float power = payload.kind() == ClashFxPayload.PARRY ? 2.0f : payload.kind() == ClashFxPayload.GOOD_PARRY ? 1.1f : 1.4f;
            ScaryMonstersCompat.recoil(attacker.getId(), defender.getX(), defender.getZ(), power);
            if (payload.kind() == ClashFxPayload.CLASH) {
                ScaryMonstersCompat.recoil(defender.getId(), attacker.getX(), attacker.getZ(), power);
            }
        }
        // Parado con el TRIDENTE, también a quien ataca sin arma: el asta a dos manos (si la esgrima ya lo animó, no se repite)
        if (defender instanceof net.minecraft.client.player.AbstractClientPlayer holder && com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(holder.getMainHandItem())
                && !FistAnimator.isMidStrike(holder) && (payload.kind() == ClashFxPayload.BLOCK || payload.kind() == ClashFxPayload.PARRY
                        || payload.kind() == ClashFxPayload.GOOD_PARRY)) {
            boolean block = payload.kind() == ClashFxPayload.BLOCK;
            FistAnimator.playClash(holder, block ? BladeAnimations.block() : BladeAnimations.deflect(), block ? 1 : 0, 0);
        }
        // Parado con los puños: los antebrazos se cierran y aguantan el golpe (con espada, el gesto de la hoja lo manda la esgrima)
        if (payload.kind() == ClashFxPayload.BLOCK && !payload.sword()
                && defender instanceof net.minecraft.client.player.AbstractClientPlayer boxer && !FistAnimator.isMidStrike(boxer)) {
            FistAnimator.playClash(boxer, BladeAnimations.block(), 1, BladeAnimations.BLOCK_LENGTH);
        }
        // La cámara, si va contigo
        if (mc.player != null && (attacker == mc.player || defender == mc.player)) {
            CameraShake.kick(switch (payload.kind()) {
                case ClashFxPayload.PARRY, ClashFxPayload.CLASH -> 3;
                case ClashFxPayload.GUARD_BREAK, ClashFxPayload.GOOD_PARRY -> 2;
                default -> 1;
            });
        }
    }

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (BURSTS.isEmpty() && SPARKS.isEmpty() && CUES.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            BURSTS.clear();
            SPARKS.clear();
            CUES.clear();
            return;
        }
        double now = FxClock.now();
        BURSTS.removeIf(b -> now - b.start() > 20.0 || now - b.start() < -40.0);
        SPARKS.removeIf(s -> now - s.start() > s.life() || now - s.start() < -40.0);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        Matrix4f matrix = poseStack.last().pose();
        Vector3f left = event.getCamera().getLeftVector();
        Vector3f up = event.getCamera().getUpVector();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // 1) Polvo: la onda por el suelo (parry, choque, guardia rota y bloqueos a puño)
        VertexConsumer mist = buffers.getBuffer(FxRenderTypes.soft(MIST));
        for (Burst b : BURSTS) {
            double age = now - b.start();
            boolean big = b.kind() != ClashFxPayload.BLOCK;
            if (!big && b.sword()) {
                continue;
            }
            // (el parry bueno levanta una onda de polvo más pequeña y más suave)
            boolean good = b.kind() == ClashFxPayload.GOOD_PARRY;
            double life = good ? 12.0 : big ? 16.0 : 10.0;
            double t = age / life;
            if (t <= 0.0 || t >= 1.0) {
                continue;
            }
            int puffs = good ? 8 : big ? 14 : 5;
            double radius = good ? 0.4 + 1.2 * easeOut(t) : big ? 0.5 + 2.3 * easeOut(t) : 0.2 + 0.6 * easeOut(t);
            for (int i = 0; i < puffs; i++) {
                double a = b.roll() * 7.0 + i * Mth.TWO_PI / puffs;
                double x = b.at().x + Math.cos(a) * radius - camera.x;
                double y = (big ? b.ground() + 0.25 + 0.2 * t : b.at().y) - camera.y;
                double z = b.at().z + Math.sin(a) * radius - camera.z;
                float alpha = (float) ((good ? 0.32 : big ? 0.5 : 0.35) * Math.pow(1.0 - t, 1.4) * Math.min(1.0, t * 6.0));
                billboard(mist, matrix, x, y, z, left, up, (float) ((big ? 0.55 : 0.3) + 0.5 * t), a * 3.0, DUST, alpha);
            }
        }
        buffers.endBatch(FxRenderTypes.soft(MIST));

        // 2) Aros: dorado (parry) o blanco (choque), de cara a la cámara, que se abren
        VertexConsumer rings = buffers.getBuffer(FxRenderTypes.glow(RING));
        for (Burst b : BURSTS) {
            boolean good = b.kind() == ClashFxPayload.GOOD_PARRY;
            if (b.kind() != ClashFxPayload.PARRY && b.kind() != ClashFxPayload.CLASH && !good) {
                continue;
            }
            double t = (now - b.start()) / (good ? 7.0 : 9.0);
            if (t <= 0.0 || t >= 1.0) {
                continue;
            }
            float alpha = (float) ((good ? 0.7 : 0.85) * Math.pow(1.0 - t, 1.5));
            billboard(rings, matrix, b.at().x - camera.x, b.at().y - camera.y, b.at().z - camera.z, left, up,
                    (float) (good ? 0.15 + 0.75 * easeOut(t) : 0.2 + 1.3 * easeOut(t)), b.roll(),
                    b.kind() == ClashFxPayload.PARRY ? GOLD : good ? SILVER : WHITE, alpha);
        }
        buffers.endBatch(FxRenderTypes.glow(RING));

        // 3) Rayos de luz: dos en X (parry) o cuatro (choque); en un bloqueo, uno pequeño
        VertexConsumer rays = buffers.getBuffer(FxRenderTypes.glow(LINE));
        for (Burst b : BURSTS) {
            if (b.kind() == ClashFxPayload.GUARD_BREAK) {
                continue;
            }
            boolean good = b.kind() == ClashFxPayload.GOOD_PARRY;
            double life = b.kind() == ClashFxPayload.BLOCK ? 5.0 : good ? 6.0 : 8.0;
            double t = (now - b.start()) / life;
            if (t <= 0.0 || t >= 1.0) {
                continue;
            }
            int count = b.kind() == ClashFxPayload.CLASH ? 4 : b.kind() == ClashFxPayload.PARRY || good ? 2 : (b.sword() ? 1 : 0);
            float length = (float) ((b.kind() == ClashFxPayload.BLOCK ? 0.5 : good ? 0.85 : 1.4) * (0.4 + 0.6 * easeOut(Math.min(1.0, t * 3.0))));
            float width = (float) ((b.kind() == ClashFxPayload.BLOCK ? 0.06 : good ? 0.085 : 0.13) * (1.0 - t));
            float alpha = (float) Math.pow(1.0 - t, 1.2);
            for (int i = 0; i < count; i++) {
                double angle = b.roll() + Math.PI / 4.0 + i * Math.PI / (count <= 2 ? 2.0 : 4.0);
                ray(rays, matrix, b.at().subtract(camera), left, up, angle, length, width, i % 2 == 0 ? WHITE : good ? SILVER : PINK, alpha);
            }
        }
        buffers.endBatch(FxRenderTypes.glow(LINE));

        // 4) Destellos: estrella blanca (rosada en el parry, roja si la guardia se rompe)
        VertexConsumer flashes = buffers.getBuffer(FxRenderTypes.glow(FLASH));
        for (Burst b : BURSTS) {
            boolean good = b.kind() == ClashFxPayload.GOOD_PARRY;
            double life = b.kind() == ClashFxPayload.BLOCK ? 5.0 : good ? 6.0 : 7.0;
            double t = (now - b.start()) / life;
            if (t <= 0.0 || t >= 1.0) {
                continue;
            }
            float size = (float) ((b.kind() == ClashFxPayload.BLOCK ? 0.45 : good ? 0.65 : 1.0) * (0.6 + 0.6 * easeOut(Math.min(1.0, t * 2.5))));
            int[] color = b.kind() == ClashFxPayload.GUARD_BREAK ? RED : b.kind() == ClashFxPayload.PARRY ? PINK : good ? SILVER : WHITE;
            billboard(flashes, matrix, b.at().x - camera.x, b.at().y - camera.y, b.at().z - camera.z, left, up, size, b.roll() * 2.0, color,
                    (float) Math.pow(1.0 - t, 1.3));
        }
        buffers.endBatch(FxRenderTypes.glow(FLASH));

        // 4b) El aviso del parry perfecto: la estrella pixelada, junto al que ataca y por delante de todo. De lejos se hace más
        // grande para que se siga viendo
        CUES.removeIf(c -> now > c.at + CLINK.length * CUE_FRAME_TICKS || now < c.at - 100.0);
        // (al empezar un duelo, los avisos que venían de camino se callan)
        if (DuelHold.active()) {
            CUES.clear();
        }
        for (Cue c : CUES) {
            Entity entity = mc.level.getEntity(c.entityId);
            if (now < c.at || entity == null || !entity.isAlive()) {
                continue;
            }
            Vec3 p = weaponPoint(entity, mc.getTimer().getGameTimeDeltaPartialTick(false));
            if (!c.sounded) {
                c.sounded = true;
                clink(mc, p);
            }
            double distance = camera.distanceTo(p);
            // (a la altura de su cabeza, al lado del arma: así se ve que es suyo, y en tercera persona no cae encima de tu personaje)
            if (entity instanceof net.minecraft.world.entity.LivingEntity) {
                p = p.add(0.0, entity.getBbHeight() * 0.38, 0.0);
            }
            RenderType type = FxRenderTypes.pixel(CLINK[Math.min(CLINK.length - 1, (int) ((now - c.at) / CUE_FRAME_TICKS))]);
            float size = (float) Mth.clamp(distance * 0.11, 0.32, 1.6);
            billboard(buffers.getBuffer(type), matrix, p.x - camera.x, p.y - camera.y, p.z - camera.z, left, up, size, 0.0, WHITE, 1.0f);
            // (NO_DEPTH_TEST de Minecraft no apaga la prueba de profundidad: solo deja la que haya)
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
            buffers.endBatch(type);
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        }

        // 5) Chispas con estela (y esquirlas)
        VertexConsumer streaks = buffers.getBuffer(FxRenderTypes.glow(LINE));
        for (Spark s : SPARKS) {
            if (!s.streak()) {
                continue;
            }
            double age = now - s.start();
            if (age <= 0.0) {
                continue;
            }
            Vec3 head = sparkAt(s, age);
            Vec3 tail = sparkAt(s, Math.max(0.0, age - 1.6));
            float alpha = (float) Math.pow(1.0 - age / s.life(), 1.1);
            streak(streaks, matrix, tail.subtract(camera), head.subtract(camera), s.width(), s.color(), alpha);
        }
        buffers.endBatch(FxRenderTypes.glow(LINE));
        VertexConsumer shards = buffers.getBuffer(FxRenderTypes.soft(SPARK));
        for (Spark s : SPARKS) {
            if (s.streak()) {
                continue;
            }
            double age = now - s.start();
            if (age <= 0.0) {
                continue;
            }
            Vec3 p = sparkAt(s, age).subtract(camera);
            billboard(shards, matrix, p.x, p.y, p.z, left, up, s.width(), age * 0.8, s.color(), (float) Math.pow(1.0 - age / s.life(), 1.2));
        }
        buffers.endBatch(FxRenderTypes.soft(SPARK));
    }

    // Dónde va la chispa: se frena con el aire y cae
    private static Vec3 sparkAt(Spark s, double age) {
        double drag = (1.0 - Math.exp(-0.18 * age)) / 0.18;
        return s.from().add(s.velocity().scale(drag)).add(0.0, -0.006 * age * age, 0.0);
    }

    // Un rayo: una línea larga de cara a la cámara, girada "angle" en la pantalla, centrada en el punto
    private static void ray(VertexConsumer buffer, Matrix4f matrix, Vec3 c, Vector3f left, Vector3f up, double angle, float length,
            float width, int[] color, float alpha) {
        double ax = (left.x() * Math.cos(angle) + up.x() * Math.sin(angle));
        double ay = (left.y() * Math.cos(angle) + up.y() * Math.sin(angle));
        double az = (left.z() * Math.cos(angle) + up.z() * Math.sin(angle));
        double bx = (-left.x() * Math.sin(angle) + up.x() * Math.cos(angle));
        double by = (-left.y() * Math.sin(angle) + up.y() * Math.cos(angle));
        double bz = (-left.z() * Math.sin(angle) + up.z() * Math.cos(angle));
        FxRenderTypes.vertex(buffer, matrix, c.x - ax * length - bx * width, c.y - ay * length - by * width, c.z - az * length - bz * width,
                0.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, c.x + ax * length - bx * width, c.y + ay * length - by * width, c.z + az * length - bz * width,
                1.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, c.x + ax * length + bx * width, c.y + ay * length + by * width, c.z + az * length + bz * width,
                1.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, c.x - ax * length + bx * width, c.y - ay * length + by * width, c.z - az * length + bz * width,
                0.0f, 1.0f, color, alpha);
    }

    // Una estela de "from" a "to", de cara a la cámara
    private static void streak(VertexConsumer buffer, Matrix4f matrix, Vec3 from, Vec3 to, float width, int[] color, float alpha) {
        Vec3 dir = to.subtract(from);
        Vec3 side = dir.cross(to.scale(-1.0));
        double length = side.length();
        if (length < 1.0E-7) {
            return;
        }
        side = side.scale(width / length);
        FxRenderTypes.vertex(buffer, matrix, from.x - side.x, from.y - side.y, from.z - side.z, 1.0f, 0.0f, color, alpha * 0.3f);
        FxRenderTypes.vertex(buffer, matrix, from.x + side.x, from.y + side.y, from.z + side.z, 1.0f, 1.0f, color, alpha * 0.3f);
        FxRenderTypes.vertex(buffer, matrix, to.x + side.x, to.y + side.y, to.z + side.z, 0.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, to.x - side.x, to.y - side.y, to.z - side.z, 0.0f, 0.0f, color, alpha);
    }

    private static void billboard(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, Vector3f left, Vector3f up, float size,
            double rotation, int[] color, float alpha) {
        double cos = Math.cos(rotation) * size;
        double sin = Math.sin(rotation) * size;
        double ax = left.x() * cos + up.x() * sin;
        double ay = left.y() * cos + up.y() * sin;
        double az = left.z() * cos + up.z() * sin;
        double bx = -left.x() * sin + up.x() * cos;
        double by = -left.y() * sin + up.y() * cos;
        double bz = -left.z() * sin + up.z() * cos;
        FxRenderTypes.vertex(buffer, matrix, x - ax - bx, y - ay - by, z - az - bz, 0.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, x + ax - bx, y + ay - by, z + az - bz, 1.0f, 0.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, x + ax + bx, y + ay + by, z + az + bz, 1.0f, 1.0f, color, alpha);
        FxRenderTypes.vertex(buffer, matrix, x - ax + bx, y - ay + by, z - az + bz, 0.0f, 1.0f, color, alpha);
    }

    private static double easeOut(double t) {
        double q = 1.0 - Mth.clamp(t, 0.0, 1.0);
        return 1.0 - q * q * q;
    }
}
