package com.comfyghoster.comfysfirstperson.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysfirstperson.ComfysFirstPerson;
import com.comfyghoster.comfysfirstperson.Config;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions.Kind;
import com.mojang.blaze3d.vertex.PoseStack;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

// LA PRIMERA PERSONA DE COMFY'S. Player Animator sabe dibujar tu cuerpo "desde los ojos" (FirstPersonMode.THIRD_PERSON_MODEL): en vez de las
// manos planas de Minecraft se ven tus BRAZOS de verdad (con lo que llevan en la mano, sus codos doblados y su tamaño). Esta capa, la más
// alta de todas, lo pide SIEMPRE en primera persona y decide cómo se colocan los brazos, mezclando tres cosas:
//  1) REPOSO VIVO (cuando no haces nada especial): las dos manos delante, la derecha algo más arriba que la izquierda; respiran, se balancean
//     al andar (más al correr), se retrasan un poco al girar la cámara y vuelven, suben al caer y rebotan al aterrizar, bajan al agacharte,
//     y la derecha golpea al minar o poner bloques
//  2) ACCIONES de Combat y Movements (puñetazos, espada, guardia, giro, dash, volteretas, paredes, valla...): su animación de verdad,
//     ENCUADRADA para que se vea desde los ojos (el cuerpo quieto respecto a la cámara, los brazos dentro de la vista)
//  3) ENTORNO (manos que tocan paredes y botones, equilibrio, cojera, comer): la animación casi sin tocar, porque apunta al sitio real del
//     mundo (la pared, el botón): así la mano va justo ahí, visto desde la cámara
// En las PATADAS se ven también las piernas. Con los impact frames de Combat, las manos se sacuden y retroceden un instante.
// Con Comfy's Tales, los brazos llevan su cuerpo y su ropa (FirstPersonBody de Tales), no la skin
public final class FirstPersonLayer {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysFirstPerson.MODID, "first_person");
    private static final int LAYER_PRIORITY = 5000;

    // QUÉ CAPAS HAY: no hay una lista fija. Cada mod Comfy's apunta sus capas en Comfy's Core al arrancar (api.client.FirstPersonActions),
    // cada una con su TIPO, y aquí se leen de ahí (así una capa nueva de Combat o Movements sale sola en primera persona):
    //  - ATTACK (golpes, giro, guardia, rodar, revivir, ballesta, el golpe de minar: Combat) y MOVE (movimientos y nado: Movements): se
    //    encuadran. El golpe de minar de Combat cuenta como acción: se ve LA MISMA animación que en tercera; el picar propio
    //    (Poses.mineToolArm / minePunchArm) queda para cuando Combat no está o no anima
    //  - CRAWL (gateo) y LIMP (cojera por hambre): con encuadre propio (sus poses de tercera persona no se ven bien desde los ojos)
    //  - REACH (manos que tocan, comer, trepar) y BALANCE (equilibrio en bordes y vallas): el ENTORNO, apuntan al mundo y se dejan casi
    //    como están. BALANCE es una postura del CUERPO: con el cuerpo entero, sus brazos salen de los hombros de verdad (como el pecho)
    // La ballesta de Combat va también aquí por si esa versión de Combat no la apunta en Core
    private static final ResourceLocation CROSSBOW = id("comfyscombat", "crossbow");
    // La POSTURA CON ESPADA de Combat (entre golpe y golpe) está apuntada en Core como ATTACK, pero NO es un golpe: si se encuadra como
    // acción, el brazo se estira hacia el centro de la pantalla (el encuadre de los ataques sube los brazos con espada para que se vea la
    // hoja entera) y la hoja queda tirada hacia delante y arriba. Aquí no cuenta como acción: es un REPOSO (la mano abajo a la derecha y el
    // objeto como en Minecraft; ver vanillaItem). Lo mismo con el hacha, el pico y la pala, que también usan esa postura en tercera persona
    private static final ResourceLocation SWORD_STANCE = id("comfyscombat", "sword_stance");
    // El swing de herramienta de Combat (picar, cavar, golpear al aire con pico, pala, azada o hacha): en tercera persona sube la herramienta por
    // encima de la cabeza, y encuadrado como un ataque metía el brazo (y el de la otra mano, que agarra el mango) pegado a la cámara. En
    // primera persona NO es un ataque: se ve como picar (mineToolArm), un arco limpio separado del centro
    private static final ResourceLocation TOOL_SWING = id("comfyscombat", "tool_swing");
    // Romper bloques a puñetazos (Combat, MiningSwing)
    private static final ResourceLocation MINING_SWING = id("comfyscombat", "mining_swing");
    // Colocar un bloque (Combat, PlaceSwing): la misma animación de tercera persona, solo en el brazo que lo coloca
    private static final ResourceLocation PLACE_SWING = id("comfyscombat", "place_swing");

    private static final FirstPersonConfiguration SHOW_ARMS = new FirstPersonConfiguration(true, true, true, true);
    private static final FirstPersonConfiguration NO_HANDS = new FirstPersonConfiguration(true, true, false, false);

    // (SOLO para las pruebas de desarrollo, por reflexión: los pesos de la capa en el último tick)
    public static volatile String devState = "";
    // (SOLO para las pruebas de desarrollo: sin el giro según el rayo de la vista, para comparar)
    public static volatile boolean devNoViewFix;
    // (solo pruebas: los objetos como antes, sin seguir a la mano)
    public static volatile boolean devLooseItems;
    // (SOLO para las pruebas: el brazo de los golpes como antes, casi quieto, para comparar)
    public static volatile boolean devOldArm;
    // (SOLO para las pruebas: las cuentas del tamaño del objeto)
    public static volatile String devItemScale = "";

    // ¿Está ahora nuestra primera persona? (lo mira el AnimationStackMixin de Comfy's Core, ver ComfysFirstPerson)
    public static volatile boolean active;
    // PARA COMFY'S ATLAS (lo mira por su nombre: no cambiar): ¿dibuja el cuerpo también las manos y lo que llevan? Con el libro abierto, no: el cuerpo se ve, pero
    // el libro y los brazos los pone el Atlas, fijos en la vista
    public static volatile boolean bodyHands;
    // (después de dibujar el mundo y hasta el fotograma siguiente: ahí Player Animator pregunta si quitar las manos de Minecraft)
    private static boolean handStage;

    public static void onRenderStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            handStage = true;
        }
    }

    public static void onFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event) {
        handStage = false;
    }
    // (los textos de las pruebas solo se preparan al desarrollar)
    private static final boolean DEV = !net.neoforged.fml.loading.FMLEnvironment.production;
    private static Boolean punchy;
    private static Boolean otherMod;
    // Las piernas se ven (patada) en este fotograma
    static boolean legsVisible;
    // La patada giratoria del elfo (barrido giratorio y patada giratoria en el aire) se está viendo
    static boolean spinVisible;
    // El cuerpo entero (pecho y piernas) se ve en este fotograma (opción fullBody; no al gatear, nadar ni planear)
    static boolean bodyVisible;

    // Para Comfy's Atmosphere (por reflexión): ¿se ve ahora una patada en primera persona? 0 = no, 1 = sí, 2 = la patada giratoria. Con
    // esto el desenfoque de profundidad y el motion blur no emborronan la pierna cuando pasa cerca de la cámara
    public static float legFocus() {
        if (!active || !legsVisible || !Config.KICK_LEGS.get()) {
            return 0.0f;
        }
        return spinVisible ? 2.0f : 1.0f;
    }

    private FirstPersonLayer() {
    }

    // (para las pruebas automáticas: el estado de las manos que se apoyan)
    public static String contactDebug() {
        return FirstPersonContact.debug();
    }

    private static ResourceLocation id(String ns, String path) {
        return ResourceLocation.fromNamespaceAndPath(ns, path);
    }

    public static void register() {
        if (punchyLoaded()) {
            ComfysFirstPerson.LOGGER.warn("Punchy is installed: Comfy's First Person steps aside and leaves the first person to it "
                    + "(option overPunchy to use this one anyway)");
        }
        if (otherModLoaded()) {
            ComfysFirstPerson.LOGGER.warn("First-person Model (firstperson) is installed: Comfy's First Person is turned off");
        }
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Hands::new);
    }

    private static boolean punchyLoaded() {
        if (punchy == null) {
            punchy = ModList.get().getMods().stream().anyMatch(m -> m.getModId().contains("punchy"));
        }
        return punchy;
    }

    private static boolean otherModLoaded() {
        if (otherMod == null) {
            otherMod = ModList.get().isLoaded("firstperson");
        }
        return otherMod;
    }

    static boolean enabledFor(AbstractClientPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        return player == mc.player && Config.ENABLED.get() && !otherModLoaded() && (!punchyLoaded() || Config.OVER_PUNCHY.get())
                && mc.options.getCameraType().isFirstPerson() && !player.isSleeping() && !player.isSpectator();
    }

    // Cuándo se APARTA, como las manos de Minecraft: con la interfaz oculta (F1, para capturas) y mirando por el catalejo no se ve nada; muerto,
    // Minecraft tumba el cuerpo y desde los ojos los brazos salían disparados
    private static boolean stepsAside(AbstractClientPlayer player) {
        return Minecraft.getInstance().options.hideGui || player.isScoping() || player.isDeadOrDying();
    }

    // Un MAPA en la mano: en el modelo del cuerpo es solo un dibujo pequeño y no se puede leer. Lo enseñan las manos de Minecraft
    private static boolean holdsMap(AbstractClientPlayer player) {
        return player.getMainHandItem().getItem() instanceof net.minecraft.world.item.MapItem
                || player.getOffhandItem().getItem() instanceof net.minecraft.world.item.MapItem;
    }

    // Al salir de un mundo: nada de lo anterior pasa al siguiente
    public static void onLogout() {
        active = false;
        bodyHands = false;
        legsVisible = false;
        spinVisible = false;
        bodyVisible = false;
        FirstPersonContact.reset();
        WallHands.reset();
    }

    // ---- Lo que se hace al dibujar al jugador en la pasada de primera persona (LivingEntityRendererMixin)

    // (para los mixins: ¿se está dibujando este jugador en nuestra pasada de primera persona?)
    public static boolean inOurPass(LivingEntity entity) {
        return ourPass(entity);
    }

    private static boolean ourPass(LivingEntity entity) {
        return active && FirstPersonMode.isFirstPersonPass() && entity == Minecraft.getInstance().getCameraEntity();
    }

    public static void beforeRender(LivingEntityRenderer<?, ?> renderer, LivingEntity entity) {
        if (!(renderer instanceof PlayerRenderer player)) {
            return;
        }
        // (el modelo es el mismo para todos los jugadores: lo de abajo se deshace en cada dibujo, para que la tercera persona y los
        // demás jugadores siempre lleven sus brazos)
        PlayerModel<AbstractClientPlayer> model = player.getModel();
        setSkinLimbsHidden(model, false, false);
        if (!ourPass(entity)) {
            return;
        }
        // (sin poder dibujar el cuerpo de Tales, la skin no se esconde)
        boolean tales = TalesBridge.canRender() && TalesBridge.hidesSkin();
        // Con el cuerpo de Tales, los brazos y el pecho de la SKIN no se dibujan: los tapa entera la piel de Tales (algo más grande y pintada
        // por todas sus caras). Antes se dibujaban debajo y, desde algunos ángulos con la cámara tan cerca, la skin asomaba a manchas
        // por encima de la piel desnuda. (skipDraw: la pieza sigue "visible" y colocada, solo no pinta su caja. Las piernas, solo si
        // Tales las cubre: las patas del elfo las dibuja otra capa)
        setSkinLimbsHidden(model, tales, tales && entity instanceof AbstractClientPlayer ap && TalesBridge.coversLegs(ap));
        // El pecho con el cuerpo entero; las piernas con el cuerpo entero o en las patadas
        boolean body = bodyVisible;
        model.body.visible = body;
        model.jacket.visible = body && !tales;
        boolean legs = body || (legsVisible && Config.KICK_LEGS.get());
        model.rightLeg.visible = legs;
        model.leftLeg.visible = legs;
        model.rightPants.visible = legs && !tales;
        model.leftPants.visible = legs && !tales;
        // Con el cuerpo de Tales, las mangas de la skin no (las tapa su cuerpo y se pelearían con él)
        if (tales) {
            model.rightSleeve.visible = false;
            model.leftSleeve.visible = false;
        }
    }

    // Brazos y pecho de la skin fuera; las piernas solo si Tales también las cubre (el elfo no)
    private static void setSkinLimbsHidden(PlayerModel<AbstractClientPlayer> model, boolean hidden, boolean legs) {
        model.rightArm.skipDraw = hidden;
        model.leftArm.skipDraw = hidden;
        model.body.skipDraw = hidden;
        model.rightLeg.skipDraw = legs;
        model.leftLeg.skipDraw = legs;
    }

    public static void afterModel(LivingEntityRenderer<?, ?> renderer, LivingEntity entity, PoseStack pose, MultiBufferSource buffers, int light,
            float partial, java.util.List<?> layers) {
        if (!ourPass(entity) || !(renderer instanceof PlayerRenderer player) || !(entity instanceof AbstractClientPlayer p)) {
            return;
        }
        if (bodyVisible && !p.isSpectator()) {
            // (también el cuerpo y la ropa de Tales pasan por el recorte de la cabeza: Tales dibuja ahí sombreros y cascos)
            // (el cuerpo de Tales SIN el recorte de la cabeza: aquí solo dibuja brazos, pecho y piernas, y el recorte se comía la piel de
            // los hombros, que dejaba huecos al mover la cámara)
            TalesBridge.render(player, p, pose, buffers, light);
            renderBodyLayers(p, pose, buffers, light, partial, layers, player.getModel().head);
        } else {
            TalesBridge.render(player, p, pose, buffers, light);
        }
        setSkinLimbsHidden(player.getModel(), false, false);
    }

    // CUERPO ENTERO: la armadura, los accesorios (Curios, Relics...), alas, mochilas y lo que pongan otros mods, como en tercera persona.
    // Player Animator las quita todas en primera persona (menos la de la mano, que ya se dibujó); aquí se dibujan con lo que hay a la
    // altura de la cabeza recortado (FirstPersonCull), para que el casco o una corona no tapen la vista
    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void renderBodyLayers(AbstractClientPlayer p, PoseStack pose, MultiBufferSource buffers, int light, float partial,
            java.util.List<?> layers, net.minecraft.client.model.geom.ModelPart head) {
        if (layers == null) {
            return;
        }
        // (los mismos valores que da Minecraft a las capas)
        float speed = 0.0f;
        float position = 0.0f;
        if (!p.isPassenger() && p.isAlive()) {
            speed = Math.min(1.0f, p.walkAnimation.speed(partial));
            position = p.walkAnimation.position(partial);
        }
        float age = p.tickCount + partial;
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot) - Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot));
        float headPitch = Mth.lerp(partial, p.xRotO, p.getXRot());
        FirstPersonCull cull = new FirstPersonCull(buffers, pose, head);
        // El CASCO nunca se ve desde los ojos (ni la cabeza: esa ya la oculta Player Animator). Mientras se dibujan estas capas, el hueco
        // del casco cuenta como vacío y luego se devuelve tal cual: solo afecta a este dibujo, no al inventario ni a lo que ven los demás.
        // (el recorte por posición no basta: el borde de abajo del casco queda a la altura del cuello, igual que el pecho de la armadura)
        var armor = p.getInventory().armor;
        net.minecraft.world.item.ItemStack helmet = armor.get(3);
        armor.set(3, net.minecraft.world.item.ItemStack.EMPTY);
        drawingBodyLayers = true;
        try {
            renderLayers(p, pose, cull, light, partial, layers, position, speed, age, headYaw, headPitch);
        } finally {
            drawingBodyLayers = false;
            armor.set(3, helmet);
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void renderLayers(AbstractClientPlayer p, PoseStack pose, FirstPersonCull cull, int light, float partial,
            java.util.List<?> layers, float position, float speed, float age, float headYaw, float headPitch) {
        for (Object o : layers) {
            if (!(o instanceof net.minecraft.client.renderer.entity.layers.RenderLayer layer)
                    || o instanceof net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer
                    // (el cuerpo y la ropa de Tales ya los dibuja TalesBridge)
                    || o.getClass().getName().startsWith("com.comfyghoster.comfystales.client.NakedLayer")
                    || o.getClass().getName().startsWith("com.comfyghoster.comfystales.client.GarmentLayer")) {
                continue;
            }
            Integer failures = failedLayers.get(o.getClass());
            if (failures != null && failures >= MAX_LAYER_FAILURES) {
                continue;
            }
            PoseStack.Pose before = pose.last();
            try {
                layer.render(pose, cull, light, p, position, speed, partial, age, headYaw, headPitch);
            } catch (RuntimeException e) {
                // (una capa de otro mod que falla aquí no debe tirar el juego: se avisa una vez y, si sigue fallando, se deja de dibujar en
                // primera persona. Lo que dejó a medias en la pila de posiciones se deshace: si no, Minecraft se cierra al acabar el fotograma)
                while (pose.last() != before && !pose.clear()) {
                    pose.popPose();
                }
                if (failedLayers.merge(o.getClass(), 1, Integer::sum) == 1) {
                    ComfysFirstPerson.LOGGER.warn("The player layer {} failed in first person", o.getClass().getName(), e);
                }
            }
            cull.finish();
        }
    }

    // (para HumanoidArmorLayerMixin: se están dibujando las capas del cuerpo en primera persona)
    public static boolean drawingBodyLayers;

    private static final int MAX_LAYER_FAILURES = 5;
    private static final java.util.Map<Class<?>, Integer> failedLayers = new java.util.HashMap<>();

    // ---- La capa

    private static final class Hands implements IAnimation {
        // Hasta dónde puede llegar el brazo de lado con el giro del torso sumado (radianes, antes de comprimirlo al encuadre) y cuánto de la
        // inclinación del torso pasa al brazo
        private static final float FOLD_YAW_LIMIT = 1.9f;
        private static final float FOLD_PITCH = 0.7f;
        private final AbstractClientPlayer player;
        private final Motion motion = new Motion();
        // El giro y la inclinación del TORSO que traen las animaciones de debajo (radianes), leídos al pedir "body" en cada fotograma: en
        // primera persona el torso sigue a la cabeza, así que ese giro se pasa a los brazos de los ataques (ver foldBody)
        // Lo último que se ha comido (1) o bebido (2), con qué mano y cuánto llevaba: sigue valiendo mientras el brazo baja
        private int snack;
        private boolean snackMain = true;
        private float snackTime;

        private float animBodyYaw;
        private float animBodyPitch;
        private float animBodyRoll;
        // LA HOJA EN LOS ATAQUES. El encuadre mueve mucho los brazos con espada (los sube para que la hoja se vea entera y les comprime el
        // giro a los lados), pero el giro de la espada EN LA MANO llega tal cual de la animación de tercera persona, pensado para el brazo
        // de allí. Sin corregirlo, en muchos tajos la hoja quedaba tumbada hacia atrás, hacia la cámara, en vez de apuntar al frente con el
        // filo. Para cada brazo se guarda cuánto lo ha girado el encuadre (un giro en 3D: cuaternión) y su codo, y la espada de esa mano
        // gira al revés lo mismo: así apunta adonde apunta en tercera persona (y sigue a la mirada). Solo en las acciones (en reposo, nada)
        private final org.joml.Quaternionf armTurnRight = new org.joml.Quaternionf();
        private final org.joml.Quaternionf armTurnLeft = new org.joml.Quaternionf();
        private Vec3f bendRight = Vec3f.ZERO;
        private Vec3f bendLeft = Vec3f.ZERO;
        // LA ESPADA Y LAS HERRAMIENTAS EN REPOSO. Fuera de las acciones, el brazo que se dibuja es el del reposo de primera persona
        // (Poses.idleArm: delante, abajo a la derecha), pero el giro del objeto en la mano llegaba tal cual de las capas de tercera persona
        // (la postura de Combat, los pasos...), pensado para otro brazo: la hoja quedaba torcida y, al andar, cambiaba de golpe. Ahora, en
        // reposo, el objeto queda respecto a la CÁMARA EXACTAMENTE como en Minecraft sin mods (ver vanillaItem). Para eso se guarda el giro
        // del brazo que se dibuja y la mirada
        private Vec3f drawnRight = Vec3f.ZERO;
        private Vec3f drawnLeft = Vec3f.ZERO;
        // (y dónde está su hombro: para ver desde qué lado se mira el objeto)
        private Vec3f drawnPosRight;
        private Vec3f drawnPosLeft;
        // (y su tamaño)
        private Vec3f drawnSizeRight;
        private Vec3f drawnSizeLeft;
        private float lookNow;
        // (solo los golpes de Combat: en los saltos, dashes y demás el objeto va quieto en la mano, como al andar)
        private float strikeNow;
        private float moveNow;
        // Cuánto se está usando un objeto (tensar el arco, comer...): mientras, el objeto no va al reposo de Minecraft
        private float useNow;
        private float combat;
        private float combatO;
        private float move;
        private float moveO;
        private float env;
        private float envO;
        // El equilibrio (borde, valla) sin otras capas del entorno: con el cuerpo entero, brazos colgando de los hombros (0 a 1)
        private float bodyEnv;
        private float bodyEnvO;
        private float use;
        private float useO;
        private float kick;
        private float hookRight;
        private float axe;
        // Golpes de Combat con escudo o mazo en la mano (sus combos): ver Poses.toolStrikeArm
        private float toolStrike;
        private float toolStrikeO;
        // Los combos con pico, pala o azada: la animación de tercera persona tal cual (Poses.realArm)
        private float toolReal;
        private boolean maceStrike;
        // Quitándose al zombi de encima (SHAKE_, de Combat) se dobla tanto hacia delante que los brazos caían por debajo de la vista: de esa
        // inclinación solo les llega una parte (los ojos también se inclinarían con el cuerpo)
        private static final float SHAKE_LEAN = 0.15f;
        private boolean shaking;
        private float toolRealO;
        // Pegado a una pared en el aire (deslizarse, engancharse, colgarse): las manos arriba, apoyadas, sin meterse en el muro
        private float wall;
        private float wallO;
        private float hookLeft;
        private float kickO;
        // PATADA GIRATORIA (SPIN_SWEEP, AIR_SPIN_KICK): su peso (0 a 1), los ticks desde que empezó y cuánto dura la vuelta. En primera
        // persona el cuerpo no gira con la vuelta, así que la pierna BARRE la pantalla de derecha a izquierda pasando por el centro
        private float spin;
        private float spinO;
        private int spinTicks;
        private int spinLength = 8;
        private String spinStrike;
        // Lo que se ve la mano izquierda (0 = fuera de pantalla, 1 = a la vista)
        private float left;
        private float leftO;
        private boolean onFor;
        // Gateando, corriendo rápido, con hambre (mano en la tripa) y con zoom (0 a 1)
        private float crawl;
        private float crawlO;
        // Nadando tumbado (en el agua) y las manos con apoyo en el mundo al gatear
        private float swim;
        private float swimO;
        // Volando como Superman (0 a 1) y si van los dos puños delante
        private float fly;
        private float flyO;
        private boolean flyBoth;
        private final CrawlHands crawlHands = new CrawlHands();
        private float fast;
        private float fastO;
        private float hunger;
        private float hungerO;
        private float zoom;
        private float zoomO;
        private boolean bellyLeft = true;
        // La reacción del entorno que se encuadra (HandReach.mode) y su peso
        private int reactMode;
        private float react;
        private float reactO;
        // Minando (0 a 1), qué mano pega con las manos vacías (se alterna a veces con la izquierda) y la fase del golpe anterior
        private float mine;
        private float mineO;
        // Picando con el swing de herramienta de Combat: el brazo hace EL MISMO movimiento que en tercera persona (Poses.realArm)
        private float mineAnim;
        private float mineAnimO;
        private float place;
        private float placeO;
        private boolean placeRight = true;
        // (este fotograma: cuánto manda la animación de tercera persona en cada brazo; el objeto de esa mano la sigue tal cual)
        private float realRight;
        private float realLeft;
        private boolean punchLeft;
        private int swings;
        private float lastAttack;
        // Ticks que las piernas siguen visibles tras una patada (para que no parpadeen al acabar)
        private int kickHold;
        // El giro de cada pierna que llega de Combat (pitch: negativo = levantada hacia delante), para saber qué pierna patea
        private float rightLegPitch;
        private float leftLegPitch;
        // A caballo: cuánto se sujetan las riendas (0 a 1) y lo rápido que va la montura (0 quieto, 1 galope)
        private float ride;
        private float rideO;
        private float gait;
        private float gaitO;
        // El Atlas de Comfy's Atlas en la mano principal con la otra libre: las dos manos sujetan el libro abierto delante (0 a 1)
        private float book;
        private float bookO;
        // Cuánto cabe el libro delante (1 = entero; menos, con una pared cerca): ver Poses.towardEyes
        private float bookRoom = 1.0f;
        private float bookRoomO = 1.0f;

        Hands(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public boolean isActive() {
            // (con el Atlas a dos manos tampoco: lo dibuja él, clavado en la vista para poder leer el mapa)
            // (pegando con él cerrado, o contra el pecho, sí lo llevan las manos del cuerpo)
            boolean bookInView = holdsBook(player) && AtlasBridge.ownHands() && !AtlasBridge.striking(player) && !AtlasBridge.onChest(player);
            boolean on = enabledFor(player) && !stepsAside(player) && (!holdsMap(player) || acting()) && (!bookInView || bodyVisible);
            if (player == Minecraft.getInstance().player) {
                active = on;
                bodyHands = on && !bookInView;
            }
            return on;
        }

        // Con un mapa en la mano, un ataque o un movimiento de otro mod sí se ve (y al acabar vuelve el mapa)
        private boolean acting() {
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
            return anyAttack(data) || any(data, Kind.MOVE);
        }

        @Override
        public void tick() {
            if (!enabledFor(player)) {
                return;
            }
            combatO = combat;
            moveO = move;
            envO = env;
            useO = use;
            kickO = kick;
            leftO = left;
            crawlO = crawl;
            fastO = fast;
            hungerO = hunger;
            zoomO = zoom;
            reactO = react;
            mineO = mine;
            mineAnimO = mineAnim;
            placeO = place;
            wallO = wall;
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player);
            swimO = swim;
            // (gateando: el de Comfy's Movements o el de Minecraft, al meterse en un hueco de un bloque)
            boolean crawling = any(data, Kind.CRAWL) || (player.isVisuallyCrawling() && !player.isInWater());
            crawl = approach(crawl, crawling ? 1.0f : 0.0f, 0.3f);
            // (también con el nado de tortuga de Comfy's Animations: nadando despacio y a flote, que Minecraft no tumba)
            float[] turtleNow = Bridges.turtle(player, 1.0f);
            swim = approach(swim, (player.isVisuallySwimming() && player.isInWater()) || (turtleNow != null && turtleNow[0] > 0.5f) ? 1.0f : 0.0f, 0.3f);
            // Volando como Superman (Comfy's Animations): el puño al frente; los dos a toda velocidad
            float[] flightNow = Bridges.flight(player, 1.0f);
            flyO = fly;
            fly = approach(fly, flightNow != null ? Math.max(flightNow[0], flightNow[6]) : 0.0f, 0.3f);
            // (sin correr y bajando se ven los dos brazos)
            flyBoth = flightNow != null && (flightNow[2] > 0.3f || flightNow[5] < 0.5f || flightNow[6] > 0.3f);
            // (gateando, el brazo que golpea o se cubre se despega del suelo; el otro sigue apoyado)
            int raised = crawling ? StrikeBridge.crawlArms(player) : 0;
            crawlFreeRightO = crawlFreeRight;
            crawlFreeLeftO = crawlFreeLeft;
            crawlFreeRight = approach(crawlFreeRight, (raised & 1) != 0 ? 1.0f : 0.0f, 0.6f);
            crawlFreeLeft = approach(crawlFreeLeft, (raised & 2) != 0 ? 1.0f : 0.0f, 0.6f);
            if (crawl > 0.0f) {
                crawlHands.tick(player);
            } else {
                crawlHands.reset();
            }
            fast = approach(fast, Bridges.fastSprint(player) && player.onGround() ? 1.0f : 0.0f, 0.25f);
            hunger = approach(hunger, any(data, Kind.LIMP) ? 1.0f : 0.0f, 0.2f);
            zoom = approach(zoom, Bridges.zoom(), 0.35f);
            int mode = Bridges.handMode(player);
            // (lo que se agarra de cerca lo encuadra TouchHands, si Animations dice dónde está; la visera, siempre aquí)
            boolean framed = mode == 6 || mode >= 3 && mode <= 5 && !TouchHands.supported();
            if (framed) {
                reactMode = mode;
            }
            react = approach(react, framed ? 1.0f : 0.0f, 0.3f);
            // (la mano de la tripa: la izquierda, salvo que lleve algo y la derecha esté libre)
            int placing = active(data, PLACE_SWING) ? StrikeBridge.placingArm(player) : 0;
            if (placing != 0) {
                placeRight = placing > 0;
            }
            place = approach(place, placing != 0 ? 1.0f : 0.0f, 0.6f);
            bellyLeft = player.getOffhandItem().isEmpty() || !player.getMainHandItem().isEmpty();
            combat = approach(combat, (anyAttack(data) || active(data, CROSSBOW)) ? 1.0f : 0.0f, 0.45f);
            move = approach(move, any(data, Kind.MOVE) ? 1.0f : 0.0f, 0.4f);
            // (comer y beber los mueve la misma capa que trepar, pero no es tocar el entorno: con esto mandaba la pose de fuera y desde los ojos la
            // comida no llegaba nunca a la boca. Ver Poses.eatArm)
            var using = player.isUsingItem() ? player.getUseItem().getUseAnimation() : net.minecraft.world.item.UseAnim.NONE;
            boolean eats = using == net.minecraft.world.item.UseAnim.EAT || using == net.minecraft.world.item.UseAnim.DRINK || snack > 0 && use > 0.02f;
            env = approach(env, ((any(data, Kind.REACH) && !eats && !TouchHands.onlyTouching(player)) || any(data, Kind.BALANCE)) ? 1.0f : 0.0f, 0.3f);
            bodyEnvO = bodyEnv;
            bodyEnv = approach(bodyEnv, any(data, Kind.BALANCE) && !any(data, Kind.REACH) ? 1.0f : 0.0f, 0.3f);
            use = approach(use, player.isUsingItem() ? 1.0f : 0.0f, 0.4f);
            boolean nearWall = !player.onGround() && move > 0.3f
                    && !player.level().noCollision(player, player.getBoundingBox().inflate(0.4, 0.0, 0.4));
            wall = approach(wall, nearWall ? 1.0f : 0.0f, 0.35f);
            String strike = StrikeBridge.current(player);
            // (patada: SOLO si el ataque de verdad golpea con la pierna, según Combat (StrikeBridge.usesLegs). No se mira si la pierna se
            // mueve: los puñetazos y los tajos de espada también dan un paso o giran la cadera. Se queda unos ticks para no parpadear)
            kickHold = StrikeBridge.usesLegs(player, strike) ? 4 : Math.max(0, kickHold - 1);
            kick = approach(kick, kickHold > 0 ? 1.0f : 0.0f, 0.5f);
            spinO = spin;
            boolean spinning = "SPIN_SWEEP".equals(strike) || "AIR_SPIN_KICK".equals(strike);
            if (spinning) {
                if (!strike.equals(spinStrike)) {
                    spinTicks = 0;
                    // (la vuelta acaba en el tick 11 en el barrido y en el 8 en el aire, como en las animaciones de Combat)
                    spinLength = "SPIN_SWEEP".equals(strike) ? 11 : 8;
                } else {
                    spinTicks++;
                }
                spinStrike = strike;
            } else {
                spinStrike = null;
            }
            spin = approach(spin, spinning && spinTicks <= spinLength + 1 ? 1.0f : 0.0f, 0.5f);
            // Cuerpo entero: no tumbado (gateo, nado), planeando con élitros ni con el tridente (ahí el cuerpo de pie quedaría mal)
            bodyVisible = Config.FULL_BODY.get() && crawl < 0.05f && swim < 0.05f && !player.isVisuallySwimming() && !player.isFallFlying()
                    && !player.isAutoSpinAttack()
                    // (tumbado boca abajo en el doble salto con el tridente: el cuerpo queda detrás de los ojos)
                    && Bridges.viewDrop(1.0f) <= 0.0f
                    // (derribado: los ojos están en el suelo y el pecho taparía el cielo; se ven los brazos)
                    && !StrikeBridge.cameraDown();
            // A caballo (también mula, burro, llama no: solo los que se guían; el camello es un AbstractHorse): la velocidad de la montura
            rideO = ride;
            gaitO = gait;
            boolean riding = Config.RIDING_REINS.get() && player.getVehicle() instanceof net.minecraft.world.entity.animal.horse.AbstractHorse;
            ride = approach(ride, riding ? 1.0f : 0.0f, 0.25f);
            if (riding) {
                var v = player.getVehicle();
                double dx = v.getX() - v.xo;
                double dz = v.getZ() - v.zo;
                // (~0,1 bloques por tick al paso, ~0,2 al trote, 0,35 o más al galope)
                float speed = (float) Math.sqrt(dx * dx + dz * dz);
                gait = approach(gait, Mth.clamp((speed - 0.03f) / 0.35f, 0.0f, 1.0f), 0.2f);
            } else {
                gait = approach(gait, 0.0f, 0.2f);
            }
            // El Atlas a dos manos (como la postura HOLD_BOOK de tercera persona: solo con la otra mano libre)
            bookO = book;
            book = approach(book, holdsBook(player) ? 1.0f : 0.0f, 0.25f);
            bookRoomO = bookRoom;
            bookRoom = approach(bookRoom, book > 0.0f ? roomForBook(player) : 1.0f, 0.5f);
            // Ganchos de lado (el derechazo y el gancho de izquierda): el brazo cruza la pantalla en horizontal
            axe = approach(axe, "AXE_KICK".equals(strike) ? 1.0f : 0.0f, 0.6f);
            toolStrikeO = toolStrike;
            boolean tool = strike != null && (strike.startsWith("PICK_") || strike.startsWith("SHOVEL_") || strike.startsWith("HOE_")
                    // (el tajazo a la carrera, con espada: también tal cual, que la hoja cruce toda la pantalla)
                    || "RUN_SLASH".equals(strike)
                    // (el tridente: los dos brazos y el asta van calculados juntos, y cubriéndose se ve el mango delante)
                    || strike.startsWith("TIDE_")
                    // (quitarse al zombi de encima: SHAKE_)
                    || strike.startsWith("SHAKE_"));
            if (strike != null) {
                shaking = strike.startsWith("SHAKE_");
                maceStrike = strike.startsWith("MACE_");
            }
            toolRealO = toolReal;
            toolReal = approach(toolReal, tool ? 1.0f : 0.0f, 0.5f);
            boolean heavy = strike != null && (strike.startsWith("SHIELD_") || strike.startsWith("MACE_"));
            toolStrike = approach(toolStrike, heavy ? 1.0f : 0.0f, 0.5f);
            hookRight = approach(hookRight, "RIGHT_HOOK".equals(strike) ? 1.0f : 0.0f, 0.6f);
            hookLeft = approach(hookLeft, "HOOK".equals(strike) ? 1.0f : 0.0f, 0.6f);
            // La mano SECUNDARIA (la izquierda; la derecha para los zurdos) solo cuando hace falta: corriendo, en acciones de Combat/Movements, usando un objeto o con algo en la mano izquierda
            boolean mainRight = Poses.mainArm(player, true);
            boolean wantsLeft = Config.SHOW_LEFT_HAND_ALWAYS.get() || player.isSprinting() || combat > 0.05f || move > 0.05f || env > 0.05f
                    || player.isUsingItem() || !player.getOffhandItem().isEmpty() || player.isSwimming() || player.onClimbable()
                    || crawl > 0.05f || fast > 0.05f || ride > 0.05f || (hunger > 0.05f && bellyLeft) || (react > 0.05f && (reactMode == 3 || reactMode == 4 || !mainRight))
                    || (motion.crouch > 0.3f && player.getMainHandItem().isEmpty()) || (mine > 0.05f && punchLeft)
                    || active(data, MINING_SWING) || (place > 0.05f && placeRight != mainRight)
                    || System.currentTimeMillis() - Bridges.swimDashMillis() < 1100L || FoliageHands.wantsOffHand(player)
                    || swim > 0.05f || (fly > 0.05f && (flyBoth || !mainRight)) || book > 0.05f;
            left = approach(left, wantsLeft ? 1.0f : 0.0f, 0.22f);
            // Minando: rompiendo un bloque (el de Minecraft o el hachazo de Comfy's Timber) o golpeando un bloque
            Minecraft mc = Minecraft.getInstance();
            float attack = player.getAttackAnim(1.0f);
            boolean onBlock = mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
                    && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
            boolean mining = (onBlock && ((mc.gameMode != null && mc.gameMode.isDestroying()) || (attack > 0.0f && mc.options.keyAttack.isDown())))
                    || (active(data, TOOL_SWING) && !player.getMainHandItem().isEmpty())
                    // (a mano, hasta que acaba el gesto: la hierba se rompe en el acto y si no se cortaría a la mitad)
                    || active(data, MINING_SWING);
            mine = approach(mine, mining ? 1.0f : 0.0f, 0.5f);
            // (y a puñetazos, la de Combat también tal cual, con las dos manos)
            boolean fists = active(data, MINING_SWING);
            mineAnim = approach(mineAnim, fists || (active(data, TOOL_SWING) && !player.getMainHandItem().isEmpty()) ? 1.0f : 0.0f, 0.5f);
            // (cada golpe nuevo: la fase vuelve a empezar; con las manos vacías, uno de cada tres con la izquierda si está libre)
            if (attack < lastAttack - 0.2f || (lastAttack == 0.0f && attack > 0.0f)) {
                swings++;
                punchLeft = player.getOffhandItem().isEmpty() && swings % 3 == 2;
            }
            lastAttack = attack;
            motion.tick(player);
            // Manos que se apoyan en la pared en vez de atravesarla (FirstPersonContact)
            FirstPersonContact.tick(player);
            WallHands.tick(player);
            if (DEV) {
                devState = String.format("combat=%.2f move=%.2f env=%.2f use=%.2f fast=%.2f mine=%.2f react=%.2f crouch=%.2f left=%.2f", combat,
                        move, env, use, fast, mine, react, motion.crouch, left);
            }
        }

        // GATEANDO, el brazo que golpea o se cubre (0 = apoyado en el suelo, 1 = en el aire)
        private float crawlFreeRight;
        private float crawlFreeRightO;
        private float crawlFreeLeft;
        private float crawlFreeLeftO;

        private float crawlFree(boolean right, float tickDelta) {
            return right ? Mth.lerp(tickDelta, crawlFreeRightO, crawlFreeRight) : Mth.lerp(tickDelta, crawlFreeLeftO, crawlFreeLeft);
        }

        // Lo que el gateo tumba el cuerpo (CrawlAnimator de Comfy's Movements). Las animaciones de gateo de Combat llevan el brazo pegado a ese
        // cuerpo: aquí el cuerpo no se tumba, así que se le devuelve el giro para que apunte adonde apunta visto desde fuera
        private static final float CRAWL_PITCH = 84.0f * Mth.DEG_TO_RAD;

        private static Vec3f standUp(Vec3f arm) {
            return eulerZYX(new org.joml.Quaternionf().rotationX(CRAWL_PITCH)
                    .mul(new org.joml.Quaternionf().rotationZYX(arm.getZ(), arm.getY(), arm.getX())));
        }

        // LOS ATAQUES EN PRIMERA PERSONA: muchos golpes (la esgrima, los tajos a dos manos...) mueven la espada sobre todo GIRANDO EL TORSO (el
        // brazo va casi quieto respecto al pecho y es el cuerpo el que barre). En primera persona el torso no gira (sigue a la cabeza), así que
        // sin esto solo se veía el brazo: un vaivén corto, como los golpes de antes. Aquí el giro y la inclinación del torso de la animación se
        // suman al brazo (en el modelo, girar el torso a un lado es girar el brazo al otro: por eso se restan), así la hoja barre la pantalla
        // igual que barre en tercera persona. Vale para CUALQUIER capa de ataque (no hay listas de golpes). En las vueltas enteras (360°) el
        // giro de espaldas (cerca de 180°) se apaga poco a poco: si no, el brazo saltaría de un lado a otro al pasar por detrás
        private Vec3f foldBody(TransformType type, Vec3f value0, float share) {
            if (type != TransformType.ROTATION || share <= 0.0f) {
                return value0;
            }
            float yaw = Mth.wrapDegrees(animBodyYaw * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            float back = Mth.clamp((Mth.PI - Math.abs(yaw)) / (Mth.PI / 3.0f), 0.0f, 1.0f);
            float armYaw = Mth.clamp(value0.getY() - yaw * back * share, -FOLD_YAW_LIMIT, FOLD_YAW_LIMIT);
            float armPitch = value0.getX() - Mth.clamp(animBodyPitch, -0.9f, 0.9f) * share * FOLD_PITCH * (1.0f - crawl);
            return new Vec3f(armPitch, armYaw, value0.getZ());
        }

        // El giro que el encuadre le ha dado a este brazo: de la pose que traía la animación (con el torso ya pasado al brazo, foldBody,
        // y girada con la mirada) a la que se dibuja. Por el peso de la acción: en reposo no se corrige nada
        // (Los giros de Minecraft y Player Animator van en orden Z, Y, X: rotationZYX)
        private void rememberArmTurn(boolean right, Vec3f folded, Vec3f out, float look, float action) {
            org.joml.Quaternionf wanted = new org.joml.Quaternionf().rotationX(look)
                    .mul(new org.joml.Quaternionf().rotationZYX(folded.getZ(), folded.getY(), folded.getX()));
            org.joml.Quaternionf drawn = new org.joml.Quaternionf().rotationZYX(out.getZ(), out.getY(), out.getX());
            org.joml.Quaternionf turn = drawn.conjugate().mul(wanted);
            (right ? armTurnRight : armTurnLeft).identity().slerp(turn, Mth.clamp(action, 0.0f, 1.0f));
        }

        // El giro de la espada en la mano que deja la hoja como en tercera persona. En la mano, Player Animator pone primero el codo (bend:
        // un giro alrededor de su eje), luego los giros fijos de Minecraft para el objeto en la mano (X -90°, Y 180°) y por último el giro
        // de la animación. Así que el arreglo del brazo se pasa al sistema del objeto antes de aplicarlo
        private static Vec3f itemTurn(Vec3f value0, org.joml.Quaternionf armTurn, Vec3f bend) {
            if (armTurn.equals(IDENTITY, 1.0e-4f)) {
                return value0;
            }
            float axis = -bend.getX();
            org.joml.Quaternionf frame = new org.joml.Quaternionf().rotateAxis(bend.getY(), Mth.cos(axis), 0.0f, Mth.sin(axis))
                    .rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
            org.joml.Quaternionf result = new org.joml.Quaternionf(frame).conjugate().mul(armTurn).mul(frame)
                    .mul(new org.joml.Quaternionf().rotationZYX(value0.getZ(), value0.getY(), value0.getX()));
            org.joml.Vector3f e = result.getEulerAnglesZYX(new org.joml.Vector3f());
            return new Vec3f(e.x, e.y, e.z);
        }

        private static final org.joml.Quaternionf IDENTITY = new org.joml.Quaternionf();

        // Los ángulos (x, y, z) que, puestos con rotationZYX(z, y, x), dan otra vez ese giro. OJO: getEulerAnglesZYX de JOML 1.10.5 (la
        // de Minecraft 1.21.1) NO lo cumple para giros grandes (comprobado: daba otro giro distinto), por eso se sacan aquí de la matriz
        private static Vec3f eulerZYX(org.joml.Quaternionf q) {
            org.joml.Matrix3f m = q.get(new org.joml.Matrix3f());
            // (en JOML mCR es columna C, fila R: M = Rz·Ry·Rx → fila 2 = (-sen y, cos y·sen x, cos y·cos x))
            float y = (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f));
            float x = (float) Math.atan2(m.m12, m.m22);
            float z = (float) Math.atan2(m.m01, m.m00);
            return new Vec3f(x, y, z);
        }

        // EL OBJETO COMO EN MINECRAFT. El giro del objeto en la mano que lo deja, visto desde la cámara, EXACTAMENTE con la orientación de
        // la primera persona de Minecraft sin mods, sea cual sea la pose del brazo que se dibuja (drawn, su codo bend) y la mirada (look).
        // - En Minecraft (ItemInHandRenderer), el objeto en primera persona se coloca en el espacio de la cámara solo con el giro de su modelo
        //   para "firstperson_righthand" (el de la espada: X 0°, Y -90°, Z 25°)
        // - Aquí se dibuja con el modelo del cuerpo: brazo (Z, Y, X), codo, los giros fijos de Minecraft para el objeto en la mano (X -90°,
        //   Y 180°), el giro de la animación (lo que se calcula) y el giro del modelo para "thirdperson_righthand". Y del espacio del modelo a
        //   la cámara: deshacer la mirada (X) y darle la vuelta (el modelo va con y hacia abajo: giro de 180° en Z)
        // Igualando las dos cadenas sale el giro. Los giros del modelo se leen del objeto de verdad (vale para los de otros mods).
        // Y LO QUE SE VE: Minecraft dibuja el objeto abajo a la derecha, muy a un lado (unos 45° del centro), y desde ahí se le ve la cara.
        // Nuestra mano está más cerca del centro: con la misma orientación se vería DE CANTO (el hacha, la hoja...). Por eso el objeto se
        // gira además lo que hay del rayo de la vista hasta donde lo pone Minecraft al rayo hasta nuestra mano: así se ve igual que allí
        private org.joml.Quaternionf vanillaItem(boolean right, Vec3f drawn, Vec3f drawnPos, Vec3f bend, float look,
                net.minecraft.world.item.ItemStack stack) {
            Minecraft mc = Minecraft.getInstance();
            var model = mc.getItemRenderer().getModel(stack, player.level(), player, 0);
            var transforms = model.getTransforms();
            boolean leftHand = !right;
            var fpT = transforms.getTransform(right ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
            org.joml.Quaternionf fp = displayTurn(fpT, leftHand);
            org.joml.Quaternionf tp = displayTurn(transforms.getTransform(right ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND), leftHand);
            org.joml.Quaternionf fixed = new org.joml.Quaternionf().rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
            float axis = -bend.getX();
            org.joml.Quaternionf bendQ = new org.joml.Quaternionf().rotateAxis(bend.getY(), Mth.cos(axis), 0.0f, Mth.sin(axis));
            org.joml.Quaternionf frame = new org.joml.Quaternionf(bendQ).mul(fixed);
            org.joml.Quaternionf arm = new org.joml.Quaternionf().rotationZYX(drawn.getZ(), drawn.getY(), drawn.getX());
            org.joml.Quaternionf view = new org.joml.Quaternionf();
            if (drawnPos != null && !devNoViewFix) {
                // Dónde está la mano (píxeles del modelo: x+ = izquierda, y+ = abajo, z- = adelante): el hombro, la parte de arriba del brazo
                // hasta el codo (4 px) y la de abajo doblada (6 px), y la mano un poco hacia dentro del centro del brazo
                org.joml.Vector3f ray = handRay(right, drawn, drawnPos, bend, look);
                org.joml.Vector3f vanillaRay = vanillaGrip(right, fpT, fp);
                if (ray.lengthSquared() > 1.0e-4f && vanillaRay.lengthSquared() > 1.0e-4f) {
                    view.rotationTo(vanillaRay.normalize(), ray.normalize());
                }
            }
            return frame.conjugate().mul(arm.conjugate()).mul(new org.joml.Quaternionf().rotationX(look)).mul(new org.joml.Quaternionf().rotationZ(Mth.PI))
                    .mul(view).mul(fp).mul(tp.conjugate());
        }

        private static final float EYE_ABOVE_NECK = 3.6f;

        // Dónde está la mano respecto a los ojos, ya en los ejes de la cámara (píxeles del modelo): el hombro, la parte de arriba del brazo
        // hasta el codo (4 px) y la de abajo doblada (6 px), y la mano un poco hacia dentro del centro del brazo.
        // (los ojos: 1,62 bloques del suelo y el cuello del modelo a 1,41, con el modelo a 0,9375: unos 3,6 px por encima del cuello)
        private static org.joml.Vector3f handRay(boolean right, Vec3f drawn, Vec3f drawnPos, Vec3f bend, float look) {
            float axis = -bend.getX();
            org.joml.Quaternionf bendQ = new org.joml.Quaternionf().rotateAxis(bend.getY(), Mth.cos(axis), 0.0f, Mth.sin(axis));
            org.joml.Quaternionf arm = new org.joml.Quaternionf().rotationZYX(drawn.getZ(), drawn.getY(), drawn.getX());
            org.joml.Vector3f hand = bendQ.transform(new org.joml.Vector3f(0.0f, 6.0f, 0.0f)).add(right ? -1.0f : 1.0f, 4.0f, 0.0f);
            arm.transform(hand).add(drawnPos.getX(), drawnPos.getY(), drawnPos.getZ());
            org.joml.Vector3f ray = hand.sub(0.0f, -EYE_ABOVE_NECK, 0.0f);
            new org.joml.Quaternionf().rotationZ(Mth.PI).mul(new org.joml.Quaternionf().rotationX(-look)).transform(ray);
            return ray;
        }

        // Donde coge el objeto la mano en Minecraft, en bloques respecto a la cámara: el centro del objeto, que sale de applyItemArmTransform
        // y la traslación de su modelo, y desde ahí la empuñadura, a 1/4 del borde de abajo a la izquierda del dibujo del objeto
        private static org.joml.Vector3f vanillaGrip(boolean right, net.minecraft.client.renderer.block.model.ItemTransform fpT,
                org.joml.Quaternionf fp) {
            float s = right ? 1.0f : -1.0f;
            org.joml.Vector3f grip = new org.joml.Vector3f(s * (0.56f + fpT.translation.x()), -0.52f + fpT.translation.y(),
                    -0.72f + fpT.translation.z());
            return grip.add(fp.transform(new org.joml.Vector3f(-0.25f * fpT.scale.x(), -0.25f * fpT.scale.y(), 0.0f)));
        }

        // EL TAMAÑO DEL OBJETO. En Minecraft el objeto en primera persona va lejos de la cámara (unos 0,9 bloques) y con el tamaño de su
        // modelo para "firstperson" (la espada: 0,68). Aquí va en la mano del modelo, mucho más cerca de los ojos y con el tamaño de
        // "thirdperson" (0,85) por el del modelo (0,9375) y el del brazo: se veía enorme. En pantalla, lo que se ve es tamaño / distancia:
        // se escala para que esa cuenta salga igual que en Minecraft (y por la opción "Tamaño de los objetos"). Se calcula con la mano QUIETA
        // (Poses.stillArm) y no cambia: el objeto mide siempre lo mismo y solo se ve más grande o más pequeño al acercarse o alejarse, como
        // cualquier cosa. (Antes seguía a la mano en cada momento y, al correr, los objetos crecían hasta el doble y se salían del puño)
        private Vec3f itemScale(boolean right, Vec3f value0) {
            net.minecraft.world.item.ItemStack stack = handStack(right);
            // (el Atlas a dos manos: siempre del mismo tamaño, el que le da AtlasItemRenderer)
            if (holdsBook(player)) {
                return value0;
            }
            if (stack.isEmpty()) {
                return value0;
            }
            var transforms = Minecraft.getInstance().getItemRenderer().getModel(stack, player.level(), player, 0).getTransforms();
            var fpT = transforms.getTransform(right ? net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.FIRST_PERSON_LEFT_HAND);
            var tpT = transforms.getTransform(right ? net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
            float ours = handRay(right, Poses.stillArm(player, motion, right, TransformType.ROTATION),
                    Poses.stillArm(player, motion, right, TransformType.POSITION), Poses.stillArm(player, motion, right, TransformType.BEND), 0.0f)
                            .length() * (MODEL_SCALE / 16.0f);
            float theirs = vanillaGrip(right, fpT, displayTurn(fpT, !right)).length();
            float armS = Config.HAND_SIZE.get().floatValue();
            float fpS = Math.max(fpT.scale.y(), 1.0e-3f);
            float tpS = Math.max(tpT.scale.y(), 1.0e-3f);
            if (ours < 1.0e-3f || theirs < 1.0e-3f) {
                return value0;
            }
            float k = Mth.clamp(SCREEN_FIT * fpS * ours / (tpS * MODEL_SCALE * armS * theirs), 0.1f, 2.0f) * Config.ITEM_SIZE.get().floatValue();
            if (DEV) {
                devItemScale = String.format("ours=%.2f theirs=%.2f arm=%.2f k=%.2f", ours, theirs, armS, k);
            }
            // (usando herramientas, el tamaño de tercera persona, el que le toca a esa mano)
            k = Mth.lerp(right ? realRight : realLeft, k, 1.0f);
            return new Vec3f(value0.getX() * k, value0.getY() * k, value0.getZ() * k);
        }

        // (el modelo del jugador se dibuja a 0,9375 de su tamaño)
        private static final float MODEL_SCALE = 0.9375f;
        // (ajuste medido en capturas comparando con Minecraft sin mods: la cuenta de arriba deja el objeto aún bastante más grande, porque
        // la mano de verdad queda más cerca de los ojos de lo que da la cadena de huesos aproximada de handRay)
        private static final float SCREEN_FIT = 0.78f;

        private net.minecraft.world.item.ItemStack handStack(boolean right) {
            boolean main = (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == right;
            return main ? player.getMainHandItem() : player.getOffhandItem();
        }

        // El giro que da Minecraft al objeto para ese modo de verlo (ItemTransform.apply: rotationXYZ, en la mano izquierda con Y y Z al
        // revés, y el giro extra de NeoForge "right_rotation")
        private static org.joml.Quaternionf displayTurn(net.minecraft.client.renderer.block.model.ItemTransform t, boolean leftHand) {
            float s = leftHand ? -1.0f : 1.0f;
            return new org.joml.Quaternionf().rotationXYZ(t.rotation.x() * Mth.DEG_TO_RAD, s * t.rotation.y() * Mth.DEG_TO_RAD,
                    s * t.rotation.z() * Mth.DEG_TO_RAD)
                    .mul(new org.joml.Quaternionf().rotationXYZ(t.rightRotation.x() * Mth.DEG_TO_RAD, s * t.rightRotation.y() * Mth.DEG_TO_RAD,
                            s * t.rightRotation.z() * Mth.DEG_TO_RAD));
        }

        // Lo que lleva esa mano, si es una espada, herramienta o arco (los que en reposo se ven como en Minecraft); si no, vacío. El tridente
        // no: en la mano Minecraft le cambia el modelo entero
        private net.minecraft.world.item.ItemStack bladeIn(boolean right) {
            boolean main = right == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            net.minecraft.world.item.ItemStack stack = main ? player.getMainHandItem() : player.getOffhandItem();
            boolean shown = (Poses.longItem(stack) && !(stack.getItem() instanceof net.minecraft.world.item.TridentItem))
                    || stack.getItem() instanceof net.minecraft.world.item.BowItem;
            return shown ? stack
                    : net.minecraft.world.item.ItemStack.EMPTY;
        }

        // El Atlas de Comfy's Atlas (por su id: sin depender de ese mod al compilar) en la mano principal, con la otra mano vacía
        private static final ResourceLocation ATLAS_ITEM = id("comfysatlas", "atlas");

        // El libro llega a algo menos de un bloque de los ojos: se mira si hay pared en el centro, a los lados y abajo
        private static final float BOOK_REACH = 1.2f;

        private static float roomForBook(AbstractClientPlayer player) {
            net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
            double free = BOOK_REACH + 0.06;
            for (float[] turn : new float[][] { { 0.0f, 0.0f }, { 0.0f, -32.0f }, { 0.0f, 32.0f }, { 24.0f, -26.0f }, { 24.0f, 26.0f } }) {
                net.minecraft.world.phys.Vec3 end = eye.add(net.minecraft.world.phys.Vec3
                        .directionFromRotation(Math.min(90.0f, player.getXRot() + turn[0]), player.getYRot() + turn[1]).scale(BOOK_REACH + 0.06));
                var hit = player.level().clip(new net.minecraft.world.level.ClipContext(eye, end,
                        net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
                if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                    free = Math.min(free, hit.getLocation().distanceTo(eye));
                }
            }
            return Mth.clamp((float) (free - 0.06) / BOOK_REACH, 0.2f, 1.0f);
        }

        private static boolean holdsBook(AbstractClientPlayer player) {
            net.minecraft.world.item.ItemStack main = player.getMainHandItem();
            return !main.isEmpty() && player.getOffhandItem().isEmpty()
                    && ATLAS_ITEM.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(main.getItem()));
        }

        private static float approach(float v, float target, float k) {
            float n = v + (target - v) * k;
            return Math.abs(n - target) < 0.01f ? target : n;
        }

        // ¿Está activa ahora alguna capa de ese tipo de las que los mods apuntaron en Core?
        private static boolean any(PlayerAnimationAccess.PlayerAssociatedAnimationData data, Kind kind) {
            for (ResourceLocation id : FirstPersonActions.layers(kind)) {
                if (active(data, id)) {
                    return true;
                }
            }
            return false;
        }

        // ¿Hay algún ATAQUE de verdad? (las capas ATTACK menos la postura con espada, que es un reposo)
        private static boolean anyAttack(PlayerAnimationAccess.PlayerAssociatedAnimationData data) {
            for (ResourceLocation id : FirstPersonActions.layers(Kind.ATTACK)) {
                if (!SWORD_STANCE.equals(id) && !TOOL_SWING.equals(id) && !MINING_SWING.equals(id) && !PLACE_SWING.equals(id)
                        && active(data, id)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean active(PlayerAnimationAccess.PlayerAssociatedAnimationData data, ResourceLocation id) {
            return data.get(id) instanceof IAnimation anim && anim.isActive();
        }

        @Override
        public void setupAnim(float tickDelta) {
        }

        @Override
        public @NotNull FirstPersonMode getFirstPersonMode(float tickDelta) {
            // (con el libro en la vista: el cuerpo, sí; y las manos de Minecraft también, que es donde dibuja el Atlas)
            return handStage && !bodyHands ? FirstPersonMode.VANILLA : FirstPersonMode.THIRD_PERSON_MODEL;
        }

        @Override
        public @NotNull FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
            return bodyHands ? SHOW_ARMS : NO_HANDS;
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
            if (!FirstPersonMode.isFirstPersonPass()) {
                return value0;
            }
            float c = Mth.lerp(tickDelta, combatO, combat);
            float m = Mth.lerp(tickDelta, moveO, move);
            float e = Mth.lerp(tickDelta, envO, env);
            float u = Mth.lerp(tickDelta, useO, use);
            // El peso de cada modo (la acción manda sobre el entorno, y los dos sobre el reposo)
            float action = Math.max(c, m);
            float envW = e * (1.0f - action);
            float useW = u * (1.0f - action) * (1.0f - envW);
            float idleW = Math.max(0.0f, 1.0f - action - envW - useW);
            float yawDiff = Mth.wrapDegrees(Mth.lerp(tickDelta, player.yHeadRotO, player.yHeadRot)
                    - Mth.lerp(tickDelta, player.yBodyRotO, player.yBodyRot)) * Mth.DEG_TO_RAD;
            // (con lo que la baja un movimiento: los brazos van con la vista)
            float look = (Mth.lerp(tickDelta, player.xRotO, player.getXRot()) + Bridges.viewDrop(tickDelta)) * Mth.DEG_TO_RAD;
            lookNow = look;
            strikeNow = c;
            moveNow = m * (1.0f - c);
            useNow = u;
            // EL ATLAS MANDA SOBRE CASI TODO: corriendo, saltando, agachado, junto a una pared... las dos manos siguen quietas delante, para
            // poder leer el mapa. Solo cede a los golpes, a picar, a usar algo, al gateo, al nado y al catalejo del zoom
            float bookWeight = Mth.lerp(tickDelta, bookO, book) * (1.0f - c) * (1.0f - u) * (1.0f - Mth.lerp(tickDelta, mineO, mine))
                    * (1.0f - Mth.lerp(tickDelta, crawlO, crawl)) * (1.0f - Mth.lerp(tickDelta, swimO, swim))
                    * (1.0f - Mth.lerp(tickDelta, zoomO, zoom));
            // Con el libro contra el pecho, las manos y el libro van como en tercera persona
            boolean chest = bodyHands && holdsBook(player) && AtlasBridge.onChest(player) && !AtlasBridge.striking(player);
            if (chest) {
                bookWeight = 0.0f;
            }
            switch (modelName) {
                case "body", "torso" -> {
                    if (type == TransformType.ROTATION && "body".equals(modelName)) {
                        animBodyYaw = value0.getY();
                        animBodyPitch = value0.getX();
                        animBodyRoll = value0.getZ();
                        // El cuerpo sigue a la cabeza (salvo en el entorno: ahí la mano apunta al mundo desde el cuerpo de verdad)
                        return new Vec3f(0.0f, -yawDiff * (1.0f - envW * (1.0f - bookWeight)), 0.0f);
                    }
                    if (type == TransformType.POSITION && "torso".equals(modelName) && bodyVisible) {
                        // Cuerpo entero: el pecho, un poco hacia ATRÁS (más cuanto más miras abajo), para que no tape la vista desde los ojos
                        return new Vec3f(0.0f, Poses.bodyDown(look), Poses.bodyBack(look));
                    }
                    if (type == TransformType.ROTATION || type == TransformType.POSITION || type == TransformType.BEND) {
                        // (también sin doblar la cintura: las patadas en picado la doblan y las piernas se saldrían de la vista)
                        return new Vec3f(0.0f, 0.0f, 0.0f);
                    }
                    return value0;
                }
                case "rightArm", "leftArm" -> {
                    boolean right = "rightArm".equals(modelName);
                    if (!bodyHands && type == TransformType.SCALE) {
                        // (los brazos los dibuja el Atlas: estos, a nada, y con ellos las mangas y la ropa que los siguen)
                        return new Vec3f(0.0f, 0.0f, 0.0f);
                    }
                    if (chest) {
                        return type == TransformType.SCALE ? value0 : Poses.realArm(type, value0, new Vec3f(0.0f, 0.0f, 0.0f), look, 0.0f);
                    }
                    // (el brazo de la mano principal: el derecho; el izquierdo para los zurdos)
                    boolean mainArm = Poses.mainArm(player, right);
                    float crawlFree = crawlFree(right, tickDelta);
                    if (crawlFree > 0.0f && type == TransformType.ROTATION) {
                        value0 = standUp(value0);
                    }
                    Vec3f idle = Poses.idleArm(player, motion, right, type, value0, look, tickDelta);
                    Vec3f folded = foldBody(type, value0, action > 0.0f ? c / action : 0.0f);
                    Vec3f act = Poses.actionArm(type, folded, look,
                            Poses.longItem(right ? player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT
                                    ? player.getMainHandItem() : player.getOffhandItem()
                                    : player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT
                                            ? player.getMainHandItem() : player.getOffhandItem()));
                    // CUÁNTO MANDA LA ANIMACIÓN DE TERCERA PERSONA TAL CUAL (usar herramientas y sus combos): ver Poses.realArm
                    float mineReal = Mth.lerp(tickDelta, mineO, mine) * Mth.lerp(tickDelta, mineAnimO, mineAnim) * (1.0f - action)
                            * (1.0f - Mth.lerp(tickDelta, crawlO, crawl)) * (1.0f - Mth.lerp(tickDelta, swimO, swim));
                    float strikeReal = Mth.lerp(tickDelta, toolRealO, toolReal) * c;
                    if (right != (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT)) {
                        // (la otra mano, si alza una antorcha, sigue alumbrando: CarryHands)
                        mineReal *= 1.0f - Mth.clamp(CarryHands.raised(player, tickDelta), 0.0f, 1.0f);
                    }
                    // (colocando un bloque: solo el brazo que lo lleva)
                    float placeReal = right == placeRight ? Mth.lerp(tickDelta, placeO, place) * (1.0f - action)
                            * (1.0f - Mth.lerp(tickDelta, crawlO, crawl)) * (1.0f - Mth.lerp(tickDelta, swimO, swim)) : 0.0f;
                    mineReal = Math.max(mineReal, placeReal);
                    float realW = Mth.clamp(mineReal + strikeReal, 0.0f, 1.0f);
                    if (right) {
                        realRight = realW;
                    } else {
                        realLeft = realW;
                    }
                    // (combos de escudo y mazo: el brazo alzado no pasa por delante de la cámara)
                    float tw = Mth.lerp(tickDelta, toolStrikeO, toolStrike);
                    if (tw > 0.0f) {
                        act = Poses.blend(act, Poses.toolStrikeArm(type, act, look, right), tw);
                    }
                    float hook = right ? hookRight : hookLeft;
                    if (hook > 0.0f) {
                        act = Poses.hookArm(act, type, value0, look, hook, Mth.lerp(tickDelta, motion.lagYawO, motion.lagYaw));
                    }
                    Vec3f envP = Poses.envArm(type, value0);
                    Vec3f useP = Poses.useArm(type, value0, look);
                    if (player.isUsingItem() && player.getUseItem().getUseAnimation() == net.minecraft.world.item.UseAnim.CROSSBOW && type != TransformType.SCALE) {
                        float time = net.minecraft.world.item.CrossbowItem.getChargeDuration(player.getUseItem(), player);
                        float loaded = Mth.clamp((player.getTicksUsingItem() + tickDelta) / Math.max(1.0f, time), 0.0f, 1.0f);
                        useP = Poses.loadArm(type, right, mainArm == (player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND), loaded, look);
                    }
                    // Comiendo o bebiendo: la comida, a la boca (y el otro brazo, como estaba)
                    if (player.isUsingItem()) {
                        var eating = player.getUseItem().getUseAnimation();
                        snack = eating == net.minecraft.world.item.UseAnim.EAT ? 1 : eating == net.minecraft.world.item.UseAnim.DRINK ? 2 : 0;
                        snackMain = player.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND;
                        snackTime = player.getTicksUsingItem() + tickDelta;
                    }
                    if (snack > 0 && type != TransformType.SCALE) {
                        useP = mainArm == snackMain ? Poses.eatArm(type, right, snack == 2, snackTime, look) : idle;
                    }
                    // Cuerpo entero mirando abajo: los brazos cuelgan de los hombros, alineados con el pecho (no en acciones, usando algo,
                    // minando, gateando, nadando ni con reacciones del entorno).
                    // El EQUILIBRIO en un borde (EdgeBalance) también sale de los hombros de verdad: antes usaba el encuadre del entorno (los
                    // hombros 2,5 px por delante y sin seguir la mirada) mientras el pecho va 4 px hacia atrás, y los brazos se veían flotando
                    // sueltos delante de la cámara, despegados del cuerpo (y con la ropa de Tales, solo las mangas)
                    float bodyEnvW = Mth.lerp(tickDelta, bodyEnvO, bodyEnv);
                    // El Atlas a dos manos: las manos FIJAS delante (ver bookWeight)
                    float bw = bookWeight;
                    float room = Mth.lerp(tickDelta, bookRoomO, bookRoom);
                    float hangW = bodyVisible ? Math.max(Poses.hang(look, Mth.lerp(tickDelta, motion.crouchO, motion.crouch)) * (1.0f - e) * (1.0f - bw), bodyEnvW * (1.0f - bw)) * (1.0f - action) * (1.0f - u)
                            * (1.0f - Mth.lerp(tickDelta, mineO, mine)) * (1.0f - placeReal) * (1.0f - Mth.lerp(tickDelta, crawlO, crawl))
                            * (1.0f - Mth.lerp(tickDelta, swimO, swim)) * (1.0f - Mth.lerp(tickDelta, reactO, react)) : 0.0f;
                    if (type == TransformType.SCALE) {
                        // (pegado a la pared, más pequeños: así caben entre los ojos y el muro)
                        Vec3f s = Poses.size(value0);
                        float k = 1.0f - 0.4f * Mth.lerp(tickDelta, wallO, wall);
                        // (con el FOV abierto, un poco más gruesos: en pantalla, el mismo tamaño; ver FovLock)
                        float fk = 1.0f + (FovLock.factor() - 1.0f) * (1.0f - hangW);
                        // (colgando, a tamaño real como el pecho)
                        Vec3f sized = Poses.blend(new Vec3f(s.getX() * k * fk, s.getY() * k, s.getZ() * k * fk), value0, hangW);
                        // (usando herramientas, a tamaño real, como en tercera persona: si no, la otra mano no llega al mango)
                        sized = Poses.blend(sized, new Vec3f(value0.getX() * fk, value0.getY(), value0.getZ() * fk), realW);
                        sized = Poses.blend(sized, new Vec3f(room, room, room), bw);
                        sized = TouchHands.size(player, right, tickDelta, sized, (1.0f - action) * (1.0f - u) * (1.0f - bw));
                        WallHands.size(right, sized);
                        // (el objeto de esta mano hereda este tamaño: ver itemScale)
                        if (right) {
                            drawnSizeRight = sized;
                        } else {
                            drawnSizeLeft = sized;
                        }
                        return sized;
                    }
                    Vec3f out = mix4(idle, idleW, act, action, envP, envW, useP, useW);
                    // Encuadres propios: gateo (manos al suelo), correr rápido (bombeo; solo sin acción) y hambre (la mano en la tripa)
                    out = Poses.blend(out, Poses.crawlArm(player, right, type, tickDelta, look), Mth.lerp(tickDelta, crawlO, crawl) * (1.0f - crawlFree));
                    float[] toon = Bridges.cartoonRun(player, tickDelta);
                    if (toon[0] > 0.0f) {
                        out = Poses.blend(out, Poses.cartoonArm(right, type, right ? toon[1] : toon[2], out, look), toon[0] * (1.0f - action) * (1.0f - u));
                    }
                    out = Poses.blend(out, Poses.fastArm(player, right, type, tickDelta, out, look), Mth.lerp(tickDelta, fastO, fast) * (1.0f - action) * (1.0f - toon[0]));
                    if (mainArm != bellyLeft) {
                        out = Poses.blend(out, Poses.bellyArm(right, type, motion.ticks + tickDelta, look),
                                Mth.lerp(tickDelta, hungerO, hunger) * (1.0f - action) * (1.0f - Mth.lerp(tickDelta, crawlO, crawl)));
                    }
                    // Reacciones del entorno (cofre, botón, puerta, visera al sol), encuadradas desde los ojos
                    out = Poses.blend(out, Poses.reactArm(reactMode, right, type, look), Mth.lerp(tickDelta, reactO, react) * (1.0f - action));
                    // Apartar la vegetación de la cara (Comfy's Animations decide cuándo y con qué mano; cede a acciones y a usar objetos)
                    out = FoliageHands.apply(player, right, type, tickDelta, look, out, (1.0f - action) * (1.0f - u));
                    // La antorcha (o el farol), alzada delante alumbrando (Animations decide cuándo; ver CarryHands)
                    out = CarryHands.torch(player, right, type, tickDelta, look, out,
                            (1.0f - action) * (1.0f - e) * (1.0f - Mth.lerp(tickDelta, reactO, react)));
                    // Patadas (el elfo): los brazos equilibran. El del lado de la pierna que patea se abre, el otro guarda delante
                    float kw = Mth.lerp(tickDelta, kickO, kick) * c;
                    if (kw > 0.0f && Config.KICK_LEGS.get()) {
                        boolean kickRight = rightLegPitch <= leftLegPitch;
                        float lift = Mth.clamp((-Math.min(rightLegPitch, leftLegPitch) - 0.3f) / 1.2f, 0.0f, 1.0f);
                        out = Poses.blend(out, Poses.kickBalanceArm(right, type, kickRight, lift, motion.ticks + tickDelta, look),
                                kw * 0.65f * (1.0f - axe * 0.5f));
                    }
                    if (type == TransformType.POSITION) {
                        // El hombro gira con la mirada alrededor de los ojos (los brazos ya giran con ella): así al mirar arriba o abajo las
                        // manos siguen en pantalla, como la mano de Minecraft
                        out = Poses.followView(out, look * (1.0f - envW * (1.0f - Mth.lerp(tickDelta, reactO, react))));
                    }
                    float wl = Mth.lerp(tickDelta, wallO, wall);
                    if (wl > 0.0f) {
                        out = Poses.wallArm(out, type, right, wl, look);
                    }
                    if (!mainArm) {
                        out = Poses.leftOut(out, type, right, Mth.lerp(tickDelta, leftO, left));
                    }
                    // Tumbado: nadando (brazadas) y gateando (manos con apoyo en el suelo del mundo, IK): mandan sobre todo lo demás
                    float sw = Mth.lerp(tickDelta, swimO, swim);
                    if (sw > 0.0f) {
                        // (con el nado de tortuga de Animations, sus brazadas: las manos entran por los lados de la pantalla, al mismo ritmo
                        // que en tercera persona; si no, el crol / braza de siempre)
                        float[] turtle = Bridges.turtle(player, tickDelta);
                        Vec3f stroke = turtle != null ? Poses.turtleArm(right, type, turtle[1], turtle[2], turtle[3], look)
                                : Poses.swimArm(player, right, type, tickDelta, look, motion.ticks + tickDelta);
                        if (turtle != null && turtle.length > 4 && turtle[4] > 0.0f) {
                            // (hacia atrás, de espaldas)
                            Vec3f back = Poses.backstrokeArm(right, type, turtle[1], look);
                            stroke = stroke == null || back == null ? stroke : Poses.blend(stroke, back, turtle[4]);
                        }
                        out = Poses.blend(out, stroke, sw);
                    }
                    // Volando como Superman: el puño (o los dos, a toda velocidad) al frente, a un lado de la vista (no en acciones ni usando algo)
                    float fw = Mth.lerp(tickDelta, flyO, fly) * (1.0f - action) * (1.0f - u) * (1.0f - sw);
                    if (fw > 0.0f) {
                        float[] flight = Bridges.flight(player, tickDelta);
                        if (flight != null) {
                            boolean lead = right == (flight[3] > 0.5f);
                            out = Poses.blend(out, Poses.flyArm(right, type, lead, flight, motion.ticks + tickDelta, look), fw);
                        }
                    }
                    float cw = Mth.lerp(tickDelta, crawlO, crawl);
                    if (cw > 0.0f) {
                        out = Poses.blend(out, crawlHands.arm(player, right, type, tickDelta), cw * (1.0f - crawlFree));
                        if (crawlFree > 0.0f && type == TransformType.POSITION) {
                            // (la vista va a ras de suelo: ese hombro, algo más abajo y hacia fuera, para que el brazo no tape la mira)
                            float side = right ? -1.0f : 1.0f;
                            out = new Vec3f(out.getX() + 2.0f * side * cw * crawlFree, out.getY() + 2.5f * cw * crawlFree, out.getZ());
                        }
                    }
                    // Agachado en sigilo: manos en alerta (no en acciones, gateo, nado, usando algo ni con reacciones del entorno)
                    float cr = Mth.lerp(tickDelta, motion.crouchO, motion.crouch) * (1.0f - action) * (1.0f - cw) * (1.0f - sw) * (1.0f - u)
                            * (1.0f - Mth.lerp(tickDelta, reactO, react)) * (1.0f - e);
                    if (cr > 0.0f && !player.isPassenger()) {
                        boolean holding = !handStack(right).isEmpty();
                        out = Poses.blend(out, Poses.crouchArm(player, right, type, holding, tickDelta, motion.ticks + tickDelta, look), cr);
                    }
                    // A caballo: las manos en las riendas, botando al ritmo de la montura (no en acciones ni usando algo)
                    float rd = Mth.lerp(tickDelta, rideO, ride) * (1.0f - action) * (1.0f - u) * (1.0f - Mth.lerp(tickDelta, reactO, react));
                    if (rd > 0.0f && player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity mount) {
                        out = Poses.blend(out, Poses.reinArm(right, type, mount.walkAnimation.position(tickDelta),
                                Mth.lerp(tickDelta, gaitO, gait), motion.ticks + tickDelta, look), rd);
                    }
                    // Picar / romper bloques: con herramienta, la derecha golpea en arco; con las manos vacías, puñetazos (a veces la izquierda)
                    float mw = Mth.lerp(tickDelta, mineO, mine) * (1.0f - action) * (1.0f - cw) * (1.0f - sw);
                    if (mw > 0.0f) {
                        float a = player.getAttackAnim(tickDelta);
                        if (!player.getMainHandItem().isEmpty()) {
                            if (mainArm) {
                                // (el arco propio, solo sin el swing de Combat; con él manda realArm, más abajo)
                                out = Poses.blend(out, Poses.mineToolArm(right, type, a, look), mw * (1.0f - Mth.lerp(tickDelta, mineAnimO, mineAnim)));
                            }
                        } else if (mainArm != punchLeft) {
                            out = Poses.blend(out, Poses.minePunchArm(right, type, a, look), mw * (1.0f - Mth.lerp(tickDelta, mineAnimO, mineAnim)));
                        }
                    }
                    // Los brazos SEPARADOS DEL CENTRO (opción armSeparation) para que no tapen la vista: en reposo y en todo lo que no es un
                    // ataque (la antorcha, la mano en la tripa, agachado, las reacciones...). No en los ataques ni minando (ahí el arma puede
                    // cruzar el centro, como en Minecraft), ni gateando, nadando, colgando del cuerpo o con la mano apuntando al mundo
                    // (picando con herramienta SÍ se separan: el arco de mineToolArm, con la otra mano agarrando el mango, tapaba el bloque)
                    float mineSep = player.getMainHandItem().isEmpty() ? mw : 0.0f;
                    // (con el Atlas tampoco: las dos manos tienen que llegar a las tapas del libro)
                    float sepW = (1.0f - action) * (1.0f - envW) * (1.0f - mineSep) * (1.0f - cw) * (1.0f - sw) * (1.0f - hangW) * (1.0f - bw);
                    out = Poses.separate(out, type, right, Config.ARM_SEPARATION.get().floatValue() * sepW);
                    // USAR HERRAMIENTAS: la animación de tercera persona entera, encima de todo lo anterior
                    if (realW > 0.0f) {
                        // (en las vueltas enteras de los combos el giro se apaga al quedar de espaldas, como en foldBody)
                        float turn = Mth.wrapDegrees(animBodyYaw * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                        turn *= Mth.clamp((Mth.PI - Math.abs(turn)) / (Mth.PI / 3.0f), 0.0f, 1.0f);
                        Vec3f real = Poses.realArm(type, value0, new Vec3f(shaking ? animBodyPitch * SHAKE_LEAN : animBodyPitch, turn, animBodyRoll), look,
                                look * strikeReal / Math.max(1.0e-4f, mineReal + strikeReal));
                        if (type == TransformType.POSITION) {
                            real = Poses.lowerTool(real, player.getMainHandItem(), look, mineReal / Math.max(1.0e-4f, mineReal + strikeReal));
                        }
                        out = Poses.blend(out, real, realW);
                    }
                    // ATACANDO CON HAMBRE: ese brazo no ataca, sigue con la mano en la tripa (como en tercera persona)
                    float hungerHand = StrikeBridge.hungerHand(player, tickDelta);
                    if (right ? hungerHand > 0.0f : hungerHand < 0.0f) {
                        Vec3f belly = Poses.bellyArm(right, type, motion.ticks + tickDelta, look);
                        out = Poses.blend(out, type == TransformType.POSITION ? Poses.followView(belly, look) : belly, Math.abs(hungerHand));
                    }
                    // Dash en el agua: brazada potente hacia atrás y luego deslizarse con los brazos estirados (manda sobre todo)
                    float dp = (System.currentTimeMillis() - Bridges.swimDashMillis()) / 1100.0f;
                    if (dp >= 0.0f && dp < 1.0f && player.isInWater()) {
                        float dw = dp < 0.8f ? 1.0f : 1.0f - (dp - 0.8f) / 0.2f;
                        out = Poses.blend(out, Poses.swimDashArm(right, type, dp, look), dw);
                    }
                    out = Poses.zoomDown(out, type, Mth.lerp(tickDelta, zoomO, zoom));
                    out = Poses.blend(out, Poses.hangArm(type, value0), hangW);
                    // El Atlas: las dos manos sujetan el libro abierto delante, por encima de todo lo anterior
                    if (bw > 0.0f) {
                        Vec3f hold = Poses.bookArm(right, type, look, FovLock.factor());
                        if (!right && type == TransformType.POSITION) {
                            // (recién sacado: la izquierda sube, agarra la tapa por su borde y la abre)
                            hold = Poses.openBook(hold, AtlasBridge.opening(player, tickDelta), look);
                        }
                        out = Poses.blend(out, type == TransformType.POSITION
                                ? Poses.againstBob(Poses.towardEyes(hold, room), player, tickDelta, look) : hold, bw);
                    }
                    // Al cambiar de objeto: la mano baja al bolsillo y sube con el objeto nuevo (Animations decide cuándo; ver CarryHands)
                    out = CarryHands.pocket(player, right, type, tickDelta, out, value0, 1.0f - action);
                    // Al subir losas y escalones, la cámara (Comfy's Camera) sube suave pero el cuerpo de golpe: las manos bajan lo mismo que va
                    // retrasada la cámara, para subir juntas sin tirón (en píxeles del modelo: 16 por bloque; y hacia abajo es +)
                    float step = Bridges.stepOffset();
                    if (step != 0.0f && type == TransformType.POSITION && out != null) {
                        out = new Vec3f(out.getX(), out.getY() - step * 16.0f, out.getZ());
                    }
                    // Al final de todo: si la mano (o lo que lleva) atravesaría una pared cercana, se apoya en ella (FirstPersonContact)
                    // (usando herramientas no: picando siempre hay un bloque cerca, y apoyarse en él deformaría la animación)
                    if (out != null) {
                        out = Poses.blend(FirstPersonContact.arm(right, type, out, tickDelta, look), out, Math.max(realW, bw));
                    }
                    out = Poses.blend(Poses.shake(out, type, right, motion), out, bw);
                    // Lo último: el FOV abierto (correr...) metería los brazos hacia el centro y los haría pequeños; se separan del centro de la
                    // vista lo mismo que encoge, y en pantalla quedan siempre en su sitio (no al colgar del cuerpo: ahí van pegados a los hombros)
                    float fov = 1.0f + (FovLock.factor() - 1.0f) * (1.0f - hangW) * (1.0f - bw);
                    if (type == TransformType.POSITION && out != null && fov != 1.0f) {
                        out = new Vec3f(out.getX() * fov, -4.0f + (out.getY() + 4.0f) * fov, out.getZ());
                    }
                    // Agarrando una palanca, un pomo, la tapa de un cofre...: el puño, en ese sitio del mundo (ver TouchHands)
                    out = TouchHands.apply(player, right, type, tickDelta, look, out, (1.0f - action) * (1.0f - u) * (1.0f - bw));
                    // Y nada de esto metido en los bloques de alrededor (ver WallHands; con herramientas y con el Atlas no, como arriba)
                    out = WallHands.apply(player, right, type, tickDelta, out, Math.max(realW, bw));
                    // (para la espada de esta mano: cuánto ha girado el encuadre el brazo respecto a la animación, y su codo; ver "rightItem")
                    if (type == TransformType.POSITION && out != null) {
                        if (right) {
                            drawnPosRight = out;
                        } else {
                            drawnPosLeft = out;
                        }
                    }
                    if (type == TransformType.ROTATION && out != null) {
                        // (con la animación tal cual, el objeto ya va bien en la mano: nada que corregir)
                        rememberArmTurn(right, folded, out, look, c * (1.0f - realW) * (1.0f - bw));
                        if (right) {
                            drawnRight = out;
                        } else {
                            drawnLeft = out;
                        }
                    } else if (type == TransformType.BEND && out != null) {
                        if (right) {
                            bendRight = out;
                        } else {
                            bendLeft = out;
                        }
                    }
                    return out;
                }
                case "rightLeg", "leftLeg" -> {
                    if (type == TransformType.ROTATION) {
                        // (lo que llega de Combat, antes de encuadrar: para saber qué pierna patea y equilibrar con el brazo contrario)
                        if ("rightLeg".equals(modelName)) {
                            rightLegPitch = value0.getX();
                        } else {
                            leftLegPitch = value0.getX();
                        }
                    }
                    float k = Mth.lerp(tickDelta, kickO, kick);
                    legsVisible = k > 0.05f;
                    float sw = Mth.lerp(tickDelta, spinO, spin);
                    spinVisible = legsVisible && sw > 0.05f;
                    Vec3f framed = Poses.leg(type, value0, k, axe, look);
                    if (bodyVisible) {
                        // Cuerpo entero: la cadera algo atrás (menos que el pecho: un truco de "punto ciego", se nota solo en la cadera que no
                        // ves) y, en las patadas, la pierna que se estira para llegar bien a la vista
                        framed = Poses.bodyLeg(type, framed, k, look);
                    }
                    if (sw <= 0.0f) {
                        return framed;
                    }
                    // (de 0 a 1 a lo largo de la vuelta: la pierna cruza el centro a mitad)
                    float phase = Mth.clamp((spinTicks + tickDelta) / spinLength, 0.0f, 1.0f);
                    return Poses.spinLeg(type, framed, value0, sw * k, phase, look);
                }
                case "rightItem", "leftItem" -> {
                    boolean right = "rightItem".equals(modelName);
                    if (chest) {
                        return value0;
                    }
                    if (type == TransformType.SCALE) {
                        return itemScale(right, value0);
                    }
                    if (bookWeight > 0.0f) {
                        // (el Atlas va quieto entre las manos: ningún salto ni voltereta lo gira)
                        value0 = Poses.blend(value0, new Vec3f(0.0f, 0.0f, 0.0f), bookWeight);
                    }
                    if (type != TransformType.ROTATION) {
                        return value0;
                    }
                    if (snack > 0 && useNow > 0.0f && right == (snackMain == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT))) {
                        // (la comida, de cara a los ojos, gire como gire la mano)
                        Vec3f turn = right ? drawnRight : drawnLeft;
                        org.joml.Quaternionf hand = new org.joml.Quaternionf().rotationZYX(turn.getZ(), turn.getY(), turn.getX()).rotateX((right ? bendRight : bendLeft).getY())
                                .rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
                        org.joml.Matrix3f held = hand.conjugate().mul(Poses.eatItem(right, snack == 2, snackTime, look)).get(new org.joml.Matrix3f());
                        return new Vec3f((float) Math.atan2(held.m12, held.m22), (float) Math.asin(Mth.clamp(-held.m02, -1.0f, 1.0f)), (float) Math.atan2(held.m01, held.m00));
                    }
                    Vec3f inAction = itemTurn(value0, right ? armTurnRight : armTurnLeft, right ? bendRight : bendLeft);
                    float maceW = maceStrike && Poses.mainArm(player, right) ? Mth.lerp(tickDelta, toolStrikeO, toolStrike) : 0.0f;
                    if (maceW > 0.0f) {
                        // EL MAZO, FIRME EN LA MANO: su ángulo sale del brazo que se ve (Poses.maceItem). Con el de la animación de fuera, hecho para
                        // un brazo que se mueve mucho más, giraba por su cuenta
                        inAction = Poses.blend(inAction, Poses.maceItem(right ? drawnRight : drawnLeft, lookNow), maceW);
                    }
                    float rest = (1.0f - Mth.clamp(strikeNow, 0.0f, 1.0f)) * (1.0f - Mth.clamp(useNow, 0.0f, 1.0f))
                            * (1.0f - (right ? realRight : realLeft));
                    net.minecraft.world.item.ItemStack blade = rest > 0.0f ? bladeIn(right) : net.minecraft.world.item.ItemStack.EMPTY;
                    if (blade.isEmpty()) {
                        return inAction;
                    }
                    // Espada o herramienta fuera de las acciones: como en Minecraft (vanillaItem), con un fundido según el peso de la acción
                    // (así al empezar y acabar un golpe la hoja pasa suave de una a otra)
                    // Ese giro se calcula con la mano QUIETA y vale para todas las poses: el objeto queda fijo en la mano y va con ella. (Antes se
                    // calculaba con el brazo de cada fotograma, para verse siempre igual desde la cámara: al andar o correr la mano giraba y
                    // el objeto no, y se salía del puño)
                    org.joml.Quaternionf restQ = vanillaItem(right, Poses.stillArm(player, motion, right, TransformType.ROTATION),
                            Poses.stillArm(player, motion, right, TransformType.POSITION),
                            Poses.stillArm(player, motion, right, TransformType.BEND), 0.0f, blade);
                    // (en las volteretas y los saltos el brazo da giros enormes y la hoja acababa tumbada delante de la cara: ahí sigue en el puño,
                    // pero apuntando como en Minecraft)
                    float loose = devLooseItems ? 1.0f : moveNow;
                    if (loose > 0.0f) {
                        restQ.slerp(vanillaItem(right, right ? drawnRight : drawnLeft, right ? drawnPosRight : drawnPosLeft,
                                right ? bendRight : bendLeft, lookNow, blade), loose);
                    }
                    org.joml.Quaternionf actQ = new org.joml.Quaternionf().rotationZYX(inAction.getZ(), inAction.getY(), inAction.getX());
                    return eulerZYX(actQ.slerp(restQ, rest));
                }
                default -> {
                    return value0;
                }
            }
        }
    }

    // La mezcla de las cuatro poses según su peso (la suma de pesos es 1)
    private static Vec3f mix4(Vec3f a, float wa, Vec3f b, float wb, Vec3f c, float wc, Vec3f d, float wd) {
        float sum = wa + wb + wc + wd;
        if (sum <= 1.0e-4f) {
            return a;
        }
        return new Vec3f((a.getX() * wa + b.getX() * wb + c.getX() * wc + d.getX() * wd) / sum,
                (a.getY() * wa + b.getY() * wb + c.getY() * wc + d.getY() * wd) / sum,
                (a.getZ() * wa + b.getZ() * wb + c.getZ() * wc + d.getZ() * wd) / sum);
    }

    static long now() {
        return Util.getMillis();
    }
}
