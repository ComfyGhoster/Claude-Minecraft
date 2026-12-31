package com.comfyghoster.comfysscarymonsters.client;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.mixin.QuadrupedModelAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;

// REACCIONES de las criaturas a los golpes y MUERTES animadas, solo en tu pantalla (cada ordenador las dibuja; no cambian nada del
// juego). Idea propia, al estilo de los dibujos animados:
// - cada golpe da un IMPULSO al cuerpo que rebota y se va calmando, como un muelle: se echa hacia atrás si le das de frente, hacia delante
//   si es por la espalda, se ladea si es de lado; se aplasta y se estira (squash & stretch); con un golpe muy fuerte, da un saltito.
//   La fuerza: tus golpes se miden de verdad (recarga, crítico, corriendo, hacha o maza); los de Comfy's Combat avisan de lo fuertes que
//   son; flechas, mobs y explosiones tienen la suya
// - los humanoides (zombis, esqueletos...) además mueven los brazos, la cabeza y una pierna
// - al morir, en vez de caer de lado como siempre, caen según el último golpe: de espaldas, de bruces, de lado, desplomándose de rodillas,
//   despedidos hacia atrás (un golpe enorme o una explosión: vuelan un poco, caen de espaldas y se arrastran) o tambaleándose antes de caer
//   de bruces (un crítico). Los cuadrúpedos caen de lado y las arañas se dan la vuelta, patas arriba. Todo dentro del
//   segundo que Minecraft deja al mob antes de quitarlo
@EventBusSubscriber(modid = ComfysScaryMonsters.MODID, value = Dist.CLIENT)
public final class ReactionClient {
    public enum Family {
        HUMANOID, QUADRUPED, SPIDER, CREEPER, GENERIC
    }

    private enum Death {
        BACK, FORWARD, SIDE, COLLAPSE, THROWN, STAGGER
    }

    // Un golpe recibido: cuándo (ticks del mundo), de dónde vino (radianes respecto a hacia donde mira: 0 = de frente, +PI/2 = por su
    // izquierda), su fuerza (1 = un golpe normal) y si fue crítico o lo lanza por los aires
    private record Hit(double time, float angle, float power, boolean crit, boolean launch, float side) {
    }

    // Tu último ataque (para medir la fuerza del golpe cuando llegue el aviso de daño)
    private record Pending(int target, double time, float power, boolean crit, boolean launch) {
    }

    private static final Map<Integer, Hit> HITS = new HashMap<>();
    private static final Map<Integer, Death> DEATHS = new HashMap<>();
    private static Pending pending;
    // Lo que dura una reacción (después se olvida)
    private static final double REACTION_TICKS = 40.0;

    private ReactionClient() {
    }

    // ---- ¿A quién?

    // Las criaturas (no los jugadores, que tienen sus propias animaciones, ni los soportes de armadura ni los jefes)
    public static boolean reacts(LivingEntity entity) {
        return !(entity instanceof Player) && !(entity instanceof ArmorStand) && !entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    public static Family familyOf(EntityModel<?> model) {
        if (model instanceof HumanoidModel<?>) {
            return Family.HUMANOID;
        }
        if (model instanceof QuadrupedModel<?>) {
            return Family.QUADRUPED;
        }
        if (model instanceof SpiderModel<?>) {
            return Family.SPIDER;
        }
        if (model instanceof CreeperModel<?>) {
            return Family.CREEPER;
        }
        return Family.GENERIC;
    }

    // ---- Los golpes

    // Tu ataque (en tu ordenador también se avisa): se apunta su fuerza de verdad para el golpe que llegará enseguida
    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide() || !(event.getTarget() instanceof LivingEntity target)) {
            return;
        }
        float strength = player.getAttackStrengthScale(0.5f);
        boolean full = strength > 0.9f;
        boolean crit = full && player.fallDistance > 0.0f && !player.onGround() && !player.onClimbable() && !player.isInWater()
                && !player.hasEffect(MobEffects.BLINDNESS) && !player.isPassenger() && !player.isSprinting();
        boolean sprint = full && player.isSprinting();
        boolean heavy = player.getMainHandItem().getItem() instanceof AxeItem || player.getMainHandItem().getItem() instanceof MaceItem;
        float power = 0.45f + 0.75f * strength;
        if (crit) {
            power *= 1.45f;
        }
        if (heavy && full) {
            power *= 1.3f;
        }
        if (sprint) {
            power *= 1.25f;
        }
        pending = new Pending(target.getId(), player.level().getGameTime(), power, crit, sprint && heavy);
    }

    // El aviso de daño de una criatura (lo llama LivingEntityHurtMixin): empieza su reacción
    public static void onDamage(LivingEntity entity, DamageSource source) {
        if (!ClientConfig.HIT_REACTIONS.get() && !ClientConfig.DEATH_ANIMATIONS.get() || !reacts(entity)) {
            return;
        }
        double now = entity.level().getGameTime();
        // De dónde vino: del que golpea, del proyectil o del punto del daño; si no hay (fuego, caída...), sin dirección
        Vec3 from = source.getSourcePosition();
        if (from == null && source.getEntity() != null) {
            from = source.getEntity().position();
        }
        float angle;
        boolean directional = from != null;
        if (directional) {
            double dx = from.x - entity.getX();
            double dz = from.z - entity.getZ();
            // Hacia donde mira el cuerpo: (-sen, cos); su izquierda: (cos, sen)
            float yaw = entity.yBodyRot * Mth.DEG_TO_RAD;
            double forward = dx * -Mth.sin(yaw) + dz * Mth.cos(yaw);
            double left = dx * Mth.cos(yaw) + dz * Mth.sin(yaw);
            angle = (float) Math.atan2(left, forward);
        } else {
            angle = ThreadLocalRandom.current().nextFloat() * Mth.TWO_PI;
        }
        float power;
        boolean crit = false;
        boolean launch = false;
        Pending mine = pending;
        if (mine != null && mine.target() == entity.getId() && now - mine.time() <= 10.0) {
            power = mine.power();
            crit = mine.crit();
            launch = mine.launch();
            pending = null;
        } else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            power = 2.0f;
            launch = true;
        } else if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            power = 0.85f;
        } else if (!directional) {
            power = 0.6f;
        } else {
            power = 1.0f;
        }
        power *= ClientConfig.REACTION_STRENGTH.get().floatValue();
        HITS.put(entity.getId(), new Hit(now, angle, power, crit, launch, ThreadLocalRandom.current().nextBoolean() ? 1.0f : -1.0f));
    }

    // Comfy's Combat avisa de lo fuerte que fue su golpe (0 suave ... 3 muy fuerte): refuerza la reacción que acaba de empezar
    public static void boost(int entityId, int strength) {
        Hit hit = HITS.get(entityId);
        Minecraft mc = Minecraft.getInstance();
        if (hit == null || mc.level == null || mc.level.getGameTime() - hit.time() > 3.0) {
            return;
        }
        float factor = 0.8f + 0.3f * Mth.clamp(strength, 0, 3);
        HITS.put(entityId, new Hit(hit.time(), hit.angle(), hit.power() * factor, hit.crit() || strength >= 3, hit.launch(), hit.side()));
    }

    // Comfy's Combat: un parry o un choque de armas hace rebotar a este (lejos de fromX, fromZ), aunque no reciba daño
    public static void recoil(int entityId, double fromX, double fromZ, float power) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ClientConfig.HIT_REACTIONS.get() || !(mc.level.getEntity(entityId) instanceof LivingEntity entity)
                || !reacts(entity)) {
            return;
        }
        float yaw = entity.yBodyRot * Mth.DEG_TO_RAD;
        double dx = fromX - entity.getX();
        double dz = fromZ - entity.getZ();
        double forward = dx * -Mth.sin(yaw) + dz * Mth.cos(yaw);
        double left = dx * Mth.cos(yaw) + dz * Mth.sin(yaw);
        float angle = (float) Math.atan2(left, forward);
        HITS.put(entity.getId(), new Hit(mc.level.getGameTime(), angle, power * ClientConfig.REACTION_STRENGTH.get().floatValue(), false,
                false, ThreadLocalRandom.current().nextBoolean() ? 1.0f : -1.0f));
    }

    private static Hit activeHit(LivingEntity entity) {
        Hit hit = HITS.get(entity.getId());
        if (hit == null) {
            return null;
        }
        double age = entity.level().getGameTime() - hit.time();
        if (age > REACTION_TICKS || age < -5.0) {
            if (entity.deathTime <= 0) {
                HITS.remove(entity.getId());
            }
            return null;
        }
        return hit;
    }

    // ---- El muelle: un impulso que rebota y se va calmando (0 al empezar; primero sube, luego se pasa al otro lado, cada vez menos)
    private static float spring(double t, double period, double damping) {
        if (t <= 0.0) {
            return 0.0f;
        }
        return (float) (Math.exp(-damping * t) * Math.sin(Mth.TWO_PI * t / period) * 1.35);
    }

    // ¿Le está moviendo los brazos y la cabeza ahora una reacción o su muerte? (para que Fresh Animations se aparte un momento)
    public static boolean posesLimbs(Object entity) {
        // (las arañas solo mueven el cuerpo entero: a ellas no les hace falta)
        if (!(entity instanceof LivingEntity living) || !reacts(living) || living instanceof net.minecraft.world.entity.monster.Spider) {
            return false;
        }
        if (living.deathTime > 0 && ClientConfig.DEATH_ANIMATIONS.get()) {
            return true;
        }
        return ClientConfig.HIT_REACTIONS.get() && HITS.containsKey(living.getId())
                && living.level().getGameTime() - HITS.get(living.getId()).time() < 24.0;
    }

    // ¿Cambia la muerte de Minecraft (caer de lado) por la nuestra?
    public static boolean replacesDeath(LivingEntity entity) {
        return entity.deathTime > 0 && ClientConfig.DEATH_ANIMATIONS.get() && reacts(entity);
    }

    // ---- El cuerpo entero (antes de que Minecraft lo gire hacia donde mira)

    public static void moveBody(LivingEntity entity, PoseStack poseStack, float partialTick, Family family) {
        if (!reacts(entity)) {
            return;
        }
        if (replacesDeath(entity)) {
            deathBody(entity, poseStack, partialTick, family);
            return;
        }
        if (!ClientConfig.HIT_REACTIONS.get()) {
            return;
        }
        Hit hit = activeHit(entity);
        if (hit == null) {
            return;
        }
        double t = entity.level().getGameTime() + partialTick - hit.time();
        float p = Math.min(hit.power(), 2.5f);
        float s = spring(t, 9.0, 0.17);
        // Se aparta del golpe: de frente, hacia atrás (positivo = atrás); de lado, ladeándose hacia el otro lado
        float lean = (float) Math.cos(hit.angle()) * 20.0f * p * s;
        float roll = (float) Math.sin(hit.angle()) * 16.0f * p * spring(t - 0.5, 10.0, 0.17);
        float twist = (hit.crit() ? 34.0f * hit.side() : 7.0f * (float) Math.sin(hit.angle())) * p * spring(t, 11.0, 0.15);
        // Aplastar y estirar: primero se aplasta, luego se estira un poco, cada vez menos
        float squash = 0.13f * p * spring(t, 7.0, 0.22);
        // Un saltito si el golpe es muy fuerte (o lo lanza)
        float hop = hit.launch() || p > 1.6f ? (float) Math.max(0.0, Math.sin(Math.min(1.0, t / 9.0) * Math.PI)) * 0.12f * p : 0.0f;
        if (family == Family.QUADRUPED) {
            // (un cuadrúpedo se encabrita hacia atrás menos y se ladea más)
            lean *= 0.6f;
            roll *= 1.2f;
        }
        float facing = 180.0f - Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        poseStack.translate(0.0f, hop, 0.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(facing));
        poseStack.mulPose(Axis.YP.rotationDegrees(twist));
        poseStack.mulPose(Axis.XP.rotationDegrees(lean));
        poseStack.mulPose(Axis.ZP.rotationDegrees(-roll));
        poseStack.scale(1.0f + squash * 0.5f, 1.0f - squash, 1.0f + squash * 0.5f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing));
    }

    // La muerte: qué caída le toca según el último golpe (una vez por muerte) y cómo va
    private static Death deathOf(LivingEntity entity, Family family) {
        Death death = DEATHS.get(entity.getId());
        if (death != null) {
            return death;
        }
        Hit hit = HITS.get(entity.getId());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (hit == null || entity.level().getGameTime() - hit.time() > 60.0) {
            death = Death.COLLAPSE;
        } else if (hit.launch() || hit.power() > 1.9f) {
            death = Death.THROWN;
        } else if (hit.crit() && random.nextBoolean()) {
            death = Death.STAGGER;
        } else if (hit.power() < 0.75f && random.nextFloat() < 0.5f) {
            death = Death.COLLAPSE;
        } else {
            double c = Math.cos(hit.angle());
            double sd = Math.sin(hit.angle());
            death = Math.abs(sd) > Math.abs(c) * 1.2 ? Death.SIDE : c > 0 ? Death.BACK : Death.FORWARD;
        }
        // Los cuadrúpedos y demás no caen de espaldas ni de bruces: de lado (o se desploman); las arañas, siempre patas arriba
        if (family == Family.SPIDER) {
            death = death == Death.THROWN ? Death.THROWN : Death.SIDE;
        } else if (family != Family.HUMANOID && (death == Death.BACK || death == Death.FORWARD || death == Death.STAGGER)) {
            death = random.nextFloat() < 0.3f ? Death.COLLAPSE : Death.SIDE;
        }
        DEATHS.put(entity.getId(), death);
        return death;
    }

    // Rebote al caer: llega, rebota un poco y se queda
    private static float bounce(float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        if (t < 0.7f) {
            float q = t / 0.7f;
            return q * q;
        }
        float q = (t - 0.7f) / 0.3f;
        return 1.0f - 0.12f * (float) Math.sin(q * Math.PI);
    }

    private static void deathBody(LivingEntity entity, PoseStack poseStack, float partialTick, Family family) {
        Death death = deathOf(entity, family);
        Hit hit = HITS.get(entity.getId());
        float d = entity.deathTime + partialTick - 1.0f;
        float side = hit != null ? (Math.sin(hit.angle()) > 0 ? 1.0f : -1.0f) : (entity.getId() % 2 == 0 ? 1.0f : -1.0f);
        float flip = family == Family.SPIDER ? 180.0f : 90.0f;
        float height = Math.max(0.3f, entity.getBbHeight());
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float facing = 180.0f - bodyYaw;
        float pitch = 0.0f;
        float roll = 0.0f;
        float lift = 0.0f;
        float sink = 0.0f;
        float slide = 0.0f;
        switch (death) {
            case BACK -> pitch = 90.0f * bounce(d / 12.0f);
            case FORWARD -> pitch = -90.0f * bounce(d / 12.0f);
            case SIDE -> roll = -side * flip * bounce(d / (family == Family.SPIDER ? 10.0f : 12.0f));
            case COLLAPSE -> {
                // Se le doblan las piernas (se hunde) y luego cae hacia delante (o de lado)
                sink = 0.32f * height * Mth.clamp(d / 6.0f, 0.0f, 1.0f);
                float fall = bounce((d - 5.0f) / 10.0f);
                if (family == Family.HUMANOID) {
                    pitch = -80.0f * fall;
                } else {
                    roll = -side * flip * fall;
                }
            }
            case THROWN -> {
                // Despedido: sale hacia atrás (lejos del golpe) con un pequeño vuelo, sin girar, cae de espaldas (o de lado) y se arrastra
                // un poco por el suelo
                float q = Mth.clamp(d / 6.0f, 0.0f, 1.0f);
                lift = (float) Math.sin(q * Math.PI) * 0.22f * height;
                slide = 1.1f * (1.0f - (float) Math.pow(1.0f - Mth.clamp(d / 12.0f, 0.0f, 1.0f), 2.0f));
                float fall = bounce(d / 8.0f);
                if (family == Family.HUMANOID) {
                    pitch = 90.0f * fall;
                } else {
                    roll = -side * flip * fall;
                }
            }
            case STAGGER -> {
                // Se tambalea un par de pasos, como mareado, y cae de bruces
                float sway = Mth.clamp(1.0f - d / 9.0f, 0.0f, 1.0f);
                roll = side * 12.0f * (float) Math.sin(d * 0.9f) * sway;
                float fall = bounce((d - 7.0f) / 9.0f);
                pitch = -8.0f * Mth.clamp(d / 6.0f, 0.0f, 1.0f) - 82.0f * fall;
                sink = 0.08f * height * Mth.clamp(d / 7.0f, 0.0f, 1.0f);
            }
        }
        // El arrastre: en el mundo, hacia el lado contrario al golpe
        if (slide > 0.0f && hit != null) {
            float yaw = bodyYaw * Mth.DEG_TO_RAD;
            double fromX = -Mth.sin(yaw) * Math.cos(hit.angle()) + Mth.cos(yaw) * Math.sin(hit.angle());
            double fromZ = Mth.cos(yaw) * Math.cos(hit.angle()) + Mth.sin(yaw) * Math.sin(hit.angle());
            poseStack.translate(-fromX * slide, 0.0, -fromZ * slide);
        }
        poseStack.translate(0.0f, lift - sink, 0.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(facing));
        poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing));
    }

    // ---- Brazos, cabeza y piernas (después de que Minecraft los coloque: se suma a lo que ya tengan)

    // Los humanoides (zombis, esqueletos, piglins, endermans...)
    public static void poseLimbs(HumanoidModel<?> model, LivingEntity entity, float partialTick) {
        bendLimbs(entity, partialTick);
        if (limbs(entity, partialTick, model.head, model.rightArm, model.leftArm, null, model.rightLeg, model.leftLeg)) {
            model.hat.copyFrom(model.head);
        }
    }

    // Los codos y las rodillas de una reacción (se encogen con el golpe) y de una muerte (flojos; de rodillas al desplomarse)
    private static void bendLimbs(LivingEntity entity, float partialTick) {
        if (!reacts(entity)) {
            return;
        }
        if (replacesDeath(entity)) {
            Death death = DEATHS.get(entity.getId());
            if (death == null) {
                return;
            }
            float d = entity.deathTime + partialTick - 1.0f;
            float q = Mth.clamp(d / 8.0f, 0.0f, 1.0f);
            boolean kneeling = death == Death.COLLAPSE;
            Bends.blend(Bends.RIGHT_ARM, q, -0.45f);
            Bends.blend(Bends.LEFT_ARM, q, -0.7f);
            Bends.blend(Bends.RIGHT_LEG, q, kneeling ? 1.7f : 0.35f);
            Bends.blend(Bends.LEFT_LEG, q, kneeling ? 1.6f : 0.12f);
            return;
        }
        Hit hit = ClientConfig.HIT_REACTIONS.get() ? activeHit(entity) : null;
        if (hit == null) {
            return;
        }
        double t = entity.level().getGameTime() + partialTick - hit.time();
        float p = Math.min(hit.power(), 2.5f);
        float arms = Math.abs(spring(t - 0.5, 8.0, 0.16)) * p;
        float legs = Math.abs(spring(t, 12.0, 0.15)) * p;
        Bends.add(Bends.RIGHT_ARM, -0.7f * arms);
        Bends.add(Bends.LEFT_ARM, -0.6f * arms);
        Bends.add(Bends.RIGHT_LEG, (Math.sin(hit.angle()) > 0.0 ? 0.15f : 0.45f) * legs);
        Bends.add(Bends.LEFT_LEG, (Math.sin(hit.angle()) > 0.0 ? 0.45f : 0.15f) * legs);
    }

    // Los demás: cuadrúpedos (vacas, cerdos, ovejas, osos...), creepers, y los de piezas con nombre (aldeanos, illagers, brujas, gólems)
    public static void poseOther(EntityModel<?> model, LivingEntity entity, float partialTick) {
        if (!reacts(entity)) {
            return;
        }
        if (model instanceof QuadrupedModel<?> quadruped) {
            QuadrupedModelAccessor parts = (QuadrupedModelAccessor) quadruped;
            animal(entity, partialTick, parts.comfysscarymonsters$head(), parts.comfysscarymonsters$rightFrontLeg(),
                    parts.comfysscarymonsters$leftFrontLeg(), parts.comfysscarymonsters$rightHindLeg(), parts.comfysscarymonsters$leftHindLeg());
            return;
        }
        if (!(model instanceof HierarchicalModel<?> hierarchical)) {
            return;
        }
        ModelPart root = hierarchical.root();
        ModelPart head = child(root, "head");
        if (model instanceof CreeperModel<?>) {
            animal(entity, partialTick, head, child(root, "right_front_leg"), child(root, "left_front_leg"), child(root, "right_hind_leg"),
                    child(root, "left_hind_leg"));
            return;
        }
        limbs(entity, partialTick, head, child(root, "right_arm"), child(root, "left_arm"), child(root, "arms"), child(root, "right_leg"),
                child(root, "left_leg"));
    }

    private static ModelPart child(ModelPart root, String name) {
        return root.hasChild(name) ? root.getChild(name) : null;
    }

    // Golpe o muerte de un cuerpo de dos piernas (las piezas que no tenga, null). "crossed" = los brazos cruzados de los aldeanos (una
    // sola pieza). Devuelve si ha movido algo
    private static boolean limbs(LivingEntity entity, float partialTick, ModelPart head, ModelPart rightArm, ModelPart leftArm,
            ModelPart crossed, ModelPart rightLeg, ModelPart leftLeg) {
        if (!reacts(entity)) {
            return false;
        }
        if (replacesDeath(entity)) {
            return deathLimbs(entity, partialTick, head, rightArm, leftArm, crossed, rightLeg, leftLeg);
        }
        if (!ClientConfig.HIT_REACTIONS.get()) {
            return false;
        }
        Hit hit = activeHit(entity);
        if (hit == null) {
            return false;
        }
        double t = entity.level().getGameTime() + partialTick - hit.time();
        float p = Math.min(hit.power(), 2.5f);
        float front = (float) Math.cos(hit.angle());
        float left = (float) Math.sin(hit.angle());
        // La cabeza va con retraso (latigazo); los brazos salen disparados y vuelven; una pierna da un paso para no caerse
        float headSwing = spring(t - 1.0, 9.0, 0.18) * p;
        float arms = spring(t - 0.5, 8.0, 0.16) * p;
        float step = spring(t, 12.0, 0.15) * p;
        if (head != null) {
            head.xRot += -front * 0.45f * headSwing;
            head.zRot += -left * 0.35f * headSwing;
            head.yRot += (hit.crit() ? 0.6f * hit.side() : 0.0f) * headSwing;
        }
        // De frente: los brazos se van hacia delante y arriba (el cuerpo va hacia atrás); por la espalda, hacia atrás. Y se abren
        if (rightArm != null) {
            rightArm.xRot += -front * 0.9f * arms;
            rightArm.zRot += (0.35f + 0.3f * Math.max(0.0f, -left)) * Math.abs(arms);
        }
        if (leftArm != null) {
            leftArm.xRot += -front * 0.8f * arms;
            leftArm.zRot -= (0.35f + 0.3f * Math.max(0.0f, left)) * Math.abs(arms);
        }
        if (crossed != null) {
            crossed.xRot += -front * 0.5f * arms;
        }
        // El paso: la pierna del lado del golpe se va hacia atrás (de frente) o adelante (por detrás)
        ModelPart stepLeg = left > 0.0f ? leftLeg : rightLeg;
        if (stepLeg != null) {
            stepLeg.xRot += front * 0.45f * step;
        }
        return true;
    }

    private static boolean deathLimbs(LivingEntity entity, float partialTick, ModelPart head, ModelPart rightArm, ModelPart leftArm,
            ModelPart crossed, ModelPart rightLeg, ModelPart leftLeg) {
        Death death = DEATHS.get(entity.getId());
        if (death == null) {
            return false;
        }
        float d = entity.deathTime + partialTick - 1.0f;
        float q = Mth.clamp(d / 8.0f, 0.0f, 1.0f);
        // Los brazos se van con la caída (hacia arriba al caer de espaldas, al frente al caer de bruces) y al final quedan sueltos
        float flail = (float) Math.sin(Math.min(1.0, d / 10.0) * Math.PI);
        float rightX = 0.0f;
        float leftX = 0.0f;
        float rightZ = 0.0f;
        float leftZ = 0.0f;
        float headX = 0.0f;
        float headZ = 0.0f;
        switch (death) {
            case BACK, THROWN -> {
                // (estirados por encima de la cabeza: tumbado de espaldas quedan a ras del suelo, no apuntando al cielo)
                rightX = -3.0f + 0.3f * flail;
                leftX = -2.9f - 0.2f * flail;
                rightZ = 0.4f;
                leftZ = -0.5f;
                headX = -0.5f;
            }
            case FORWARD, STAGGER -> {
                rightX = -2.9f;
                leftX = -2.6f;
                rightZ = 0.2f;
                leftZ = -0.25f;
                headX = 0.4f;
            }
            case COLLAPSE -> {
                // De rodillas (las piernas hacia delante) y los brazos colgando
                float knees = Mth.clamp(d / 6.0f, 0.0f, 1.0f);
                if (rightLeg != null) {
                    rightLeg.xRot = -1.3f * knees;
                }
                if (leftLeg != null) {
                    leftLeg.xRot = -1.2f * knees;
                }
                rightX = 0.2f;
                leftX = 0.1f;
                headX = 0.6f;
            }
            case SIDE -> {
                rightZ = 1.1f;
                leftZ = -1.1f;
                headZ = 0.4f;
            }
        }
        if (rightArm != null) {
            rightArm.xRot = Mth.lerp(q, rightArm.xRot, rightX);
            rightArm.zRot = Mth.lerp(q, rightArm.zRot, rightZ);
        }
        if (leftArm != null) {
            leftArm.xRot = Mth.lerp(q, leftArm.xRot, leftX);
            leftArm.zRot = Mth.lerp(q, leftArm.zRot, leftZ);
        }
        if (crossed != null) {
            crossed.xRot = Mth.lerp(q, crossed.xRot, -0.25f);
        }
        if (head != null) {
            head.xRot = Mth.lerp(q, head.xRot, headX);
            head.zRot = Mth.lerp(q, head.zRot, headZ);
        }
        return true;
    }

    // Golpe o muerte de un cuerpo de cuatro patas (y los creepers): la cabeza da un respingo y las patas se agitan; al morir, las patas
    // se quedan tiesas y abiertas (como en los dibujos animados)
    private static void animal(LivingEntity entity, float partialTick, ModelPart head, ModelPart rightFront, ModelPart leftFront,
            ModelPart rightHind, ModelPart leftHind) {
        ModelPart[] legs = { rightFront, leftFront, rightHind, leftHind };
        if (replacesDeath(entity)) {
            float d = entity.deathTime + partialTick - 1.0f;
            float q = Mth.clamp(d / 8.0f, 0.0f, 1.0f);
            // Un pataleo al caer y luego tiesas
            float kick = (float) Math.sin(Math.min(1.0, d / 12.0) * Math.PI * 3.0) * (1.0f - q) * 0.4f;
            for (int i = 0; i < legs.length; i++) {
                if (legs[i] != null) {
                    boolean frontLeg = i < 2;
                    legs[i].xRot = Mth.lerp(q, legs[i].xRot, frontLeg ? -0.55f : 0.55f) + kick * (i % 2 == 0 ? 1.0f : -1.0f);
                    legs[i].zRot = Mth.lerp(q, legs[i].zRot, i % 2 == 0 ? 0.2f : -0.2f);
                }
            }
            if (head != null) {
                head.xRot = Mth.lerp(q, head.xRot, 0.35f);
            }
            return;
        }
        if (!ClientConfig.HIT_REACTIONS.get()) {
            return;
        }
        Hit hit = activeHit(entity);
        if (hit == null) {
            return;
        }
        double t = entity.level().getGameTime() + partialTick - hit.time();
        float p = Math.min(hit.power(), 2.5f);
        float front = (float) Math.cos(hit.angle());
        float left = (float) Math.sin(hit.angle());
        float headSwing = spring(t - 1.0, 9.0, 0.18) * p;
        float kick = spring(t - 0.5, 8.0, 0.16) * p;
        if (head != null) {
            head.xRot += -front * 0.5f * headSwing;
            head.zRot += -left * 0.3f * headSwing;
        }
        // Las de delante se levantan (de frente) y las de atrás cocean (por detrás)
        for (int i = 0; i < legs.length; i++) {
            if (legs[i] != null) {
                boolean frontLeg = i < 2;
                legs[i].xRot += (frontLeg ? -front * 0.55f : -front * 0.35f) * kick;
                legs[i].zRot += (i % 2 == 0 ? 1.0f : -1.0f) * 0.15f * Math.abs(kick);
            }
        }
    }

    // ¿Pone cara de golpe (ojos apretados) ahora? Unos ticks tras cada golpe
    public static boolean hurtFace(LivingEntity entity) {
        Hit hit = HITS.get(entity.getId());
        return hit != null && entity.level().getGameTime() - hit.time() < 9.0;
    }

    // ---- Limpieza: se olvida lo de las criaturas que ya no están
    @SubscribeEvent
    static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            HITS.clear();
            DEATHS.clear();
            pending = null;
            return;
        }
        if (mc.level.getGameTime() % 40 == 0) {
            HITS.keySet().removeIf(id -> {
                Entity e = mc.level.getEntity(id);
                return e == null || e.isRemoved();
            });
            DEATHS.keySet().removeIf(id -> {
                Entity e = mc.level.getEntity(id);
                return e == null || e.isRemoved() || (e instanceof LivingEntity l && l.deathTime <= 0);
            });
        }
    }
}
