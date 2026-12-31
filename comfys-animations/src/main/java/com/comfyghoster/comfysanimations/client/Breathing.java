package com.comfyghoster.comfysanimations.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.fml.loading.FMLEnvironment;

// LA RESPIRACIÓN. Una capa que SUMA encima de todo lo demás (no cambia ninguna otra animación: toma la postura que ya hay y le añade un
// poco): el pecho sube y se abre al coger aire, los hombros, brazos y manos suben con él (aunque se despeguen un pelín del hombro), y
// al soltar el aire las rodillas se doblan muy poco. NUNCA mueve al jugador entero: los pies siguen en el suelo.
//  - El ritmo va con el esfuerzo: quieto, lento y suave (~0,25 Hz); andando, algo más rápido; correr, saltar, trepar, picar o pelear
//    cansan, y al parar jadea rápido y hondo, encorvado, hasta volver a la calma en unos 14 s. La fase avanza continua: sin saltos al cambiar
//  - Herido (menos de la mitad de la vida), más rápida y entrecortada cuanto peor está; con hambre, agitada y tarda más en recuperarse
//  - Dormido, muy lenta; agachado, contenida; bajo el agua aguanta el aire y al salir da una bocanada; muerto, nada. En mitad de un golpe se atenúa para no ensuciarlo
//  - En primera persona los brazos también suben y bajan, más flojo (la cámara no se mueve)
//  - Prioridad 5100: la última de todas (también encima de la primera persona, 5000), para sumarse a lo que se vea
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class Breathing {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "breathing");
    private static final int LAYER_PRIORITY = 5100;

    // Cuánto (píxeles del modelo y radianes) con intensidad 1 y en calma
    static final float CHEST_UP = 0.45f;
    static final float CHEST_OPEN = 0.03f;
    static final float ARMS_UP = 0.65f;
    static final float SHOULDERS_OUT = 0.025f;
    static final float HEAD_UP = 0.12f;
    static final float KNEE = 0.035f;
    // Ritmo en calma y con el máximo esfuerzo (respiraciones por segundo)
    static final float CALM_HZ = 0.25f;
    static final float HARD_HZ = 1.25f;
    // Encorvado al jadear: lo que se dobla el tronco, lo que se endereza al coger aire, las rodillas y la cabeza (radianes)
    static final float SLUMP_BEND = 0.25f;
    // (2026-12-29, pedido del usuario: la espalda subía demasiado y se salía de la cabeza) Encorvado,
    // el pecho y los hombros suben menos. (No adelantar la cabeza: lo alto del tronco no avanza al doblarse y la espalda asomaría más)
    static final float SLUMP_CHEST_CUT = 0.6f;
    static final float SLUMP_HEAVE = 0.06f;
    static final float SLUMP_KNEE = 0.24f;
    static final float SLUMP_HEAD = 0.12f;
    // Los brazos cuelgan por delante, con los codos sueltos (solo las manos vacías: un arma conserva su postura)
    static final float SLUMP_ARM = 0.42f;
    static final float SLUMP_ELBOW = 0.3f;
    // (primera persona: los brazos se mueven la mitad)
    static final float FIRST_PERSON = 0.5f;

    // (SOLO para las pruebas: ritmo, amplitud y esfuerzo del jugador local)
    public static volatile String devState = "";
    public static volatile float devB;

    private Breathing() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Breath::new);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.BREATHING.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 48.0 * 48.0) {
                // (lejos la respiración se queda quieta donde estaba, sin repetir el último tramo)
                if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Breath breath) {
                    breath.phaseO = breath.phase;
                    breath.ampO = breath.amp;
                    breath.slumpO = breath.slump;
                }
                continue;
            }
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Breath breath) {
                breath.update(enabled);
            }
        }
    }

    // ¿Está recuperando el aliento o malherido? (entonces no hace la postura heroica ni los gestos de espera)
    static boolean isPanting(AbstractClientPlayer player) {
        return Config.BREATHING.get() && PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Breath breath
                && breath.tired > 0.15f;
    }

    // Lo encorvado que está al jadear, de 0 a 1 (Waist: entonces el tronco ya se dobla solo)
    static float slumpOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Breath breath ? Math.min(1.0f, breath.slump) : 0.0f;
    }

    private static final class Breath implements IAnimation {
        private final AbstractClientPlayer player;
        // Esfuerzo acumulado (0 = en calma, 1 = sin aliento)
        private float effort;
        private float phase;
        private float phaseO;
        private float amp;
        private float ampO;
        private boolean wasOnGround = true;
        // Lo malherido que está (0 a 1), lo encorvado que está al jadear, los ticks aguantando el aire y la bocanada al salir del agua
        private float wound;
        private float tired;
        private float slump;
        private float slumpO;
        private int heldTicks;
        private float gasp;
        // La respiración en curso y cuánto se aparta de lo normal
        private int cycle;
        private float cycleAmp = 1.0f;
        private float cycleHz = 1.0f;
        private float s;
        // (del fotograma)
        private float b;
        private float scale;

        Breath(AbstractClientPlayer player) {
            this.player = player;
        }

        // Cansa hasta "cap" como mucho: cuanto más cerca está, menos sube
        private void tire(float cap, float rate) {
            effort += Math.max(0.0f, cap - effort) * rate;
        }

        void update(boolean enabled) {
            phaseO = phase;
            ampO = amp;
            // ---- El esfuerzo: sube deprisa con lo que cansa y baja despacio al descansar
            double dx = player.getX() - player.xo;
            double dz = player.getZ() - player.zo;
            double speed = dx * dx + dz * dz;
            boolean moving = speed > 0.0004;
            // (montado, volando o en vagoneta se va deprisa sin cansarse)
            boolean onFoot = !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying;
            float before = effort;
            // (correr: también por la velocidad, que vale para los demás jugadores aunque no se sepa si llevan pulsado correr)
            boolean running = onFoot && moving && (player.isSprinting() || speed > 0.04);
            if (running) {
                tire(1.0f, 0.02f);
            }
            if (onFoot && player.onClimbable() && player.getY() - player.yo > 0.05) {
                tire(0.6f, 0.012f);
            }
            if (onFoot && wasOnGround && !player.onGround() && player.getDeltaMovement().y > 0.2) {
                tire(1.0f, 0.07f);
            }
            wasOnGround = player.onGround();
            // (golpear, picar o talar)
            if (player.swinging) {
                tire(0.65f, 0.014f);
            }
            if (player.hurtTime == player.hurtDuration - 1 && player.hurtTime > 0) {
                tire(1.0f, 0.18f);
            }
            boolean hungry = player.getFoodData().getFoodLevel() <= 6;
            if (effort <= before) {
                // Parado se recupera en unos 14 s; andando le cuesta más, y con hambre también
                effort -= (0.002f + 0.0035f * effort) * (moving ? 0.6f : 1.0f) * (hungry ? 0.6f : 1.0f);
            }
            // Las heridas: desde algo más de media vida, y a tope con un 10 %
            float health = player.getHealth() / Math.max(1.0f, player.getMaxHealth());
            wound += (Mth.clamp((0.55f - health) / 0.45f, 0.0f, 1.0f) - wound) * 0.06f;
            // (andando, nunca del todo en calma; herido o con hambre, siempre algo agitado)
            float floor = moving && onFoot ? 0.15f : 0.0f;
            if (wound > 0.02f) {
                floor = Math.max(floor, 0.2f + 0.45f * wound);
            }
            if (hungry) {
                floor = Math.max(floor, 0.3f);
            }
            // Bajo el agua aguanta el aire; al salir, una bocanada: cuanto más rato estuvo, más le cuesta
            if (player.isUnderWater()) {
                heldTicks++;
            } else if (heldTicks > 0) {
                if (heldTicks > 30) {
                    effort = Math.max(effort, Math.min(0.95f, heldTicks / 240.0f));
                    gasp = 1.0f;
                    // (empieza cogiendo aire; con la amplitud a cero no se nota el salto)
                    phase = -Mth.HALF_PI;
                    phaseO = phase;
                }
                heldTicks = 0;
            }
            gasp = Math.max(0.0f, gasp - 0.03f);
            // (poco a poco: que el mínimo no dé un tirón)
            if (effort < floor) {
                effort = Math.min(floor, effort + 0.03f);
            }
            effort = Mth.clamp(effort, 0.0f, 1.0f);
            // ---- Ritmo y amplitud. Cada respiración es un poco distinta; herido, entrecortada: unas cortas y otras más hondas
            int now = Mth.floor(phase / Mth.TWO_PI);
            if (now != cycle) {
                cycle = now;
                float uneven = 0.07f + 0.25f * wound;
                cycleAmp = 1.0f + (player.getRandom().nextFloat() * 2.0f - 1.0f) * uneven;
                cycleHz = 1.0f + (player.getRandom().nextFloat() * 2.0f - 1.0f) * uneven * 0.8f;
            }
            float hz = Mth.lerp(effort, CALM_HZ, HARD_HZ) * (1.0f + 0.3f * wound) * cycleHz;
            float target = (1.0f + 1.8f * effort) * (1.0f - 0.2f * wound) * cycleAmp + 0.8f * gasp;
            // (corriendo, la zancada ya mueve el cuerpo: el jadeo se nota sobre todo al parar)
            if (running) {
                target *= 0.7f;
            }
            if (player.isCrouching()) {
                // Agachado contiene la respiración
                target *= 0.65f;
                hz *= 0.85f;
            }
            if (player.isSleeping()) {
                hz = 0.15f;
                target = 0.6f;
            }
            // La postura de jadeo: parado y sin aliento (o malherido), encorvado hasta recuperarse
            slumpO = slump;
            tired = Math.max(Mth.clamp((effort - 0.4f) / 0.45f, 0.0f, 1.0f), 0.7f * wound);
            slump += ((enabled && HeroicStance.isStandingStill(player) ? tired : 0.0f) - slump) * (tired > slump ? 0.12f : 0.18f);
            if (slump < 0.002f) {
                slump = 0.0f;
            }
            if (!enabled || !player.isAlive() || player.isUnderWater() || player.isSpectator()) {
                target = 0.0f;
            }
            // (en mitad de un golpe, más flojo)
            if (player.swinging) {
                target *= 0.4f;
            }
            phase += Mth.TWO_PI * hz / 20.0f;
            if (phase > Mth.TWO_PI * 64.0f) {
                phase -= Mth.TWO_PI * 64.0f;
                phaseO -= Mth.TWO_PI * 64.0f;
            }
            // La amplitud cambia suave (unos 0,5 s)
            amp += (target - amp) * (gasp > 0.0f ? 0.3f : 0.1f);
            if (!FMLEnvironment.production && player == Minecraft.getInstance().player) {
                devState = String.format(java.util.Locale.ROOT, "hz=%.2f amp=%.2f esfuerzo=%.2f herida=%.2f encorvado=%.2f", hz, amp, effort, wound, slump);
            }
        }

        @Override
        public boolean isActive() {
            return amp > 0.002f || ampO > 0.002f || slump > 0.0f || slumpO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            float a = Mth.lerp(tickDelta, ampO, amp) * Config.BREATHING_INTENSITY.get().floatValue();
            // Inspirar algo más rápido que espirar: la onda se deforma un poco (sube antes, baja más despacio)
            float p = Mth.lerp(tickDelta, phaseO, phase);
            float wave = Mth.sin(p) + 0.25f * Mth.sin(2.0f * p - 1.0f);
            // (de -1 a 1 aprox.; 1 = pulmones llenos)
            b = wave * 0.8f * a;
            if (player == Minecraft.getInstance().player) {
                devB = b;
            }
            Minecraft mc = Minecraft.getInstance();
            scale = player == mc.player && mc.getCameraEntity() == player && mc.options.getCameraType().isFirstPerson() ? FIRST_PERSON : 1.0f;
            // (en primera persona no se encorva: adelantaría los brazos delante de la vista)
            s = scale < 1.0f ? 0.0f : Mth.lerp(tickDelta, slumpO, slump) * Math.min(1.0f, Config.BREATHING_INTENSITY.get().floatValue());
        }

        // Lo que sube el pecho y los hombros, sin pasarse al jadear muy hondo: si no, el tronco se despega de la cadera
        private static float soft(float x, float k) {
            return x / (1.0f + k * Math.abs(x));
        }

        private boolean emptyHand(boolean right) {
            boolean main = right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            return (main ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        }

        private float armHang(boolean right) {
            return s > 0.0f && emptyHand(right) ? SLUMP_ARM * s : 0.0f;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (b == 0.0f && s == 0.0f || type == TransformType.SCALE) {
                return value0;
            }
            if (type == TransformType.BEND) {
                // Las rodillas: al espirar se doblan un pelín (~2°) y al inspirar se estiran. Las piernas cuelgan de la cadera y los
                // pies no se despegan ni se hunden (no se traslada nada que arrastre la base)
                if (modelName.equals("rightLeg") || modelName.equals("leftLeg")) {
                    return new Vec3f(value0.getX(), value0.getY() + Math.max(0.0f, -b) * KNEE * scale + SLUMP_KNEE * s, value0.getZ());
                }
                if (modelName.endsWith("Arm") && s > 0.0f && emptyHand(modelName.equals("rightArm"))) {
                    return new Vec3f(value0.getX(), value0.getY() - SLUMP_ELBOW * s, value0.getZ());
                }
                // El tronco se dobla por la cintura (los pies no se mueven): encorvado al jadear, y se endereza un poco con cada bocanada
                if (modelName.equals("torso") && s > 0.0f) {
                    return new Vec3f(value0.getX(), value0.getY() - (SLUMP_BEND - SLUMP_HEAVE * b) * s, value0.getZ());
                }
                return value0;
            }
            // (sosteniendo el Atlas, los brazos quietos: el mapa no se mece)
            if (modelName.endsWith("Arm") && StepAnimator.holdsAtlasTwoHanded(player)) {
                return value0;
            }
            boolean rot = type == TransformType.ROTATION;
            switch (modelName) {
                case "torso" -> {
                    // El pecho sube (Y negativo = arriba) y se abre un poco hacia atrás ("torso" es el tronco; "body" movería al
                    // jugador entero, en bloques)
                    return rot ? new Vec3f(value0.getX() - CHEST_OPEN * b * scale, value0.getY(), value0.getZ())
                            : new Vec3f(value0.getX(), value0.getY() - CHEST_UP * soft(b, 0.6f) * scale * (1.0f - SLUMP_CHEST_CUT * s), value0.getZ());
                }
                case "rightArm" -> {
                    return rot ? new Vec3f(value0.getX() - armHang(true), value0.getY(), value0.getZ() + SHOULDERS_OUT * b * scale)
                            : new Vec3f(value0.getX(), value0.getY() - ARMS_UP * soft(b, 0.25f) * scale * (1.0f - SLUMP_CHEST_CUT * s), value0.getZ());
                }
                case "leftArm" -> {
                    return rot ? new Vec3f(value0.getX() - armHang(false), value0.getY(), value0.getZ() - SHOULDERS_OUT * b * scale)
                            : new Vec3f(value0.getX(), value0.getY() - ARMS_UP * soft(b, 0.25f) * scale * (1.0f - SLUMP_CHEST_CUT * s), value0.getZ());
                }
                case "rightLeg", "leftLeg" -> {
                    // (el muslo adelanta la mitad de lo que dobla la rodilla: el pie queda en su sitio)
                    return rot ? new Vec3f(value0.getX() - SLUMP_KNEE * 0.5f * s, value0.getY(), value0.getZ()) : value0;
                }
                case "head" -> {
                    // (la cabeza apenas acompaña; en primera persona nada, que no se mueva la vista)
                    if (rot) {
                        // Sin aliento, la cabeza cae y sube con cada respiración
                        return new Vec3f(value0.getX() + (SLUMP_HEAD - 0.03f * b) * s, value0.getY(), value0.getZ());
                    }
                    return scale < 1.0f ? value0 : new Vec3f(value0.getX(), value0.getY() - HEAD_UP * b, value0.getZ());
                }
                default -> {
                    return value0;
                }
            }
        }
    }
}
