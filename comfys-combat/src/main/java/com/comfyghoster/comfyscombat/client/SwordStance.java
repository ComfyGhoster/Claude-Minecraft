package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.buildLoop;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Swords;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

// LA POSTURA CON ESPADA (opción swordStance), entre golpe y golpe:
// - QUIETO y con la otra mano libre: la espada a DOS MANOS, delante y apuntando al frente (guardia media), las piernas abiertas con las
//   rodillas algo dobladas y una respiración lenta
// - ANDANDO, corriendo o con algo en la otra mano (antorcha, escudo, comida...): a UNA MANO, el brazo de la espada bajo y pegado al cuerpo y
//   la hoja apuntando al frente. Aquí NO se toca el otro brazo (ni el torso ni las piernas): debajo se ven los pasos de Comfy's
//   Animations y, con una antorcha, su pose de alumbrar el camino
// El cambio de una a otra es un fundido suave (y los muelles de Comfy's Animations le dan inercia). Los golpes (1100) mandan sobre ella y,
// al acabar, se funden de vuelta a esta postura. Por encima de los pasos de Comfy's Animations (650) para quitarles el balanceo del brazo
// de la espada, pero por debajo de sus acciones (agacharse 652, cojera 655, acciones 658, alcanzar con la mano 660...), de las acciones de
// Movements (900), de la ballesta (680) y de minar (1040+): todas esas mandan sobre la postura
// El HACHA es un arma de UNA mano, como la espada andando: quieto, plantado con el hacha al frente en una mano y el otro brazo suelto (a dos
// manos solo al talar o picar: ToolSwing); andando, la misma postura a una mano que la espada
// Con PICO, PALA o AZADA, quieto y con la otra mano libre, la misma postura a dos manos (las dos manos juntas en el mango), con la
// cabeza de la herramienta arriba y delante; andando, nada (se lleva como siempre)
// Para todos los jugadores: se calcula con lo que se ve de cada uno (lo que lleva en las manos y su velocidad)
public final class SwordStance {
    static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "sword_stance");
    private static final int LAYER_PRIORITY = 651;
    // Fundido al cambiar de postura (y al aparecer o irse): de dos manos a una es más rápido (al echar a andar no debe ir con retraso)
    private static final int FADE_TO_ONE_HAND = 5;
    private static final int FADE_TO_TWO_HANDS = 8;
    private static final int FADE_OUT = 5;
    // Velocidad (bloques por tick) a partir de la que "anda", y por debajo de la que vuelve a estar quieto (con margen: no parpadea)
    private static final double WALK_START = 0.03;
    private static final double WALK_STOP = 0.012;
    // Ticks quieto antes de volver a coger la espada a dos manos (parar un instante entre dos pasos no la cambia)
    private static final int SETTLE_TICKS = 6;

    // ---- La postura a dos manos (para un diestro; los zurdos, en espejo). Grados
    // LAS DOS MANOS JUNTAS EN EL CENTRO, delante de la tripa (a la altura del ombligo), sujetando la empuñadura, y la hoja CENTRADA apuntando
    // al frente y hacia arriba (guardia media). Antes el brazo de la espada casi no se cerraba hacia dentro (giro -16°) y la hoja salía hacia
    // un lado; con otros mods encima se veía la espada baja a un costado y la otra mano sola en la tripa. Los ángulos salen de la geometría
    // del modelo: hombros a 5 px del centro, brazo de 4 px hasta el codo y 5 px del codo a la mano; la mano de la espada va a (−0,3; 8,6;
    // −3,5) px del cuello y la otra justo debajo (0,6; 9; −3): los dos brazos muy cerrados hacia dentro y los codos algo doblados
    static final double TWO_MAIN_PITCH = -30;
    static final double TWO_MAIN_YAW = -53;
    static final double TWO_MAIN_ELBOW = 21;
    static final double TWO_OTHER_PITCH = -24;
    static final double TWO_OTHER_YAW = 56;
    static final double TWO_OTHER_ELBOW = 25;
    // Cuánto sube la punta de la hoja sobre la horizontal (al frente, centrada). El giro de la espada en la mano se CALCULA para que apunte
    // así sea cual sea la postura del brazo (bladeFor); antes era un número a ojo (-46) que dejaba la hoja torcida hacia un lado
    static final double TWO_BLADE_UP = 35;
    static final double TWO_BODY_YAW = -8;
    static final double TWO_LEAN = -4;
    // ---- La postura a una mano: el brazo de la espada bajo, pegado al cuerpo y algo adelantado, y la hoja APUNTANDO AL FRENTE (como en la
    // guardia a dos manos), un poco levantada. Antes el brazo iba girado hacia fuera (giro horizontal 75°) y la hoja apuntaba al costado:
    // con el brazo colgando, su giro horizontal hace girar la mano entera. Sin ese giro la hoja apunta al frente, que es como la quiere el
    // usuario. (Probado en el juego: DevSwordPoseTest)
    static final double ONE_MAIN_PITCH = -8;
    static final double ONE_MAIN_YAW = 0;
    static final double ONE_MAIN_ROLL = 5;
    static final double ONE_MAIN_ELBOW = 18;
    static final double ONE_BLADE_PITCH = 5;
    static final double ONE_BLADE_YAW = 0;
    static final double ONE_BLADE_ROLL = 0;

    // ---- HACHA, PICO, PALA Y AZADA quieto (y con la otra mano libre): la MISMA postura a dos manos que la espada (las dos manos juntas en
    // el mango delante del ombligo, codos doblados), con el mango más levantado: la cabeza de la herramienta arriba y delante, apoyada
    // contra el hombro del arma. Andando no hay postura (se llevan como siempre, a una mano, con el balanceo de los pasos)
    static final double TOOL_HANDLE_UP = 70;

    // ---- EL ARCO (opción bowStance), sin tensar. Va en la mano que lo lleva (la principal: Minecraft lo dibuja ahí)
    // - QUIETO: el brazo del arco bajo y algo separado de la pierna, con el codo un poco doblado, y el arco VERTICAL junto a la pierna con la
    //   punta de arriba algo adelantada; la otra mano suelta cerca de la cadera, un poco atrás (lista para coger una flecha); el torso algo
    //   girado (el lado del arco delante), las rodillas algo dobladas y una respiración lenta
    // - ANDANDO: solo el brazo del arco y el arco (lo demás, los pasos de Comfy's Animations)
    // Al tensar (usar el arco) la postura se aparta y manda la animación de tensar. Grados (para un diestro; los zurdos, en espejo)
    static final double BOW_MAIN_PITCH = -10;
    static final double BOW_MAIN_ROLL = 9;
    static final double BOW_MAIN_ELBOW = 22;
    static final double BOW_OTHER_PITCH = 12;
    static final double BOW_OTHER_ROLL = 7;
    static final double BOW_OTHER_ELBOW = 32;
    static final double BOW_BODY_YAW = 9;
    // Cuánto se adelanta la punta de arriba del arco respecto a la vertical
    static final double BOW_TILT = 4;
    static final double BOW_WALK_PITCH = -6;
    static final double BOW_WALK_ELBOW = 16;
    // (las cuatro posturas del arco: quieto y andando, diestro y zurdo. Se hacen la primera vez que hacen falta, porque el giro del arco en
    // la mano se calcula con el modelo del arco, que no está cargado al arrancar)
    private static final KeyframeAnimation[] BOW = new KeyframeAnimation[4];

    private static final KeyframeAnimation TWO_RIGHT = createTwoHands(false);
    private static final KeyframeAnimation TWO_LEFT = createTwoHands(true);
    private static final KeyframeAnimation ONE_RIGHT = createOneHand(false);
    private static final KeyframeAnimation ONE_LEFT = createOneHand(true);
    private static final KeyframeAnimation TOOL_RIGHT = createTwoHands(false, TOOL_HANDLE_UP, 1.0, "tool");
    private static final KeyframeAnimation TOOL_LEFT = createTwoHands(true, TOOL_HANDLE_UP, 1.0, "tool");
    // El HACHA quieto, a una mano. Estados 16 y 18
    // El TRIDENTE (TideAnimations). Estados: 20 tranquilo (de pie a su lado), 21 andando a una mano (la otra, ocupada), 25 andando a dos manos,
    // 24 en guardia (peleando); +2 si es zurdo
    // Cuánto dura la guardia desde el último golpe (ticks)
    private static final int TRIDENT_READY_TICKS = 100;
    private static final Map<AbstractClientPlayer, Integer> TRIDENT_FOUGHT = ByIdentity.map();
    private static final KeyframeAnimation AXE_RIGHT = createAxeHand(false);
    private static final KeyframeAnimation AXE_LEFT = createAxeHand(true);
    // El MAZO: a dos manos, más pesado (el mazo más tumbado hacia delante, con la cabeza baja, el cuerpo más agachado y las rodillas más
    // dobladas, cargando el peso). Estados 12 y 14
    private static final KeyframeAnimation MACE_RIGHT = createMaceHands(false);
    private static final KeyframeAnimation MACE_LEFT = createMaceHands(true);

    // Lo que tiene puesto cada jugador: 0 = dos manos, 1 = una mano (+2 si es zurdo); 4 = herramienta a dos manos (6 si es zurdo); 8 = arco
    // quieto, 9 = arco andando (+2 si es zurdo). Por debajo de 8, los pares son a dos manos. Sin entrada = sin postura
    private static final Map<AbstractClientPlayer, Integer> ACTIVE = ByIdentity.map();
    // Desde cuándo está quieto cada jugador (ticks de su edad)
    private static final Map<AbstractClientPlayer, Integer> STILL_SINCE = ByIdentity.map();

    private SwordStance() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<>(null, new FirstPersonFit(player)));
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
            Integer now = ACTIVE.get(player);
            Integer state = wanted(player, now);
            if (state == null) {
                if (now != null) {
                    ACTIVE.remove(player);
                    ModifierLayer<IAnimation> layer = layerOf(player);
                    if (layer != null && layer.getAnimation() != null) {
                        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT, Ease.INOUTSINE), null);
                    }
                }
                continue;
            }
            if (now != null && now.equals(state)) {
                continue;
            }
            ACTIVE.put(player, state);
            ModifierLayer<IAnimation> layer = layerOf(player);
            if (layer != null) {
                boolean two = state % 2 == 0;
                int fade = two ? FADE_TO_TWO_HANDS : FADE_TO_ONE_HAND;
                KeyframeAnimation animation = switch (state) {
                    case 0 -> TWO_RIGHT;
                    case 1 -> ONE_RIGHT;
                    case 2 -> TWO_LEFT;
                    case 4 -> TOOL_RIGHT;
                    case 6 -> TOOL_LEFT;
                    case 12 -> MACE_RIGHT;
                    case 14 -> MACE_LEFT;
                    case 16 -> AXE_RIGHT;
                    case 18 -> AXE_LEFT;
                    case 20, 22 -> TideAnimations.calm(state == 22);
                    case 21, 23 -> TideAnimations.carry(state == 23);
                    case 25, 27 -> TideAnimations.carryBoth(state == 27);
                    case 24, 26 -> TideAnimations.ready(state == 26);
                    case 3 -> ONE_LEFT;
                    default -> bow(state - 8);
                };
                layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fade, Ease.INOUTSINE), new KeyframeAnimationPlayer(animation));
            }
        }
    }

    // La postura que toca (null = ninguna)
    private static Integer wanted(AbstractClientPlayer player, Integer now) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping() || player.isPassenger()
                || player.isSwimming() || player.isFallFlying() || player.onClimbable() || player.isVisuallyCrawling() || player.isUsingItem()
                || player.isAutoSpinAttack() || SpinAnimator.isAnimating(player)) {
            // (cargando o haciendo el giro / gran giro: la espada va como en el giro, con el filo hacia fuera; ver FirstPersonFit)
            return null;
        }
        ItemStack main = player.getMainHandItem();
        boolean left = player.getMainArm() == HumanoidArm.LEFT;
        if (main.getItem() instanceof net.minecraft.world.item.BowItem) {
            return Config.BOW_STANCE.get() ? 8 + (still(player, now) ? 0 : 1) + (left ? 2 : 0) : null;
        }
        if (!Config.SWORD_STANCE.get()) {
            return null;
        }
        if (Swords.isSword(main)) {
            // (con el combate de espada apagado, nada)
            return Config.SWORD_COMBAT.get() ? (twoHanded(player, now) ? 0 : 1) + (left ? 2 : 0) : null;
        }
        // El mazo: su postura pesada a dos manos, solo quieto
        if (com.comfyghoster.comfyscombat.Weapons.isMaceWeapon(main)) {
            return twoHanded(player, now) ? 12 + (left ? 2 : 0) : null;
        }
        if (com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(main)) {
            if (FistAnimator.strikeOf(player) != null || FistAnimator.isGuarding(player)) {
                TRIDENT_FOUGHT.put(player, player.tickCount);
            }
            Integer fought = TRIDENT_FOUGHT.get(player);
            boolean fighting = fought != null && player.tickCount - fought >= 0 && player.tickCount - fought < TRIDENT_READY_TICKS;
            boolean free = player.getOffhandItem().isEmpty() && !HungerHand.occupied(player);
            return (!twoHanded(player, now) ? free ? 25 : 21 : fighting ? 24 : 20) + (left ? 2 : 0);
        }
        // El hacha, a una mano: quieto, su postura; andando (o con algo en la otra mano), como la espada
        if (Swords.isAxe(main)) {
            return (twoHanded(player, now) ? 16 : 1) + (left ? 2 : 0);
        }
        // Pico, pala, azada: a dos manos solo quieto (andando, sin postura: como siempre)
        ToolKind kind = ToolKind.of(main);
        if (kind != null && kind.twoHanded) {
            return twoHanded(player, now) ? 4 + (left ? 2 : 0) : null;
        }
        return null;
    }

    // ¿Le toca la espada a dos manos? Quieto (un momento), en el suelo, sin correr y con la otra mano libre
    private static boolean twoHanded(AbstractClientPlayer player, Integer now) {
        // (con hambre, la otra mano está en la tripa: HungerHand)
        if (!player.getOffhandItem().isEmpty() || HungerHand.occupied(player)) {
            STILL_SINCE.remove(player);
            return false;
        }
        return still(player, now);
    }

    // ¿Está quieto (un momento), en el suelo y sin correr? (con margen: parar un instante entre dos pasos no cuenta)
    private static boolean still(AbstractClientPlayer player, Integer now) {
        if (player.isSprinting()) {
            STILL_SINCE.remove(player);
            return false;
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double speed = Math.sqrt(dx * dx + dz * dz);
        boolean wasTwo = now != null && now % 2 == 0;
        boolean moving = speed > (wasTwo ? WALK_START : WALK_STOP) || !player.onGround();
        if (moving) {
            STILL_SINCE.remove(player);
            return false;
        }
        Integer since = STILL_SINCE.get(player);
        if (since == null) {
            STILL_SINCE.put(player, player.tickCount);
            return wasTwo;
        }
        return wasTwo || player.tickCount - since >= SETTLE_TICKS;
    }

    // ¿Tiene ahora la espada a dos manos? (lo pregunta el estilo de espada para elegir el combo; a falta de postura, se mira lo mismo)
    public static boolean isTwoHanded(AbstractClientPlayer player) {
        Integer now = ACTIVE.get(player);
        if (now != null) {
            return now < 8 && now % 2 == 0;
        }
        return player.getOffhandItem().isEmpty() && !HungerHand.occupied(player) && !player.isSprinting() && player.onGround()
                && Math.hypot(player.getX() - player.xo, player.getZ() - player.zo) <= WALK_STOP;
    }

    // La capa de la postura, y si lleva ahora una del tridente (cualquiera) o una a una sola mano
    static IAnimation stanceLayer(AbstractClientPlayer player) {
        return layerOf(player);
    }

    static boolean tridentStance(AbstractClientPlayer player) {
        Integer now = ACTIVE.get(player);
        return now != null && now >= 20 && now <= 27;
    }

    static boolean tridentOneHand(AbstractClientPlayer player) {
        Integer now = ACTIVE.get(player);
        return now != null && now >= 20 && now <= 23;
    }

    // ¿Lo lleva cruzado delante, moviéndose?
    static boolean tridentCarried(AbstractClientPlayer player) {
        Integer now = ACTIVE.get(player);
        return now != null && (now == 25 || now == 27);
    }

    // ¿Lleva el tridente cogido con las dos manos (en guardia o en movimiento)?
    static boolean tridentReady(AbstractClientPlayer player) {
        Integer now = ACTIVE.get(player);
        return now != null && now >= 24 && now <= 27;
    }

    // ¿Lleva puesta la postura?
    public static boolean isHolding(AbstractClientPlayer player) {
        return ACTIVE.containsKey(player);
    }

    // A dos manos (en bucle de 40 ticks, respirando: los brazos y la cadera suben y bajan un poco)
    private static KeyframeAnimation createTwoHands(boolean left) {
        return createTwoHands(left, TWO_BLADE_UP, 1.0, "sword");
    }

    // (Para las pruebas de desarrollo: la postura a dos manos con otra inclinación de la hoja y, con rollSign -1, el roll al revés)
    static void probeTwoHand(AbstractClientPlayer player, double up, double rollSign) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null) {
            layer.setAnimation(new KeyframeAnimationPlayer(createTwoHands(player.getMainArm() == HumanoidArm.LEFT, up, rollSign, "sword")));
        }
    }

    // (what = "sword" o "tool": solo cambia el nombre; "up" es cuánto sube la hoja o el mango sobre la horizontal)
    private static KeyframeAnimation createTwoHands(boolean left, double up, double rollSign, String what) {
        double m = left ? -1.0 : 1.0;
        int length = 40;
        int half = length / 2;
        return buildLoop(what + "_two_hands_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            // El pie del otro lado delante (el del arma detrás), rodillas algo dobladas
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            double mainYaw = TWO_MAIN_YAW * m - TWO_BODY_YAW * m;
            track(main.pitch, 0, TWO_MAIN_PITCH, half, TWO_MAIN_PITCH - 3, length, TWO_MAIN_PITCH);
            track(main.yaw, 0, mainYaw, length, mainYaw);
            track(main.bend, 0, TWO_MAIN_ELBOW * Taijutsu.ARM_BEND, length, TWO_MAIN_ELBOW * Taijutsu.ARM_BEND);
            track(other.pitch, 0, TWO_OTHER_PITCH, half, TWO_OTHER_PITCH - 3, length, TWO_OTHER_PITCH);
            track(other.yaw, 0, TWO_OTHER_YAW * m - TWO_BODY_YAW * m, length, TWO_OTHER_YAW * m - TWO_BODY_YAW * m);
            track(other.bend, 0, TWO_OTHER_ELBOW * Taijutsu.ARM_BEND, length, TWO_OTHER_ELBOW * Taijutsu.ARM_BEND);
            // La hoja: calculada para el brazo en reposo y al tomar aire (los dos extremos de la respiración), así sigue recta al frente
            double[] blade = bladeFor(TWO_MAIN_PITCH, mainYaw, TWO_MAIN_ELBOW, TWO_LEAN, TWO_BODY_YAW * m, up);
            double[] bladeIn = bladeFor(TWO_MAIN_PITCH - 3, mainYaw, TWO_MAIN_ELBOW, TWO_LEAN - 1.5, TWO_BODY_YAW * m, up);
            track(item.pitch, 0, blade[0], half, bladeIn[0], length, blade[0]);
            track(item.roll, 0, blade[1] * rollSign, half, bladeIn[1] * rollSign, length, blade[1] * rollSign);
            track(a.body.yaw, 0, TWO_BODY_YAW * m, length, TWO_BODY_YAW * m);
            track(a.body.pitch, 0, TWO_LEAN, half, TWO_LEAN - 1.5, length, TWO_LEAN);
            track(a.body.y, 0, -0.04, half, -0.055, length, -0.04);
            // (la cabeza compensa el giro del torso: sigue mirando al frente)
            track(a.head.yaw, 0, -TWO_BODY_YAW * m, length, -TWO_BODY_YAW * m);
            track(frontLeg.pitch, 0, -10, length, -10);
            track(backLeg.pitch, 0, 9, length, 9);
            track(frontLeg.yaw, 0, -6 * m, length, -6 * m);
            track(backLeg.yaw, 0, 10 * m, length, 10 * m);
            track(frontLeg.bend, 0, 18, half, 22, length, 18);
            track(backLeg.bend, 0, 10, half, 13, length, 10);
        });
    }

    // El HACHA quieto (bucle de 40 ticks, respirando): el brazo del hacha algo adelantado con el codo doblado y la cabeza del hacha arriba y
    // delante; el otro brazo suelto, el cuerpo algo de lado y las rodillas dobladas, como en las demás guardias
    private static final double AXE_MAIN_PITCH = -16;
    private static final double AXE_MAIN_ROLL = 7;
    private static final double AXE_MAIN_ELBOW = 34;
    private static final double AXE_HANDLE_UP = 32;

    private static KeyframeAnimation createAxeHand(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 40;
        int half = length / 2;
        return buildLoop("axe_one_hand_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            double bodyYaw = TWO_BODY_YAW * m;
            track(main.pitch, 0, AXE_MAIN_PITCH, half, AXE_MAIN_PITCH - 3, length, AXE_MAIN_PITCH);
            track(main.yaw, 0, -bodyYaw, length, -bodyYaw);
            track(main.roll, 0, AXE_MAIN_ROLL * m, length, AXE_MAIN_ROLL * m);
            track(main.bend, 0, AXE_MAIN_ELBOW * Taijutsu.ARM_BEND, length, AXE_MAIN_ELBOW * Taijutsu.ARM_BEND);
            track(other.pitch, 0, 6, half, 4, length, 6);
            track(other.roll, 0, -8 * m, half, -9.5 * m, length, -8 * m);
            track(other.bend, 0, 26 * Taijutsu.ARM_BEND, half, 29 * Taijutsu.ARM_BEND, length, 26 * Taijutsu.ARM_BEND);
            double[] blade = bladeFor(AXE_MAIN_PITCH, -bodyYaw, AXE_MAIN_ELBOW, TWO_LEAN, bodyYaw, AXE_HANDLE_UP);
            track(item.pitch, 0, blade[0], length, blade[0]);
            track(item.roll, 0, blade[1], length, blade[1]);
            track(a.body.yaw, 0, bodyYaw, length, bodyYaw);
            track(a.body.pitch, 0, TWO_LEAN, half, TWO_LEAN - 1.5, length, TWO_LEAN);
            track(a.body.y, 0, -0.04, half, -0.055, length, -0.04);
            track(a.head.yaw, 0, -bodyYaw, length, -bodyYaw);
            track(frontLeg.pitch, 0, -10, length, -10);
            track(backLeg.pitch, 0, 9, length, 9);
            track(frontLeg.yaw, 0, -6 * m, length, -6 * m);
            track(backLeg.yaw, 0, 10 * m, length, 10 * m);
            track(frontLeg.bend, 0, 18, half, 22, length, 18);
            track(backLeg.bend, 0, 10, half, 13, length, 10);
        });
    }

    // La postura PESADA del mazo a dos manos (en bucle de 48 ticks, respiración lenta): los brazos más bajos y los codos más doblados (el peso
    // tira hacia abajo), el mango tumbado hacia delante con la cabeza del mazo baja, el torso echado adelante, la cadera más baja y las
    // rodillas bien dobladas; el peso se mece un poco de una pierna a otra
    private static final double MACE_MAIN_PITCH = -22;
    private static final double MACE_OTHER_PITCH = -18;
    private static final double MACE_MAIN_ELBOW = 34;
    private static final double MACE_OTHER_ELBOW = 44;
    private static final double MACE_LEAN = -9;
    private static final double MACE_HANDLE_UP = 18;

    private static KeyframeAnimation createMaceHands(boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 48;
        int half = length / 2;
        return buildLoop("mace_two_hands_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var item = left ? a.leftItem : a.rightItem;
            var frontLeg = left ? a.rightLeg : a.leftLeg;
            var backLeg = left ? a.leftLeg : a.rightLeg;
            double bodyYaw = TWO_BODY_YAW * 1.3 * m;
            double mainYaw = TWO_MAIN_YAW * m - bodyYaw;
            track(main.pitch, 0, MACE_MAIN_PITCH, half, MACE_MAIN_PITCH - 4, length, MACE_MAIN_PITCH);
            track(main.yaw, 0, mainYaw, length, mainYaw);
            track(main.bend, 0, MACE_MAIN_ELBOW * Taijutsu.ARM_BEND, half, (MACE_MAIN_ELBOW + 4) * Taijutsu.ARM_BEND,
                    length, MACE_MAIN_ELBOW * Taijutsu.ARM_BEND);
            track(other.pitch, 0, MACE_OTHER_PITCH, half, MACE_OTHER_PITCH - 4, length, MACE_OTHER_PITCH);
            track(other.yaw, 0, TWO_OTHER_YAW * m - bodyYaw, length, TWO_OTHER_YAW * m - bodyYaw);
            track(other.bend, 0, MACE_OTHER_ELBOW * Taijutsu.ARM_BEND, half, (MACE_OTHER_ELBOW + 4) * Taijutsu.ARM_BEND,
                    length, MACE_OTHER_ELBOW * Taijutsu.ARM_BEND);
            double[] handle = bladeFor(MACE_MAIN_PITCH, mainYaw, MACE_MAIN_ELBOW, MACE_LEAN, bodyYaw, MACE_HANDLE_UP);
            double[] handleIn = bladeFor(MACE_MAIN_PITCH - 4, mainYaw, MACE_MAIN_ELBOW + 4, MACE_LEAN - 2, bodyYaw, MACE_HANDLE_UP + 4);
            track(item.pitch, 0, handle[0], half, handleIn[0], length, handle[0]);
            track(item.roll, 0, handle[1], half, handleIn[1], length, handle[1]);
            track(a.body.yaw, 0, bodyYaw, length, bodyYaw);
            track(a.body.pitch, 0, MACE_LEAN, half, MACE_LEAN - 2, length, MACE_LEAN);
            track(a.body.roll, 0, 2 * m, half, -2 * m, length, 2 * m);
            track(a.body.y, 0, -0.1, half, -0.125, length, -0.1);
            track(a.head.yaw, 0, -bodyYaw, length, -bodyYaw);
            track(a.head.pitch, 0, -MACE_LEAN * 0.8, length, -MACE_LEAN * 0.8);
            track(frontLeg.pitch, 0, -16, length, -16);
            track(backLeg.pitch, 0, 13, length, 13);
            track(frontLeg.yaw, 0, -9 * m, length, -9 * m);
            track(backLeg.yaw, 0, 14 * m, length, 14 * m);
            track(frontLeg.bend, 0, 34, half, 30, length, 34);
            track(backLeg.bend, 0, 22, half, 27, length, 22);
        });
    }

    // El giro de la espada en la mano (pitch y roll, en grados) para la postura a dos manos de un diestro (m = 1) o un zurdo (m = -1): lo
    // usan también los golpes a dos manos (StanceStrikes), que salen de esta postura y vuelven a ella
    static double[] twoBlade(double m) {
        return bladeFor(TWO_MAIN_PITCH, TWO_MAIN_YAW * m - TWO_BODY_YAW * m, TWO_MAIN_ELBOW, TWO_LEAN, TWO_BODY_YAW * m, TWO_BLADE_UP);
    }

    // El giro de la espada en la mano (grados: {pitch, roll}) para que, con el brazo y el torso así, la hoja apunte RECTA AL FRENTE y
    // "up" grados hacia arriba. Cómo se coloca la espada (Player Animator y Minecraft): torso, brazo (giros Z, Y, X), codo (un giro X), los
    // giros fijos de Minecraft para el objeto en la mano (X -90°, Y 180°) y por último el giro de la animación (Z, Y, X). Con todo a cero
    // (el brazo colgando) la hoja apunta al frente; en el sistema del objeto, la hoja va a lo largo de +Y. Se busca la dirección que
    // queremos en ese sistema y el pitch y el roll que llevan +Y hasta ella (el giro Y no hace falta: los golpes tampoco lo usan)
    // (Espacio del modelo: y+ = abajo, z- = adelante)
    static double[] bladeFor(double armPitch, double armYaw, double elbow, double bodyPitch, double bodyYaw, double up) {
        org.joml.Quaternionf prefix = new org.joml.Quaternionf().rotationZYX(0.0f, (float) Math.toRadians(bodyYaw), (float) Math.toRadians(bodyPitch))
                .mul(new org.joml.Quaternionf().rotationZYX(0.0f, (float) Math.toRadians(armYaw), (float) Math.toRadians(armPitch)))
                .mul(new org.joml.Quaternionf().rotationX((float) Math.toRadians(elbow * Taijutsu.ARM_BEND)))
                .rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI);
        double u = Math.toRadians(up);
        org.joml.Vector3f t = prefix.conjugate().transform(new org.joml.Vector3f(0.0f, (float) -Math.sin(u), (float) -Math.cos(u)));
        // Rz(roll)·Rx(pitch) lleva (0, 1, 0) a (-cos p·sin r, cos p·cos r, sin p)
        double pitch = Math.asin(Math.max(-1.0, Math.min(1.0, t.z)));
        double roll = Math.atan2(-t.x, t.y);
        return new double[] {Math.toDegrees(pitch), Math.toDegrees(roll)};
    }

    // A una mano: SOLO el brazo de la espada y la hoja (lo demás, de las capas de debajo: los pasos, la antorcha...)
    private static KeyframeAnimation createOneHand(boolean left) {
        return createOneHand(left, ONE_MAIN_YAW, ONE_BLADE_PITCH, ONE_BLADE_YAW, ONE_BLADE_ROLL);
    }

    // (Para las pruebas de desarrollo: pone al jugador la postura a una mano con otro giro de la hoja, para comparar)
    static void probeOneHand(AbstractClientPlayer player, double armYaw, double bladePitch, double bladeYaw, double bladeRoll) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null) {
            layer.setAnimation(new KeyframeAnimationPlayer(createOneHand(player.getMainArm() == HumanoidArm.LEFT, armYaw, bladePitch, bladeYaw, bladeRoll)));
        }
    }

    private static KeyframeAnimation createOneHand(boolean left, double armYaw, double bladePitch, double bladeYaw, double bladeRoll) {
        double m = left ? -1.0 : 1.0;
        int length = 40;
        return buildLoop("sword_one_hand_" + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var item = left ? a.leftItem : a.rightItem;
            track(main.pitch, 0, ONE_MAIN_PITCH, length, ONE_MAIN_PITCH);
            track(main.yaw, 0, armYaw * m, length, armYaw * m);
            track(main.roll, 0, ONE_MAIN_ROLL * m, length, ONE_MAIN_ROLL * m);
            track(main.bend, 0, ONE_MAIN_ELBOW * Taijutsu.ARM_BEND, length, ONE_MAIN_ELBOW * Taijutsu.ARM_BEND);
            track(item.pitch, 0, bladePitch, length, bladePitch);
            track(item.yaw, 0, bladeYaw * m, length, bladeYaw * m);
            track(item.roll, 0, bladeRoll * m, length, bladeRoll * m);
        });
    }

    // ---- EL ARCO
    // La postura del arco que toca (0 = quieto, 1 = andando, +2 zurdo), hecha la primera vez
    private static net.minecraft.client.resources.model.BakedModel bowModel;

    private static KeyframeAnimation bow(int index) {
        // (con otro paquete de texturas el arco puede ser otro modelo: se vuelven a hacer)
        var model = BowShape.model(new ItemStack(net.minecraft.world.item.Items.BOW));
        if (model != bowModel) {
            bowModel = model;
            java.util.Arrays.fill(BOW, null);
        }
        if (BOW[index] == null) {
            BOW[index] = createBow(index % 2 == 0, index >= 2);
        }
        return BOW[index];
    }

    private static KeyframeAnimation createBow(boolean still, boolean left) {
        double m = left ? -1.0 : 1.0;
        int length = 40;
        int half = length / 2;
        double bodyYaw = still ? BOW_BODY_YAW * m : 0.0;
        double pitch = still ? BOW_MAIN_PITCH : BOW_WALK_PITCH;
        double elbow = still ? BOW_MAIN_ELBOW : BOW_WALK_ELBOW;
        // (el brazo del arco descuenta el giro del torso: así sigue junto a la pierna)
        double armYaw = -bodyYaw;
        double[] item = bowFor(left, pitch, armYaw, BOW_MAIN_ROLL * m, elbow, bodyYaw);
        double[] itemIn = bowFor(left, pitch - 2, armYaw, BOW_MAIN_ROLL * m, elbow, bodyYaw);
        return buildLoop("bow_" + (still ? "still_" : "walk_") + (left ? "left" : "right"), length, a -> {
            var main = left ? a.leftArm : a.rightArm;
            var other = left ? a.rightArm : a.leftArm;
            var hand = left ? a.leftItem : a.rightItem;
            track(main.pitch, 0, pitch, half, pitch - 2, length, pitch);
            track(main.yaw, 0, armYaw, length, armYaw);
            track(main.roll, 0, BOW_MAIN_ROLL * m, length, BOW_MAIN_ROLL * m);
            track(main.bend, 0, elbow * Taijutsu.ARM_BEND, length, elbow * Taijutsu.ARM_BEND);
            track(hand.pitch, 0, item[0], half, itemIn[0], length, item[0]);
            track(hand.yaw, 0, item[1], half, itemIn[1], length, item[1]);
            track(hand.roll, 0, item[2], half, itemIn[2], length, item[2]);
            track(hand.x, 0, item[3], half, itemIn[3], length, item[3]);
            track(hand.y, 0, item[4], half, itemIn[4], length, item[4]);
            track(hand.z, 0, item[5], half, itemIn[5], length, item[5]);
            if (!still) {
                return;
            }
            // La otra mano, suelta junto a la cadera y algo atrás (hacia el carcaj)
            track(other.pitch, 0, BOW_OTHER_PITCH, half, BOW_OTHER_PITCH + 2, length, BOW_OTHER_PITCH);
            track(other.yaw, 0, -bodyYaw, length, -bodyYaw);
            track(other.roll, 0, -BOW_OTHER_ROLL * m, length, -BOW_OTHER_ROLL * m);
            track(other.bend, 0, BOW_OTHER_ELBOW * Taijutsu.ARM_BEND, length, BOW_OTHER_ELBOW * Taijutsu.ARM_BEND);
            // El torso algo girado (el lado del arco delante) y respirando; la cabeza sigue mirando al frente
            track(a.body.yaw, 0, bodyYaw, length, bodyYaw);
            track(a.body.pitch, 0, -2, half, -3, length, -2);
            track(a.body.y, 0, -0.02, half, -0.035, length, -0.02);
            track(a.head.yaw, 0, -bodyYaw, length, -bodyYaw);
            // El pie del lado del arco algo delante, las rodillas un poco dobladas
            var frontLeg = left ? a.leftLeg : a.rightLeg;
            var backLeg = left ? a.rightLeg : a.leftLeg;
            track(frontLeg.pitch, 0, -6, length, -6);
            track(backLeg.pitch, 0, 5, length, 5);
            track(frontLeg.bend, 0, 9, half, 12, length, 9);
            track(backLeg.bend, 0, 6, half, 8, length, 6);
        });
    }

    // El giro del arco en la mano (grados: {pitch, yaw, roll}) y lo que se mueve (píxeles: {x, y, z}) para que, con el brazo y el torso así, el arco quede VERTICAL junto a la
    // pierna (la punta de arriba BOW_TILT grados hacia delante) y de canto hacia el lado (se ve de perfil, como lo lleva un arquero). Igual
    // que bladeFor, pero con el giro entero: hacia dónde van los brazos del arco en su modelo lo mide BowShape, y Minecraft le pone además su giro de "thirdperson_righthand" (se lee del modelo de verdad). Espacio del modelo: y+ = abajo, z- = adelante
    static double[] bowFor(boolean left, double armPitch, double armYaw, double armRoll, double elbow, double bodyYaw) {
        float d = (float) (Math.PI / 180.0);
        org.joml.Quaternionf prefix = new org.joml.Quaternionf().rotationZYX(0.0f, (float) bodyYaw * d, 0.0f)
                .mul(new org.joml.Quaternionf().rotationZYX((float) armRoll * d, (float) armYaw * d, (float) armPitch * d))
                .mul(new org.joml.Quaternionf().rotationX((float) (elbow * Taijutsu.ARM_BEND) * d))
                .rotateX((float) (-Math.PI / 2.0)).rotateY((float) Math.PI);
        // Lo que queremos: brazos del arco hacia arriba y algo adelante; la CUERDA HACIA EL CUERPO y la madera por delante. La cara plana mira siempre al mismo lado, en las dos manos: con la otra, el arco quedaría del revés
        double tilt = Math.toRadians(BOW_TILT);
        org.joml.Vector3f limbs = new org.joml.Vector3f(0.0f, (float) -Math.cos(tilt), (float) -Math.sin(tilt));
        org.joml.Vector3f face = new org.joml.Vector3f(1.0f, 0.0f, 0.0f);
        org.joml.Matrix3f want = new org.joml.Matrix3f(limbs, face, new org.joml.Vector3f(limbs).cross(face));
        BowShape shape = BowShape.of(new ItemStack(net.minecraft.world.item.Items.BOW));
        org.joml.Vector3f a0 = new org.joml.Vector3f(shape.limbs);
        org.joml.Vector3f n0 = new org.joml.Vector3f(shape.limbs).cross(shape.arrow);
        org.joml.Matrix3f model = new org.joml.Matrix3f(a0, n0, new org.joml.Vector3f(a0).cross(n0));
        org.joml.Quaternionf orient = new org.joml.Quaternionf().setFromNormalized(want.mul(model.transpose()));
        net.minecraft.client.renderer.block.model.ItemTransform transform = bowTransform(left);
        org.joml.Quaternionf display = bowDisplay(left, transform);
        org.joml.Quaternionf turn = prefix.conjugate().mul(orient).mul(display.conjugate());
        // (los ángulos para rotationZYX(z, y, x), sacados de la matriz: la getEulerAnglesZYX de JOML 1.10.5 falla con giros grandes)
        org.joml.Matrix3f r = turn.get(new org.joml.Matrix3f());
        double y = Math.asin(Math.max(-1.0, Math.min(1.0, -r.m02)));
        double x = Math.atan2(r.m12, r.m22);
        double z = Math.atan2(r.m01, r.m00);
        // La empuñadura, donde queda la del arco de Minecraft (con él, no se mueve nada)
        org.joml.Vector3f grip = vanillaGrip(left, new org.joml.Quaternionf(prefix), limbs, face).sub(turn.transform(shape.gripInHand(left, transform)));
        return new double[] {Math.toDegrees(x), Math.toDegrees(y), Math.toDegrees(z), grip.x, grip.y, grip.z};
    }

    // Dónde queda en la mano la empuñadura del arco de Minecraft puesto así. handInverse: el giro de la mano, al revés
    private static org.joml.Vector3f vanillaGrip(boolean left, org.joml.Quaternionf handInverse, org.joml.Vector3f limbs, org.joml.Vector3f face) {
        BowShape shape = BowShape.VANILLA;
        org.joml.Vector3f n0 = new org.joml.Vector3f(shape.limbs).cross(shape.arrow);
        org.joml.Matrix3f model = new org.joml.Matrix3f(new org.joml.Vector3f(shape.limbs), n0, new org.joml.Vector3f(shape.limbs).cross(n0));
        org.joml.Matrix3f want = new org.joml.Matrix3f(limbs, face, new org.joml.Vector3f(limbs).cross(face));
        org.joml.Quaternionf turn = handInverse.mul(new org.joml.Quaternionf().setFromNormalized(want.mul(model.transpose())))
                .mul(bowDisplay(left, VANILLA_BOW[left ? 1 : 0]).conjugate());
        return turn.transform(shape.gripInHand(left, VANILLA_BOW[left ? 1 : 0]));
    }

    // (de models/item/bow.json de Minecraft: thirdperson_righthand y thirdperson_lefthand)
    private static final net.minecraft.client.renderer.block.model.ItemTransform[] VANILLA_BOW = { vanillaBow(260.0f, -40.0f), vanillaBow(-280.0f, 40.0f) };

    private static net.minecraft.client.renderer.block.model.ItemTransform vanillaBow(float yaw, float roll) {
        return new net.minecraft.client.renderer.block.model.ItemTransform(new org.joml.Vector3f(-80.0f, yaw, roll),
                new org.joml.Vector3f(-1.0f / 16.0f, -2.0f / 16.0f, 2.5f / 16.0f), new org.joml.Vector3f(0.9f, 0.9f, 0.9f));
    }

    private static net.minecraft.client.renderer.block.model.ItemTransform bowTransform(boolean left) {
        return Minecraft.getInstance().getItemRenderer().getModel(new ItemStack(net.minecraft.world.item.Items.BOW), null, null, 0).getTransforms()
                .getTransform(left ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                        : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
    }

    // El giro que Minecraft da al arco en la mano en tercera persona (ItemTransform.apply: rotationXYZ, en la izquierda con Y y Z al revés)
    private static org.joml.Quaternionf bowDisplay(boolean left, net.minecraft.client.renderer.block.model.ItemTransform t) {
        float d = (float) (Math.PI / 180.0);
        float s = left ? -1.0f : 1.0f;
        return new org.joml.Quaternionf().rotationXYZ(t.rotation.x() * d, s * t.rotation.y() * d, s * t.rotation.z() * d)
                .mul(new org.joml.Quaternionf().rotationXYZ(t.rightRotation.x() * d, s * t.rightRotation.y() * d, s * t.rightRotation.z() * d));
    }

    private static void track(State axis, double... tickAndValue) {
        for (int i = 0; i + 1 < tickAndValue.length; i += 2) {
            key(axis, (int) tickAndValue[i], tickAndValue[i + 1], Ease.INOUTSINE);
        }
    }

    // En PRIMERA PERSONA, la espada a dos manos se baja un poco (si no, la hoja taparía el centro de la pantalla). Radianes
    private static final float FIRST_PERSON_LOWER = 0.3f;

    private static final class FirstPersonFit extends AbstractModifier {
        private final AbstractClientPlayer player;

        FirstPersonFit(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            // Con el giro o el gran giro puestos, la postura se aparta DEL TODO y al instante (sin esperar a su fundido de salida): las
            // animaciones del giro no mueven la espada en la mano (rightItem), así que lo que quedara de la postura le cambiaría el sentido
            // a la hoja. Así el giro conserva su espada de siempre, con el filo hacia fuera
            if (SpinAnimator.isAnimating(player)) {
                return value0;
            }
            Integer state = ACTIVE.get(player);
            // (el sitio del arco en la mano es para verlo desde fuera; en primera persona lo gira Comfy's First Person a su manera)
            if (type == TransformType.POSITION && state != null && state >= 8 && FirstPersonMode.isFirstPersonPass()
                    && ("rightItem".equals(modelName) || "leftItem".equals(modelName))) {
                return value0;
            }
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            if (type == TransformType.ROTATION && state != null && state < 8 && state % 2 == 0 && FirstPersonMode.isFirstPersonPass()
                    && ("rightArm".equals(modelName) || "leftArm".equals(modelName))) {
                return new Vec3f(Math.min(value.getX() + FIRST_PERSON_LOWER, 0.0f), value.getY(), value.getZ());
            }
            return value;
        }
    }
}
