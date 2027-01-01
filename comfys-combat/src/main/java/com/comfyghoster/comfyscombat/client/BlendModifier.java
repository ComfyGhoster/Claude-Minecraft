package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Map;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// EL MEZCLADOR de las animaciones de combate. Va por fuera de la capa de los golpes y mezcla lo que ella pone con lo que hay debajo (la
// postura de pelea, el andar y el correr de Comfy's Movements...) con un PESO por zona del cuerpo que sube y baja suavemente:
//  - Brazos, torso/cabeza y piernas tienen cada zona su peso. Andando o corriendo, en los golpes normales las piernas siguen casi del todo
//    con el paso (el golpe se queda en los brazos y el torso): ya no se "congelan" los pies al golpear en marcha.
//  - Al acabar un golpe no se corta en 2 ticks: el peso baja con un MUELLE (como el cuerpo que vuelve a su sitio), con un pequeño rebote al
//    final, mientras se mantiene la última pose del golpe. Al acabar el todo, la capa se vacía.
//  - REBOTE de impacto (bounce): al acertar, un muelle amortiguado echa atrás un poco el torso y el brazo, y vuelve oscilando (discreto).
// Todo se interpola entre ticks con tickDelta: nada va a saltos aunque el juego vaya a más FPS que ticks
final class BlendModifier extends AbstractModifier {
    // Zonas del cuerpo
    private static final int ARMS = 0;
    private static final int BODY = 1;
    private static final int LEGS = 2;

    private final AbstractClientPlayer player;
    // Peso de cada zona (ahora y en el tick anterior) y su velocidad (muelle)
    private final float[] weight = { 1.0f, 1.0f, 1.0f };
    private final float[] weightOld = { 1.0f, 1.0f, 1.0f };
    private final float[] speed = new float[3];
    // Soltando: el golpe acabó, los pesos bajan a 0 con su muelle y la pose se queda en la última del golpe
    private boolean releasing;
    // Este golpe puede dejar las piernas al paso (golpes normales; las patadas y los especiales necesitan todo el cuerpo)
    private boolean legsFollowWalk = true;
    // La última pose que dio el golpe (para mantenerla mientras se suelta)
    private final Map<String, Vec3f> last = new HashMap<>();
    // El rebote de impacto: posición y velocidad del muelle (y su valor en el tick anterior)
    private float bounce;
    private float bounceOld;
    private float bounceSpeed;
    // Lo suave que es el paso por las zonas: andando se mide la velocidad del jugador
    private float moving;
    private float movingOld;

    // Los pasos al andar cubriéndose: mientras mandan, las piernas y la cadera ya son las de debajo
    private final GuardStride stride;

    BlendModifier(AbstractClientPlayer player, GuardStride stride) {
        this.player = player;
        this.stride = stride;
    }

    // Empieza una animación nueva: los pesos suben (desde donde estuvieran, así no hay salto si llega otro golpe mientras se suelta)
    void begin(boolean legsFollowWalk) {
        this.legsFollowWalk = legsFollowWalk;
        releasing = false;
        last.clear();
    }

    // La animación acaba: se suelta suavemente
    void release() {
        if (!releasing) {
            releasing = true;
            // (un empujoncito hacia abajo: así el muelle se pasa un poco y vuelve, como un cuerpo que se asienta)
            for (int i = 0; i < 3; i++) {
                speed[i] = Math.min(speed[i], -0.05f);
            }
            // (bajando la guardia en marcha: las piernas ya iban con el paso; no se quedan congeladas a media zancada mientras se suelta)
            if (stride.walking(1.0f) > 0.9f) {
                weight[LEGS] = 0.0f;
                weightOld[LEGS] = 0.0f;
                speed[LEGS] = 0.0f;
            }
        }
    }

    // Vuelve al estado normal (sin animación o quitada de golpe)
    void reset() {
        releasing = false;
        last.clear();
        for (int i = 0; i < 3; i++) {
            weight[i] = 1.0f;
            weightOld[i] = 1.0f;
            speed[i] = 0.0f;
        }
    }

    boolean isReleasing() {
        return releasing;
    }

    boolean isReleased() {
        return releasing && weight[ARMS] <= 0.01f && weight[BODY] <= 0.01f && weight[LEGS] <= 0.01f && Math.abs(speed[ARMS]) < 0.02f;
    }

    // Golpe acertado: el rebote (fuerza 0 a 1)
    void kick(float strength) {
        bounceSpeed += 0.55f * strength;
    }

    @Override
    public boolean isActive() {
        return super.isActive() || releasing && !isReleased();
    }

    private final Pace pace = new Pace();

    @Override
    public void tick() {
        super.tick();
        System.arraycopy(weight, 0, weightOld, 0, 3);
        bounceOld = bounce;
        movingOld = moving;
        float targetMoving = Mth.clamp((float) ((pace.step(player) - 0.02) / 0.06), 0.0f, 1.0f);
        if (!player.onGround()) {
            targetMoving = 0.0f;
        }
        moving += (targetMoving - moving) * 0.3f;
        for (int i = 0; i < 3; i++) {
            float target;
            if (releasing) {
                target = 0.0f;
            } else if (i == LEGS && legsFollowWalk) {
                target = 1.0f - 0.85f * moving;
            } else if (i == BODY && legsFollowWalk) {
                target = 1.0f - 0.35f * moving;
            } else {
                target = 1.0f;
            }
            // Muelle: subir es muy rápido y firme (en 2 ticks: el golpe siguiente del combo llega entero al impacto); soltar es más lento, con un poco de rebote
            float stiffness = releasing ? 0.16f : 0.8f;
            float damping = releasing ? 0.62f : 0.9f;
            speed[i] = speed[i] * (1.0f - damping) + (target - weight[i]) * stiffness;
            weight[i] += speed[i];
            // (el rebote al soltar puede pasarse un poco por debajo de 0: la pose va un pelín más allá y vuelve)
            weight[i] = Mth.clamp(weight[i], -0.12f, 1.0f);
        }
        // El rebote de impacto: muelle amortiguado
        bounceSpeed += -bounce * 0.38f;
        bounceSpeed *= 0.68f;
        bounce += bounceSpeed;
        if (Math.abs(bounce) < 0.0005f && Math.abs(bounceSpeed) < 0.0005f) {
            bounce = 0.0f;
            bounceSpeed = 0.0f;
        }
    }

    // El mismo ángulo (radianes), dando las vueltas que hagan falta para quedar lo más cerca de "near"
    private static float shortest(float angle, float near) {
        return near + Mth.wrapDegrees((angle - near) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    private static boolean hip(String part, TransformType type) {
        return type == TransformType.POSITION && "body".equals(part);
    }

    private static int zoneOf(String part) {
        return switch (part) {
            case "rightArm", "leftArm", "rightItem", "leftItem" -> ARMS;
            case "rightLeg", "leftLeg" -> LEGS;
            default -> BODY;
        };
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        Vec3f animated;
        boolean inner = anim != null && anim.isActive();
        String key = null;
        if (inner && !releasing) {
            animated = super.get3DTransform(modelName, type, tickDelta, value0);
            // Si el golpe no fija la altura del cuerpo, Player Animator deja pasar la de debajo (la bajada de cadera de los pasos de Movements),
            // pero con las piernas del golpe, hechas para la altura normal: los pies se hundían en el suelo. Cuenta como altura 0
            // (andando cubierto no: las piernas son las de los pasos, y necesitan su bajada de cadera)
            if (hip(modelName, type) && animated.getY() == value0.getY() && !player.getAbilities().flying && stride.walking(tickDelta) <= 0.001f) {
                animated = new Vec3f(animated.getX(), 0.0f, animated.getZ());
            }
            key = modelName + type.ordinal();
            last.put(key, animated);
        } else {
            animated = last.get(modelName + type.ordinal());
            if (animated == null) {
                animated = inner ? super.get3DTransform(modelName, type, tickDelta, value0) : value0;
            }
            if (type == TransformType.ROTATION) {
                // (los golpes que acaban con una vuelta entera, a 360°: se suelta por el camino corto, sin desenrollar la vuelta)
                animated = new Vec3f(shortest(animated.getX(), value0.getX()), shortest(animated.getY(), value0.getY()),
                        shortest(animated.getZ(), value0.getZ()));
            }
        }
        // (la altura del cuerpo va con las piernas: si las piernas siguen andando, la cadera también sigue la de los pasos)
        int zone = hip(modelName, type) ? LEGS : zoneOf(modelName);
        float w = Mth.lerp(tickDelta, weightOld[zone], weight[zone]);
        Vec3f out = w >= 0.999f ? animated : value0.add(animated.add(value0.scale(-1.0f)).scale(w));
        // El rebote: el torso se echa un poco atrás y los brazos retroceden, y vuelven oscilando
        if (type == TransformType.ROTATION) {
            float b = Mth.lerp(tickDelta, bounceOld, bounce);
            if (b != 0.0f) {
                if ("body".equals(modelName)) {
                    out = out.add(new Vec3f(b * 0.10f, 0.0f, 0.0f));
                } else if ("rightArm".equals(modelName) || "leftArm".equals(modelName)) {
                    out = out.add(new Vec3f(b * 0.22f, 0.0f, 0.0f));
                } else if ("head".equals(modelName)) {
                    out = out.add(new Vec3f(-b * 0.06f, 0.0f, 0.0f));
                }
            }
        } else if (type == TransformType.BEND && ("rightArm".equals(modelName) || "leftArm".equals(modelName))) {
            float b = Mth.lerp(tickDelta, bounceOld, bounce);
            if (b != 0.0f) {
                // (el codo cede un poco con el impacto)
                out = out.add(new Vec3f(0.0f, -Math.abs(b) * 0.25f, 0.0f));
            }
        }
        return out;
    }
}
