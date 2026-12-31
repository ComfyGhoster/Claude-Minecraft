package com.comfyghoster.comfysscarymonsters.client;

import static com.comfyghoster.comfysscarymonsters.client.MobAnimClient.smooth;

import com.comfyghoster.comfysscarymonsters.attack.LungeGoal;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// Posturas de ataque: abalanzarse, agarrar y tambalearse.
// Recordatorio de ángulos (de pie): xRot negativo en un brazo = levantarlo hacia delante; zRot positivo en el brazo derecho
// (negativo en el izquierdo) = abrirlo hacia fuera; yRot negativo en el derecho (positivo en el izquierdo) = cerrarlo hacia
// dentro cuando está hacia delante; xRot negativo en la cabeza = mirar arriba
public final class AttackPoses {
    private static final float WINDUP = LungeGoal.WINDUP_TICKS;

    private AttackPoses() {
    }

    // ---- Abalanzarse: se agacha (brazos atrás, como cogiendo impulso) y salta con los brazos por delante

    private static float lungeWindup(float t) {
        return t < WINDUP ? smooth(t / WINDUP) : 1.0F - smooth((t - WINDUP) / 2.0F);
    }

    private static float lungeLeap(float t) {
        return t < WINDUP ? 0.0F : smooth((t - WINDUP) / 2.0F);
    }

    // Agachado -25° y, al lanzarse, casi tumbado en el aire (-70°: vuela "en plancha" hacia ti)
    static float lungeLean(float t) {
        return -25.0F * lungeWindup(t) - 70.0F * lungeLeap(t);
    }

    static void lunge(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float w = lungeWindup(t);
        float l = lungeLeap(t);
        float age = entity.tickCount + partialTick;
        if (w > 0.0F) {
            // Inclinado hacia delante: la cabeza mira arriba para no perderte de vista
            CrawlClient.blend(model.head, w, -0.35F, 0.0F, 0.0F);
            CrawlClient.blend(model.rightArm, w, 0.5F, 0.0F, 0.25F);
            CrawlClient.blend(model.leftArm, w, 0.5F, 0.0F, -0.25F);
            CrawlClient.blend(model.rightLeg, w, -0.35F, 0.0F, 0.0F);
            CrawlClient.blend(model.leftLeg, w, 0.25F, 0.0F, 0.0F);
            Bends.blend(Bends.RIGHT_ARM, w, -0.9F);
            Bends.blend(Bends.LEFT_ARM, w, -0.9F);
            Bends.blend(Bends.RIGHT_LEG, w, 0.75F);
            Bends.blend(Bends.LEFT_LEG, w, 0.55F);
        }
        if (l > 0.0F) {
            // Con el cuerpo casi tumbado: brazos estirados por delante de la cabeza (garras abiertas), cabeza levantada
            // mirándote y piernas estiradas detrás agitándose
            float flutter = 0.15F * Mth.sin(age * 1.6F);
            CrawlClient.blend(model.head, l, -1.1F, 0.0F, 0.0F);
            CrawlClient.blend(model.rightArm, l, -2.9F, 0.0F, 0.2F);
            CrawlClient.blend(model.leftArm, l, -2.9F, 0.0F, -0.2F);
            CrawlClient.blend(model.rightLeg, l, flutter, 0.0F, 0.1F);
            CrawlClient.blend(model.leftLeg, l, -flutter, 0.0F, -0.1F);
            Bends.blend(Bends.RIGHT_ARM, l, -0.25F);
            Bends.blend(Bends.LEFT_ARM, l, -0.4F);
            Bends.blend(Bends.RIGHT_LEG, l, 0.45F + 2.0F * flutter);
            Bends.blend(Bends.LEFT_LEG, l, 0.45F - 2.0F * flutter);
        }
    }

    // ---- Agarrar: montado encima de tu cabeza, inclinado hacia delante (girando sobre sus caderas), con los brazos
    //      bajando a taparte la cara, las piernas a los lados de tu cabeza y mordiendo.
    //      Ángulos relativos al cuerpo inclinado 40°: brazos 28° hacia delante y algo hacia dentro → las manos quedan
    //      delante de tus ojos; piernas 10° hacia atrás y abiertas 31° → bajan por los lados de tu cabeza hasta tu pecho

    //      No se queda quieto: entre mordisco y mordisco te araña la cara alternando los brazos (uno coge impulso mientras
    //      el otro golpea) y sacude la cabeza; en cada MORDISCO (cuando el servidor te hace daño: el primero a los 12 ticks
    //      y luego cada grabBiteSeconds) se echa atrás con los dos brazos arriba y cae de golpe sobre tu cara mordiendo

    // El servidor da el primer mordisco a los 12 ticks del agarre (GrabManager) y luego uno cada grabBiteSeconds
    private static final float FIRST_BITE = 12.0F;
    // Ticks que tarda en coger impulso antes del mordisco y en volver después
    private static final float BITE_WINDUP = 6.0F;
    private static final float BITE_IMPACT = 4.0F;

    // Distancia (en ticks, con signo) al mordisco más cercano: negativo = todavía no ha llegado
    private static float toNearestBite(float t) {
        float interval = Math.max(5.0F, (float) Math.floor(com.comfyghoster.comfysscarymonsters.Config.GRAB_BITE_SECONDS.get() * 20.0));
        if (t < FIRST_BITE) {
            return t - FIRST_BITE;
        }
        float k = Math.round((t - FIRST_BITE) / interval);
        return t - (FIRST_BITE + k * interval);
    }

    // Peso de "coger impulso" (0..1, sube justo antes del mordisco) y de "impacto" (1..0 justo después)
    private static float biteWindup(float d) {
        return d >= -BITE_WINDUP && d < 0.0F ? smooth((d + BITE_WINDUP) / BITE_WINDUP) : 0.0F;
    }

    private static float biteImpact(float d) {
        return d >= 0.0F && d < BITE_IMPACT ? 1.0F - d / BITE_IMPACT : 0.0F;
    }

    static float grabLean(float t) {
        float d = toNearestBite(t);
        // Se balancea sobre tu cabeza y, al morder, se echa atrás y cae hacia delante
        float rock = 5.0F * Mth.sin(t * 0.5F);
        float bite = 12.0F * biteWindup(d) - 10.0F * biteImpact(d);
        return (-40.0F + rock + bite) * smooth(t / 4.0F);
    }

    static void grab(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float g = smooth(t / 4.0F);
        float age = entity.tickCount + partialTick;
        float d = toNearestBite(t);
        float windup = biteWindup(d);
        float impact = biteImpact(d);
        // Mientras prepara el mordisco no araña
        float clawing = 1.0F - Math.max(windup, impact);

        // Arañazos alternos: el brazo se aparta de tu cara (hacia delante y hacia fuera) y vuelve de golpe
        float swingRight = Math.max(0.0F, Mth.sin(age * 0.8F)) * clawing;
        float swingLeft = Math.max(0.0F, Mth.sin(age * 0.8F + Mth.PI)) * clawing;
        // Mordisco: los dos brazos arriba (impulso) y abajo de golpe contra tu cara (impacto)
        float bothUp = -0.8F * windup + 0.15F * impact;
        // Brazos en reposo: −0,75 (casi verticales en el mundo, con el cuerpo inclinado 40°) y cerrados hacia dentro 0,45:
        // así las manos quedan ~30 cm delante de tus ojos y en el centro de la pantalla (comprobado con capturas)
        CrawlClient.blend(model.rightArm, g, -0.75F - 0.6F * swingRight + bothUp, 0.0F, -0.45F + 0.4F * swingRight + 0.3F * windup);
        CrawlClient.blend(model.leftArm, g, -0.75F - 0.6F * swingLeft + bothUp, 0.0F, 0.45F - 0.4F * swingLeft - 0.3F * windup);
        // Piernas apretando a los lados de tu cabeza, pataleando un poco
        float kick = 0.12F * Mth.sin(age * 0.9F);
        CrawlClient.blend(model.rightLeg, g, 0.17F + kick, 0.0F, 0.55F);
        CrawlClient.blend(model.leftLeg, g, 0.17F - kick, 0.0F, -0.55F);
        // (los codos se encogen al coger impulso y se estiran al arañar; las pantorrillas se cierran contra ti)
        Bends.blend(Bends.RIGHT_ARM, g, -0.35F - 0.6F * swingRight - 0.5F * windup);
        Bends.blend(Bends.LEFT_ARM, g, -0.35F - 0.6F * swingLeft - 0.5F * windup);
        Bends.blend(Bends.RIGHT_LEG, g, 0.35F - kick);
        Bends.blend(Bends.LEFT_LEG, g, 0.35F + kick);
        CrawlClient.blend(model.body, g, 0.0F, 0.0F, 0.06F * Mth.sin(age * 1.1F));
        // Cabeza: mirando hacia abajo, a tu cabeza, sacudiéndose; al morder se echa atrás y baja de golpe
        float gnaw = 0.6F + 0.15F * Math.max(0.0F, Mth.sin(age * 0.7F)) * clawing;
        float headPitch = gnaw - 0.55F * windup + 0.45F * impact;
        CrawlClient.blend(model.head, g, headPitch, 0.25F * Mth.sin(age * 0.9F) * clawing, 0.15F * Mth.sin(age * 1.3F));
    }

    // ---- (Jugador) agarrado: los dos brazos hacia ARRIBA intentando quitarse al zombi de la cabeza (a destiempo),
    //      cabeza agachada y sacudiéndose, algo encorvado por el peso y piernas forcejeando

    static float grabbedLean(float t) {
        return -6.0F * smooth(t / 4.0F);
    }

    static void grabbed(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float g = smooth(t / 4.0F);
        float age = entity.tickCount + partialTick;
        float pullRight = 0.25F * Mth.sin(age * 0.7F);
        float pullLeft = 0.25F * Mth.sin(age * 0.7F + Mth.PI);
        CrawlClient.blend(model.rightArm, g, -2.75F + pullRight, -0.25F, 0.0F);
        CrawlClient.blend(model.leftArm, g, -2.75F + pullLeft, 0.25F, 0.0F);
        CrawlClient.blend(model.head, g, 0.15F, 0.3F * Mth.sin(age * 0.8F), 0.0F);
        CrawlClient.blend(model.body, g, 0.0F, 0.15F * Mth.sin(age * 0.45F), 0.0F);
        CrawlClient.blend(model.rightLeg, g, 0.3F * Mth.sin(age * 0.5F), 0.0F, 0.08F);
        CrawlClient.blend(model.leftLeg, g, -0.3F * Mth.sin(age * 0.5F), 0.0F, -0.08F);
    }

    // ---- (Jugador) se suelta: agarra al zombi de su cabeza y lo lanza hacia delante.
    //      Momentos (ticks): 0-3 sube los brazos del todo, 3-5 lo agarra echándose atrás, 5-8 lo lanza (brazos hacia delante,
    //      cuerpo hacia delante; el servidor lo suelta en GrabManager.THROW_AT_TICK = 5), 8-16 vuelve a la postura normal

    // Interpolación suave por tramos entre "fotogramas clave" (tiempos y valores)
    static float keys(float t, float[] times, float[] values) {
        if (t <= times[0]) {
            return values[0];
        }
        for (int i = 1; i < times.length; i++) {
            if (t < times[i]) {
                return Mth.lerp(smooth((t - times[i - 1]) / (times[i] - times[i - 1])), values[i - 1], values[i]);
            }
        }
        return values[values.length - 1];
    }

    private static final float[] THROW_TIMES = { 0.0F, 3.0F, 5.0F, 8.0F, 16.0F };
    private static final float[] THROW_ARMS = { -2.75F, -3.05F, -3.05F, -1.0F, -0.4F };
    private static final float[] THROW_LEAN = { -6.0F, 4.0F, 10.0F, -18.0F, 0.0F };
    private static final float[] THROW_HEAD = { 0.15F, -0.3F, -0.4F, 0.2F, 0.0F };

    static float throwLean(float t) {
        return keys(t, THROW_TIMES, THROW_LEAN);
    }

    static void throwOff(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        // Al final se funde con la postura normal
        float w = t < 12.0F ? 1.0F : 1.0F - smooth((t - 12.0F) / 4.0F);
        float arms = keys(t, THROW_TIMES, THROW_ARMS);
        // Las manos juntas arriba (agarrándolo) y un poco más separadas al lanzar
        float inward = t < 5.0F ? 0.3F : 0.15F;
        CrawlClient.blend(model.rightArm, w, arms, -inward, 0.0F);
        CrawlClient.blend(model.leftArm, w, arms, inward, 0.0F);
        CrawlClient.blend(model.head, w, keys(t, THROW_TIMES, THROW_HEAD), 0.0F, 0.0F);
        CrawlClient.blend(model.body, w, 0.0F, 0.0F, 0.0F);
        // Un paso adelante con la pierna derecha al lanzar
        float step = t < 5.0F ? 0.0F : keys(t, new float[] { 5.0F, 8.0F, 16.0F }, new float[] { 0.0F, -0.45F, 0.0F });
        CrawlClient.blend(model.rightLeg, w, step, 0.0F, 0.0F);
        CrawlClient.blend(model.leftLeg, w, -step * 0.6F, 0.0F, 0.0F);
    }

    // ---- Tambalearse: echado hacia atrás, brazos arriba agitándose

    private static float staggerWeight(float t) {
        return t < 3.0F ? smooth(t / 3.0F) : 1.0F - smooth((t - 3.0F) / 17.0F);
    }

    static float staggerLean(float t) {
        return 20.0F * staggerWeight(t);
    }

    static void stagger(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float s = staggerWeight(t);
        float age = entity.tickCount + partialTick;
        float flail = 0.35F * Mth.sin(age * 1.4F);
        CrawlClient.blend(model.rightArm, s, -2.5F + flail, 0.0F, 0.5F);
        CrawlClient.blend(model.leftArm, s, -2.5F - flail, 0.0F, -0.5F);
        CrawlClient.blend(model.head, s, -0.5F, 0.0F, 0.0F);
        CrawlClient.blend(model.rightLeg, s, -0.4F, 0.0F, 0.0F);
        CrawlClient.blend(model.leftLeg, s, 0.3F, 0.0F, 0.0F);
        Bends.blend(Bends.RIGHT_ARM, s, -0.6F + flail);
        Bends.blend(Bends.LEFT_ARM, s, -0.6F - flail);
        Bends.blend(Bends.RIGHT_LEG, s, 0.5F);
        Bends.blend(Bends.LEFT_LEG, s, 0.35F);
    }
}
