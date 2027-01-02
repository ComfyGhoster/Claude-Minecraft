package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.StrikeShape;

import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AdjustmentModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

// Pone las animaciones del combate a mano (golpes y guardia) en los jugadores con Player Animator, igual que SpinAnimator
// con las del giro. Solo existe en el cliente
public final class FistAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fists");
    // Como el giro: por encima de Better Combat y de Comfy's Movements (900)
    private static final int LAYER_PRIORITY = 1100;
    // Fundidos cortos: los golpes son rápidos y así no se notan las transiciones
    private static final int STRIKE_FADE_TICKS = 2;
    private static final int GUARD_FADE_TICKS = 3;
    private static final int FADE_OUT_TICKS = 4;
    // Al acabar un golpe, el fundido de salida solo en sus últimos ticks (cuando ya volvió a la guardia). Antes duraba 4 y en los
    // golpes rápidos (un jab dura 6) empezaba justo en el impacto: el brazo nunca llegaba a estirarse del todo ni se veía el paso
    private static final int STRIKE_FADE_OUT_TICKS = 2;

    // Cuándo acaba la animación puesta en cada jugador (en ticks de este contador); la guardia no acaba sola
    private static final Map<AbstractClientPlayer, Long> STRIKE_ENDS = ByIdentity.map();
    // El golpe que tiene puesto cada jugador (para el ajuste del torso del martillazo)
    private static final Map<AbstractClientPlayer, Strike> CURRENT = ByIdentity.map();
    // Golpes que no son un Strike pero sí patadas (la patada martillo en picado), para Comfy's First Person
    private static final Map<AbstractClientPlayer, String> SPECIAL = ByIdentity.map();
    // Cuánto sigue el torso a la mirada en el martillazo (1 = del todo)
    private static final float LOOK_FOLLOW = 0.6f;
    // Golpes rectos (StrikeShape.isAimed): cuánto sube (negativo) o baja el brazo respecto a la animación para apuntar al punto
    // de su estela (radianes). Las animaciones están hechas apuntando a la altura del hombro (la ráfaga, a la de un pecho)
    private static final Map<AbstractClientPlayer, Float> AIM_PITCH = ByIdentity.map();
    private static final double BAKED_AIM = 1.4;
    private static final double BAKED_FLURRY_AIM = 1.3;
    // El mezclador de cada jugador (ver BlendModifier)
    // OJO: la clave es el OBJETO jugador (weakKeys compara por identidad), no equals(): Entity.hashCode() es su número de entidad, y a tu
    // jugador se lo cambian al entrar al mundo, después de crear sus capas. Con un mapa normal nunca se encontraba el suyo: los golpes se
    // cortaban en seco al acabar y no había rebote al acertar (arreglado el 2026-12-28)
    private static final Map<AbstractClientPlayer, BlendModifier> BLENDS = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    // Los jugadores con la guardia puesta (sus piernas andan al moverse: ver GuardStride)
    private static final java.util.Set<AbstractClientPlayer> GUARDING = ByIdentity.set();
    // La pose (de pie, agachado o gateando) con la que se puso la guardia de cada jugador: si cambia, se cambia de guardia (ver LowStance)
    private static final Map<AbstractClientPlayer, LowStance.Mode> GUARD_MODE = ByIdentity.map();
    // Los que están de pie en la guardia de boxeo, o golpeando desde ella: llevan sus propios pasos (BoxerSteps)
    private static final java.util.Set<AbstractClientPlayer> BOXING = ByIdentity.set();
    // Gateando: los brazos que la animación de ahora levanta del suelo (LowStance.bit)
    private static final Map<AbstractClientPlayer, Integer> CRAWL_ARMS = ByIdentity.map();
    // Cubierto, tras parar o desviar un golpe: en qué tick vuelve la guardia
    private static final Map<AbstractClientPlayer, Long> GUARD_BACK = ByIdentity.map();
    private static final int GUARD_CHANGE_TICKS = 4;
    private static long ticks;

    private FistAnimator() {
    }

    // Cada capa lleva un "ajuste" que, durante el martillazo, inclina además el torso según hacia dónde mira el jugador
    public static void registerLayer() {
        // (Por fuera de todo, la pausa de impacto: congela la animación entera al acertar, ver HitStopModifier)
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> {
                    GuardStride stride = new GuardStride(player, () -> GUARDING.contains(player) && !BOXING.contains(player));
                    BlendModifier blend = new BlendModifier(player, stride);
                    BLENDS.put(player, blend);
                    return new ModifierLayer<>(null, blend, new MaceDive.FirstPersonDive(player), new HitStopModifier(player), new StabGuide.Modifier(player), new AdjustmentModifier(part -> adjust(player, part)),
                            new FlyingBody(player, () -> usesLegs(player)), new FlowAnimations.Turn(player),
                            // (pegado a la animación: los pasos al moverse cubriéndose, ver GuardStride)
                            stride, new BoxerSteps(player, () -> BOXING.contains(player)));
                });
    }

    // Mirando abajo, el torso se dobla hacia delante con el golpe; mirando arriba, se echa atrás (pitch negativo =
    // inclinarse adelante, como en las animaciones; en radianes)
    private static Optional<AdjustmentModifier.PartModifier> adjust(AbstractClientPlayer player, String part) {
        // Con las hojas trabadas: lo que va ganando o perdiendo (BladeLockClient)
        Optional<AdjustmentModifier.PartModifier> lock = BladeLockClient.adjust(player, part);
        if (lock.isPresent()) {
            return lock;
        }
        Strike current = CURRENT.get(player);
        if (current == null) {
            return Optional.empty();
        }
        if ("body".equals(part) && current == Strike.AIR_SMASH) {
            float pitch = -(float) Math.toRadians(player.getXRot()) * LOOK_FOLLOW;
            return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(pitch, 0.0f, 0.0f), new Vec3f(0.0f, 0.0f, 0.0f)));
        }
        // Golpes rectos: el brazo que golpea (a mano, los dos) sube o baja hacia el punto apuntado
        if (("rightArm".equals(part) || "leftArm".equals(part)) && StrikeShape.isAimed(current) && !StabGuide.isGuiding(player, current)) {
            Float aim = AIM_PITCH.get(player);
            boolean mainArm = "rightArm".equals(part) == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            if (aim != null && aim != 0.0f && (current.kind == Strike.Kind.FIST || mainArm)) {
                return Optional.of(new AdjustmentModifier.PartModifier(new Vec3f(aim, 0.0f, 0.0f), new Vec3f(0.0f, 0.0f, 0.0f)));
            }
        }
        return Optional.empty();
    }

    // Cuánto tiene que subir el brazo un golpe recto para apuntar al punto de su estela (StrikeShape.aimHeight)
    private static float aimPitchOf(AbstractClientPlayer player, Strike strike) {
        if (!StrikeShape.isAimed(strike)) {
            return 0.0f;
        }
        int hint = player == net.minecraft.client.Minecraft.getInstance().player ? ImpactPredictor.currentAim() : -1;
        double distance = strike.kind == Strike.Kind.SWORD ? 3.2 : 2.2;
        double baked = strike == Strike.FLURRY ? BAKED_FLURRY_AIM : BAKED_AIM;
        double wanted = Math.atan2(StrikeShape.aimHeight(player, strike, hint) - StrikeShape.SHOULDER, distance);
        double animated = Math.atan2(baked - StrikeShape.SHOULDER, distance);
        // (más arriba = pitch más negativo)
        return (float) -(wanted - animated);
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    public static boolean playStrike(AbstractClientPlayer player, Strike strike) {
        return playStrike(player, strike, -1, 0);
    }

    // El golpe de OTRO jugador, con el enemigo al que apunta
    static void playRemoteStrike(AbstractClientPlayer player, Strike strike, int combo, int step, int target) {
        remoteAim = target;
        playStrike(player, strike, combo, step);
        remoteAim = -1;
    }

    private static int remoteAim = -1;

    // Construye ya todas las animaciones de los combos (cada una con su movimiento de cuerpo). Si alguna falla, el error sale en el
    // registro al arrancar y no en mitad de una pelea
    public static void warmUp() {
        try {
            JumpStabAnimations.warmUp();
        } catch (RuntimeException e) {
            com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.error("Could not build the jump stab animations", e);
        }
        for (int combo = 0; combo < Strike.comboCount(); combo++) {
            for (int step = 0; step < Strike.comboLength(combo); step++) {
                Strike strike = Strike.of(combo, step);
                try {
                    if (GroundAnimations.handles(strike)) {
                        for (int variant = 0; variant < 4; variant++) {
                            GroundAnimations.of(strike, (variant & 1) != 0, (variant & 2) != 0);
                        }
                    } else if (strike.kind == Strike.Kind.SWORD) {
                        WeaponAnimations.of(strike, false, combo, step);
                        WeaponAnimations.of(strike, true, combo, step);
                    } else {
                        FistAnimations.strike(strike, combo, step);
                    }
                } catch (RuntimeException e) {
                    com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.error("Could not build the animation of combo {} hit {}", combo, step, e);
                }
            }
        }
    }

    // El golpe "step" del combo "combo" (combo -1: golpe suelto): cada combo mueve el cuerpo a su manera
    // Devuelve si el golpe SE VE (animación y estela puestas): si no, quien lo pide no debe atacar
    public static boolean playStrike(AbstractClientPlayer player, Strike strike, int combo, int step) {
        HitStop.release(player.getId());
        // (las estocadas: a qué enemigo va cada pinchazo)
        boolean straight = StabGuide.begin(player, strike, player == net.minecraft.client.Minecraft.getInstance().player ? ImpactPredictor.currentAim() : remoteAim);
        // Con hambre, el brazo izquierdo no suelta la tripa: los puñetazos de izquierda se dan en espejo, con la derecha (HungerHand)
        Strike swapped = HungerHand.swap(player, strike);
        // Con Punchy Moves (opción punchyAttacks): los puñetazos y tajos normales en el suelo los anima Punchy (se le avisa ahora, al
        // empezar el golpe). Aquí solo la estela; y se quita lo que quedara de una animación de aquí (con ella puesta, Punchy se aparta)
        PunchyCompat.Mode punchy = PunchyCompat.modeFor(player, strike, combo);
        if (punchy == PunchyCompat.Mode.PUNCHY) {
            stop(player, 2);
            PunchyCompat.strikeStarted(player);
            SwingTrails.strike(player, strike);
            return true;
        }
        // Los golpes de espada llevan la animación del brazo principal (espejada para zurdos)
        KeyframeAnimation animation;
        try {
            // (los remates al suelo y los lanzadores de las herramientas llevan su propia animación de cuerpo entero: GroundAnimations)
            animation = strike.isShake() ? ShakeAnimations.of(strike, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT)
                    : GroundAnimations.handles(strike)
                    ? GroundAnimations.of(strike, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT,
                            !player.getMainHandItem().isEmpty())
                    : strike.kind == Strike.Kind.SWORD
                    ? WeaponAnimations.of(strike, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT, combo, step, straight)
                    : FistAnimations.strike(strike, combo, step);
        } catch (RuntimeException e) {
            // (Ya salió en el registro al arrancar: sin animación no hay golpe)
            return false;
        }
        // Agachado o gateando: su propia versión del golpe (ver LowStance)
        LowStance.Mode low = LowStance.forStrike(player, strike);
        if (low == LowStance.Mode.CROUCH && !com.comfyghoster.comfyscombat.Config.STRIKE_FULL_BODY.get()) {
            low = LowStance.Mode.NONE;
        }
        if (low != LowStance.Mode.NONE) {
            try {
                animation = LowStance.strike(player, swapped != null && low == LowStance.Mode.CRAWL ? swapped : strike, animation, low);
            } catch (RuntimeException e) {
                // (si no se puede, se ve el golpe de pie)
                ComfysCombat.LOGGER.error("Could not build the low version of {}", strike, e);
                low = LowStance.Mode.NONE;
            }
        }
        // Con el agua hasta la cintura, haciendo pie: solo los brazos (o las piernas) del golpe. Sin hacer pie, el golpe entero, adaptado a la postura del agua
        // como al volar (FlyingBody)
        if (low == LowStance.Mode.CRAWL) {
            // (gateando ya son solo los brazos)
        } else if (WaterCombat.fighting(player) && Strike.isWaterCombo(combo) && !WaterCombat.afloat(player)) {
            try {
                animation = WaterCombat.forWater(animation, strike);
            } catch (RuntimeException e) {
                // (si no se puede aislar, se ve el golpe normal)
            }
        }
        // Con Punchy Moves, los golpes que Punchy no tiene (en el aire, el espadazo en diagonal...): los brazos de aquí y el resto del cuerpo
        // con Punchy (su salto, su caída...)
        else if (punchy == PunchyCompat.Mode.ARMS) {
            try {
                animation = WaterCombat.armsOnly(animation);
            } catch (RuntimeException e) {
                // (si no se puede aislar, se ve el golpe entero de aquí)
            }
        }
        // Con "strikeFullBody" apagado: solo los brazos del golpe (el cuerpo y las piernas siguen con lo que pongan Minecraft u otros mods).
        // Las patadas y los golpes especiales (saltos, picados) necesitan todo el cuerpo y se quedan como están
        else if (!com.comfyghoster.comfyscombat.Config.STRIKE_FULL_BODY.get() && !WaterCombat.isKick(strike)
                && (strike.power == Strike.Power.NORMAL || strike.power == Strike.Power.FINISHER || strike.power == Strike.Power.SLASH
                        || strike.power == Strike.Power.HEAVY || strike.power == Strike.Power.STAB || strike.power == Strike.Power.FLURRY)) {
            try {
                animation = WaterCombat.armsOnly(animation);
            } catch (RuntimeException e) {
                // (si no se puede aislar, se ve el golpe normal)
            }
        }
        // Con algo en la otra mano (antorcha, comida, un bloque...; el escudo no, que tiene sus golpes): los golpes de espada dejan ese brazo
        // a las capas de debajo (la antorcha alzada alumbrando el camino de Comfy's Animations, o lo que toque)
        if (low != LowStance.Mode.CRAWL && strike.kind == Strike.Kind.SWORD && !strike.isShield() && OffhandFree.holdsSomething(player)) {
            try {
                animation = OffhandFree.withoutOtherArm(animation, player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT);
            } catch (RuntimeException e) {
                // (si no se puede aislar, se ve el golpe entero)
            }
        }
        // Los giros enteros (barrido giratorio, voltereta) entran al instante: un fundido desde la pose normal los giraría a medias
        int fade = strike == Strike.BACKFLIP_KICK || strike == Strike.SPIN_SWEEP || strike == Strike.AIR_SPIN_KICK ? 0
                : STRIKE_FADE_TICKS;
        // (golpes normales: andando, las piernas siguen con el paso; patadas, giros y golpes especiales usan todo el cuerpo)
        boolean boxing = Strike.keepsGuard(combo) && strike.kind == Strike.Kind.FIST && low == LowStance.Mode.NONE;
        boolean legsFollow = !strike.isShake() && !WaterCombat.isKick(strike) && !FlowAnimations.turns(strike) && !boxing && (strike.power == Strike.Power.NORMAL || strike.power == Strike.Power.FINISHER
                || strike.power == Strike.Power.SLASH || strike.power == Strike.Power.HEAVY || strike.power == Strike.Power.STAB
                || strike.power == Strike.Power.FLURRY);
        int length = strike.length;
        if (swapped != null) {
            // (a partir de aquí, el golpe de derecha: apuntado, estela y primera persona)
            strike = swapped;
        }
        boolean crawling = low == LowStance.Mode.CRAWL;
        // (gateando, el golpe cambiado por el hambre ya viene hecho con la derecha: sin espejo)
        if (play(player, animation, fade, legsFollow, swapped != null && !crawling)) {
            if (crawling) {
                CRAWL_ARMS.put(player, LowStance.bit(LowStance.strikesLeft(player, strike)));
            }
            if (boxing) {
                BOXING.add(player);
            }
            STRIKE_ENDS.put(player, ticks + length);
            CURRENT.put(player, strike);
            // (gateando el brazo ya va al frente: el ajuste cuenta desde el hombro de pie)
            AIM_PITCH.put(player, crawling ? 0.0f : aimPitchOf(player, strike));
            // La estela HD del golpe (enseña su alcance) y, los barridos de pierna, las hojas y las marcas del suelo
            if (strike == Strike.DIVE_KICK && combo == Strike.DIAGONAL_STOMP_VARIANT) {
                // La pisada en diagonal: la estela sale por debajo de los pies, no delante
                SwingTrails.diveStomp(player);
            } else if (!AfterSwingCompat.replacesSwordTrail(player, strike)) {
                SwingTrails.strike(player, strike);
            }
            // (AfterSwing, si está: su estela sigue a la espada animada)
            AfterSwingCompat.strike(player, strike);
            if (strike.isLegSweep() && !crawling) {
                LegTrail.start(player, strike);
            }
            return true;
        }
        return false;
    }

    // Golpe acertado: el rebote del cuerpo (fuerza del golpe de HitStopTimes, de 1 a 3 aprox.)
    public static void impact(AbstractClientPlayer player, int strength) {
        BlendModifier blend = BLENDS.get(player);
        if (blend != null && com.comfyghoster.comfyscombat.Config.HIT_BOUNCE.get()) {
            blend.kick(Math.min(1.0f, 0.4f + 0.25f * strength));
        }
    }

    // La pausa de impacto alarga el golpe que tiene puesto (su animación estuvo congelada esos ticks)
    public static void delay(AbstractClientPlayer player, int pauseTicks) {
        STRIKE_ENDS.computeIfPresent(player, (p, end) -> end + pauseTicks);
    }

    // Estocada del salto con espada (JumpStabController): la pose en el aire (se mantiene hasta que se llama a stop o a la de
    // caer) y la estocada al caer (acaba sola, como un golpe)
    public static void playJumpStabAir(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (play(player, JumpStabAnimations.air(left), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.remove(player);
            CURRENT.remove(player);
        }
    }

    public static void playJumpStabLand(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (play(player, JumpStabAnimations.land(left), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.put(player, ticks + JumpStabAnimations.LAND_LENGTH);
            CURRENT.remove(player);
            if (!AfterSwingCompat.replacesSwordTrail(player, Strike.JUMP_STAB)) {
                SwingTrails.strike(player, Strike.JUMP_STAB);
            }
            AfterSwingCompat.strike(player, Strike.JUMP_STAB);
        }
    }

    // Estocada en picado (PlungeController): la pose al caer (se mantiene hasta llegar abajo) y el golpe al llegar (acaba solo)
    public static void playPlungeAir(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        // a mano (sin espada): el martillazo con el pie
        boolean foot = com.comfyghoster.comfyscombat.Fists.kindOf(player.getMainHandItem()) != Strike.Kind.SWORD;
        if (play(player, foot ? FistAnimations.footPlungeAir() : WeaponAnimations.plungeAir(left), STRIKE_FADE_TICKS)) {
            STRIKE_ENDS.remove(player);
            CURRENT.remove(player);
            if (foot) {
                SPECIAL.put(player, "AXE_KICK");
            }
        }
    }

    public static void playPlungeLand(AbstractClientPlayer player) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        boolean foot = com.comfyghoster.comfyscombat.Fists.kindOf(player.getMainHandItem()) != Strike.Kind.SWORD;
        if (play(player, foot ? FistAnimations.footPlungeLand() : WeaponAnimations.plungeLand(left), 1)) {
            STRIKE_ENDS.put(player, ticks + (foot ? FistAnimations.FOOT_PLUNGE_LAND_LENGTH : WeaponAnimations.PLUNGE_LAND_LENGTH));
            CURRENT.remove(player);
            if (foot) {
                SPECIAL.put(player, "AXE_KICK");
            }
            if (foot || !AfterSwingCompat.replacesSwordTrail(player, Strike.PLUNGE)) {
                SwingTrails.strike(player, Strike.PLUNGE);
            }
            if (!foot) {
                AfterSwingCompat.strike(player, 0, 4);
            }
        }
    }

    // Empujón con el escudo (leftArm = el escudo va en el brazo izquierdo). Acaba solo, como un golpe
    public static void playBash(AbstractClientPlayer player, boolean leftArm) {
        LowStance.Mode low = LowStance.of(player);
        if (play(player, low == LowStance.Mode.NONE ? FistAnimations.bash(leftArm) : LowStance.bash(leftArm, low), STRIKE_FADE_TICKS)) {
            if (low == LowStance.Mode.CRAWL) {
                CRAWL_ARMS.put(player, LowStance.bit(leftArm));
            }
            STRIKE_ENDS.put(player, ticks + FistAnimations.BASH_LENGTH);
            CURRENT.remove(player);
            SwingTrails.bash(player, leftArm);
        }
    }

    // La voltereta hacia atrás al disparar con el arco en el aire (ver AirBowController)
    public static void playAirBowFlip(AbstractClientPlayer player) {
        if (play(player, FistAnimations.airBowFlip(), 1)) {
            STRIKE_ENDS.put(player, ticks + FistAnimations.AIR_BOW_FLIP_LENGTH);
            CURRENT.remove(player);
        }
    }

    public static void playGuard(AbstractClientPlayer player) {
        playGuard(player, GUARD_FADE_TICKS);
    }

    // La capa de los golpes, la guardia y los choques de este jugador (TideFirstPerson lee de ella dónde va el asta)
    static IAnimation strikeLayer(AbstractClientPlayer player) {
        return layerOf(player);
    }

    // El último bloqueo o parry con el tridente de cada jugador: {cuándo, 1 si fue parry}
    private static final Map<AbstractClientPlayer, long[]> TIDE_CLASH = ByIdentity.map();

    private static boolean isLeft(AbstractClientPlayer player) {
        return player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
    }

    private static void playGuard(AbstractClientPlayer player, int fadeTicks) {
        // Con espada, el parry: la pose de la espada por delante (ver FistAnimations.swordGuard)
        boolean sword = com.comfyghoster.comfyscombat.Fists.kindOf(player.getMainHandItem()) == Strike.Kind.SWORD;
        LowStance.Mode low = LowStance.of(player);
        KeyframeAnimation guard = low != LowStance.Mode.NONE ? LowStance.guard(player, low)
                : com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem()) ? TideAnimations.cover(isLeft(player))
                : sword ? FistAnimations.swordGuard() : BoxingAnimations.guard();
        if (play(player, guard, fadeTicks, false)) {
            GUARDING.add(player);
            if (!sword && low == LowStance.Mode.NONE) {
                BOXING.add(player);
            }
            GUARD_MODE.put(player, low);
            if (low == LowStance.Mode.CRAWL) {
                CRAWL_ARMS.put(player, LowStance.clashArms(player));
            }
            STRIKE_ENDS.remove(player);
            CURRENT.remove(player);
        }
    }

    // Un choque de hojas (parar, desviar, tambalearse), en la versión de la pose del jugador. Si estaba cubierto, al acabar vuelve la guardia
    static void playClash(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks, int length) {
        LowStance.Mode low = LowStance.of(player);
        boolean guarding = GUARDING.contains(player) || GUARD_BACK.containsKey(player);
        // A puño no hay hoja que mover: los gestos de boxeo
        if (low == LowStance.Mode.NONE && com.comfyghoster.comfyscombat.Fists.kindOf(player.getMainHandItem()) == Strike.Kind.FIST) {
            if (animation == BladeAnimations.block()) {
                animation = BoxingAnimations.block();
                length = BoxingAnimations.BLOCK_LENGTH;
            } else if (animation == BladeAnimations.deflect()) {
                animation = BoxingAnimations.parry();
                length = BoxingAnimations.PARRY_LENGTH;
            }
        }
        // Con el tridente: el golpe lo para el asta, cogida con las dos manos
        if (low == LowStance.Mode.NONE && com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem())) {
            // (un mismo golpe puede avisar dos veces, por la esgrima y por el choque: la segunda no la empieza de nuevo; un parry sí tapa un bloqueo)
            boolean parry = animation == BladeAnimations.deflect();
            if (parry || animation == BladeAnimations.block()) {
                long[] last = TIDE_CLASH.get(player);
                if (last != null && ticks - last[0] < 4 && (last[1] == 1 || !parry)) {
                    return;
                }
                TIDE_CLASH.put(player, new long[] { ticks, parry ? 1 : 0 });
            }
            if (animation == BladeAnimations.block()) {
                animation = TideAnimations.block(isLeft(player));
                length = TideAnimations.BLOCK_LENGTH;
            } else if (animation == BladeAnimations.deflect()) {
                animation = TideAnimations.parry(isLeft(player));
                length = TideAnimations.PARRY_LENGTH;
                TideFx.parry(player);
            }
        }
        if (!play(player, low == LowStance.Mode.NONE ? animation : LowStance.clash(player, animation, low), fadeTicks)) {
            return;
        }
        STRIKE_ENDS.remove(player);
        CURRENT.remove(player);
        if (low == LowStance.Mode.CRAWL) {
            CRAWL_ARMS.put(player, LowStance.clashArms(player));
        }
        if (guarding && length > 0) {
            GUARD_BACK.put(player, ticks + length);
        }
    }

    // ¿Se está cubriendo (a mano, con la espada o con el escudo)? Para los pasos de Comfy's Animations, POR SU NOMBRE (CombatBridge): no
    // renombrar
    public static boolean isGuarding(AbstractClientPlayer player) {
        return GUARDING.contains(player) || GUARD_BACK.containsKey(player) || ShieldPose.isPosed(player);
    }

    static int crawlArmsOf(AbstractClientPlayer player) {
        BlendModifier blend = BLENDS.get(player);
        return isAnimating(player) && (blend == null || !blend.isReleasing()) ? CRAWL_ARMS.getOrDefault(player, 0) : 0;
    }

    // Una animación suelta en la capa de golpes (tropiezo al perder el forcejeo, retroceso del choque...)
    public static boolean playCustom(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks) {
        return play(player, animation, fadeTicks);
    }

    private static boolean play(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks) {
        return play(player, animation, fadeTicks, false);
    }

    private static boolean play(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks, boolean legsFollow) {
        return play(player, animation, fadeTicks, legsFollow, false);
    }

    // "mirror" = en espejo (la izquierda por la derecha)
    private static boolean play(AbstractClientPlayer player, KeyframeAnimation animation, int fadeTicks, boolean legsFollow, boolean mirror) {
        GUARDING.remove(player);
        BOXING.remove(player);
        GUARD_BACK.remove(player);
        CRAWL_ARMS.remove(player);
        SPECIAL.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null || animation == null) {
            return false;
        }
        BlendModifier blend = BLENDS.get(player);
        if (blend != null) {
            // (si se estaba soltando otra animación, la nueva entra desde esa pose: el fundido parte de lo que se ve)
            blend.begin(legsFollow);
        }
        IAnimation played = new KeyframeAnimationPlayer(animation);
        if (mirror) {
            played = new ModifierLayer<>(played, new dev.kosmx.playerAnim.api.layered.modifier.MirrorModifier(true));
        }
        if (fadeTicks <= 0) {
            layer.setAnimation(played);
        } else {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.OUTQUAD), played);
        }
        return true;
    }

    // Al salir del mundo (ClientReset): el mezclador de cada jugador lo guarda a él y, con él, el mundo entero
    static void forgetPlayers() {
        BLENDS.clear();
    }

    // Cada tick: los golpes se funden con la pose normal al terminar (si no llega otro antes)
    public static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Long> entry : new ArrayList<>(STRIKE_ENDS.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            if (player.isRemoved()) {
                STRIKE_ENDS.remove(player);
            } else if (ticks >= entry.getValue() - 1) {
                stop(player, STRIKE_FADE_OUT_TICKS);
            }
        }
        // Tras parar un golpe cubierto, vuelve la guardia
        for (Map.Entry<AbstractClientPlayer, Long> entry : new ArrayList<>(GUARD_BACK.entrySet())) {
            if (entry.getKey().isRemoved()) {
                GUARD_BACK.remove(entry.getKey());
            } else if (ticks >= entry.getValue()) {
                playGuard(entry.getKey());
            }
        }
        // Cubierto y se agacha, se levanta o se pone a gatear: la guardia que toca
        for (AbstractClientPlayer player : new ArrayList<>(GUARDING)) {
            if (!player.isRemoved() && LowStance.of(player) != GUARD_MODE.get(player)) {
                playGuard(player, GUARD_CHANGE_TICKS);
            }
        }
        // Los que ya terminaron de soltarse: se vacía su capa
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        for (Map.Entry<AbstractClientPlayer, BlendModifier> entry : new ArrayList<>(BLENDS.entrySet())) {
            // Los que ya no están: fuera (el mezclador guarda a su jugador, así que nunca se borrarían solos de la memoria)
            if (entry.getKey().isRemoved() || entry.getKey().clientLevel != level) {
                BLENDS.remove(entry.getKey());
                continue;
            }
            if (entry.getValue().isReleased()) {
                ModifierLayer<IAnimation> layer = layerOf(entry.getKey());
                if (layer != null && layer.getAnimation() != null) {
                    layer.setAnimation(null);
                }
                entry.getValue().reset();
            }
        }
    }

    // ¿Tiene ahora una animación del combate a mano (contando el fundido de salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    // El golpe que está haciendo ahora (su nombre, p. ej. "JAB", "FRONT_KICK"; null si ninguno). Para Comfy's First Person, por reflexión
    public static String currentStrike(AbstractClientPlayer player) {
        // (el tajazo a la carrera tampoco es un Strike: lo lleva SpinAnimator)
        if (SpinAnimator.runSlashElapsed(player) >= 0) {
            return "RUN_SLASH";
        }
        Strike current = CURRENT.get(player);
        // (cubierto con el tridente, o encima de la ola: en primera persona se ven las dos manos y el asta tal cual)
        if (current == null && com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem()) && (isGuarding(player) || SpinAnimator.isTideRiding(player))) {
            return isGuarding(player) ? "TIDE_GUARD" : "TIDE_RIDE";
        }
        if (current != null) {
            return current.name();
        }
        // (la patada martillo no es un Strike: se apunta aparte)
        return isAnimating(player) ? SPECIAL.get(player) : null;
    }

    // El golpe que puede llevar una vuelta entera (FlowAnimations.Turn). No gateando, ni con el cuerpo libre para otros mods
    static Strike turningStrike(AbstractClientPlayer player) {
        Strike strike = CURRENT.get(player);
        return strike == null || CRAWL_ARMS.containsKey(player)
                || !com.comfyghoster.comfyscombat.Config.STRIKE_FULL_BODY.get() && !WaterCombat.isKick(strike) ? null : strike;
    }

    // Por qué tick va su animación (se para en la pausa de impacto)
    static int strikeTick(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.getAnimation() instanceof KeyframeAnimationPlayer played ? played.getCurrentTick() : 0;
    }

    // Por dónde va el golpe de ahora: {ticks desde que empezó (con la fracción del fotograma), tick del impacto, duración}; null si no hay.
    // Lo pregunta Comfy's First Person por reflexión para sus golpes de herramienta propios (pico, pala, azada, hacha)

    // El golpe que está haciendo ahora (null si ninguno). Lo usa TwoHandGrip: en los golpes a dos manos, la otra mano al mango
    static Strike strikeOf(AbstractClientPlayer player) {
        return isAnimating(player) ? CURRENT.get(player) : null;
    }

    // ¿El ataque que hace AHORA golpea con la pierna? (patadas, barridos, pisotones; también la patada giratoria cargada y los
    // golpes a bloques con los pies del elfo). Lo pregunta Comfy's First Person por reflexión para enseñar las piernas SOLO en las
    // patadas: los puñetazos y los tajos de espada también mueven las piernas (paso, giro de cadera), pero no golpean con ellas
    public static boolean usesLegs(AbstractClientPlayer player) {
        // (gateando, las patadas salen con el brazo)
        if (CRAWL_ARMS.containsKey(player)) {
            return false;
        }
        if (isAnimating(player)) {
            String strike = currentStrike(player);
            if (strike != null && LEG_STRIKES.contains(strike)) {
                return true;
            }
        }
        return SpinAnimator.isKicking(player) || MiningSwing.isKicking(player);
    }

    private static final java.util.Set<String> LEG_STRIKES = java.util.Set.of("RISING_KICK", "DROPKICK", "FRONT_KICK", "ROUNDHOUSE",
            "LOW_SWEEP", "SPIN_SWEEP", "BACKFLIP_KICK", "AIR_STOMP", "AIR_SPIN_KICK", "SLIDE_KICK", "DIVE_KICK", "AXE_KICK",
            // (las patadas y pisotones de los remates al suelo: en primera persona se ve la pierna)
            "GROUND_STOMP", "GROUND_TOE_KICK", "GROUND_PUNT", "JUMP_STOMP",
            "FLOW_CRESCENT", "FLOW_SIDE_KICK", "FLOW_HEEL", "FLOW_BUTTERFLY");

    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // ¿Tiene ahora un golpe en marcha (sin contar cuando ya se suelta)? Lo pregunta Comfy's Animations POR SU NOMBRE (CombatBridge) para que
    // sus muelles sigan de cerca los golpes rápidos: no renombrar
    public static boolean isMidStrike(AbstractClientPlayer player) {
        return CURRENT.containsKey(player) && STRIKE_ENDS.containsKey(player);
    }

    // ¿Está dando un golpe? (cubrirse no cuenta)
    // (también para Comfy's Atlas, por su nombre: no cambiar. El libro se cierra mientras pega)
    public static boolean isStriking(AbstractClientPlayer player) {
        return !GUARDING.contains(player) && isAnimating(player);
    }

    // Quitarla de golpe, sin fundido (al esquivar: que no tape ni un tick la animación de Comfy's Movements)
    public static void stopNow(AbstractClientPlayer player) {
        BOXING.remove(player);
        GUARD_BACK.remove(player);
        CRAWL_ARMS.remove(player);
        GUARDING.remove(player);
        STRIKE_ENDS.remove(player);
        CURRENT.remove(player);
        BlendModifier blend = BLENDS.get(player);
        if (blend != null) {
            blend.reset();
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null) {
            layer.setAnimation(null);
        }
    }

    public static void stop(AbstractClientPlayer player) {
        stop(player, FADE_OUT_TICKS);
    }

    private static void stop(AbstractClientPlayer player, int fadeTicks) {
        BOXING.remove(player);
        GUARD_BACK.remove(player);
        CRAWL_ARMS.remove(player);
        GUARDING.remove(player);
        STRIKE_ENDS.remove(player);
        CURRENT.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        // Con el mezclador: no se corta, se suelta con su muelle (mantiene la última pose mientras baja el peso)
        BlendModifier blend = BLENDS.get(player);
        if (blend != null && layer != null && layer.getAnimation() != null) {
            blend.release();
            return;
        }
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(fadeTicks, Ease.INOUTSINE), null);
        }
    }
}
