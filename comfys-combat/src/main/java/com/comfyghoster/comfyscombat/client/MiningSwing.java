package com.comfyghoster.comfyscombat.client;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistPayload;
import com.comfyghoster.comfyscombat.Fists;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Picar bloques A MANO, con animación propia (en vez del balanceo normal de Minecraft). Las herramientas, la espada y los demás
// objetos que no son para los puños van aparte (ToolSwing, con la tabla ToolSwings).
// A MANO (mano vacía o algo que no es un arma: un bloque, comida, una antorcha...): golpes encadenados en
//   combos (MiningMoves). El humano, con los puños; el elfo (estilo ágil de Comfy's Tales), con las piernas. Van hacia donde se
//   mira y, mirando al suelo, son martillazos o pisotones. Cada golpe tiene su "impact frame": se queda quieto un instante al
//   golpear, con un destello en el bloque. Contra bloques blandos (tierra, hierba, arena, grava...) casi no se para
//   EMPIEZA SIEMPRE CON TAJADAS (dos, una con cada mano, como apartando algo): un toque suelto a la hierba enseña el gesto entero aunque el
//   bloque se rompa al instante. Si el bloque aguanta, después vienen los golpes; si todo se rompe de un toque, siguen las tajadas
// Tu ordenador decide los golpes y se los cuenta al servidor (FistAction.BLOCK_STRIKE), que hace sonar el gruñido de Comfy's Voice
// (de vez en cuando) y avisa a los demás para que vean el mismo golpe.
// Animación "procedural" (fórmulas en cada fotograma) con entrada y salida suaves. La compatibilidad con EMF de Comfy's Core la comparte con Fresh Animations
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class MiningSwing {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mining_swing");
    // Por debajo del escudo (1050), la reanimación (1060) y los golpes (1100); por encima de la postura de combate (600) y de
    // Comfy's Movements (900)
    private static final int LAYER_PRIORITY = 1040;
    private static final float BLEND_IN_TICKS = 2.0f;
    private static final float BLEND_OUT_TICKS = 5.0f;
    // Cuánto se recoge hacia la guardia antes de que salga el golpe siguiente (1 = del todo)
    private static final float RECOVERY = 0.8f;
    // ---- A mano: dureza del bloque (la de Minecraft: tierra 0,5, piedra 1,5, obsidiana 50) a partir de la que el golpe se
    // queda quieto 1 tick, y 2 ticks; por debajo, nada (bloques blandos)
    private static final float MEDIUM_HARDNESS = 0.9f;
    private static final float HARD_HARDNESS = 3.0f;
    // Tamaño del destello del impacto en un bloque blando, medio y duro
    private static final float[] FLASH_SIZES = { 0.55f, 0.85f, 1.15f };

    // Las tajadas del principio
    private static final int OPENING_SWIPES = 2;
    // Cuántos ticks después de dejar de romper un bloque que aguanta se sigue con los golpes (entre bloque y bloque Minecraft espera 5)
    private static final int SOLID_TICKS = 8;
    // Este tick has hecho clic (o sigues pulsando) sobre un bloque. Hace falta porque la hierba se rompe en el acto: al acabar el tick ya no
    // hay bloque delante, y con un clic muy corto el botón tampoco sigue pulsado
    private static boolean blockClick;

    private MiningSwing() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, Layer::new);
    }

    private static Layer layerOf(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof Layer layer ? layer : null;
    }

    // ¿Tiene puesta la animación (contando la entrada y la salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // ¿Está golpeando un bloque con las piernas (las patadas y pisotones del elfo)? Lo usa FistAnimator.usesLegs
    static boolean isKicking(AbstractClientPlayer player) {
        Layer layer = layerOf(player);
        return layer != null && layer.move != null && layer.move.kind.legs;
    }

    // Otro jugador da un golpe a un bloque (lo avisa el servidor): se anima igual que en su pantalla
    public static void playRemote(AbstractClientPlayer player, int moveId) {
        MiningMoves move = MiningMoves.byId(moveId);
        Layer layer = layerOf(player);
        if (move != null && layer != null && Config.SWORD_MINING_SWING.get()) {
            layer.startMove(move);
        }
    }

    // (si otro golpe del mod se queda el clic, lo cancela y no llega aquí)
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        HitResult hit = Minecraft.getInstance().hitResult;
        if (event.isAttack() && hit != null && hit.getType() == HitResult.Type.BLOCK) {
            blockClick = true;
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean clicked = blockClick;
        blockClick = false;
        boolean enabled = Config.SWORD_MINING_SWING.get();
        for (AbstractClientPlayer player : mc.level.players()) {
            Layer layer = layerOf(player);
            if (layer == null) {
                continue;
            }
            // (montado no hay hachazos ni golpes de pie al picar: los pone la postura de jinete de Comfy's Animations, solo con el brazo)
            boolean local = player == mc.player;
            boolean allowed = enabled && player.isAlive() && !player.isSpectator() && !player.isPassenger();
            boolean mining = allowed && (isMining(mc, player)
                    || local && clicked && !FistAnimator.isAnimating(player) && !SpinAnimator.isAnimating(player));
            // Los golpes a mano: los tuyos los decides tú; los de los demás llegan del servidor (playRemote). Con herramienta: ToolSwing
            boolean freeHands = allowed && ToolKind.of(player.getMainHandItem()) == null && Fists.fightsWith(player.getMainHandItem());
            if (local) {
                layer.chooseMove(mc, mining && freeHands, freeHands);
            }
            layer.updateMoves(mc);
        }
    }

    // ¿Está picando un bloque? El tuyo: si Minecraft está rompiendo un bloque, o si acabas de dar un balanceo apuntando a uno.
    // Los demás: si se balancean mirando a un bloque a su alcance y no es un golpe de este mod
    static boolean isMining(Minecraft mc, AbstractClientPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.isSleeping()) {
            return false;
        }
        if (player == mc.player && mc.gameMode != null && mc.gameMode.isDestroying()) {
            return true;
        }
        // (tu jugador: el balanceo de un clic DERECHO (cama, cofre, colocar un bloque) no es picar; solo con el botón de atacar pulsado)
        if (player == mc.player && !mc.options.keyAttack.isDown()) {
            return false;
        }
        if (!player.swinging || FistAnimator.isAnimating(player) || SpinAnimator.isAnimating(player)) {
            return false;
        }
        HitResult aim = player.pick(player.blockInteractionRange(), 1.0f, false);
        return aim != null && aim.getType() == HitResult.Type.BLOCK;
    }

    private static final class Layer implements IAnimation {
        private final AbstractClientPlayer player;
        // ---- A mano: el golpe en marcha (null = ninguno), sus poses, por dónde va (ticks) y los ticks de impact frame que le
        // quedan; la mezcla con la animación normal y el número de golpe del combo
        private MiningMoves move;
        // (de dónde sale el golpe: la pose que tuviera el cuerpo al empezar, para encadenar sin pasar siempre por la guardia)
        private final MiningMoves.Pose start = new MiningMoves.Pose();
        // (y la pose en que acabó el último, para volver a la guardia desde ahí)
        private final MiningMoves.Pose last = new MiningMoves.Pose();
        private int restAge;
        private float still = 1.0f;
        private float stillO = 1.0f;
        private float legs;
        private final MiningMoves.Pose guard = new MiningMoves.Pose();
        private final MiningMoves.Pose windup = new MiningMoves.Pose();
        private final MiningMoves.Pose impact = new MiningMoves.Pose();
        private final MiningMoves.Pose current = new MiningMoves.Pose();
        private int moveAge;
        private int frozen;
        private float moveWeight;
        private float moveWeightO;
        private int comboIndex;
        // Las tajadas: cuántas van desde que pulsaste, cuántas faltan pase lo que pase (para que el gesto se vea entero), con qué mano toca, y
        // hace cuántos ticks que no rompes un bloque de los que aguantan
        private int swipes;
        private int pendingSwipes;
        private boolean swipeLeft;
        private int solidAge = SOLID_TICKS;
        private boolean lastLegs;
        private float mw;

        Layer(AbstractClientPlayer player) {
            this.player = player;
        }

        // ---- Solo TU jugador: qué golpe toca. mining = está picando a mano; freeHands = podría (no lleva herramienta, no va montado...)
        void chooseMove(Minecraft mc, boolean mining, boolean freeHands) {
            // (como en ToolSwing: también lo que lleva roto y la espera entre bloques, porque "isDestroying" no siempre está marcado. En creativo
            // todo se rompe de un toque)
            boolean solid = !player.getAbilities().instabuild && mc.gameMode != null && (mc.gameMode.isDestroying() || mc.options.keyAttack.isDown()
                    && mc.gameMode instanceof com.comfyghoster.comfyscombat.mixin.MultiPlayerGameModeAccessor game
                    && (game.comfyscombat$destroyProgress() > 0.0f || game.comfyscombat$destroyDelay() > 0));
            solidAge = solid ? 0 : Math.min(SOLID_TICKS, solidAge + 1);
            if (!mc.options.keyAttack.isDown() || moveWeight <= 0.0f) {
                // Has soltado el botón (o llevabas un rato sin picar): la próxima vez, otra vez desde las tajadas
                swipes = 0;
                comboIndex = 0;
            }
            if (!freeHands) {
                pendingSwipes = 0;
            } else if (mining && swipes == 0) {
                // (si ya hay una en marcha, con una más basta: clic a clic se encadenan alternando las manos)
                pendingSwipes = Math.max(pendingSwipes, move == null ? OPENING_SWIPES : 1);
            }
            nextMove = null;
            if (!mining && pendingSwipes <= 0) {
                return;
            }
            // (el que está en marcha acaba en este tick: el siguiente sale ya, sin un tick parado entre medias)
            if (move != null && (frozen > 0 || moveAge + 1 < move.kind.length)) {
                return;
            }
            boolean elf = Styles.local() == Strike.Style.AGILE;
            if (pendingSwipes > 0 || swipes < OPENING_SWIPES || solidAge >= SOLID_TICKS) {
                nextMove = MiningMoves.swipe(elf, swipeLeft);
                swipeLeft = !swipeLeft;
                swipes++;
                pendingSwipes = Math.max(0, pendingSwipes - 1);
            } else {
                nextMove = MiningMoves.next(elf, player.getXRot() >= MiningMoves.DOWN_DEGREES, comboIndex++);
            }
        }

        // El golpe que empieza en este tick (chooseMove), o null
        private MiningMoves nextMove;

        void updateMoves(Minecraft mc) {
            if (move != null) {
                if (frozen > 0) {
                    frozen--;
                } else {
                    moveAge++;
                    if (moveAge == move.kind.impact) {
                        onImpact(mc);
                    }
                    if (moveAge >= move.kind.length) {
                        computeMove(0.0f);
                        last.set(current);
                        restAge = 0;
                        move = null;
                    }
                }
            }
            if (nextMove != null && move == null) {
                MiningMoves next = nextMove;
                nextMove = null;
                startMove(next);
                // El servidor hace sonar la voz (de vez en cuando) y se lo enseña a los demás
                PacketDistributor.sendToServer(new FistPayload(FistAction.BLOCK_STRIKE.ordinal(), next.ordinal(), 0, -1));
            }
            moveWeightO = moveWeight;
            restAge = move == null ? restAge + 1 : 0;
            // (andando, agachado o en el aire las piernas son las de siempre: la postura con los pies plantados solo vale parado)
            stillO = still;
            boolean planted = player.onGround() && !player.isCrouching() && player.walkAnimation.speed() < 0.15f;
            still = Mth.clamp(still + (planted ? 0.2f : -0.34f), 0.0f, 1.0f);
            boolean on = move != null;
            moveWeight = on ? Math.min(1.0f, moveWeight + 1.0f / BLEND_IN_TICKS)
                    : Math.max(0.0f, moveWeight - 1.0f / BLEND_OUT_TICKS);
        }

        void startMove(MiningMoves next) {
            // Sale de como esté el cuerpo (el final del golpe anterior) y acaba en la guardia de su estilo
            if (moveWeight > 0.0f) {
                computeMove(0.0f);
                start.set(current);
            } else {
                MiningMoves.guard(start, next.kind.agile);
            }
            MiningMoves.guard(guard, next.kind.agile);
            lastLegs = next.kind.agile;
            next.poses(windup, impact, player.getXRot());
            move = next;
            moveAge = 0;
            frozen = 0;
        }

        // El golpe llega al bloque: impact frame (más largo cuanto más duro es el bloque) y destello donde golpea
        private void onImpact(Minecraft mc) {
            if (move.isSwipe()) {
                // (una tajada aparta, no golpea: ni destello ni parón)
                return;
            }
            BlockHitResult hit = blockAim(mc);
            if (hit == null) {
                return;
            }
            BlockPos pos = hit.getBlockPos();
            BlockState state = player.level().getBlockState(pos);
            float hardness = state.getDestroySpeed(player.level(), pos);
            int level = hardness < 0.0f || hardness >= HARD_HARDNESS ? 2 : hardness >= MEDIUM_HARDNESS ? 1 : 0;
            frozen = level;
            Vec3 at = hit.getLocation().subtract(player.getEyePosition()).normalize().scale(-0.15).add(hit.getLocation());
            ImpactFx.flashAt(at, FLASH_SIZES[level], level == 2);
            if (level == 2 && player == mc.player) {
                CameraShake.kick(0);
            }
        }

        // El bloque al que mira el jugador (al que golpea), y el punto exacto
        private BlockHitResult blockAim(Minecraft mc) {
            HitResult aim = player.pick(player.blockInteractionRange(), 1.0f, false);
            return aim instanceof BlockHitResult block && aim.getType() == HitResult.Type.BLOCK ? block : null;
        }

        @Override
        public boolean isActive() {
            return moveWeight > 0.0f || moveWeightO > 0.0f;
        }

        @Override
        public void setupAnim(float tickDelta) {
            compute(tickDelta);
        }

        private void compute(float delta) {
            float moveBlend = Mth.lerp(delta, moveWeightO, moveWeight);
            mw = moveBlend * moveBlend * (3.0f - 2.0f * moveBlend);
            legs = mw * (move != null && move.kind.legs ? 1.0f : Mth.lerp(delta, stillO, still));
            computeMove(delta);
        }

        // La pose del golpe a mano en este fotograma: donde esté -> carga (frenando) -> impacto (la cadera primero, luego el brazo y al final
        // el codo) -> rebota y se recoge hacia la guardia (el codo primero), sin llegar a clavarse en ella: de ahí sale el golpe siguiente
        private void computeMove(float delta) {
            if (move == null) {
                // Entre golpes (o al acabar), la guardia del estilo del último golpe
                MiningMoves.guard(guard, lastLegs);
                float k = Mth.clamp((restAge + delta) / BLEND_OUT_TICKS, 0.0f, 1.0f);
                MiningMoves.Pose.lerp(current, last, guard, k * k * (3.0f - 2.0f * k));
                return;
            }
            MiningMoves.Kind kind = move.kind;
            // Quieto en el impact frame
            float t = Math.min(kind.length, moveAge + (frozen > 0 ? 0.0f : delta));
            if (t <= kind.windup) {
                float k = t / kind.windup;
                float out = 1.0f - (1.0f - k) * (1.0f - k);
                MiningMoves.Pose.lerp(current, start, windup, out, k * k * (3.0f - 2.0f * k), out);
            } else if (t <= kind.impact) {
                float k = (t - kind.windup) / (kind.impact - kind.windup);
                MiningMoves.Pose.lerp(current, windup, impact, 1.0f - (1.0f - k) * (1.0f - k), k * k, k * k * k);
            } else {
                float k = (t - kind.impact) / (kind.length - kind.impact);
                float slow = RECOVERY * k * k * (3.0f - 2.0f * k);
                MiningMoves.Pose.lerp(current, impact, guard, slow, slow, RECOVERY * (1.0f - (1.0f - k) * (1.0f - k)));
            }
        }

        @Override
        public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta,
                @NotNull Vec3f value0) {
            if (type == TransformType.SCALE) {
                return value0;
            }
            compute(tickDelta);
            if (mw > 0.0f) {
                return moveTransform(modelName, type, value0);
            }
            return value0;
        }

        // ---- A mano. Los brazos y piernas van pegados al torso: si el torso se inclina, la pieza lleva su ángulo visible MÁS la
        // inclinación (para que se vea con el ángulo que toca). La cabeza sigue mirando adonde mira el jugador
        private Vec3f moveTransform(String modelName, TransformType type, Vec3f value0) {
            MiningMoves.Pose p = current;
            boolean rotation = type == TransformType.ROTATION;
            if (type == TransformType.BEND) {
                // (con bendy-lib los codos se doblan con ángulo negativo y las rodillas con positivo)
                return switch (modelName) {
                    case "rightArm" -> bend(value0, mw, -p.rightArm[3]);
                    case "leftArm" -> bend(value0, mw, -p.leftArm[3]);
                    case "rightLeg" -> bend(value0, legs, p.rightLeg[3]);
                    case "leftLeg" -> bend(value0, legs, p.leftLeg[3]);
                    default -> value0;
                };
            }
            return switch (modelName) {
                case "body" -> rotation ? mix(value0, mw, rad(p.bodyPitch), rad(p.bodyYaw), rad(p.bodyRoll))
                        : new Vec3f(value0.getX(), Mth.lerp(legs, value0.getY(), p.bodyY - p.hipDrop() / 16.0f), value0.getZ());
                case "head" -> rotation ? new Vec3f(value0.getX() + rad(p.bodyPitch) * mw, value0.getY() + rad(p.bodyYaw) * mw,
                        value0.getZ()) : value0;
                case "rightArm" -> rotation ? limb(value0, mw, p.rightArm, p.bodyPitch, 0.0f) : value0;
                case "leftArm" -> rotation ? limb(value0, mw, p.leftArm, p.bodyPitch, 0.0f) : value0;
                case "rightLeg" -> rotation ? limb(value0, legs, p.rightLeg, p.bodyPitch, p.bodyYaw * PLANT) : value0;
                case "leftLeg" -> rotation ? limb(value0, legs, p.leftLeg, p.bodyPitch, p.bodyYaw * PLANT) : value0;
                default -> value0;
            };
        }

        // (los pies se quedan plantados: las piernas deshacen casi todo el giro del torso)
        private static final float PLANT = 0.7f;

        private static Vec3f bend(Vec3f value0, float weight, float degrees) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), 0.0f), Mth.lerp(weight, value0.getY(), rad(degrees)), value0.getZ());
        }

        private static Vec3f limb(Vec3f value0, float weight, float[] angles, float bodyPitch, float undoYaw) {
            return mix(value0, weight, rad(angles[0] + bodyPitch), rad(angles[1] - undoYaw), rad(angles[2]));
        }

        private static Vec3f mix(Vec3f value0, float weight, float x, float y, float z) {
            return new Vec3f(Mth.lerp(weight, value0.getX(), x), Mth.lerp(weight, value0.getY(), y),
                    Mth.lerp(weight, value0.getZ(), z));
        }

        private static float rad(float degrees) {
            return degrees * Mth.DEG_TO_RAD;
        }
    }
}
