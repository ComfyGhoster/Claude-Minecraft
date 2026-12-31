package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.buildLoop;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;

// LA POSTURA DE TIRADOR CON BALLESTA (cargada o sin cargar, en cualquier mano): los dos brazos delante sosteniéndola con los codos
// doblados, el torso girado (el hombro del brazo de apoyo hacia delante), algo agachado y las piernas abiertas con las rodillas dobladas.
// - Al andar cambia a otra animación (como la carga del giro): solo los brazos con la ballesta; torso y piernas rectos dando pasos
// - Los brazos suben y bajan con la mirada (apuntando arriba o abajo)
// - Mientras CARGA la ballesta se aparta suave (se ve la pose de cargar de Minecraft) y vuelve al acabar
// Para todos los jugadores: se calcula con lo que se ve de cada uno (lo que lleva en la mano, si la está usando, su velocidad)
public final class CrossbowStance {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "crossbow");
    // Por encima de los pasos de Comfy's Movements (650) y de la postura de combate (600); por debajo de las acciones de Movements (900)
    // y de los golpes (1100): un dash o un salto con voltereta mandan sobre ella
    private static final int LAYER_PRIORITY = 680;
    private static final int FADE_IN_TICKS = 6;
    private static final int FADE_OUT_TICKS = 5;
    // Cuánto baja el cuerpo (bloques): lo justo para que, con las rodillas dobladas, los pies sigan en el suelo
    private static final double DROP = -0.09;

    private static final KeyframeAnimation RIGHT = create(false);
    private static final KeyframeAnimation LEFT = create(true);
    // ANDANDO (como la carga del giro): otra animación aparte, solo con los BRAZOS sosteniendo la ballesta. El torso y las piernas no se
    // tocan: debajo se ven los pasos de Comfy's Movements (o el andar normal de Minecraft), rectos y con su balanceo
    private static final KeyframeAnimation WALK_RIGHT = createWalk(false);
    private static final KeyframeAnimation WALK_LEFT = createWalk(true);

    // El lado que tiene puesto cada jugador (null = sin postura; 0 derecha quieto, 1 izquierda quieto, 2 derecha andando, 3 izquierda andando)
    private static final Map<AbstractClientPlayer, Integer> ACTIVE = ByIdentity.map();

    private CrossbowStance() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<>(null, new Aim(player)));
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Una vez por tick de juego (lo llama FistController), para todos los jugadores que se ven
    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (AbstractClientPlayer player : level.players()) {
            Boolean side = wanted(player);
            Integer now = ACTIVE.get(player);
            if (side == null) {
                if (now != null) {
                    ACTIVE.remove(player);
                    ModifierLayer<IAnimation> layer = layerOf(player);
                    if (layer != null && layer.getAnimation() != null) {
                        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
                    }
                }
            } else {
                double dx = player.getX() - player.xo;
                double dz = player.getZ() - player.zo;
                double speed = Math.sqrt(dx * dx + dz * dz);
                // (con margen: empieza a "andar" a 0,02 bloques por tick y deja de hacerlo por debajo de 0,008, así no parpadea)
                boolean wasWalking = now != null && now >= 2;
                boolean walking = player.onGround() ? speed > (wasWalking ? 0.008 : 0.02) : wasWalking;
                int state = (side ? 1 : 0) + (walking ? 2 : 0);
                if (now != null && now == state) {
                    continue;
                }
                ACTIVE.put(player, state);
                ModifierLayer<IAnimation> layer = layerOf(player);
                if (layer != null) {
                    layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.INOUTSINE),
                            new KeyframeAnimationPlayer(switch (state) {
                                case 1 -> LEFT;
                                case 2 -> WALK_RIGHT;
                                case 3 -> WALK_LEFT;
                                default -> RIGHT;
                            }));
                }
            }
        }
    }

    // ¿Postura de ballesta? null = no; true = la ballesta va en la mano izquierda (postura al revés); false = en la derecha
    private static Boolean wanted(AbstractClientPlayer player) {
        if (!Config.CROSSBOW_STANCE.get() || !player.isAlive() || player.isSpectator() || player.isSleeping() || player.isPassenger()
                || player.isSwimming() || player.isFallFlying() || player.onClimbable() || player.isVisuallyCrawling()) {
            return null;
        }
        // Cargándola (o usando otra cosa): se aparta y se ve la pose de cargar de Minecraft
        if (player.isUsingItem()) {
            return null;
        }
        boolean mainHand = player.getMainHandItem().getItem() instanceof CrossbowItem;
        boolean offHand = player.getOffhandItem().getItem() instanceof CrossbowItem;
        if (!mainHand && !offHand) {
            return null;
        }
        boolean mainIsLeft = player.getMainArm() == HumanoidArm.LEFT;
        // (en la mano principal manda; si solo va en la otra, la del otro lado)
        return mainHand ? mainIsLeft : !mainIsLeft;
    }

    // ¿Tiene puesta la postura? (para quien lo necesite)
    public static boolean isHolding(AbstractClientPlayer player) {
        return ACTIVE.containsKey(player);
    }

    // La pose (en bucle de 30 ticks, con una respiración suave). left = la ballesta en la mano izquierda (todo al revés)
    private static KeyframeAnimation create(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 30;
        return buildLoop("crossbow_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var support = left ? a.rightArm : a.leftArm;
            // El pie de delante es el del lado del brazo de apoyo (como un tirador: ese hombro va delante)
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            // Torso: echado hacia delante, girado y algo agachado; respira subiendo y bajando un poco
            track(a.body.pitch, 0, -9, length, -9);
            track(a.body.yaw, 0, -18 * m, length, -18 * m);
            track(a.body.y, 0, DROP, length / 2.0, DROP - 0.02, length, DROP);
            // Brazos delante a la altura de los hombros (el giro del torso se compensa para que apunten hacia donde mira)
            track(main.pitch, 0, -68, length / 2.0, -70, length, -68);
            track(main.yaw, 0, 18 * m - 14 * m, length, 18 * m - 14 * m);
            track(support.pitch, 0, -62, length / 2.0, -64, length, -62);
            track(support.yaw, 0, 18 * m + 34 * m, length, 18 * m + 34 * m);
            // Codos doblados: el del gatillo poco, el de apoyo más (sujeta la ballesta por debajo)
            track(main.bend, 0, 28 * Taijutsu.ARM_BEND, length, 28 * Taijutsu.ARM_BEND);
            track(support.bend, 0, 52 * Taijutsu.ARM_BEND, length, 52 * Taijutsu.ARM_BEND);
            // Piernas abiertas, una delante y otra detrás, rodillas dobladas (la de delante más)
            track(frontLeg.pitch, 0, -20, length, -20);
            track(backLeg.pitch, 0, 14, length, 14);
            track(frontLeg.yaw, 0, -10 * m, length, -10 * m);
            track(backLeg.yaw, 0, 12 * m, length, 12 * m);
            track(frontLeg.bend, 0, 40, length / 2.0, 44, length, 40);
            track(backLeg.bend, 0, 24, length / 2.0, 27, length, 24);
        });
    }

    // Los brazos de la pose, sin torso ni piernas. Como el torso ya no va girado, los brazos no llevan la compensación de su giro
    private static KeyframeAnimation createWalk(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 30;
        return buildLoop("crossbow_walk_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var support = left ? a.rightArm : a.leftArm;
            track(main.pitch, 0, -72, length, -72);
            track(main.yaw, 0, -10 * m, length, -10 * m);
            track(support.pitch, 0, -66, length, -66);
            track(support.yaw, 0, 30 * m, length, 30 * m);
            track(main.bend, 0, 28 * Taijutsu.ARM_BEND, length, 28 * Taijutsu.ARM_BEND);
            track(support.bend, 0, 52 * Taijutsu.ARM_BEND, length, 52 * Taijutsu.ARM_BEND);
        });
    }

    private static void track(State axis, double... tickAndValue) {
        for (int i = 0; i + 1 < tickAndValue.length; i += 2) {
            key(axis, (int) tickAndValue[i], tickAndValue[i + 1], Ease.INOUTSINE);
        }
    }

    // Los brazos siguen la mirada: apuntando arriba suben, apuntando abajo bajan (radianes de la cabeza, un poco menos)
    private static final class Aim extends AbstractModifier {
        private final AbstractClientPlayer player;

        Aim(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            if (type == TransformType.ROTATION && ("rightArm".equals(modelName) || "leftArm".equals(modelName))) {
                float pitch = Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * Mth.DEG_TO_RAD;
                return value.add(new Vec3f(pitch * 0.85f, 0.0f, 0.0f));
            }
            return value;
        }
    }
}
