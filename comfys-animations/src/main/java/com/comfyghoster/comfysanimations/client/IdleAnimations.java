package com.comfyghoster.comfysanimations.client;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// ANIMACIONES DE ESPERA: si el jugador se queda quieto unos segundos (en el suelo, sin usar nada, sin agacharse...), hace gestos variados al
// azar: se estira, mira alrededor, se rasca la cabeza, cambia el peso de pierna, se cruje el cuello o se mira la mano. Cada gesto mueve SOLO
// sus partes: el resto sigue con la pose que tuviera (ver GestureLayer). En cuanto se mueve o hace algo, el gesto se deshace enseguida.
//  - Los que usan las manos, solo con ellas libres: con una espada, un arco o una antorcha salen los de cabeza y piernas
// Capa de prioridad 654: por encima de los pasos y las posturas de pie (650-652), que fijan los brazos y tapaban los gestos (el personaje se quedaba
// tieso y solo se veía moverse la cabeza), y por debajo de la cojera, el bolsillo, la antorcha, las acciones y los golpes (655+)
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class IdleAnimations {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "idle");
    private static final int LAYER_PRIORITY = 654;
    private static final RandomSource RANDOM = RandomSource.create();

    private IdleAnimations() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, GestureLayer::new);
    }


    // Lo que lleva cada jugador: ticks quieto, pausa entre gestos y el último gesto (para no repetirlo)
    private static final java.util.WeakHashMap<AbstractClientPlayer, int[]> STATE = new java.util.WeakHashMap<>();

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        boolean enabled = Config.IDLE_ANIMATIONS.get();
        int delay = Config.IDLE_DELAY.get() * 20;
        for (AbstractClientPlayer player : mc.level.players()) {
            if (!(PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof GestureLayer layer)) {
                continue;
            }
            // (lejos no empieza gestos, y el que tenga a medias se acaba: si no, se quedaría congelado)
            if (player.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 48.0 * 48.0) {
                layer.cancel();
                layer.advance();
                continue;
            }
            // [0] = ticks quieto, [1] = pausa que queda antes del siguiente gesto, [2] = último gesto
            int[] s = STATE.computeIfAbsent(player, p -> new int[] { 0, 0, -1 });
            boolean still = enabled && canIdle(mc, player) && !Reactions.isReacting(player) && !Breathing.isPanting(player);
            if (still) {
                s[0]++;
            } else {
                s[0] = 0;
                layer.cancel();
            }
            if (s[1] > 0) {
                s[1]--;
            }
            // (no empieza un gesto mientras la cabeza está mirando a alguien: espera a que aparte la vista)
            if (still && !layer.playing() && s[0] >= delay && s[1] <= 0 && !HeadLook.isLooking(player)) {
                // Elige un gesto distinto del anterior y, al azar, con un lado u otro (de los que se pueden hacer con lo que lleva en las manos)
                boolean mirror = RANDOM.nextBoolean();
                int pick = RANDOM.nextInt(ANIMS.length);
                for (int i = 0; i < ANIMS.length && (pick == s[2] || !handsFree(player, ANIMS[pick].hands(), mirror)); i++) {
                    pick = (pick + 1) % ANIMS.length;
                }
                s[2] = pick;
                layer.play(ANIMS[pick], mirror);
                // Tras el gesto, unos segundos de respiración tranquila antes del siguiente
                s[1] = (int) (ANIMS[pick].seconds() * 20.0f) + 50 + RANDOM.nextInt(100);
            }
            layer.advance();
        }
    }

    // Empieza un gesto concreto (para las pruebas)
    static void play(AbstractClientPlayer player, int index, boolean mirror) {
        if (PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof GestureLayer layer) {
            layer.play(ANIMS[index], mirror);
        }
    }

    // ¿Tiene libres las manos que usa el gesto? (0 = ninguna, 1 = una, la derecha o la izquierda si va en espejo, 2 = las dos). Con un objeto que ya
    // tiene su postura en la otra mano (una espada se coge con las dos), tampoco
    private static boolean handsFree(AbstractClientPlayer player, int hands, boolean mirror) {
        if (hands == 0) {
            return true;
        }
        if (HeroicStance.ownPose(player.getMainHandItem()) || HeroicStance.ownPose(player.getOffhandItem())) {
            return false;
        }
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        boolean rightFree = (right ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        boolean leftFree = (right ? player.getOffhandItem() : player.getMainHandItem()).isEmpty();
        return hands == 2 ? rightFree && leftFree : mirror ? leftFree : rightFree;
    }

    // ¿Está haciendo ahora un gesto de espera? (HeadLook deja la cabeza quieta mientras tanto)
    public static boolean isPlaying(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof GestureLayer l && l.isActive();
    }

    // ¿Está tranquilo y quieto? (cualquier movimiento o acción corta la espera)
    private static boolean canIdle(Minecraft mc, AbstractClientPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !player.onGround() || player.isCrouching() || player.isSleeping()
                || player.isPassenger() || player.isSwimming() || player.isInWater() || player.isFallFlying() || player.isUsingItem()
                || player.swinging || player.hurtTime > 0 || player.onClimbable() || player.isSprinting()) {
            return false;
        }
        // Se ha movido (también vale el empujón de otro) o ha girado bruscamente
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        double dy = player.getY() - player.yo;
        if (dx * dx + dz * dz > 0.0004 || Math.abs(dy) > 0.02 || Math.abs(Mth.wrapDegrees(player.getYRot() - player.yRotO)) > 12.0f) {
            return false;
        }
        // El jugador local: también cuenta si está pulsando teclas de moverse, atacar o usar
        if (player == mc.player) {
            var o = mc.options;
            if (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown()
                    || o.keyAttack.isDown() || o.keyUse.isDown() || (mc.gameMode != null && mc.gameMode.isDestroying())) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------------------------------------------
    // LOS GESTOS, en segundos (radianes: cabeza X+ = abajo, Y+ = a su derecha, Z+ = ladeada a su derecha). Una cabeza de verdad gira despacio: ninguno
    // pasa de unos 100 grados por segundo ni vibra
    // ------------------------------------------------------------------------------------------------------------------------------
    static final GestureLayer.Gesture[] ANIMS = {
            // 1) ESTIRARSE: los puños suben por delante del pecho, se estiran por encima de la cabeza, mira arriba y suelta
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 4.2f;
                }

                public int hands() {
                    return 2;
                }

                public void move(float t, GestureLayer.Move m) {
                    float hands = Pose.window(t, 0.0f, 0.8f, 3.1f, 4.2f);
                    float up = Pose.window(t, 0.5f, 1.5f, 2.9f, 3.9f);
                    m.rightHand = m.leftHand = hands;
                    m.rightFist.set(Mth.lerp(up, -4.4f, -7.0f), Mth.lerp(up, 0.5f, -7.2f), Mth.lerp(up, -5.5f, -0.2f));
                    m.leftFist.set(-m.rightFist.x, m.rightFist.y, m.rightFist.z);
                    m.rightElbow.set(-1.0f, Mth.lerp(up, 0.8f, 0.0f), Mth.lerp(up, 0.2f, -0.4f));
                    m.leftElbow.set(1.0f, m.rightElbow.y, m.rightElbow.z);
                    m.head[0] = -0.32f * up;
                    m.torso[0] = -0.06f * up;
                }
            },
            // 2) MIRAR ALREDEDOR: a un lado, se queda, y luego al otro; el pecho acompaña un poco
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 5.8f;
                }

                public void move(float t, GestureLayer.Move m) {
                    float look = 0.7f * Pose.smooth(t / 1.2f) - 1.3f * Pose.smooth((t - 1.9f) / 1.7f) + 0.6f * Pose.smooth((t - 4.4f) / 1.4f);
                    m.head[0] = 0.05f * Pose.window(t, 0.0f, 1.2f, 4.4f, 5.8f);
                    m.head[1] = look;
                    m.torso[1] = 0.2f * look;
                }
            },
            // 3) RASCARSE LA CABEZA: la mano al lado de la cabeza, y es la MANO la que rasca; la cabeza solo se ladea hacia ella
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 3.8f;
                }

                public int hands() {
                    return 1;
                }

                public void move(float t, GestureLayer.Move m) {
                    float k = Pose.window(t, 0.0f, 0.9f, 2.8f, 3.8f);
                    float scratch = Mth.sin(t * 15.0f) * Pose.window(t, 0.9f, 1.2f, 2.4f, 2.7f);
                    m.onHead = true;
                    m.rightHand = k;
                    m.rightFist.set(-5.9f, -5.2f + 0.7f * scratch, 0.6f - 0.4f * scratch);
                    m.rightElbow.set(-1.0f, 0.35f, -0.35f);
                    m.head[0] = 0.1f * k;
                    m.head[2] = 0.14f * k;
                }
            },
            // 4) CAMBIAR EL PESO DE PIERNA: la cadera a un lado, con la otra rodilla suelta, y luego al otro
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 5.6f;
                }

                public void move(float t, GestureLayer.Move m) {
                    m.weight = Pose.smooth(t / 1.1f) - 2.0f * Pose.smooth((t - 2.0f) / 1.5f) + Pose.smooth((t - 4.5f) / 1.1f);
                    m.head[2] = 0.05f * m.weight;
                }
            },
            // 5) CRUJIR EL CUELLO: la cabeza a un lado, un tironcito, y al otro
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 4.6f;
                }

                public void move(float t, GestureLayer.Move m) {
                    float tilt = 0.36f * Pose.smooth(t / 0.9f) - 0.72f * Pose.smooth((t - 1.6f) / 1.3f) + 0.36f * Pose.smooth((t - 3.6f) / 1.0f);
                    float snap = 0.07f * (Pose.window(t, 1.05f, 1.2f, 1.25f, 1.6f) - Pose.window(t, 3.05f, 3.2f, 3.25f, 3.6f));
                    m.head[0] = 0.08f * Pose.window(t, 0.0f, 0.9f, 3.6f, 4.6f);
                    m.head[2] = tilt + snap;
                }
            },
            // 6) MIRARSE LA MANO: la levanta delante, la gira despacio y la cabeza baja a mirarla
            new GestureLayer.Gesture() {
                public float seconds() {
                    return 4.4f;
                }

                public int hands() {
                    return 1;
                }

                public void move(float t, GestureLayer.Move m) {
                    float k = Pose.window(t, 0.0f, 1.0f, 3.4f, 4.4f);
                    float turn = Mth.sin((t - 1.0f) * 2.6f) * Pose.window(t, 1.0f, 1.4f, 2.9f, 3.4f);
                    m.rightHand = k;
                    m.rightFist.set(-2.8f, 2.6f, -6.6f);
                    m.rightElbow.set(-0.6f - 0.5f * turn, 1.0f, 0.2f);
                    m.head[0] = 0.5f * k;
                    m.head[1] = 0.26f * k;
                    m.head[2] = 0.05f * turn;
                }
            } };
}
