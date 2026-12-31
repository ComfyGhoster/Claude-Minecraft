package com.comfyghoster.comfysscarymonsters.client;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;

// Zombis que gatean (lado del cliente: cómo se DIBUJAN). El servidor solo les pone la postura "tumbado" (Pose.SWIMMING);
// aquí: (1) se tumba el cuerpo entero poco a poco (caída de ~1/4 s) y (2) se colocan brazos, piernas y cabeza.
//
// Ejes del modelo (en "píxeles" de la skin, 16 = 1 bloque): Y hacia abajo (de la cabeza a los pies), Z hacia la espalda.
// Tumbado boca abajo, la cara mira al suelo, la "Y del modelo" apunta hacia delante (hacia donde avanza) y la Z hacia arriba.
// Por eso, tumbado: xRot de un brazo = subirlo/bajarlo respecto al suelo, zRot = barrerlo por el suelo (como al nadar a braza).
public final class CrawlClient {
    // Cuánto avanza la caída por tick (0,2 → 5 ticks = 1/4 de segundo)
    private static final float FALL_STEP = 0.2F;
    // Altura a la que queda el centro del cuerpo tumbado (en bloques): el pecho roza el suelo
    private static final float LIE_HEIGHT = 0.14F;
    // Brazo estirado hacia delante, apoyado en el suelo (un pelín hacia abajo, lo justo para que la mano toque el suelo)
    private static final float ARM_REACH = -Mth.PI + 0.19F;
    private static final float TWO_PI = Mth.TWO_PI;

    // Progreso de la caída de cada mob dibujado: [anterior, actual], de 0 (de pie) a 1 (tumbado)
    private static final Map<LivingEntity, float[]> PROGRESS = new WeakHashMap<>();

    private CrawlClient() {
    }

    // Al salir del mundo (los números de los mobs se repiten de un mundo a otro: el nuevo heredaría la postura del viejo)
    public static void clear() {
        PROGRESS.clear();
    }

    // ¿El servidor lo ha tumbado?
    private static boolean wantsCrawl(LivingEntity entity) {
        return entity instanceof Mob && entity.hasPose(Pose.SWIMMING) && !entity.isBaby();
    }

    // Cada tick del cliente: avanza (o deshace) la caída de cada mob conocido
    public static void tick() {
        Iterator<Map.Entry<LivingEntity, float[]>> it = PROGRESS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, float[]> entry = it.next();
            LivingEntity entity = entry.getKey();
            if (entity == null || entity.isRemoved() || entity.level() != net.minecraft.client.Minecraft.getInstance().level) {
                it.remove();
                continue;
            }
            float[] p = entry.getValue();
            p[0] = p[1];
            p[1] = Mth.clamp(p[1] + (wantsCrawl(entity) ? FALL_STEP : -FALL_STEP), 0.0F, 1.0F);
        }
    }

    // Progreso de la caída en este fotograma (0 = de pie, 1 = tumbado). Lo llama el mixin para cada mob humanoide que se dibuja
    public static float progress(LivingEntity entity, float partialTick) {
        float[] p = PROGRESS.get(entity);
        if (p == null) {
            // La primera vez que lo vemos: si ya estaba tumbado (p. ej. al cargar el mundo) aparece ya en el suelo, sin caer
            float start = wantsCrawl(entity) ? 1.0F : 0.0F;
            p = new float[] { start, start };
            PROGRESS.put(entity, p);
        }
        float t = Mth.lerp(partialTick, p[0], p[1]);
        // Curva suave: empieza y acaba despacio
        return t * t * (3.0F - 2.0F * t);
    }

    // ¿Está (aunque sea a medias) en la animación de gatear? Para pedirle a EMF que no lo anime
    public static boolean isPosed(Object entity) {
        float[] p = entity instanceof LivingEntity living ? PROGRESS.get(living) : null;
        return p != null && (p[0] > 0.0F || p[1] > 0.0F);
    }

    // Tumba el cuerpo entero. Se aplica justo ANTES de que Minecraft gire el modelo hacia donde mira el mob.
    // Queremos: girar hacia donde mira → tumbar hacia delante → desplazar. Como el giro lo pone Minecraft después,
    // lo "deshacemos" al final (girar, tumbar, desplazar, des-girar): así el giro de Minecraft queda en su sitio
    public static void tiltBody(LivingEntity entity, PoseStack poseStack, float partialTick, float amount) {
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float facing = 180.0F - bodyYaw;
        poseStack.mulPose(Axis.YP.rotationDegrees(facing));
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F * amount));
        // Tumbado, los pies quedarían donde estaba el mob y la cabeza 2 bloques por delante: lo centramos (1 bloque atrás)
        // y lo subimos lo justo para que el pecho quede sobre el suelo (mismos números que usa Minecraft con el jugador)
        poseStack.translate(0.0F, -1.0F * amount, LIE_HEIGHT * amount);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing));
    }

    // Coloca las piezas al gatear. Se llama justo después de que Minecraft (o el zombi) las haya colocado a su manera, y
    // mezcla su postura con la nuestra según "amount" (así la caída es suave también para brazos y piernas)
    public static void poseModel(HumanoidModel<?> model, LivingEntity entity, float partialTick, float amount) {
        float limb = entity.walkAnimation.position(partialTick);
        float speed = Math.min(1.0F, entity.walkAnimation.speed(partialTick));
        float age = entity.tickCount + partialTick;
        float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot) - bodyYaw);
        float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());

        // 0 = quieto, 1 = avanzando (a gatas se mueve despacio: por eso se multiplica)
        float moving = Mth.clamp(speed * 3.0F, 0.0F, 1.0F);
        // Fase del ciclo de brazadas: va con lo que avanza, así los brazos "tiran" al ritmo del movimiento
        float phase = limb * 0.9F;

        poseArm(model.rightArm, phase, moving, age, -1.0F, amount);
        poseArm(model.leftArm, phase + Mth.PI, moving, age, 1.0F, amount);

        // Piernas: arrastradas, algo abiertas; los pies se levantan un poco al ritmo de las brazadas
        float sway = moving * 0.12F * Mth.sin(phase);
        blend(model.rightLeg, amount, 0.1F + Math.max(0.0F, Mth.sin(phase)) * 0.25F * moving, 0.0F, 0.12F + sway);
        blend(model.leftLeg, amount, 0.1F + Math.max(0.0F, Mth.sin(phase + Mth.PI)) * 0.25F * moving, 0.0F, -0.12F + sway);

        // Las rodillas: el pie que se levanta, más doblado (arrastra las piernas, no se desliza como una tabla)
        Bends.blend(Bends.RIGHT_LEG, amount, 0.15F + 0.5F * Math.max(0.0F, Mth.sin(phase)) * moving);
        Bends.blend(Bends.LEFT_LEG, amount, 0.15F + 0.5F * Math.max(0.0F, Mth.sin(phase + Mth.PI)) * moving);

        // Cuerpo recto
        blend(model.body, amount, 0.0F, 0.0F, 0.0F);

        // Cabeza levantada mirando al frente. Tumbado, girar la cabeza a los lados es girarla sobre el eje Z
        float headUp = -1.35F + Mth.clamp(pitch * Mth.DEG_TO_RAD, -0.4F, 0.4F) * 0.5F;
        float headTurn = Mth.clamp(-headYaw * Mth.DEG_TO_RAD * 0.7F, -1.0F, 1.0F);
        blend(model.head, amount, headUp, 0.0F, headTurn);
        model.hat.copyFrom(model.head);
    }

    // Un brazo. side: -1 derecho, +1 izquierdo (para que "hacia fuera" sea hacia su lado).
    // Avanzando: mano apoyada delante → la arrastra hacia el costado (tira del cuerpo) → la levanta y la vuelve a llevar delante.
    // Quieto: los dos brazos estirados hacia delante, arañando el suelo
    private static void poseArm(ModelPart arm, float phase, float moving, float age, float side, float amount) {
        float u = phase / TWO_PI;
        u -= Mth.floor(u);
        float sweep;
        float lift;
        if (u < 0.6F) {
            sweep = u / 0.6F;
            lift = 0.0F;
        } else {
            float k = (u - 0.6F) / 0.4F;
            sweep = 1.0F - k;
            lift = Mth.sin(Mth.PI * k);
        }
        float movingX = ARM_REACH - lift * 0.55F;
        float movingZ = 0.15F + sweep * 1.0F;
        float idleX = ARM_REACH - 0.25F - 0.12F * Math.max(0.0F, Mth.sin(age * 0.18F + side * 1.3F));
        float idleZ = 0.3F + 0.08F * Mth.sin(age * 0.25F + side);
        float x = Mth.lerp(moving, idleX, movingX);
        float z = side * Mth.lerp(moving, idleZ, movingZ);
        blend(arm, amount, x, 0.0F, z);
        // El codo: casi recto al apoyar la mano delante, se dobla hacia fuera al tirar del cuerpo (la mano se queda en el suelo)
        float elbow = Mth.lerp(moving, 0.25F, 0.2F + 0.95F * sweep);
        Bends.blend(side < 0.0F ? Bends.RIGHT_ARM : Bends.LEFT_ARM, amount, side * Mth.HALF_PI, elbow);
    }

    // Mezcla la rotación actual de la pieza con la nuestra (también la usa RoarClient)
    static void blend(ModelPart part, float amount, float x, float y, float z) {
        part.xRot = Mth.lerp(amount, part.xRot, x);
        part.yRot = Mth.lerp(amount, part.yRot, y);
        part.zRot = Mth.lerp(amount, part.zRot, z);
    }
}
