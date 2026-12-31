package com.comfyghoster.comfysscarymonsters.client;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.impl.IAnimatedPlayer;
import dev.kosmx.playerAnim.impl.animation.AnimationApplier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;

// LAS ANIMACIONES DEL JUGADOR EN ZOMBIS Y ESQUELETOS, de una sola fuente. Cada zombi o esqueleto cercano tiene un DOBLE (MobDouble: un
// jugador invisible que hace lo mismo que él); los mods de animación le ponen al doble las animaciones de cualquier jugador y aquí se copia
// la pose que sale al modelo del mob. No hay ninguna copia de las animaciones: si mañana cambia la forma de correr o un golpe del jugador,
// los mobs ya la llevan.
// - andar y correr (con el estilo elegido, Caricatura o Realista), subir escalones, la cintura, los muelles...: capas de Comfy's Animations
// - los golpes de los ataques corrientes: MobStrikes (los mismos de Comfy's Combat, ajustados para que caigan en el tick del daño)
// - los duelos de Combat y los movimientos de Movements: ponen sus animaciones en las pilas que les da este mod (offerStacks)
// Los zombis conservan su carácter: paseando cojean (ShambleClient) y solo al perseguirte o pelear se mueven como tú; tumbados, rugiendo,
// abalanzándose... mandan las posturas de este mod. Se pasa de una cosa a otra poco a poco ("weight").
// Con Mob Player Animator instalado, este mod no hace nada de esto (ya lo hace él)
public final class MobDoubles {
    // Solo los que se ven de cerca: más lejos no se distinguen los pasos (bloques; con margen para no entrar y salir en el borde)
    private static final double NEAR = 40.0;
    private static final double FAR = 46.0;
    // Como mucho estos a la vez (una horda entera no puede comerse los fotogramas)
    private static final int MAX = 64;
    // Ticks sin dibujarse tras los que se suelta el doble
    private static final int UNSEEN = 60;
    // Ticks sin dibujarse tras los que se deja de calcular su postura, y distancia desde la que se calcula la mitad de las veces
    private static final int HIDDEN = 3;
    private static final double CLOSE = 16.0;
    // Cuánto tarda en pasar de su carácter a las animaciones del jugador (por tick): andando, y al empezar un golpe
    private static final float FADE = 0.2F;
    private static final float FADE_STRIKE = 0.5F;
    // Sigue moviéndose como tú este rato después de perderte (ticks)
    private static final int CHASE_MEMORY = 15;

    private static final Map<Integer, Entry> DOUBLES = new HashMap<>();
    // Los que se han dibujado sin tener doble todavía
    private static final Map<Integer, Mob> WANTED = new HashMap<>();
    private static ClientLevel level;
    private static boolean broken;
    private static boolean offered;

    static final class Entry {
        final Mob mob;
        final MobDouble twin;
        final AnimationApplier applier;
        // Pilas prestadas: los duelos de Combat y los movimientos de Movements
        final AnimationStack duel = new AnimationStack();
        final AnimationStack moves = new AnimationStack();
        final MobStrikes strikes;
        final List<Runnable> layers = new ArrayList<>();
        // ¿Tiene los pasos del jugador (Comfy's Animations)? Si no, el zombi sigue cojeando al perseguir
        final boolean hasSteps;
        // La postura al final de este tick y del anterior: al dibujar se mezclan. Calcularla en cada fotograma costaba demasiado con una horda
        float[] pose = new float[SIZE];
        float[] poseO = new float[SIZE];
        boolean posed;
        // Cada cuántos ticks se calcula (1; a los de lejos, 2) y cuántos han pasado desde la última vez
        int period = 1;
        int age;
        float weight;
        float weightO;
        int chasing;
        int seen;
        boolean fast;

        Entry(Mob mob, ClientLevel level) {
            this.mob = mob;
            twin = new MobDouble(level, mob);
            applier = ((IAnimatedPlayer) (AbstractClientPlayer) twin).playerAnimator_getAnimation();
            AnimationStack stack = PlayerAnimationAccess.getPlayerAnimLayer(twin);
            strikes = new MobStrikes(mob);
            stack.addAnimLayer(900, moves);
            stack.addAnimLayer(990, strikes.layer());
            stack.addAnimLayer(1000, duel);
            hasSteps = addLayers(layers, twin);
        }

        // ¿Le están poniendo ahora un golpe, una guardia o un movimiento?
        boolean acting() {
            return strikes.isActive() || duel.isActive() || moves.isActive();
        }
    }

    private MobDoubles() {
    }

    // ---- ¿A quién?

    private static boolean handles(LivingEntity entity) {
        return entity instanceof Zombie || entity instanceof AbstractSkeleton;
    }

    private static boolean enabled() {
        return !broken && ClientConfig.PLAYER_ANIMATIONS.get() && !ModList.get().isLoaded("mobplayeranimator");
    }

    // El tamaño de su cuerpo respecto al de un jugador
    static float size(Mob mob) {
        return Math.max(0.1F, mob.getScale() * (mob.isBaby() ? 0.5F : 1.0F));
    }

    // ---- Cada tick

    public static void tick() {
        Bends.tick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            level = mc.level;
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        if (!enabled()) {
            DOUBLES.clear();
            WANTED.clear();
            return;
        }
        try {
            offerStacks();
            for (Mob mob : WANTED.values()) {
                if (DOUBLES.size() < MAX && mob.isAlive() && !mob.isRemoved() && mob.level() == level && distance(mc, mob) < NEAR) {
                    DOUBLES.put(mob.getId(), new Entry(mob, level));
                }
            }
            WANTED.clear();
            for (Iterator<Entry> it = DOUBLES.values().iterator(); it.hasNext();) {
                Entry entry = it.next();
                if (entry.mob.isRemoved() || entry.seen++ > UNSEEN || distance(mc, entry.mob) > FAR && entry.weight <= 0.0F) {
                    it.remove();
                    continue;
                }
                update(entry, distance(mc, entry.mob) <= FAR);
            }
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    // (nunca se cierra el juego por una animación de otro mod: los mobs vuelven a las posturas de este)
    private static void fail(Throwable e) {
        broken = true;
        DOUBLES.clear();
        ComfysScaryMonsters.LOGGER.error("The player animations on zombies and skeletons failed; they go back to the mod's own poses", e);
    }

    private static double distance(Minecraft mc, Mob mob) {
        return Math.sqrt(mob.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()));
    }

    private static void update(Entry entry, boolean near) {
        Mob mob = entry.mob;
        entry.twin.copy();
        if (entry.fast != entry.twin.isRunningFast()) {
            entry.fast = !entry.fast;
            fastSprint(entry.twin, entry.fast);
        }
        // (el orden de siempre: Player Animator avanza sus animaciones y después cada capa mira qué hace su jugador)
        entry.applier.tick();
        entry.layers.forEach(Runnable::run);
        boolean free = free(mob);
        entry.strikes.tick(free && !entry.duel.isActive());
        // (corriendo también cuenta: una horda que va hacia ti no tiene todavía a quién perseguir, y un cojo no corre)
        entry.chasing = mob.isAggressive() || entry.twin.isRunning() ? CHASE_MEMORY : Math.max(0, entry.chasing - 1);
        entry.weightO = entry.weight;
        boolean on = near && free && (entry.acting() || walksLikePlayer(entry));
        float step = entry.acting() ? FADE_STRIKE : FADE;
        entry.weight = Mth.clamp(entry.weight + (on ? step : -step), 0.0F, 1.0F);
        if (entry.weight <= 0.0F && entry.weightO <= 0.0F) {
            entry.posed = false;
        } else if (entry.seen <= HIDDEN) {
            // (a los de lejos, una postura cada dos ticks: en medio se mezclan las dos y no se distingue. Al pelear, siempre al día)
            if (!entry.posed || ++entry.age >= entry.period || entry.acting()) {
                sample(entry);
                entry.period = entry.acting() || distance(Minecraft.getInstance(), mob) < CLOSE ? 1 : 2;
            }
        } else {
            // (nadie lo está viendo: sus animaciones avanzan, pero la postura se calcula cuando vuelva a la vista)
            entry.posed = false;
        }
    }

    // ¿Puede llevar ahora las animaciones del jugador? (no si está en una postura de este mod o de Minecraft que manda más)
    private static boolean free(Mob mob) {
        return mob.isAlive() && !mob.isPassenger() && !mob.isSleeping() && !mob.isVisuallySwimming() && mob.getSwimAmount(1.0F) <= 0.0F
                && !mob.isFallFlying() && !CrawlClient.isPosed(mob) && !MobAnimClient.isAnimating(mob) && !ShambleClient.posedByCombat(mob);
    }

    // Andando: los esqueletos siempre como el jugador; los zombis, cuando te persiguen (paseando cojean). Los bebés no cojean nunca
    private static boolean walksLikePlayer(Entry entry) {
        Mob mob = entry.mob;
        if (!(mob instanceof Zombie)) {
            return true;
        }
        // (sin los pasos de Comfy's Animations, los zombis siguen cojeando también al perseguirte, pero no si corren)
        return entry.twin.isRunning() || entry.hasSteps && (mob.isBaby() || entry.chasing > 0 || !ClientConfig.ZOMBIE_SHAMBLE.get());
    }

    // CORRER RÁPIDO, la carrera más veloz del jugador (Comfy's Movements). Ese mod sabe quién corre así por los avisos del servidor: al doble se
    // le avisa igual. Sin él, o si cambia, corre normal
    private static boolean fastResolved;
    private static Method fastSprint;

    private static void fastSprint(MobDouble twin, boolean on) {
        if (!fastResolved) {
            fastResolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    fastSprint = Class.forName("com.comfyghoster.comfysmovements.client.FastSprint").getDeclaredMethod("onRemote",
                            AbstractClientPlayer.class, boolean.class);
                    fastSprint.setAccessible(true);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    fastSprint = null;
                }
            }
        }
        if (fastSprint != null) {
            try {
                fastSprint.invoke(null, twin, on);
            } catch (ReflectiveOperationException | RuntimeException e) {
                fastSprint = null;
            }
        }
    }

    // ---- Al dibujar

    // Cuánto se ven las animaciones del jugador en este mob ahora (0 a 1). Se pregunta una vez por fotograma, al empezar a dibujarlo
    public static float weight(LivingEntity entity, float partialTick) {
        if (!handles(entity) || !enabled()) {
            return 0.0F;
        }
        Entry entry = DOUBLES.get(entity.getId());
        if (entry == null || entry.mob != entity) {
            if (entity instanceof Mob mob) {
                WANTED.put(mob.getId(), mob);
            }
            return 0.0F;
        }
        entry.seen = 0;
        float t = Mth.lerp(partialTick, entry.weightO, entry.weight);
        return t * t * (3.0F - 2.0F * t);
    }

    // ¿Lleva (aunque sea a medias) las animaciones del jugador? Para pedirle a EMF que no lo anime
    public static boolean isPosed(Object entity) {
        Entry entry = entity instanceof Mob mob ? DOUBLES.get(mob.getId()) : null;
        return entry != null && entry.mob == entity && (entry.weight > 0.0F || entry.weightO > 0.0F);
    }

    // ---- La postura de un tick, en una lista de números: de cada pieza, posición, giro, tamaño y doblez (eje y ángulo)

    private static final String[] PARTS = { "head", "torso", "rightArm", "leftArm", "rightLeg", "leftLeg", "body", "rightItem", "leftItem" };
    private static final int HEAD = 0;
    private static final int BODY = 6;
    private static final int ITEMS = 7;
    private static final int STRIDE = 11;
    private static final int SIZE = PARTS.length * STRIDE;
    // Dónde está cada pieza de un jugador (el resto, en el origen): la animación da posiciones, y del mob se conserva la diferencia
    private static final float[] REST_X = { 0.0F, 0.0F, -5.0F, 5.0F, -1.9F, 1.9F, 0.0F, 0.0F, 0.0F };
    private static final float[] REST_Y = { 0.0F, 0.0F, 2.0F, 2.0F, 12.0F, 12.0F, 0.0F, 0.0F, 0.0F };
    private static final int[] LIMBS = { -1, Bends.TORSO, Bends.RIGHT_ARM, Bends.LEFT_ARM, Bends.RIGHT_LEG, Bends.LEFT_LEG };
    // La postura de la que parten las animaciones: giro (x, y, z) y doblez de cada pieza
    private static final float[][] BASE = new float[PARTS.length][4];

    private static void sample(Entry entry) {
        float[] old = entry.poseO;
        if (entry.age < entry.period) {
            // (antes de tiempo: se sale desde donde iba la mezcla, para que no dé un salto)
            for (int i = 0; i < SIZE; i++) {
                old[i] = at(entry, i, 0.0F);
            }
        } else {
            entry.poseO = entry.pose;
            entry.pose = old;
        }
        entry.age = 0;
        base(entry.mob, entry.strikes.isActive(), entry.twin.isRunning() && !entry.hasSteps);
        entry.applier.setTickDelta(1.0F);
        for (int i = 0; i < PARTS.length; i++) {
            float[] base = BASE[i];
            AnimationApplier a = entry.applier;
            Vec3f pos = a.get3DTransform(PARTS[i], TransformType.POSITION, new Vec3f(REST_X[i], REST_Y[i], 0.0F));
            Vec3f rot = a.get3DTransform(PARTS[i], TransformType.ROTATION, new Vec3f(base[0], base[1], base[2]));
            Vec3f scale = a.get3DTransform(PARTS[i], TransformType.SCALE, ONE);
            int k = i * STRIDE;
            entry.pose[k] = pos.getX() - REST_X[i];
            entry.pose[k + 1] = pos.getY() - REST_Y[i];
            entry.pose[k + 2] = pos.getZ();
            entry.pose[k + 3] = rot.getX();
            entry.pose[k + 4] = rot.getY();
            entry.pose[k + 5] = rot.getZ();
            entry.pose[k + 6] = scale.getX();
            entry.pose[k + 7] = scale.getY();
            entry.pose[k + 8] = scale.getZ();
            if (i < LIMBS.length && LIMBS[i] >= 0) {
                Vec3f bend = a.get3DTransform(PARTS[i], TransformType.BEND, new Vec3f(0.0F, base[3], 0.0F));
                entry.pose[k + 9] = bend.getX();
                entry.pose[k + 10] = bend.getY() + (LIMBS[i] == Bends.TORSO ? a.getBend("body").getRight() : 0.0F);
            }
        }
        if (!entry.posed) {
            entry.posed = true;
            System.arraycopy(entry.pose, 0, entry.poseO, 0, SIZE);
        }
    }

    private static final Vec3f ONE = new Vec3f(1.0F, 1.0F, 1.0F);

    // Un número de la postura en este fotograma. Los giros, por el camino corto (algunas animaciones saltan de +180 a -180 grados)
    private static float at(Entry entry, int part, int value, float partialTick) {
        return at(entry, part * STRIDE + value, partialTick);
    }

    private static float at(Entry entry, int k, float partialTick) {
        float t = Math.min(1.0F, (entry.age + partialTick) / entry.period);
        float from = entry.poseO[k];
        float to = entry.pose[k];
        int value = k % STRIDE;
        if (value >= 3 && value <= 5 && Math.abs(to - from) > Mth.PI) {
            return from + wrap(to - from) * t;
        }
        return from + (to - from) * t;
    }

    // De dónde parten las animaciones, como en un jugador: la cabeza mirando, brazos y piernas con el paso de Minecraft y las rodillas y los
    // codos un poco doblados. (El zombi viene con los brazos al frente: si no se quitaran, se le quedarían así debajo de cada animación)
    // (running: corre y no están los pasos de Comfy's Animations: rodillas altas, codos doblados y el cuerpo hacia delante)
    private static void base(Mob mob, boolean striking, boolean running) {
        for (float[] part : BASE) {
            java.util.Arrays.fill(part, 0.0F);
        }
        float headYaw = wrap((mob.yHeadRot - mob.yBodyRot) * Mth.DEG_TO_RAD);
        float headPitch = mob.getXRot() * Mth.DEG_TO_RAD;
        set(HEAD, headPitch, headYaw, 0.0F, 0.0F);
        ItemStack main = mob.getMainHandItem();
        float limb = mob.walkAnimation.position(1.0F) * 0.6662F * (mob.isBaby() ? 3.0F : 1.0F);
        float speed = Math.min(1.0F, mob.walkAnimation.speed(1.0F));
        float knees = (running ? 1.3F : 0.7F) * Mth.clamp(speed * 2.0F, 0.0F, 1.0F);
        // (corriendo, la zancada algo más corta que la de Minecraft: con el cuerpo inclinado, las piernas se abrían del todo)
        float swing = (running ? 0.95F : 1.4F) * speed;
        set(4, Mth.cos(limb) * swing, 0.005F, 0.005F, 0.08F + knees * Math.max(0.0F, -Mth.sin(limb)));
        set(5, Mth.cos(limb + Mth.PI) * swing, -0.005F, -0.005F, 0.08F + knees * Math.max(0.0F, Mth.sin(limb)));
        if (running) {
            set(BODY, -0.16F, 0.0F, 0.0F, 0.0F);
        }
        boolean right = mob.getMainArm() == HumanoidArm.RIGHT;
        if (!striking && mob.isAggressive() && main.getItem() instanceof BowItem) {
            // Apuntando con el arco, como lo hace un jugador en Minecraft (con Comfy's Animations, encima va tensarlo con las dos manos)
            set(2, -Mth.HALF_PI + headPitch, (right ? -0.1F : -0.5F) + headYaw, 0.0F, 0.0F);
            set(3, -Mth.HALF_PI + headPitch, (right ? 0.5F : 0.1F) + headYaw, 0.0F, 0.0F);
            return;
        }
        boolean throwing = !striking && mob.isAggressive() && main.is(Items.TRIDENT);
        arm(2, Mth.cos(limb + Mth.PI) * speed, !(right ? main : mob.getOffhandItem()).isEmpty(), throwing && right, 0.05F, running);
        arm(3, Mth.cos(limb) * speed, !(right ? mob.getOffhandItem() : main).isEmpty(), throwing && !right, -0.05F, running);
    }

    private static void arm(int part, float swing, boolean holds, boolean throwing, float roll, boolean running) {
        float x = holds ? swing * 0.5F - 0.314F : swing;
        if (throwing) {
            set(part, x * 0.5F - Mth.PI, 0.0F, 0.0F, -0.2F);
        } else {
            set(part, x, 0.0F, roll, (running ? -1.2F : -0.25F) - 0.3F * Math.max(0.0F, -x));
        }
    }

    private static void set(int part, float x, float y, float z, float bend) {
        BASE[part][0] = x;
        BASE[part][1] = y;
        BASE[part][2] = z;
        BASE[part][3] = bend;
    }

    // ---- Ponerla en el dibujo

    // El cuerpo entero (inclinarse, girar, botar): después de que Minecraft lo gire hacia donde mira. Igual que Player Animator con un jugador
    public static void moveBody(LivingEntity entity, PoseStack pose, float partialTick, float weight) {
        Entry entry = DOUBLES.get(entity.getId());
        if (entry == null || !entry.posed) {
            return;
        }
        // (un bebé mide la mitad: su modelo se encoge después)
        float size = entity.isBaby() ? 0.5F : 1.0F;
        pose.scale(Mth.lerp(weight, 1.0F, at(entry, BODY, 6, partialTick)), Mth.lerp(weight, 1.0F, at(entry, BODY, 7, partialTick)),
                Mth.lerp(weight, 1.0F, at(entry, BODY, 8, partialTick)));
        pose.translate(at(entry, BODY, 0, partialTick) * weight * size, (at(entry, BODY, 1, partialTick) * weight + 0.7F) * size,
                at(entry, BODY, 2, partialTick) * weight * size);
        turn(entry, BODY, pose, partialTick, weight);
        pose.translate(0.0F, -0.7F * size, 0.0F);
    }

    private static void turn(Entry entry, int part, PoseStack pose, float partialTick, float weight) {
        pose.mulPose(Axis.ZP.rotation(at(entry, part, 5, partialTick) * weight));
        pose.mulPose(Axis.YP.rotation(at(entry, part, 4, partialTick) * weight));
        pose.mulPose(Axis.XP.rotation(at(entry, part, 3, partialTick) * weight));
    }

    // Las piezas: la postura que ya tuviera (cojear...) se mezcla con la del jugador según "weight"
    public static void pose(HumanoidModel<?> model, LivingEntity entity, float partialTick, float weight) {
        Entry entry = DOUBLES.get(entity.getId());
        if (entry == null || !entry.posed) {
            return;
        }
        part(entry, 0, model.head, partialTick, weight);
        part(entry, 1, model.body, partialTick, weight);
        part(entry, 2, model.rightArm, partialTick, weight);
        part(entry, 3, model.leftArm, partialTick, weight);
        part(entry, 4, model.rightLeg, partialTick, weight);
        part(entry, 5, model.leftLeg, partialTick, weight);
        model.hat.copyFrom(model.head);
    }

    private static void part(Entry entry, int i, ModelPart part, float t, float weight) {
        // (su sitio de siempre, el del modelo de este mob, más lo que lo mueva la animación)
        net.minecraft.client.model.geom.PartPose rest = part.getInitialPose();
        part.x = Mth.lerp(weight, part.x, rest.x + at(entry, i, 0, t));
        part.y = Mth.lerp(weight, part.y, rest.y + at(entry, i, 1, t));
        part.z = Mth.lerp(weight, part.z, rest.z + at(entry, i, 2, t));
        part.xRot = Mth.lerp(weight, part.xRot, at(entry, i, 3, t));
        part.yRot = Mth.lerp(weight, part.yRot, at(entry, i, 4, t));
        part.zRot = Mth.lerp(weight, part.zRot, at(entry, i, 5, t));
        part.xScale = Mth.lerp(weight, part.xScale, at(entry, i, 6, t));
        part.yScale = Mth.lerp(weight, part.yScale, at(entry, i, 7, t));
        part.zScale = Mth.lerp(weight, part.zScale, at(entry, i, 8, t));
        if (LIMBS[i] >= 0) {
            Bends.blend(LIMBS[i], weight, at(entry, i, 9, t), at(entry, i, 10, t));
        }
    }

    private static float wrap(float radians) {
        return Mth.wrapDegrees(radians * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    // Lo que lleva en la mano también tiene animación propia (la espada que gira en la muñeca, el hacha que se tumba...)
    public static void moveItem(LivingEntity entity, boolean left, PoseStack pose, float partialTick) {
        Entry entry = DOUBLES.get(entity.getId());
        if (entry == null || entry.mob != entity || !entry.posed) {
            return;
        }
        float t = Mth.lerp(partialTick, entry.weightO, entry.weight);
        if (t <= 0.0F) {
            return;
        }
        float weight = t * t * (3.0F - 2.0F * t);
        int item = left ? ITEMS + 1 : ITEMS;
        pose.scale(Mth.lerp(weight, 1.0F, at(entry, item, 6, partialTick)), Mth.lerp(weight, 1.0F, at(entry, item, 7, partialTick)),
                Mth.lerp(weight, 1.0F, at(entry, item, 8, partialTick)));
        pose.translate(at(entry, item, 0, partialTick) * weight / 16.0F, at(entry, item, 1, partialTick) * weight / 16.0F,
                at(entry, item, 2, partialTick) * weight / 16.0F);
        turn(entry, item, pose, partialTick, weight);
    }

    // Qué se dibuja en cada mano: al tensar el arco, el jugador lo pasa a la mano contraria (BowDraw de Comfy's Animations, por reflexión)
    public static ItemStack shownItem(LivingEntity entity, ItemStack stack, HumanoidArm arm) {
        Entry entry = DOUBLES.get(entity.getId());
        if (entry == null || entry.mob != entity || entry.weight < 1.0F || bowShown == null && bowShownAsked) {
            return stack;
        }
        try {
            if (!bowShownAsked) {
                bowShownAsked = true;
                if (!ModList.get().isLoaded("comfysanimations")) {
                    return stack;
                }
                bowShown = Class.forName("com.comfyghoster.comfysanimations.client.BowDraw").getMethod("shown", LivingEntity.class, ItemStack.class,
                        HumanoidArm.class);
            }
            return (ItemStack) bowShown.invoke(null, entry.twin, stack, arm);
        } catch (ReflectiveOperationException | LinkageError e) {
            bowShown = null;
            return stack;
        }
    }

    private static Method bowShown;
    private static boolean bowShownAsked;

    // Los modelos con segunda capa (el piglin zombificado): mangas y perneras, con su brazo y su pierna
    public static void copyOverlays(HumanoidModel<?> model) {
        if (model instanceof PlayerModel<?> player) {
            player.leftSleeve.copyFrom(player.leftArm);
            player.rightSleeve.copyFrom(player.rightArm);
            player.leftPants.copyFrom(player.leftLeg);
            player.rightPants.copyFrom(player.rightLeg);
            player.jacket.copyFrom(player.body);
        }
    }

    // ---- Las capas de los demás mods. Player Animator ya las ha creado al nacer el doble (una por jugador), pero cada mod las actualiza
    // recorriendo los jugadores DEL MUNDO, y el doble no está en él: aquí se llama a su "update", por su nombre

    // (state: el campo de la capa que lleva su estado, si no es ella misma la que se actualiza; method: cómo se llama el método)
    private record LayerId(String mod, String name, String state, String method, String config, String option) {
    }

    private static final LayerId[] LAYERS = {
            new LayerId("comfysanimations", "steps", null, "update", "com.comfyghoster.comfysanimations.Config", "PROCEDURAL_WALK"),
            new LayerId("comfysanimations", "flight", null, "update", null, null),
            new LayerId("comfysanimations", "feet_guard", null, "update", null, null),
            new LayerId("comfysanimations", "waist", null, "update", null, null),
            // (tensar el arco con las dos manos)
            new LayerId("comfysanimations", "bow_draw", "state", "tick", "com.comfyghoster.comfysanimations.Config", "BOW_DRAW") };
    private static final Map<String, Method> UPDATES = new HashMap<>();

    // Devuelve si están los pasos del jugador
    private static boolean addLayers(List<Runnable> out, AbstractClientPlayer twin) {
        boolean steps = false;
        for (LayerId id : LAYERS) {
            if (!ModList.get().isLoaded(id.mod())) {
                continue;
            }
            Object layer = PlayerAnimationAccess.getPlayerAssociatedData(twin).get(ResourceLocation.fromNamespaceAndPath(id.mod(), id.name()));
            if (layer != null && id.state() != null) {
                layer = field(layer, id.state());
            }
            Object target = layer;
            Method update = target == null ? null : UPDATES.computeIfAbsent(id.name(), name -> findUpdate(target.getClass(), id));
            if (update == null) {
                continue;
            }
            boolean asks = update.getParameterCount() == 1;
            java.util.function.BooleanSupplier option = asks ? option(id) : null;
            out.add(() -> {
                try {
                    if (asks) {
                        update.invoke(target, option.getAsBoolean());
                    } else {
                        update.invoke(target);
                    }
                } catch (IllegalAccessException | InvocationTargetException e) {
                    throw new IllegalStateException("Layer " + id.name() + " of " + id.mod() + " failed", e);
                }
            });
            steps |= id.name().equals("steps");
        }
        return steps;
    }

    private static Object field(Object layer, String name) {
        try {
            java.lang.reflect.Field field = layer.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(layer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Method findUpdate(Class<?> type, LayerId id) {
        for (Method method : type.getDeclaredMethods()) {
            Class<?>[] params = method.getParameterTypes();
            if (method.getName().equals(id.method()) && (params.length == 0 || params.length == 1 && params[0] == boolean.class)) {
                method.setAccessible(true);
                return method;
            }
        }
        ComfysScaryMonsters.LOGGER.warn("The animation layer {} of {} has changed: zombies and skeletons will not use it", id.name(), id.mod());
        return null;
    }

    // La opción del otro mod que enciende esa animación (si el jugador la apaga, los mobs tampoco la llevan)
    private static java.util.function.BooleanSupplier option(LayerId id) {
        if (id.config() != null) {
            try {
                Object value = Class.forName(id.config()).getField(id.option()).get(null);
                if (value instanceof net.neoforged.neoforge.common.ModConfigSpec.BooleanValue bool) {
                    return bool::get;
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin la opción: encendida)
            }
        }
        return () -> true;
    }

    // ---- Los duelos de Comfy's Combat y los movimientos de Comfy's Movements: sus clases MobAnimator y MobMoveAnimator ponen las animaciones
    // del jugador a un mob en la pila que les dé este mod (método "useStacks", si lo tienen: si no, siguen con lo suyo)
    private static void offerStacks() {
        if (offered) {
            return;
        }
        offered = true;
        offer("comfyscombat", "com.comfyghoster.comfyscombat.client.MobAnimator", mob -> stackOf(mob, true));
        offer("comfysmovements", "com.comfyghoster.comfysmovements.client.MobMoveAnimator", mob -> stackOf(mob, false));
    }

    private static void offer(String mod, String type, Function<Mob, AnimationStack> stacks) {
        if (!ModList.get().isLoaded(mod)) {
            return;
        }
        try {
            Class.forName(type).getMethod("useStacks", Function.class).invoke(null, stacks);
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysScaryMonsters.LOGGER.debug("{} does not take animation stacks for mobs; it keeps its own poses", mod);
        }
    }

    // La pila de ese mob (null = no es uno de los nuestros o no se puede ahora). Si pelea sin haberse dibujado todavía, su doble nace aquí
    private static AnimationStack stackOf(Mob mob, boolean duel) {
        if (!handles(mob) || !enabled() || mob.level() != level || level == null) {
            return null;
        }
        Entry entry = DOUBLES.get(mob.getId());
        if (entry == null || entry.mob != mob) {
            if (DOUBLES.size() >= MAX || distance(Minecraft.getInstance(), mob) > NEAR) {
                return null;
            }
            entry = new Entry(mob, level);
            DOUBLES.put(mob.getId(), entry);
        }
        return duel ? entry.duel : entry.moves;
    }

    // Para las pruebas: su doble y cuánto se ve
    static Entry entry(LivingEntity entity) {
        return DOUBLES.get(entity.getId());
    }

    // Al salir del mundo o cambiar de dimensión: cada doble guarda el mundo entero
    public static void clear() {
        DOUBLES.clear();
        WANTED.clear();
        level = null;
        Bends.clear();
    }
}
