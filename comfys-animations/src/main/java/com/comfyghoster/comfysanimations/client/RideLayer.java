package com.comfyghoster.comfysanimations.client;

import java.lang.reflect.Proxy;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.UseAnim;
import net.neoforged.fml.ModList;

// LA POSTURA DE JINETE. Una capa de Player Animator que, mientras el personaje (o una criatura humanoide) va montado, manda sobre todo el
// cuerpo y lo pone a cabalgar:
//  - piernas abiertas abrazando el lomo, rodillas dobladas y talones abajo (según la montura: caballo, camello, cerdo, strider, araña,
//    barca...)
//  - las DOS manos juntas en las riendas, sobre el cuello del caballo; los codos acompañan el paso
//  - el torso sigue el paso de la montura (al paso se mece, al trote rebota dos veces por zancada, al galope se inclina adelante y se
//    balancea), se echa atrás al frenar, se recoge al cargar el salto, se levanta en el aire y se hunde al caer; respira estando quieto
//  - la cabeza se queda estable mirando a donde mira el jugador (compensa el vaivén del torso)
//  - al atacar, solo el brazo que golpea suelta la rienda y da un tajo desde la silla (derecho y revés alternos con espada o hacha, un
//    directo a puño); la otra mano sigue en la rienda. Al acabar, vuelve suave a la rienda
//  - con arco, ballesta, tridente, catalejo... los brazos quedan libres (la animación del objeto manda); comiendo o con escudo, solo esa mano
// Va por encima de las capas de Combat, Movements, Tales... (≤ 2100): así ningún paso, patada o postura de esgrima a pie se cuela montado.
// Y por debajo del muelle (SpringLayer, 4400), que le da el rebote. Para los mobs se registra en Mob Player Animator (si está)
public final class RideLayer implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "ride");
    private static final int LAYER_PRIORITY = 4300;
    // Ticks en entrar o salir de la postura (al subir o bajar de la montura)
    private static final float BLEND_STEP = 0.2f;
    // Velocidad de la montura (bloques/tick) que cuenta como galope tendido
    private static final float GALLOP_SPEED = 0.30f;
    // Tras un tajo, si llega otro antes de esto (ticks), sale el contrario (derecho -> revés -> derecho...)
    private static final int COMBO_GAP = 22;

    // Tipo de montura: cómo van las piernas y si hay riendas
    private enum Mount {
        // caballo, burro, mula, llama, caballos esqueleto y zombi (y monturas desconocidas que sean seres vivos)
        HORSE(-1.30f, 0.50f, 0.26f, 1.45f, true),
        // camello: lomo más ancho
        CAMEL(-1.22f, 0.62f, 0.34f, 1.30f, true),
        // cerdo (y gallina, jinete de los bebés zombi): animal pequeño, las piernas casi tocan el suelo
        SMALL(-1.05f, 0.55f, 0.40f, 0.95f, true),
        // strider: alto y estrecho, las piernas cuelgan
        STRIDER(-1.10f, 0.40f, 0.22f, 1.50f, true),
        // araña (jinete arácnido): plana y ancha
        SPIDER(-1.20f, 0.75f, 0.42f, 1.20f, false),
        // barca: sentado con las piernas delante, remando
        BOAT(-1.41f, 0.30f, 0.08f, 0.40f, false),
        // vagoneta y cualquier otro asiento: sentado normal, los brazos libres
        SEAT(-1.41f, 0.314f, 0.0785f, 0.25f, false);

        final float legPitch;
        final float legYaw;
        final float legRoll;
        final float knee;
        final boolean reins;

        Mount(float legPitch, float legYaw, float legRoll, float knee, boolean reins) {
            this.legPitch = legPitch;
            this.legYaw = legYaw;
            this.legRoll = legRoll;
            this.knee = knee;
            this.reins = reins;
        }
    }

    // Estilos del golpe montado
    private enum Slash {
        FOREHAND(13), BACKHAND(13), PUNCH(9), CHOP(10);

        final int ticks;

        Slash(int ticks) {
            this.ticks = ticks;
        }
    }

    // Brazos en los remos (ver row): cabeceo del brazo con el mango atrás y delante, cuánto sube con la altura del mango, codo, giro y apertura
    private static final float OAR_PITCH_BACK = -0.30f;
    private static final float OAR_PITCH_FRONT = -1.00f;
    private static final float OAR_LIFT = 0.30f;
    private static final float OAR_ELBOW_BACK = 1.25f;
    private static final float OAR_ELBOW_FRONT = 0.30f;
    private static final float OAR_YAW = 0.0f;
    private static final float OAR_ROLL = 0.40f;

    private final LivingEntity rider;
    private Mount mount = Mount.HORSE;
    // Estado por tick (con su valor anterior, para interpolar entre ticks)
    private float blend;
    private float blendO;
    private float speed;
    private float speedO;
    private float brake;
    private float brakeO;
    private float turn;
    private float turnO;
    private float air;
    private float airO;
    private float rise;
    private float riseO;
    private float land;
    private float landO;
    private float charge;
    private float chargeO;
    private float freeRight;
    private float freeRightO;
    private float freeLeft;
    private float freeLeftO;
    private float phaseAcc;
    private float phaseAccO;
    private boolean vehicleWasGround = true;
    private float fallSpeed;
    // El tajo en curso
    private Slash slash;
    private int slashTick = -1;
    private boolean slashRight = true;
    private Slash lastSlash;
    private int lastSlashEnd = -1000;
    private boolean wasSwinging;
    private int lastSwingTime;

    // La postura calculada para este fotograma
    private float frameBlend;
    private float bodyX;
    private float bodyZ;
    private float bodyY;
    private float lean;
    private float torsoYaw;
    private float legPitch;
    private float legYaw;
    private float legRoll;
    private float knee;
    private final float[] rightArm = new float[4];
    private final float[] leftArm = new float[4];
    private float frameFreeRight;
    private float frameFreeLeft;

    private RideLayer(LivingEntity rider) {
        this.rider = rider;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, RideLayer::new);
        registerMobLayer();
    }

    // La misma capa para zombis, esqueletos y demás humanoides (con Mob Player Animator). Por reflexión: no es una dependencia
    private static void registerMobLayer() {
        if (!ModList.get().isLoaded("mobplayeranimator")) {
            return;
        }
        try {
            Class<?> factoryType = Class.forName("me.Thelnfamous1.mobplayeranimator.api.MobAnimationFactory");
            Object holder = factoryType.getField("ANIMATION_DATA_FACTORY").get(null);
            Object factory = Proxy.newProxyInstance(factoryType.getClassLoader(), new Class<?>[] { factoryType }, (proxy, method, args) -> {
                if (method.getName().equals("invoke")) {
                    return args != null && args.length > 0 && args[0] instanceof LivingEntity entity ? new RideLayer(entity) : null;
                }
                // (los de Object, a mano: pasárselos otra vez a "proxy" volvería a entrar aquí sin fin)
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> args != null && args.length > 0 && proxy == args[0];
                    case "toString" -> "Comfy's Animations ride layer factory";
                    default -> null;
                };
            });
            holder.getClass().getMethod("registerFactory", ResourceLocation.class, int.class, factoryType).invoke(holder, LAYER_ID,
                    LAYER_PRIORITY, factory);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysAnimations.LOGGER.warn("Mob Player Animator is installed but could not be used; mob riders keep the vanilla pose", e);
        }
    }

    private static boolean enabled() {
        return Config.SPEC.isLoaded() && Config.RIDE_ANIMATIONS.get();
    }

    @Override
    public boolean isActive() {
        return blend > 0.0f || blendO > 0.0f || (rider.isPassenger() && enabled());
    }

    // ---------------------------------------------------------------- cada tick: lo que hace la montura
    @Override
    public void tick() {
        blendO = blend;
        speedO = speed;
        brakeO = brake;
        turnO = turn;
        airO = air;
        riseO = rise;
        landO = land;
        chargeO = charge;
        freeRightO = freeRight;
        freeLeftO = freeLeft;
        phaseAccO = phaseAcc;
        boolean on = enabled() && rider.isPassenger() && rider.isAlive() && !rider.isSleeping();
        blend = approach(blend, on ? 1.0f : 0.0f, BLEND_STEP);
        Entity vehicle = rider.getVehicle();
        if (vehicle != null) {
            mount = mountOf(vehicle);
            double dx = vehicle.getX() - vehicle.xo;
            double dz = vehicle.getZ() - vehicle.zo;
            double dy = vehicle.getY() - vehicle.yo;
            float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
            // (un teletransporte no es velocidad)
            if (horizontal > 2.0f) {
                horizontal = 0.0f;
                dy = 0.0;
            }
            float before = speed;
            speed += (horizontal - speed) * 0.3f;
            float acc = speed - before;
            // Frenar (perder velocidad de golpe) echa el cuerpo atrás
            brake += (Mth.clamp(-acc * 30.0f, 0.0f, 1.0f) - brake) * 0.35f;
            float yawRate = Mth.wrapDegrees(vehicle.getYRot() - vehicle.yRotO);
            turn += (Mth.clamp(yawRate / 12.0f, -1.0f, 1.0f) - turn) * 0.25f;
            boolean grounded = vehicle.onGround() || vehicle.isInWater() || mount == Mount.BOAT || mount == Mount.SEAT;
            air = approach(air, grounded ? 0.0f : 1.0f, grounded ? 0.34f : 0.2f);
            rise += (Mth.clamp((float) dy * 4.0f, -1.0f, 1.0f) - rise) * 0.4f;
            if (!grounded) {
                fallSpeed = (float) Math.max(0.0, -dy);
            } else if (!vehicleWasGround && fallSpeed > 0.12f) {
                land = Math.min(1.0f, 0.4f + fallSpeed * 2.0f);
                fallSpeed = 0.0f;
            }
            vehicleWasGround = grounded;
            // (para las monturas sin patas que animar, el "paso" sale de la distancia recorrida)
            phaseAcc += horizontal * 2.2f;
        }
        land *= 0.8f;
        // Cargar el salto del caballo (mantener Espacio): el jinete se recoge
        float wantCharge = rider instanceof LocalPlayer local && vehicle instanceof AbstractHorse ? local.getJumpRidingScale() : 0.0f;
        charge += (wantCharge - charge) * 0.4f;
        updateFreeHands();
        updateSlash();
    }

    // ¿Qué mano suelta la rienda porque usa un objeto? (arco, ballesta, comer, escudo...)
    private void updateFreeHands() {
        float right = 0.0f;
        float left = 0.0f;
        if (!mount.reins && mount != Mount.BOAT) {
            right = 1.0f;
            left = 1.0f;
        }
        if (rider.isUsingItem()) {
            UseAnim anim = rider.getUseItem().getUseAnimation();
            boolean both = anim == UseAnim.BOW || anim == UseAnim.CROSSBOW || anim == UseAnim.SPEAR || anim == UseAnim.SPYGLASS
                    || anim == UseAnim.TOOT_HORN || anim == UseAnim.BRUSH;
            if (both) {
                right = 1.0f;
                left = 1.0f;
            } else if (armOf(rider.getUsedItemHand()) == HumanoidArm.RIGHT) {
                right = 1.0f;
            } else {
                left = 1.0f;
            }
        }
        // Ballesta cargada en la mano: se sujeta apuntando (con las dos)
        if (charged(rider.getMainHandItem()) || charged(rider.getOffhandItem())) {
            right = 1.0f;
            left = 1.0f;
        }
        // Un esqueleto (u otro mob) apuntando con su arco
        if (rider instanceof Mob mob && mob.isAggressive() && (mob.getMainHandItem().getItem() instanceof ProjectileWeaponItem
                || mob.getOffhandItem().getItem() instanceof ProjectileWeaponItem)) {
            right = 1.0f;
            left = 1.0f;
        }
        freeRight = approach(freeRight, right, 0.25f);
        freeLeft = approach(freeLeft, left, 0.25f);
    }

    private static boolean charged(ItemStack stack) {
        return stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    private HumanoidArm armOf(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? rider.getMainArm() : rider.getMainArm().getOpposite();
    }

    // Cada vez que el jinete da un golpe (el "swing" de Minecraft, también el de los zombis), empieza un tajo desde la silla
    private void updateSlash() {
        boolean swinging = rider.swinging;
        boolean newSwing = swinging && (!wasSwinging || rider.swingTime < lastSwingTime);
        wasSwinging = swinging;
        lastSwingTime = rider.swingTime;
        if (slashTick >= 0) {
            slashTick++;
            if (slashTick >= slash.ticks) {
                lastSlash = slash;
                lastSlashEnd = rider.tickCount;
                slashTick = -1;
                slash = null;
            }
        }
        if (!newSwing || blend <= 0.0f) {
            return;
        }
        // Un golpe nuevo con el tajo anterior aún a medias (pasado el impacto) lo encadena; si no ha llegado al impacto, se respeta
        if (slashTick >= 0 && slashTick < slash.ticks * 0.5f) {
            return;
        }
        if (slashTick >= 0) {
            lastSlash = slash;
            lastSlashEnd = rider.tickCount;
        }
        InteractionHand hand = rider.swingingArm == null ? InteractionHand.MAIN_HAND : rider.swingingArm;
        slashRight = armOf(hand) == HumanoidArm.RIGHT;
        ItemStack stack = rider.getItemInHand(hand);
        boolean combo = rider.tickCount - lastSlashEnd <= COMBO_GAP;
        if (stack.isEmpty()) {
            slash = Slash.PUNCH;
        } else if (stack.getItem() instanceof SwordItem || stack.getItem() instanceof AxeItem || stack.getItem() instanceof TridentItem
                || stack.getItem() instanceof MaceItem) {
            slash = combo && lastSlash == Slash.FOREHAND ? Slash.BACKHAND : Slash.FOREHAND;
        } else {
            slash = Slash.CHOP;
        }
        slashTick = 0;
    }

    private static Mount mountOf(Entity vehicle) {
        if (vehicle instanceof Camel) {
            return Mount.CAMEL;
        }
        if (vehicle instanceof AbstractHorse) {
            return Mount.HORSE;
        }
        if (vehicle instanceof Pig || vehicle instanceof Chicken) {
            return Mount.SMALL;
        }
        if (vehicle instanceof Strider) {
            return Mount.STRIDER;
        }
        if (vehicle instanceof Spider) {
            return Mount.SPIDER;
        }
        if (vehicle instanceof Boat) {
            return Mount.BOAT;
        }
        return vehicle instanceof LivingEntity ? Mount.HORSE : Mount.SEAT;
    }

    // ---------------------------------------------------------------- cada fotograma: la postura
    @Override
    public void setupAnim(float pt) {
        float b = Mth.lerp(pt, blendO, blend);
        frameBlend = b * b * (3.0f - 2.0f * b);
        if (frameBlend <= 0.001f) {
            return;
        }
        Entity vehicle = rider.getVehicle();
        float t = rider.tickCount + pt;
        float sp = Mth.lerp(pt, speedO, speed);
        float g = Mth.clamp(sp / GALLOP_SPEED, 0.0f, 1.3f);
        // Cuánto hay de cada aire: quieto, al paso, al trote, al galope (se funden entre sí)
        float moving = smooth((g - 0.02f) / 0.08f);
        float still = 1.0f - moving;
        float walk = moving * (1.0f - smooth((g - 0.25f) / 0.2f));
        float trot = smooth((g - 0.25f) / 0.2f) * (1.0f - smooth((g - 0.68f) / 0.2f));
        float gallop = smooth((g - 0.68f) / 0.2f);
        // El paso de la montura: sincronizado con sus patas si las tiene
        float phase;
        if (vehicle instanceof LivingEntity living && !(vehicle instanceof Boat)) {
            phase = living.walkAnimation.position(pt) * 0.6662f;
        } else {
            phase = Mth.lerp(pt, phaseAccO, phaseAcc);
        }
        float s1 = Mth.sin(phase);
        float s2 = Mth.sin(phase * 2.0f);
        // Trote: dos botes por zancada (uno por cada par de patas en diagonal)
        float bump = Math.abs(s1) - 0.637f;
        float brk = Mth.lerp(pt, brakeO, brake);
        float trn = Mth.lerp(pt, turnO, turn);
        float inAir = Mth.lerp(pt, airO, air);
        float up = Mth.clamp(Mth.lerp(pt, riseO, rise), 0.0f, 1.0f);
        float lnd = Mth.lerp(pt, landO, land);
        float chg = Mth.lerp(pt, chargeO, charge);
        float breath = Mth.sin(t * 0.09f);
        float stand = vehicle instanceof AbstractHorse horse ? horse.getStandAnim(pt) : 0.0f;
        boolean small = mount == Mount.SMALL;
        boolean sitting = mount == Mount.BOAT || mount == Mount.SEAT;
        float gait = sitting ? 0.25f : 1.0f;

        // Torso y cuerpo
        lean = 0.07f + 0.03f * breath * still;
        lean += ((0.08f + 0.02f * s2) * walk + 0.17f * trot + (0.40f + 0.06f * s1) * gallop) * gait;
        lean -= 0.35f * brk * gait;
        lean += 0.35f * chg;
        lean += inAir * (0.22f - 0.45f * up);
        lean -= 0.22f * lnd;
        lean += 0.55f * stand;
        bodyX = (0.06f * s1 * gallop - 0.08f * brk + 0.25f * stand) * gait;
        bodyY = 0.004f * breath * still + (0.012f * s2 * walk + 0.07f * bump * trot + (0.05f * Mth.sin(phase - 0.9f) + 0.02f) * gallop) * gait;
        bodyY += 0.06f * inAir - 0.10f * lnd - 0.04f * chg;
        bodyZ = (0.035f * s1 * walk) * gait - Mth.clamp(trn, -1.0f, 1.0f) * 0.14f * Math.min(1.0f, g * 2.0f);
        torsoYaw = 0.0f;

        // Piernas: abrazan el lomo; al galope aprietan más y se mecen con el paso; en el aire, de pie en los estribos
        legPitch = mount.legPitch + 0.05f * s1 * (trot + gallop) * gait;
        legYaw = mount.legYaw;
        legRoll = mount.legRoll + 0.04f * gallop * gait;
        knee = mount.knee + (0.10f * gallop + 0.06f * bump * trot) * gait + 0.25f * inAir + 0.2f * chg;

        // Brazos en las riendas: las dos manos juntas delante, sobre el cuello; el bote del paso las hace subir y bajar
        float bob = (0.5f * s2 * walk + bump * trot + 0.6f * s1 * gallop) * gait;
        if (mount == Mount.BOAT) {
            row(vehicle, pt);
        } else {
            float reach = small ? -0.25f : -0.42f;
            // (los brazos van con el torso: si se inclina, se compensa para que las manos sigan en el cuello)
            float armX = reach + 0.55f * Math.max(0.0f, lean - 0.07f) - 0.06f * bob - 0.02f * breath * still;
            float elbow = (small ? 0.75f : 0.95f) + 0.12f * bob + 0.03f * breath * still;
            set(rightArm, armX, -0.30f, 0.02f, elbow);
            set(leftArm, armX, 0.30f, -0.02f, elbow);
        }
        frameFreeRight = smooth(Mth.lerp(pt, freeRightO, freeRight));
        frameFreeLeft = smooth(Mth.lerp(pt, freeLeftO, freeLeft));
        if (slash != null && slashTick >= 0) {
            applySlash((slashTick + pt) / slash.ticks);
        }
    }

    // En barca: cada mano agarra el mango de SU remo y lo sigue. El remo lo dibuja Minecraft con dos ángulos que salen de
    // getRowingTime (lado 0 = remo izquierdo, 1 = derecho): el "barrido" (de proa a popa) y la "altura" (pala dentro o fuera del agua).
    // Con los mismos cálculos, el brazo se estira hacia delante cuando el mango va a proa y se recoge (codo atrás) al tirar; si solo rema
    // un lado (al girar), solo se mueve ese brazo. El torso se inclina con la remada
    private void row(Entity vehicle, float pt) {
        float rightReach = 0.5f;
        float leftReach = 0.5f;
        float rightLift = 0.5f;
        float leftLift = 0.5f;
        if (vehicle instanceof Boat boat) {
            float fl = boat.getRowingTime(0, pt);
            float fr = boat.getRowingTime(1, pt);
            leftReach = (Mth.sin(-fl + 1.0f) + 1.0f) * 0.5f;
            rightReach = (Mth.sin(-fr + 1.0f) + 1.0f) * 0.5f;
            leftLift = (Mth.sin(-fl) + 1.0f) * 0.5f;
            rightLift = (Mth.sin(-fr) + 1.0f) * 0.5f;
        }
        oar(rightArm, rightReach, rightLift, 1.0f);
        oar(leftArm, leftReach, leftLift, -1.0f);
        lean += 0.22f * ((rightReach + leftReach) * 0.5f - 0.5f);
    }

    // Un brazo en su remo: reach 0 = mango atrás (tirando), 1 = mango delante (brazo estirado); lift = altura del mango
    private void oar(float[] arm, float reach, float lift, float side) {
        float x = OAR_PITCH_BACK + (OAR_PITCH_FRONT - OAR_PITCH_BACK) * reach + OAR_LIFT * (lift - 0.5f);
        float elbow = OAR_ELBOW_BACK + (OAR_ELBOW_FRONT - OAR_ELBOW_BACK) * reach;
        set(arm, x, OAR_YAW * side, OAR_ROLL * side, elbow);
    }

    // El tajo desde la silla: el brazo que golpea sale de la rienda, sube, corta y vuelve; el torso se gira con él
    private void applySlash(float u) {
        // Posturas clave del brazo derecho: {cabeceo X, giro Y, apertura Z, codo, giro del torso, inclinación extra}
        float[] k1;
        float[] k2;
        float[] k3;
        switch (slash) {
            case FOREHAND -> {
                // Derecho: de arriba a la derecha, cruzando hacia abajo a la izquierda
                k1 = new float[] { -2.55f, 0.35f, 0.30f, 0.55f, 0.32f, -0.05f };
                k2 = new float[] { -0.95f, -0.85f, -0.05f, 0.15f, -0.32f, 0.18f };
                k3 = new float[] { -0.65f, -1.00f, 0.00f, 0.30f, -0.38f, 0.14f };
            }
            case BACKHAND -> {
                // Revés: el brazo cruzado delante del pecho sale barriendo hacia fuera
                k1 = new float[] { -1.30f, -1.00f, -0.10f, 1.50f, -0.30f, 0.05f };
                k2 = new float[] { -1.55f, 0.95f, 0.55f, 0.10f, 0.36f, 0.10f };
                k3 = new float[] { -1.35f, 1.10f, 0.60f, 0.25f, 0.40f, 0.08f };
            }
            case PUNCH -> {
                // Directo: se recoge el puño y sale recto
                k1 = new float[] { -0.90f, 0.10f, 0.20f, 1.90f, 0.22f, 0.00f };
                k2 = new float[] { -1.55f, -0.20f, 0.00f, 0.05f, -0.28f, 0.12f };
                k3 = new float[] { -1.45f, -0.18f, 0.00f, 0.15f, -0.25f, 0.10f };
            }
            default -> {
                // Golpe corto con otra cosa en la mano (picar, usar...)
                k1 = new float[] { -2.30f, 0.00f, 0.10f, 0.80f, 0.10f, 0.00f };
                k2 = new float[] { -0.95f, -0.10f, 0.00f, 0.30f, -0.15f, 0.08f };
                k3 = new float[] { -0.85f, -0.10f, 0.00f, 0.35f, -0.12f, 0.06f };
            }
        }
        float[] arm = slashRight ? rightArm : leftArm;
        float side = slashRight ? 1.0f : -1.0f;
        // La rienda de la que sale (en espejo para el brazo derecho)
        float[] rest = { arm[0], arm[1] * side, arm[2] * side, arm[3], 0.0f, 0.0f };
        float[] pose = new float[6];
        if (u < 0.30f) {
            mix(pose, rest, k1, easeOut(u / 0.30f));
        } else if (u < 0.50f) {
            float s = (u - 0.30f) / 0.20f;
            mix(pose, k1, k2, s * s);
        } else if (u < 0.64f) {
            mix(pose, k2, k3, smooth((u - 0.50f) / 0.14f));
        } else {
            mix(pose, k3, rest, smooth((u - 0.64f) / 0.36f));
        }
        set(arm, pose[0], pose[1] * side, pose[2] * side, pose[3]);
        torsoYaw = pose[4] * side;
        lean += pose[5];
        // (el brazo que golpea manda: aunque estuviera "libre" por otra cosa, el tajo se ve)
        if (slashRight) {
            frameFreeRight = 0.0f;
        } else {
            frameFreeLeft = 0.0f;
        }
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        float w = frameBlend;
        if (w <= 0.001f) {
            return value0;
        }
        switch (modelName) {
            case "body" -> {
                if (type == TransformType.ROTATION) {
                    return mix(value0, w, bodyX, value0.getY(), bodyZ);
                }
                if (type == TransformType.POSITION) {
                    return mix(value0, w, 0.0f, bodyY, 0.0f);
                }
            }
            case "torso" -> {
                if (type == TransformType.ROTATION) {
                    return mix(value0, w, 0.0f, torsoYaw, 0.0f);
                }
                if (type == TransformType.BEND) {
                    // (en bendy-lib el doblez positivo del torso lo echa hacia atrás: "lean" positivo es hacia delante)
                    return mix(value0, w, 0.0f, -lean, 0.0f);
                }
            }
            case "head" -> {
                if (type == TransformType.ROTATION) {
                    // Mira a donde mira el jugador: se le quita el vaivén del cuerpo entero (el doblez del torso no gira la cabeza, solo la lleva)
                    return mix(value0, w, Mth.clamp(value0.getX() - bodyX, -1.5f, 1.5f), value0.getY(), value0.getZ() - bodyZ);
                }
            }
            case "rightLeg", "leftLeg" -> {
                float side = modelName.equals("rightLeg") ? 1.0f : -1.0f;
                if (type == TransformType.ROTATION) {
                    return mix(value0, w, legPitch, legYaw * side, legRoll * side);
                }
                if (type == TransformType.BEND) {
                    return mix(value0, w, 0.0f, knee, 0.0f);
                }
                if (type == TransformType.POSITION) {
                    return mix(value0, w, -1.9f * side, 12.0f, 0.1f);
                }
            }
            case "rightArm", "leftArm" -> {
                boolean right = modelName.equals("rightArm");
                float[] arm = right ? rightArm : leftArm;
                // (si la mano está libre por un objeto, se deja lo que hay debajo: la animación del arco, del escudo...)
                float aw = w * (1.0f - (right ? frameFreeRight : frameFreeLeft));
                if (aw <= 0.001f) {
                    return value0;
                }
                float side = right ? 1.0f : -1.0f;
                if (type == TransformType.ROTATION) {
                    return mix(value0, aw, arm[0], arm[1] + torsoYaw, arm[2]);
                }
                if (type == TransformType.BEND) {
                    return mix(value0, aw, 0.0f, -arm[3], 0.0f);
                }
                if (type == TransformType.POSITION) {
                    // El hombro va con el giro del torso (como hace Minecraft al golpear)
                    return mix(value0, aw, -Mth.cos(torsoYaw) * 5.0f * side, value0.getY(), Mth.sin(torsoYaw) * 5.0f * side);
                }
            }
            default -> {
            }
        }
        return value0;
    }

    // ---------------------------------------------------------------- utilidades
    private static Vec3f mix(Vec3f from, float w, float x, float y, float z) {
        return new Vec3f(Mth.lerp(w, from.getX(), x), Mth.lerp(w, from.getY(), y), Mth.lerp(w, from.getZ(), z));
    }

    private static void mix(float[] out, float[] a, float[] b, float t) {
        for (int i = 0; i < out.length; i++) {
            out[i] = Mth.lerp(t, a[i], b[i]);
        }
    }

    private static void set(float[] arm, float x, float y, float z, float elbow) {
        arm[0] = x;
        arm[1] = y;
        arm[2] = z;
        arm[3] = elbow;
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return x * x * (3.0f - 2.0f * x);
    }

    private static float easeOut(float x) {
        x = Mth.clamp(x, 0.0f, 1.0f);
        return 1.0f - (1.0f - x) * (1.0f - x);
    }
}
