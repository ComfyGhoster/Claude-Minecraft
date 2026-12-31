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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// ANIMACIONES DE ESPERA: si el jugador se queda quieto unos segundos (en el suelo, sin usar nada, sin agacharse...), hace gestos
// variados al azar: se estira, mira alrededor, se rasca la cabeza, cambia el peso de pierna, se cruje el cuello o se mira la mano.
// Todo el cuerpo participa (codos y rodillas se doblan). En cuanto se mueve o hace algo, el gesto se corta con un fundido rápido.
// Capa de prioridad 80: por encima de HeadLook (50) y por debajo de Combat/Movements (600+), que mandan si hacen algo
@EventBusSubscriber(modid = ComfysAnimations.MODID, value = Dist.CLIENT)
public final class IdleAnimations {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "idle");
    private static final int LAYER_PRIORITY = 80;
    private static final RandomSource RANDOM = RandomSource.create();

    private IdleAnimations() {
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, PoseLayer::new);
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
            if (!(PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof PoseLayer layer)) {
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
                // Elige un gesto distinto del anterior y, al azar, con un lado u otro
                int pick = RANDOM.nextInt(ANIMS.length);
                if (pick == s[2]) {
                    pick = (pick + 1 + RANDOM.nextInt(ANIMS.length - 1)) % ANIMS.length;
                }
                s[2] = pick;
                layer.play(ANIMS[pick], RANDOM.nextBoolean());
                // Tras el gesto, unos segundos de respiración tranquila antes del siguiente
                s[1] = ANIMS[pick].duration() + 40 + RANDOM.nextInt(100);
            }
            layer.advance();
        }
    }

    // ¿Está haciendo ahora un gesto de espera? (HeadLook deja la cabeza quieta mientras tanto)
    public static boolean isPlaying(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID) instanceof PoseLayer l && l.isActive();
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
    // LOS GESTOS. Cada uno parte de la postura relajada (Pose.relaxed) y la modifica. Ángulos en radianes:
    //  - brazo X negativo = se levanta hacia delante (-3 = por encima de la cabeza); Z positivo en el derecho = se abre hacia fuera
    //  - cabeza/cuerpo X positivo = hacia abajo/adelante; Y = gira; Z = se ladea
    // ------------------------------------------------------------------------------------------------------------------------------
    private static final PoseLayer.Anim[] ANIMS = {
            // 1) ESTIRARSE: sube los brazos por encima de la cabeza (codos que se estiran), se echa atrás, se pone de puntillas y suelta
            new PoseLayer.Anim() {
                public int duration() {
                    return 85;
                }

                public int fadeIn() {
                    return 14;
                }

                public int fadeOut() {
                    return 18;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    float up = Pose.window(t, 4, 30, 58, 78);
                    // Al principio los codos doblados (como quien coge impulso), luego estirados del todo
                    float straight = Pose.smooth((t - 18) / 14.0f);
                    float tremble = Mth.sin(t * 1.3f) * 0.025f * Pose.window(t, 28, 34, 52, 58);
                    Pose.set(p.rightArm, -2.85f * up + tremble, -0.1f * up, 0.07f + 0.25f * up);
                    Pose.set(p.leftArm, -2.85f * up - tremble, 0.1f * up, -0.07f - 0.25f * up);
                    p.rightElbow = Mth.lerp(up, 0.18f, Mth.lerp(straight, 1.6f, 0.05f));
                    p.leftElbow = p.rightElbow;
                    Pose.add(p.body, up, -0.16f, 0, 0);
                    Pose.add(p.head, up, -0.42f, 0, 0.05f);
                    // De puntillas: el cuerpo sube un poco y las rodillas se estiran
                    p.bodyY += 0.04f * up * straight;
                    p.rightKnee = Mth.lerp(up, 0.06f, 0.0f);
                    p.leftKnee = p.rightKnee;
                    // Al soltar, un pequeño "ahh": hombros caen y se encoge un poco
                    float relax = Pose.window(t, 60, 68, 72, 84);
                    Pose.add(p.body, relax, 0.08f, 0, 0);
                    p.rightKnee += 0.2f * relax;
                    p.leftKnee += 0.2f * relax;
                    p.bodyY -= 0.03f * relax;
                }
            },
            // 2) MIRAR ALREDEDOR: gira la cabeza a un lado, luego al otro (el torso acompaña un poco y el peso se mueve)
            new PoseLayer.Anim() {
                public int duration() {
                    return 110;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    float a = Pose.window(t, 5, 22, 40, 55);
                    float b = Pose.window(t, 45, 62, 85, 102);
                    float look = 0.95f * a - 0.85f * b;
                    Pose.add(p.head, 1, 0.05f * (a + b) - 0.08f * a, look, 0.06f * look);
                    Pose.add(p.body, 1, 0, 0.28f * look, -0.03f * look);
                    // Los brazos se quedan sueltos pero el del lado al que gira se va atrás un poco
                    p.rightArm[0] += 0.18f * look;
                    p.leftArm[0] -= 0.18f * look;
                    // El peso pasa a la pierna del lado hacia el que mira; la otra rodilla se afloja
                    p.rightKnee += 0.28f * Math.max(0, -look);
                    p.leftKnee += 0.28f * Math.max(0, look);
                    p.rightLeg[0] -= 0.08f * Math.max(0, -look);
                    p.leftLeg[0] -= 0.08f * Math.max(0, look);
                    p.bodyY -= 0.02f * Math.abs(look);
                }
            },
            // 3) RASCARSE LA CABEZA: una mano a la cabeza (codo muy doblado) rascando; la otra en la cadera; cabeza ladeada
            new PoseLayer.Anim() {
                public int duration() {
                    return 80;
                }

                public int fadeIn() {
                    return 12;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    float k = Pose.window(t, 0, 14, 62, 78);
                    float scratch = Mth.sin(t * 1.6f) * Pose.window(t, 14, 18, 58, 62);
                    Pose.set(p.rightArm, Mth.lerp(k, p.rightArm[0], -2.55f + 0.1f * scratch), Mth.lerp(k, 0, -0.35f),
                            Mth.lerp(k, p.rightArm[2], -0.15f + 0.06f * scratch));
                    p.rightElbow = Mth.lerp(k, p.rightElbow, 2.0f + 0.15f * scratch);
                    // Mano en la cadera: brazo abierto hacia fuera y algo atrás, codo doblado
                    Pose.set(p.leftArm, Mth.lerp(k, p.leftArm[0], 0.25f), Mth.lerp(k, 0, 0.2f), Mth.lerp(k, p.leftArm[2], -0.55f));
                    p.leftElbow = Mth.lerp(k, p.leftElbow, 1.45f);
                    Pose.add(p.head, k, 0.12f + 0.03f * scratch, -0.12f, 0.22f);
                    Pose.add(p.body, k, 0.03f, -0.08f, 0.05f);
                    // Peso en una pierna, la otra rodilla suelta
                    p.leftKnee += 0.3f * k;
                    p.leftLeg[0] -= 0.1f * k;
                    p.leftLeg[2] -= 0.04f * k;
                    p.bodyY -= 0.015f * k;
                }
            },
            // 4) CAMBIAR EL PESO DE PIERNA: la cadera va a un lado (rodilla contraria suelta), luego al otro
            new PoseLayer.Anim() {
                public int duration() {
                    return 100;
                }

                public int fadeIn() {
                    return 14;
                }

                public int fadeOut() {
                    return 16;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    // shift va de -1 (peso a la izquierda) a +1 (peso a la derecha), pasando suave por el centro
                    float shift = Pose.window(t, 4, 24, 44, 56) - Pose.window(t, 50, 64, 82, 98);
                    float r = Math.max(0, shift);
                    float lft = Math.max(0, -shift);
                    Pose.add(p.body, 1, 0.02f * Math.abs(shift), 0.05f * shift, -0.07f * shift);
                    Pose.add(p.head, 1, 0, -0.06f * shift, 0.08f * shift);
                    // La pierna libre: rodilla doblada, un poco adelantada y hacia dentro
                    p.leftKnee += 0.45f * r;
                    p.leftLeg[0] -= 0.14f * r;
                    p.leftLeg[2] += 0.05f * r;
                    p.rightKnee += 0.45f * lft;
                    p.rightLeg[0] -= 0.14f * lft;
                    p.rightLeg[2] -= 0.05f * lft;
                    p.bodyY -= 0.025f * Math.abs(shift);
                    // Los brazos cuelgan y se balancean un poco con el cambio
                    p.rightArm[2] += 0.06f * shift;
                    p.leftArm[2] += 0.06f * shift;
                    p.rightElbow += 0.1f * r;
                    p.leftElbow += 0.1f * lft;
                }
            },
            // 5) CRUJIR EL CUELLO: una mano a la nuca, cabeza a un lado (golpecito), luego al otro; los hombros se mueven
            new PoseLayer.Anim() {
                public int duration() {
                    return 75;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    float hand = Pose.window(t, 0, 12, 58, 72);
                    float left = Pose.window(t, 12, 22, 30, 36);
                    float right = Pose.window(t, 34, 44, 52, 60);
                    // El "crack": un tironcito al final de cada lado
                    float snap = 0.08f * (Pose.window(t, 21, 22, 23, 26) + Pose.window(t, 43, 44, 45, 48));
                    float tilt = 0.5f * left - 0.5f * right;
                    Pose.add(p.head, 1, 0.1f * hand, 0.1f * tilt, tilt + Math.signum(tilt) * snap);
                    // Mano derecha en la nuca (codo muy doblado, brazo arriba y abierto)
                    Pose.set(p.rightArm, Mth.lerp(hand, p.rightArm[0], -2.3f), Mth.lerp(hand, 0, 0.3f), Mth.lerp(hand, p.rightArm[2], 0.55f));
                    p.rightElbow = Mth.lerp(hand, p.rightElbow, 2.1f);
                    // Hombros contrarios al cuello y el otro brazo suelto que se balancea
                    Pose.add(p.body, 1, 0.02f * hand, 0.04f * tilt, -0.08f * tilt);
                    p.leftArm[2] -= 0.08f * Math.abs(tilt);
                    p.leftElbow += 0.12f * hand;
                    p.rightKnee += 0.12f * hand;
                    p.leftKnee += 0.06f * hand;
                    p.bodyY -= 0.01f * hand;
                }
            },
            // 6) MIRARSE LA MANO (o lo que lleva): levanta el antebrazo delante, la gira, la mira inclinando la cabeza y el torso
            new PoseLayer.Anim() {
                public int duration() {
                    return 90;
                }

                public int fadeIn() {
                    return 12;
                }

                public void pose(float t, Pose p, PoseLayer l) {
                    float k = Pose.window(t, 0, 16, 70, 88);
                    float turn = Mth.sin(t * 0.18f) * Pose.window(t, 18, 28, 60, 70);
                    Pose.set(p.rightArm, Mth.lerp(k, p.rightArm[0], -1.15f), Mth.lerp(k, 0, -0.45f + 0.35f * turn),
                            Mth.lerp(k, p.rightArm[2], 0.05f));
                    p.rightElbow = Mth.lerp(k, p.rightElbow, 1.35f + 0.15f * turn);
                    Pose.add(p.head, k, 0.5f, -0.3f, 0.1f + 0.06f * turn);
                    Pose.add(p.body, k, 0.08f, -0.1f, 0.02f);
                    // El otro brazo cuelga algo más atrás y las rodillas se relajan
                    p.leftArm[0] += 0.12f * k;
                    p.leftElbow += 0.15f * k;
                    p.rightKnee += 0.15f * k;
                    p.leftKnee += 0.22f * k;
                    p.leftLeg[0] -= 0.06f * k;
                    p.bodyY -= 0.015f * k;
                }
            } };
}
