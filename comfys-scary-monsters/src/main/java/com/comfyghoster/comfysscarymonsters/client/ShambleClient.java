package com.comfyghoster.comfysscarymonsters.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfysscarymonsters.ClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.fml.ModList;

// El caminar de MUERTO VIVIENTE de los zombis, como en las películas: cojeando. Cada zombi es distinto (sale de su UUID, así que es
// siempre el mismo zombi con la misma cojera, en todos los ordenadores):
// - una pierna mala (la derecha o la izquierda): casi no se dobla, va girada hacia fuera y se arrastra; la buena da el paso rápido
// - al apoyarse en la pierna mala el cuerpo se hunde y se ladea hacia ese lado (el "tropezón" de cada paso)
// - encorvado hacia delante (sobre las caderas), con la cabeza caída hacia un lado, bamboleándose, y algún tirón brusco de cuello
// - los brazos: si te persigue, estirados hacia ti pero desiguales (uno más alto) y agarrando el aire; si no, colgando muertos, con
//   un balanceo flojo y retrasado (en algunos, un brazo ni se mueve)
// Solo cambia el dibujo (no la velocidad). No se usa con los bebés (corren), nadando, montados, gateando, en las animaciones del mod
// (rugir, abalanzarse...) ni en los duelos de Comfy's Combat (Mob Player Animator); se apaga con la opción zombieShamble
public final class ShambleClient {
    // Cuánto se encorva (grados hacia delante, sobre las caderas) andando y quieto
    private static final float HUNCH_WALK = 16.0F;
    private static final float HUNCH_IDLE = 9.0F;
    // La altura de las caderas (bloques): de ahí se dobla el cuerpo
    private static final float HIP = 0.75F;

    private static boolean mpaResolved;
    private static Method mpaLayer;
    private static Method stackActive;

    private ShambleClient() {
    }

    // ¿Lleva este zombi el caminar de muerto viviente? (sin contar gatear ni las animaciones del mod: eso lo mira quien llama)
    public static boolean applies(LivingEntity entity) {
        if (!(entity instanceof Zombie zombie) || !ClientConfig.ZOMBIE_SHAMBLE.get()) {
            return false;
        }
        return zombie.isAlive() && !zombie.isBaby() && !zombie.isPassenger() && !zombie.isInWater() && !zombie.isVisuallySwimming()
                && !zombie.isFallFlying() && !animatedByCombat(zombie) && !posedByCombat(zombie);
    }

    // ---- Su "personalidad" (de su UUID): qué pierna cojea, hacia dónde cae la cabeza, cómo lleva los brazos y cuánto se tambalea

    private static long seed(LivingEntity entity) {
        return entity.getUUID().getLeastSignificantBits() ^ entity.getUUID().getMostSignificantBits();
    }

    // +1 = cojea de la pierna derecha; -1 = de la izquierda
    private static float badSide(LivingEntity entity) {
        return (seed(entity) & 1L) == 0 ? 1.0F : -1.0F;
    }

    // Hacia dónde cae la cabeza (+1 derecha, -1 izquierda)
    private static float headSide(LivingEntity entity) {
        return ((seed(entity) >>> 1) & 1L) == 0 ? 1.0F : -1.0F;
    }

    // 0 = los dos brazos se balancean; 1 = el brazo derecho cuelga muerto; 2 = el izquierdo
    private static int deadArm(LivingEntity entity) {
        return (int) Math.floorMod(seed(entity) >>> 2, 3L);
    }

    // Cuánto se tambalea (0,75 a 1,3)
    private static float wobble(LivingEntity entity) {
        return 0.75F + ((seed(entity) >>> 8) & 255L) / 255.0F * 0.55F;
    }

    // ---- El paso cojo, por fases (p va de 0 a 1 en cada zancada completa, al ritmo de lo que avanza: los pies no patinan)
    //  0,00-0,45  la pierna mala sale de atrás y se arrastra hacia delante, despacio y abriéndose en arco (no se dobla), mientras el
    //             cuerpo se levanta por el otro lado para poder pasarla
    //  0,45-1,00  carga el peso en la pierna mala: el cuerpo se hunde, se ladea hacia ella y cae hacia delante (el esfuerzo), la cabeza
    //             se descuelga... y la pierna buena da un paso corto y rápido (0,55-1,00), como recuperando el equilibrio
    // De vez en cuando, un tropezón: se va hacia delante y abre los brazos para no caerse
    // (goodKnee: lo que se dobla la rodilla de la pierna buena; la mala casi no se dobla: cede un poco al cargar el peso)
    private record Gait(float goodLeg, float goodKnee, float badLeg, float badKnee, float badOut, float roll, float dip, float lurch, float headDrop, float stumble,
            float stumbleSide) {
    }

    // Cuánto anda (0 quieto, 1 andando del todo)
    private static float walking(LivingEntity entity, float partialTick) {
        return Mth.clamp(entity.walkAnimation.speed(partialTick) * 2.4F, 0.0F, 1.0F);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    private static Gait gait(LivingEntity entity, float partialTick) {
        float walk = walking(entity, partialTick);
        float wob = wobble(entity);
        float bad = badSide(entity);
        float cycle = entity.walkAnimation.position(partialTick) * 0.6662F / Mth.TWO_PI;
        float p = cycle - Mth.floor(cycle);

        float good;
        float goodKnee = 0.0F;
        float badLeg;
        float badOut;
        float hike;
        float load;
        if (p < 0.45F) {
            // La mala, de atrás adelante arrastrándose (empieza muy despacio) y abriéndose en arco; la buena, apoyada, va quedando atrás
            float t = p / 0.45F;
            badLeg = Mth.lerp(t * t, 0.62F, -0.15F);
            badOut = Mth.sin(t * Mth.PI) * 0.3F;
            good = Mth.lerp(p / 0.55F, -0.45F, 0.6F);
            hike = Mth.sin(t * Mth.PI);
            load = 0.0F;
        } else {
            // La mala, apoyada, va quedando atrás; la buena espera un momento y luego da su paso corto y rápido
            float t = (p - 0.45F) / 0.55F;
            badLeg = Mth.lerp(t, -0.15F, 0.62F);
            badOut = 0.0F;
            if (p < 0.55F) {
                good = Mth.lerp(p / 0.55F, -0.45F, 0.6F);
            } else {
                float s = (p - 0.55F) / 0.45F;
                // (la rodilla se dobla al pasar el pie por el aire, y el muslo sube lo justo para que el pie no se hunda)
                goodKnee = 0.95F * Mth.sin(s * Mth.PI);
                good = Mth.lerp(ease(s), 0.6F, -0.45F) - 0.2F * Mth.sin(s * Mth.PI) - 0.4F * goodKnee;
            }
            hike = 0.0F;
            load = Mth.sin(t * Mth.PI);
        }

        float roll = (-bad * 5.0F * hike + bad * 9.0F * load) * walk * wob;
        float dip = (0.075F * load * load - 0.02F * hike) * walk * wob;
        float lurch = 8.0F * load * load * walk;
        float headDrop = 0.2F * load * walk;

        // El tropezón: en algunos ratos de ~4,5 s (según el zombi), durante 14 ticks
        float time = entity.tickCount + partialTick;
        long slot = (long) Math.floor(time / 90.0F);
        long h = (slot * 0xD1B54A32D192ED03L) ^ seed(entity);
        h ^= h >>> 31;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 29;
        float stumble = 0.0F;
        float side = ((h >>> 5) & 1L) == 0 ? 1.0F : -1.0F;
        float within = time - slot * 90.0F - (h >>> 8 & 31L);
        if ((h & 3L) == 0L && walk > 0.3F && within >= 0.0F && within < 14.0F) {
            float t = within / 14.0F;
            stumble = (t < 0.25F ? ease(t / 0.25F) : 1.0F - ease((t - 0.25F) / 0.75F)) * walk;
        }
        lurch += 13.0F * stumble;
        dip += 0.07F * stumble;
        roll += side * 7.0F * stumble;
        float badKnee = 0.05F + (0.22F * load + 0.12F * hike) * walk;
        return new Gait(good * walk, 0.1F + goodKnee * walk, badLeg * walk, badKnee, badOut * walk, roll, dip, lurch, headDrop, stumble, side);
    }

    // Cuánto se encorva ahora (grados): lo normal, más lo que cae hacia delante en cada paso y en los tropezones
    private static float hunchDegrees(float walk, Gait gait) {
        return Mth.lerp(walk, HUNCH_IDLE, HUNCH_WALK) + gait.lurch();
    }

    // Antes de girar el modelo hacia donde mira: lo encorva sobre las caderas, lo ladea y lo hunde según el paso
    // (amount: cuánto cojea ahora; el resto lo ponen las animaciones del jugador, ver MobDoubles)
    public static void leanBody(LivingEntity entity, PoseStack poseStack, float partialTick, float amount) {
        float walk = walking(entity, partialTick);
        Gait gait = gait(entity, partialTick);
        float time = entity.tickCount + partialTick;
        float wob = wobble(entity);
        // (y quieto también se balancea un poco, como si no se sostuviera bien)
        float roll = (gait.roll() + Mth.sin(time * 0.045F + seed(entity) % 7) * 2.5F * wob) * amount;
        float facing = 180.0F - MobAnimClient.renderBodyYaw(entity, partialTick);
        poseStack.translate(0.0F, -gait.dip() * amount, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(facing));
        poseStack.translate(0.0F, HIP, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(-hunchDegrees(walk, gait) * amount));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
        poseStack.translate(0.0F, -HIP, 0.0F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing));
    }

    // Después de que Minecraft coloque las piezas: piernas cojas, cabeza caída y brazos
    public static void pose(HumanoidModel<?> model, LivingEntity entity, float partialTick) {
        float walk = walking(entity, partialTick);
        Gait gait = gait(entity, partialTick);
        float time = entity.tickCount + partialTick;
        float wob = wobble(entity);
        float bad = badSide(entity);
        float hunch = hunchDegrees(walk, gait) * Mth.DEG_TO_RAD;

        // Piernas: verticales pese al encorvado (se dobla por las caderas)
        net.minecraft.client.model.geom.ModelPart badLeg = bad > 0 ? model.rightLeg : model.leftLeg;
        net.minecraft.client.model.geom.ModelPart goodLeg = bad > 0 ? model.leftLeg : model.rightLeg;
        goodLeg.xRot = -hunch + gait.goodLeg();
        goodLeg.yRot = 0.0F;
        goodLeg.zRot = -bad * 0.03F;
        // La mala: rígida, con la punta del pie hacia fuera y abriéndose en arco al pasar
        badLeg.xRot = -hunch + gait.badLeg();
        badLeg.yRot = bad * 0.32F;
        badLeg.zRot = bad * (0.06F + gait.badOut());
        Bends.blend(bad > 0 ? Bends.LEFT_LEG : Bends.RIGHT_LEG, 1.0F, gait.goodKnee());
        Bends.blend(bad > 0 ? Bends.RIGHT_LEG : Bends.LEFT_LEG, 1.0F, gait.badKnee());

        // Cabeza: caída hacia un lado, mirando al frente (contra el encorvado) y bamboleándose; se descuelga al cargar el peso en la mala;
        // de vez en cuando, un tirón de cuello
        float lol = headSide(entity);
        float twitch = twitch(entity, time);
        model.head.zRot = lol * (0.28F + 0.08F * Mth.sin(time * 0.06F)) * wob + twitch * 0.35F;
        model.head.xRot = model.head.xRot - hunch * 0.7F + 0.06F * Mth.sin(time * 0.05F + 1.3F) + gait.headDrop();
        model.head.yRot = model.head.yRot + twitch * 0.25F;
        model.hat.copyFrom(model.head);

        // Brazos: en pleno golpe, los de Minecraft (el zarpazo, con los codos encogidos al coger impulso y estirados al dar); si no, los nuestros
        if (model.attackTime > 0.0F) {
            float cocked = -1.1F * Mth.sin(Math.max(0.0F, 1.0F - model.attackTime * 1.6F) * Mth.PI) - 0.15F;
            Bends.blend(Bends.RIGHT_ARM, 1.0F, cocked);
            Bends.blend(Bends.LEFT_ARM, 1.0F, cocked);
            return;
        }
        boolean chasing = entity instanceof Mob mob && mob.isAggressive();
        int dead = deadArm(entity);
        float grasp = Mth.sin(time * 0.22F) * 0.12F;
        // En un tropezón los brazos se abren y se adelantan (para no caerse)
        float flail = gait.stumble();
        if (chasing) {
            // Estirados hacia ti (contra el encorvado), desiguales y agarrando el aire; con cada paso cojo suben y bajan
            float bob = 0.12F * gait.headDrop();
            model.rightArm.xRot = -Mth.HALF_PI - 0.12F - hunch + grasp + bob + (dead == 1 ? 0.55F : 0.0F) - 0.3F * flail;
            model.leftArm.xRot = -Mth.HALF_PI + 0.22F - hunch - grasp * 0.8F + bob + (dead == 2 ? 0.55F : 0.0F) - 0.3F * flail;
            model.rightArm.yRot = -0.12F + 0.05F * Mth.sin(time * 0.17F);
            model.leftArm.yRot = 0.16F + 0.05F * Mth.sin(time * 0.15F + 2.0F);
            model.rightArm.zRot = 0.05F + 0.5F * flail;
            model.leftArm.zRot = -0.05F - 0.5F * flail;
            // Los codos: uno más doblado que el otro, y se cierran al agarrar el aire
            Bends.blend(Bends.RIGHT_ARM, 1.0F, -0.38F - grasp * 1.4F - (dead == 1 ? 0.35F : 0.0F));
            Bends.blend(Bends.LEFT_ARM, 1.0F, -0.5F + grasp * 1.4F - (dead == 2 ? 0.35F : 0.0F));
        } else {
            // Colgando muertos, algo por delante del cuerpo (el encorvado los adelanta un poco), con un balanceo flojo y retrasado
            float lag = (gait.goodLeg() - gait.badLeg()) * 0.2F;
            float sway = Mth.sin(time * 0.05F) * 0.05F;
            model.rightArm.xRot = hunch * 0.7F + (dead == 1 ? 0.0F : lag * bad) + sway - 0.7F * flail;
            model.leftArm.xRot = hunch * 0.7F + (dead == 2 ? 0.0F : -lag * bad) - sway - 0.7F * flail;
            model.rightArm.yRot = 0.0F;
            model.leftArm.yRot = 0.0F;
            // El brazo muerto, algo separado y colgando del hombro hundido
            model.rightArm.zRot = (dead == 1 ? 0.14F : 0.05F) + 0.6F * flail;
            model.leftArm.zRot = (dead == 2 ? -0.14F : -0.05F) - 0.6F * flail;
            // Los codos: flojos; el del brazo muerto cuelga recto
            Bends.blend(Bends.RIGHT_ARM, 1.0F, (dead == 1 ? -0.06F : -0.32F - 0.6F * Math.max(0.0F, -lag * bad)) - 0.7F * flail);
            Bends.blend(Bends.LEFT_ARM, 1.0F, (dead == 2 ? -0.06F : -0.32F - 0.6F * Math.max(0.0F, lag * bad)) - 0.7F * flail);
        }
    }

    // Tirones bruscos de cuello, de vez en cuando (0 casi siempre; ±1 un instante)
    private static float twitch(LivingEntity entity, float time) {
        long slot = (long) Math.floor(time / 23.0F);
        long h = (slot * 0x9E3779B97F4A7C15L) ^ seed(entity);
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        if ((h & 7L) != 0L) {
            return 0.0F;
        }
        float within = time - slot * 23.0F;
        if (within > 6.0F) {
            return 0.0F;
        }
        float sign = ((h >>> 3) & 1L) == 0 ? 1.0F : -1.0F;
        // Sale de golpe y vuelve despacio
        float t = within / 6.0F;
        return sign * (t < 0.15F ? t / 0.15F : 1.0F - (t - 0.15F) / 0.85F);
    }

    // ---- Sin Mob Player Animator, Comfy's Combat pone al zombi posturas sencillas al golpear, cubrirse o esquivar (DuelClient). Este caminar
    // va después y movía los brazos otra vez: el golpe no se veía. Mientras dura una, se le deja
    private static boolean duelResolved;
    private static Method duelPosing;

    static boolean posedByCombat(Mob mob) {
        if (!duelResolved) {
            duelResolved = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    duelPosing = Class.forName("com.comfyghoster.comfyscombat.client.DuelClient").getMethod("isPosing", int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    duelPosing = null;
                }
            }
        }
        if (duelPosing == null) {
            return false;
        }
        try {
            return (Boolean) duelPosing.invoke(null, mob.getId());
        } catch (ReflectiveOperationException | RuntimeException e) {
            duelPosing = null;
            return false;
        }
    }

    // ¿Le está poniendo Comfy's Combat una animación (duelos) con Mob Player Animator? Entonces se deja la suya
    private static boolean animatedByCombat(Mob mob) {
        if (!mpaResolved) {
            mpaResolved = true;
            if (ModList.get().isLoaded("mobplayeranimator")) {
                try {
                    mpaLayer = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationAccess").getMethod("getMobAnimLayer", Mob.class);
                    stackActive = Class.forName("dev.kosmx.playerAnim.api.layered.AnimationStack").getMethod("isActive");
                } catch (ReflectiveOperationException | LinkageError e) {
                    mpaLayer = null;
                }
            }
        }
        if (mpaLayer == null) {
            return false;
        }
        try {
            Object stack = mpaLayer.invoke(null, mob);
            return stack != null && Boolean.TRUE.equals(stackActive.invoke(stack));
        } catch (ReflectiveOperationException | RuntimeException e) {
            // (no volver a probar: fallaría en cada fotograma)
            mpaLayer = null;
            return false;
        }
    }
}
