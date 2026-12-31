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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

// CON HAMBRE (6 muslos o menos, cuando ya no se puede correr): el personaje se lleva una mano al estómago, va algo encogido y anda COJO:
//  - la mano IZQUIERDA sobre la tripa (codo doblado, el antebrazo cruzado delante). La derecha sigue con lo que lleve
//    (si la izquierda lleva algo y la derecha está vacía, se cambian). Con objetos en las DOS manos, no hay mano en la tripa
//  - QUIETO: solo esa postura (encogido, la mano en la tripa)
//  - ANDANDO: una cojera, AL RITMO DE LOS PASOS (StepAnimator.gait: el mismo reloj de pasos, así nada patina ni va a destiempo). La pierna
//    del lado de la mano en la tripa es la DÉBIL: da el paso más corto, la rodilla se le dobla poco y levanta menos el pie (la saca algo
//    hacia fuera). La SANA recibe el peso: al apoyarla el cuerpo cae un poco (esa rodilla se dobla para amortiguar) y se echa hacia ella;
//    al pasar a la débil el cuerpo sube (la débil va casi recta). El brazo libre se balancea más para compensar y la mano de la tripa
//    rebota un poco con cada caída
// Antes se veía "desbalanceado" porque la cojera tenía su propio ritmo (un ciclo cada 1,4 bloques, los pasos van a uno cada 2,2), el
// cuerpo ENTERO (con los pies) se inclinaba y ladeaba 8° y bajaba sin que las piernas lo supieran (los pies se hundían en el suelo), y a la
// pierna mala se le recortaba el giro a la mitad (el pie dejaba de pisar donde tocaba y patinaba). Ahora cada cambio de las piernas se
// calcula con la misma cinemática inversa que los pasos: los pies siguen en el suelo
// Va encima de los pasos (StepAnimator): los modifica (no los sustituye). Tu hambre la sabe el propio cliente; la de los DEMÁS jugadores
// solo la avisa el servidor de Comfy's Movements (si está instalado; ver MovementsBridge): sin él, en multijugador solo cojea tu personaje
public final class HungerLimp {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "hunger_limp");
    // Justo encima de los pasos (650) y DEBAJO de las manos que tocan (660) y del equilibrio (665): si la mano de la tripa toca una
    // pared o va a un botón, manda eso y luego vuelve a la tripa. Las acciones (900) y los golpes también mandan
    private static final int LAYER_PRIORITY = 655;
    private static final int HUNGRY_FOOD = 6;

    // Medidas de la pierna (las mismas que StepAnimator): muslo y espinilla en bloques, y lo más que se estira
    private static final float LEG = 6.0f / 16.0f * 0.9375f;
    private static final float REACH = LEG * 2.0f * 0.985f;
    // Encogido: el tronco doblado hacia delante (doblez de "torso" de bendy-lib, negativo = hacia delante: solo el tronco, los pies no se
    // mueven), quieto y algo más al caer sobre la pierna sana
    private static final float HUNCH = 0.2f;
    private static final float HUNCH_STEP = 0.03f;
    // (2026-12-25: todo más suave, a menos de la mitad: el usuario lo veía balancearse demasiado)
    // Lo que cae el cuerpo al recibir el peso la pierna sana (bloques) y lo que se echa hacia ella (de lado, bloques, y ladeo, radianes)
    private static final float DROP = 0.025f;
    private static final float SHIFT = 0.012f;
    private static final float ROLL = 0.018f;
    // La pierna débil: cuánto más atrás va su pie (bloques: el paso que da es más corto; poco, porque con la pierna estirada al apoyar,
    // retrasar el pie le dobla la rodilla, y la débil debe ir casi recta; adelantar el de la sana no se puede, ya va estirada del todo),
    // qué parte de lo que levanta el pie se queda sin levantar (la rodilla casi no se dobla) y cuánto se abre hacia fuera al adelantarla
    private static final float WEAK_BACK = 0.03f;
    private static final float WEAK_STIFF = 0.5f;
    private static final float WEAK_OUT = 0.05f;
    // El brazo libre se balancea esta fracción más; la mano de la tripa rebota (radianes) con la caída
    // CORRIENDO con hambre (Comfy's Movements lo permite) se nota más: la caída, el peso y el paso corto, multiplicados por esto
    private static final float RUN_BOOST = 2.3f;
    private static final float FREE_ARM = 0.2f;
    private static final float HAND_BOUNCE = 0.03f;

    private HungerLimp() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Limp::new);
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Limp limp) {
                limp.update();
            }
        }
    }

    // Para las pruebas: lo que calcula la cojera en este fotograma (cuánto cojea, caída, peso hacia la sana y cambios de las piernas)
    public static String debug(AbstractClientPlayer player, float delta) {
        if (!(PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Limp limp)) {
            return "-";
        }
        limp.compute(delta);
        return String.format("cojera=%.2f caida=%.3f peso=%.2f muslo D=%.3f I=%.3f rodilla D=%.3f I=%.3f", limp.limp, limp.drop, limp.lean,
                limp.rightPitch, limp.leftPitch, limp.rightKnee, limp.leftKnee);
    }

    private static final class Limp implements IAnimation {
        private final AbstractClientPlayer player;
        // Cuánto se ve la postura (0 a 1) y qué brazo va a la tripa (true = el izquierdo; su pierna es la débil)
        private float amount;
        private float amountO;
        private float hand;
        private float handO;
        private boolean leftOnBelly = true;
        private float run;
        private float runO;
        private int age;

        // Lo calculado para este fotograma (ver compute)
        private float frameDelta = Float.NaN;
        private int frameAge = -1;
        private float w;
        private float h;
        private float limp;
        private float drop;
        private float lean;
        private float hunch;
        private float bounce;
        private float rightPitch;
        private float rightKnee;
        private float rightRoll;
        private float leftPitch;
        private float leftKnee;
        private float leftRoll;

        Limp(AbstractClientPlayer player) {
            this.player = player;
        }

        void update() {
            age++;
            amountO = amount;
            handO = hand;
            runO = run;
            run += ((player.isSprinting() ? 1.0f : 0.0f) - run) * 0.2f;
            boolean hungry = Config.HUNGER_LIMP.get() && !player.isCreative() && !player.isSpectator()
                    && (player == Minecraft.getInstance().player ? player.getFoodData().getFoodLevel() <= HUNGRY_FOOD : MovementsBridge.isHungry(player))
                    && player.isAlive() && !player.isPassenger() && !player.isSwimming()
                    && !player.isFallFlying() && !player.onClimbable() && !player.isVisuallyCrawling() && !player.isSleeping();
            amount += ((hungry ? 1.0f : 0.0f) - amount) * 0.12f;
            if (amount < 0.01f && !hungry) {
                amount = 0.0f;
            }
            // ¿Qué mano va a la tripa? La izquierda; si lleva algo y la derecha está libre, la derecha; con las dos ocupadas, ninguna
            ItemStack left = itemIn(HumanoidArm.LEFT);
            ItemStack right = itemIn(HumanoidArm.RIGHT);
            float wantHand = 1.0f;
            if (!left.isEmpty() && !right.isEmpty()) {
                wantHand = 0.0f;
            } else if (!left.isEmpty()) {
                leftOnBelly = false;
            } else {
                leftOnBelly = true;
            }
            if (player.isUsingItem() || player.swinging) {
                wantHand = 0.0f;
            }
            hand += (wantHand - hand) * 0.25f;
        }

        private ItemStack itemIn(HumanoidArm arm) {
            return player.getMainArm() == arm ? player.getMainHandItem() : player.getOffhandItem();
        }

        @Override
        public boolean isActive() {
            return amount > 0.0f || amountO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        // Todo lo del fotograma de una vez (Player Animator pide cada pieza por separado, y la pierna necesita su muslo Y su rodilla)
        private void compute(float delta) {
            if (delta == frameDelta && age == frameAge) {
                return;
            }
            frameDelta = delta;
            frameAge = age;
            float a = Mth.lerp(delta, amountO, amount);
            w = a * a * (3.0f - 2.0f * a);
            h = Mth.lerp(delta, handO, hand) * w;
            limp = 0.0f;
            drop = 0.0f;
            lean = 0.0f;
            bounce = 0.0f;
            rightPitch = 0.0f;
            rightKnee = 0.0f;
            rightRoll = 0.0f;
            leftPitch = 0.0f;
            leftKnee = 0.0f;
            leftRoll = 0.0f;
            hunch = HUNCH * w;
            if (w <= 0.001f) {
                return;
            }
            StepAnimator.Gait g = StepAnimator.gait(player, delta);
            if (g == null || g.weight() <= 0.0f) {
                return;
            }
            // Cuánto cojea: con hambre, con los pasos a la vista y según lo que anda (parado, nada; a paso normal, del todo). Así la
            // entrada y la salida de la cojera son tan suaves como el arranque y la parada de los pasos
            limp = w * g.weight() * g.amount();
            if (limp <= 0.001f) {
                return;
            }
            boolean weakLeft = leftOnBelly;
            float uRight = g.uRight();
            float uLeft = uRight + 0.5f - (float) Math.floor(uRight + 0.5f);
            float uWeak = weakLeft ? uLeft : uRight;
            float uStrong = weakLeft ? uRight : uLeft;
            float stance = g.stance();
            // La caída: justo después de apoyar la pierna sana (su ciclo empieza al pisar), lo más abajo a ~1/5 del ciclo y de vuelta
            // arriba antes de pasar el peso a la débil
            float load = pulse(uStrong, -0.04f, 0.42f);
            float boost = Mth.lerp(Mth.lerp(delta, runO, run), 1.0f, RUN_BOOST);
            drop = (Config.WALK_BODY_DROP.get() ? DROP : 0.0f) * limp * load * boost;
            // El peso: sobre la sana mientras la apoya; sobre la débil, menos y más corto
            lean = (stanceArc(uStrong, stance) - 0.35f * stanceArc(uWeak, stance)) * limp * boost;
            hunch += HUNCH_STEP * limp * load * boost;
            bounce = load * limp;
            // Las piernas, con la misma IK que los pasos: el pie de cada una sigue donde lo puso el paso, pero con la cadera más baja (la
            // caída: la rodilla se dobla lo justo para que el pie no se hunda). La débil, además, con el pie algo más atrás (paso corto) y
            // levantándolo menos al adelantarla (la rodilla casi recta); y se abre un poco hacia fuera
            float weakLift = gaitLift(uWeak, stance) * g.lift();
            float[] right = leg(g.rightPitch(), g.rightKnee(), !weakLeft ? WEAK_BACK * limp * boost : 0.0f, drop - (!weakLeft ? WEAK_STIFF * weakLift * limp : 0.0f));
            float[] left = leg(g.leftPitch(), g.leftKnee(), weakLeft ? WEAK_BACK * limp * boost : 0.0f, drop - (weakLeft ? WEAK_STIFF * weakLift * limp : 0.0f));
            rightPitch = right[0];
            rightKnee = right[1];
            leftPitch = left[0];
            leftKnee = left[1];
            float out = WEAK_OUT * limp * gaitLift(uWeak, stance);
            if (weakLeft) {
                leftRoll = -out;
            } else {
                rightRoll = out;
            }
        }

        // Una pierna con el pie movido: (pitch, rodilla) de los pasos; back = el pie tanto más atrás (bloques); up = tanto más arriba
        // respecto a la cadera (la cadera baja: el pie, en el suelo, queda más cerca). Devuelve lo que cambian el muslo y la rodilla
        private static float[] leg(float pitch, float knee, float back, float up) {
            if (Math.abs(back) < 1.0e-4f && Math.abs(up) < 1.0e-4f) {
                return new float[] { 0.0f, 0.0f };
            }
            // Dónde está el pie ahora (atrás y abajo, desde la cadera): el muslo con su giro y la espinilla, doblada en la rodilla
            float footBack = LEG * (Mth.sin(pitch) + Mth.sin(pitch + knee)) + back;
            float footDown = LEG * (Mth.cos(pitch) + Mth.cos(pitch + knee)) - up;
            // LEY DE LOS COSENOS con dos huesos iguales: la rodilla, y el muslo algo más adelantado que la línea cadera-pie
            float distance = Mth.clamp(Mth.sqrt(footBack * footBack + footDown * footDown), 0.15f, REACH);
            float offset = (float) Math.acos(Mth.clamp(distance / (2.0f * LEG), -1.0f, 1.0f));
            float newPitch = (float) Math.atan2(footBack, footDown) - offset;
            return new float[] { newPitch - pitch, 2.0f * offset - knee };
        }

        // Un bulto suave de 0 a 1 entre a y b del ciclo (el ciclo da la vuelta: lo de justo antes del 0 cuenta como negativo)
        private static float pulse(float u, float a, float b) {
            float x = u > 0.9f ? u - 1.0f : u;
            if (x <= a || x >= b) {
                return 0.0f;
            }
            float s = Mth.sin(Mth.PI * (x - a) / (b - a));
            return s * s;
        }

        // De 0 a 1 y vuelta a 0 mientras el pie está apoyado (lo más a mitad del apoyo)
        private static float stanceArc(float u, float stance) {
            return u < stance ? Mth.sin(Mth.PI * u / stance) : 0.0f;
        }

        // Lo que levanta un pie (0 a 1), como en StepAnimator: nada apoyado; en el aire, un arco
        private static float gaitLift(float u, float stance) {
            if (u < stance) {
                return 0.0f;
            }
            float t = (u - stance) / (1.0f - stance);
            return Mth.sin(Mth.PI * (float) Math.pow(t, 0.8));
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (w <= 0.001f) {
                return value0;
            }
            // La pierna sana: la derecha si la débil es la izquierda (+1 = hacia la derecha)
            float strongSide = leftOnBelly ? 1.0f : -1.0f;
            boolean rotation = type == TransformType.ROTATION;
            switch (modelName) {
                case "body" -> {
                    // El cuerpo entero (con los pies): solo se echa un poco hacia la pierna sana y cae lo que las piernas ya saben (ver compute).
                    // Mismo convenio que los pasos: el peso a la derecha = hacia +X y ladeo negativo
                    if (rotation) {
                        return new Vec3f(value0.getX(), value0.getY(), value0.getZ() - ROLL * lean * strongSide);
                    }
                    if (type == TransformType.POSITION) {
                        return new Vec3f(value0.getX() + SHIFT * lean * strongSide, value0.getY() - drop, value0.getZ());
                    }
                    return value0;
                }
                case "torso" -> {
                    // Encogido hacia delante: solo el tronco (los pies no se mueven)
                    if (type == TransformType.BEND) {
                        return new Vec3f(value0.getX(), value0.getY() - hunch, value0.getZ());
                    }
                    return value0;
                }
                case "rightLeg" -> {
                    return legTransform(type, value0, rightPitch, rightKnee, rightRoll);
                }
                case "leftLeg" -> {
                    return legTransform(type, value0, leftPitch, leftKnee, leftRoll);
                }
                case "leftArm", "rightArm" -> {
                    boolean isLeft = "leftArm".equals(modelName);
                    if (isLeft != leftOnBelly) {
                        // El brazo LIBRE se balancea algo más (compensa al que no se mueve), si no está golpeando ni usando nada
                        if (rotation && h > 0.001f && limp > 0.001f && !player.isUsingItem() && player.getAttackAnim(tickDelta) <= 0.0f) {
                            return new Vec3f(value0.getX() * (1.0f + FREE_ARM * limp * h), value0.getY(), value0.getZ());
                        }
                        return value0;
                    }
                    if (h <= 0.001f) {
                        return value0;
                    }
                    float side = isLeft ? 1.0f : -1.0f;
                    // LA MANO SOBRE LA TRIPA, a la altura del ombligo. Antes el brazo iba muy adelantado (-0,55) y el codo casi en ángulo recto
                    // (-1,45): el antebrazo subía y la mano quedaba en el PECHO. Ahora el brazo cuelga casi recto (solo -15°), girado hacia
                    // dentro (48°), y el codo doblado ~57°: el antebrazo cruza delante de la tripa, algo inclinado hacia abajo, y la mano
                    // queda en el centro, sobre el ombligo, pegada al cuerpo (unos 4 px por delante del cuello, ~7 px por debajo del hombro)
                    if (type == TransformType.BEND) {
                        return new Vec3f(Mth.lerp(h, value0.getX(), 0.0f), Mth.lerp(h, value0.getY(), -1.0f), 0.0f);
                    }
                    if (rotation) {
                        // El brazo pegado al cuerpo y girado hacia dentro; el antebrazo (codo doblado) cruza hasta la tripa. Al cojear, la mano
                        // aprieta un poco hacia abajo con cada caída sobre la pierna sana (un rebote suave)
                        float pitch = -0.26f + HAND_BOUNCE * bounce;
                        float yaw = 0.84f * side;
                        float roll = 0.04f * side;
                        return new Vec3f(Mth.lerp(h, value0.getX(), pitch), Mth.lerp(h, value0.getY(), yaw), Mth.lerp(h, value0.getZ(), roll));
                    }
                    return value0;
                }
                default -> {
                    return value0;
                }
            }
        }

        // Lo que cambia la cojera en una pierna: el muslo (pitch) y su apertura (roll), y la rodilla (doblez)
        private static Vec3f legTransform(TransformType type, Vec3f value0, float pitch, float knee, float roll) {
            if (type == TransformType.ROTATION) {
                return new Vec3f(value0.getX() + pitch, value0.getY(), value0.getZ() + roll);
            }
            if (type == TransformType.BEND) {
                return new Vec3f(value0.getX(), value0.getY() + knee, value0.getZ());
            }
            return value0;
        }
    }
}
