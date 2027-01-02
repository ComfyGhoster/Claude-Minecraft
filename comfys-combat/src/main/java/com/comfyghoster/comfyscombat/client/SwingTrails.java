package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.StrikeShape;
import com.comfyghoster.comfyscore.api.client.WorldLight;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

// Las estelas HD de TODOS los golpes (tajos, estocadas, puñetazos, patadas, el giro y el empujón del escudo). Además de verse
// bien, enseñan hasta dónde llega cada golpe: su borde de fuera acaba justo donde tiene que estar el borde de un enemigo para
// recibirlo.
//
// Cómo se dibujan, para que no parezcan figuras geométricas:
// - con texturas 2D de "viento" (hebras finas de distinta longitud, ver herramientas/GenerarTexturasEstelas.java)
// - la estela es el rastro que deja el arma con el tiempo: la punta va con el golpe y la cola es por dónde pasó hace un momento.
//   Al acabar el golpe la estela entera se queda en el aire un momento y se disipa
// - cada trozo se va moviendo con el aire desde que el arma pasó por él: se abre hacia fuera, sube un poco, ondula y se estrecha
//   hacia el borde. El radio tampoco es perfecto: tiembla un poco a lo largo del arco
// - cada golpe son varias capas: la estela principal, un "eco" más tenue algo desplazado (le da volumen), unos hilos de aire
//   sueltos que se quedan atrás y una hebra por el borde de fuera, siempre de cara a la cámara, que marca el alcance desde
//   cualquier ángulo
// Las estocadas y los golpes rectos son una racha de aire recta (de cara a la cámara) con una onda en la punta.
// Todo usa el reloj propio de cada personaje (HitStop): con la pausa de impacto, sus estelas se quedan quietas un instante
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class SwingTrails {
    // Del centro del cuerpo al borde del enemigo que aún se alcanza: medio cuerpo propio (0,3) y parte del margen que perdona
    // el servidor. La estela acaba ahí (un poco antes del límite de verdad: si la toca, le das)
    static final double EDGE = 0.5;

    private static final ResourceLocation[] STREAKS = { FxRenderTypes.texture("estela_0"), FxRenderTypes.texture("estela_1"),
            FxRenderTypes.texture("estela_2") };
    private static final ResourceLocation WISP = FxRenderTypes.texture("hilo");
    private static final ResourceLocation RING = FxRenderTypes.texture("onda");
    private static final ResourceLocation[] ALL_TEXTURES = { STREAKS[0], STREAKS[1], STREAKS[2], WISP };

    // Colores: espada blanco frío, puños blanco cálido, piernas (estilo ágil) verde muy claro, "hojas y viento"
    static final int[] SWORD = { 240, 247, 255 };
    static final int[] FIST = { 255, 246, 234 };
    static final int[] LEG = { 232, 255, 222 };
    // El tridente (Marea): azul de agua
    static final int[] WATER = { 128, 208, 255 };
    // El color de los barridos del golpe que se está pintando (espada o agua)
    private static int[] blade = SWORD;

    // Trozos de cada estela (más = más suave) y ticks que dura la onda de la punta
    private static final int SAMPLES = 28;
    private static final double RING_TICKS = 6.0;
    // Al acabar el recorrido la estela no se recoge de golpe: se queda en el aire y su cola avanza despacio (a esta fracción de
    // la velocidad del golpe) mientras se disipa
    private static final double RETRACT = 0.35;
    // Ticks que tarda la punta en pasar de tenue a toda su opacidad (así la punta no es un corte seco)
    private static final double HEAD_SOFT_TICKS = 0.6;
    // Tus propias estelas en primera persona se ven algo más tenues (están justo delante de los ojos)
    private static final float FIRST_PERSON_ALPHA = 0.8f;

    // ARC = banda plana (lo que barre el arma); RIM = una hebra fina por el borde de fuera del arco, siempre de cara a la cámara
    // (así el alcance se lee desde cualquier ángulo, también desde detrás); LINE = racha recta de cara a la cámara
    private enum Shape { ARC, RIM, LINE }

    private enum Ease { LINEAR, IN, OUT, IN_OUT }

    // Una capa de estela. Ángulos en grados:
    // - arco horizontal: hacia la izquierda de donde miraba al golpear (negativo = a la derecha); "tilt" inclina el plano
    //   (positivo = sube el lado izquierdo)
    // - arco vertical: elevación (0 = al frente, 90 = arriba, negativo = hacia abajo)
    // Tiempos en ticks, desde "start" (en el reloj propio del dueño): "duration" lo que tarda el arma en hacer el recorrido,
    // "tail" lo larga que es la cola mientras se mueve, y "fade" lo que tarda en disiparse al acabar
    private static final class Swing {
        int owner;
        float yaw;
        double start;
        Shape shape = Shape.ARC;
        ResourceLocation texture;
        boolean vertical;
        double tilt;
        double from;
        double to;
        double inner;
        double outer;
        // > 0: la banda solo ocupa este ancho junto al borde de fuera (como la hoja de un arma), en vez de llegar hasta "inner"
        double bandWidth;
        // Rectas: altura en la punta (la racha va del hombro, "height", al punto apuntado)
        double endHeight = Double.NaN;
        // > 0: el borde de fuera sigue una elipse (los barridos de espada llegan poco al frente y mucho a los lados)
        double sweepForward;
        double sweepSide;
        // > 0: es un hilo fino de este ancho, a "radiusFactor" veces el radio de fuera
        double band;
        double radiusFactor = 1.0;
        // Centro: altura sobre los pies, desplazamiento a la izquierda (+) y separación del plano (para el eco)
        double height;
        double side;
        // Estocadas dirigidas: de qué golpe es (hasta que sale y apunta) y de qué pinchazo
        Strike strike;
        int stab;
        // (y del centro hacia delante, para los arcos plantados de cara: el tajazo a la carrera)
        double forward;
        double normalOffset;
        double duration;
        double tail;
        double fade = 5.0;
        Ease ease = Ease.IN_OUT;
        int[] color;
        float alpha;
        // Cuánto se lo lleva el aire (1 = normal) y una semilla para que cada estela ondule distinto
        double drift = 1.0;
        double phase;
        // Rectas y bordes: ancho de la racha, tamaño de la onda de la punta (0 = sin onda) y separación de las rachas paralelas
        double width;
        double ring;
        double offsetSide;
        double offsetUp;

        Swing copy() {
            Swing s = new Swing();
            s.owner = owner;
            s.yaw = yaw;
            s.start = start;
            s.shape = shape;
            s.texture = texture;
            s.vertical = vertical;
            s.tilt = tilt;
            s.from = from;
            s.to = to;
            s.inner = inner;
            s.outer = outer;
            s.bandWidth = bandWidth;
            s.endHeight = endHeight;
            s.sweepForward = sweepForward;
            s.sweepSide = sweepSide;
            s.band = band;
            s.radiusFactor = radiusFactor;
            s.height = height;
            s.side = side;
            s.strike = strike;
            s.stab = stab;
            s.forward = forward;
            s.normalOffset = normalOffset;
            s.duration = duration;
            s.tail = tail;
            s.fade = fade;
            s.ease = ease;
            s.color = color;
            s.alpha = alpha;
            s.drift = drift;
            s.phase = phase;
            s.width = width;
            s.ring = ring;
            s.offsetSide = offsetSide;
            s.offsetUp = offsetUp;
            return s;
        }

        double life() {
            return duration + Math.max(fade, ring > 0.0 ? RING_TICKS : 0.0);
        }
    }

    private static final List<Swing> SWINGS = new ArrayList<>();

    private SwingTrails() {
    }

    // ---- Qué estela deja cada golpe (el tuyo o el de otro jugador). Los tiempos van con su animación: la punta cruza por
    // delante (o llega al final, en las estocadas) justo en el tick del impacto
    // La pisada en diagonal tras el doble salto (los pies juntos van hacia delante y abajo): una racha por pierna que baja desde la cadera
    // hasta POR DEBAJO de los pies, para que la estela siga el sentido de las piernas
    public static void diveStomp(LivingEntity player) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        for (int i = 0; i < 2; i++) {
            double side = i == 0 ? -0.12 : 0.12;
            line(player, 1, 5, 0, 0.9, -0.45, side, 0.1, 1.15, 0.7, 1.8, LEG, 1.0f);
        }
    }

    public static void strike(LivingEntity player, Strike strike) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        // Los zurdos: todo en espejo (solo la espada, que va en la mano principal)
        double m = player.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
        double fist = Config.FIST_REACH.get() + EDGE;
        double sword = Config.SWORD_REACH.get() + EDGE;
        double sweepForward = Config.SWORD_SWEEP_FORWARD_REACH.get() + EDGE;
        double sweepSide = Config.SWORD_SWEEP_SIDE_REACH.get() + EDGE;
        // Los golpes rectos van del hombro al punto apuntado (tu objetivo, o hacia donde mira el que golpea: StrikeShape)
        int hint = player == Minecraft.getInstance().player ? ImpactPredictor.currentAim() : -1;
        double aim = StrikeShape.aimHeight(player, strike, hint);
        double shoulder = StrikeShape.SHOULDER;
        int already = SWINGS.size();
        blade = strike.isTide() ? WATER : SWORD;
        double shaft = sword + strike.reachBonus;
        switch (strike) {
            // ---- Espada
            // Tajo de derecha a izquierda (bajando un poco) y revés, del torso hacia arriba (su franja de alturas)
            case SLASH_R -> swordSweep(player, 1, 4, -80 * m, 80 * m, -10 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case SLASH_L -> swordSweep(player, 1, 4, 80 * m, -80 * m, 10 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            // El barrido con dash: plano (horizontal), de izquierda a derecha y más abierto; sale al llegar del dash (la estela
            // sigue al personaje)
            case DASH_SLASH -> swordSweep(player, 3, 4, 100 * m, -100 * m, 0, sweepForward, sweepSide);
            // Los dos tajos en cruz, inclinados al revés uno del otro
            case X_SLASH -> {
                swordSweep(player, 1, 4, -80 * m, 80 * m, -13 * m, sweepForward, sweepSide);
                swordSweep(player, 5, 4, 80 * m, -80 * m, 13 * m, sweepForward, sweepSide);
            }
            // Desde arriba (por detrás de la cabeza) hasta el frente, acelerando; y desde abajo hasta arriba. Con el plano algo
            // girado (en diagonal): así, visto desde detrás del personaje, no es una raya sino una media luna
            case OVERHEAD -> vertical(player, 2, 3, 105, -25, 1.45, -0.28 * m, 24 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.0);
            // El tajo ascendente: en diagonal, de abajo a la izquierda hasta arriba a la derecha (más empinado que el del aire)
            case RISING_SLASH -> swordSweep(player, 2, 3, 95 * m, -65 * m, -50 * m, sword, sword);
            // Estocadas: del hombro al punto apuntado; la punta llega a su alcance (que es algo mayor) en el impacto
            case THRUST -> line(player, 1.5, 1.5, 0, shoulder, aim, -0.3 * m, 0.5, sword + strike.reachBonus, 0.55, 1.5, SWORD, 1.0f);
            // Desde la guardia: la estocada rápida y el contraataque, rectos como la estocada; el rompeguardias sube como el ascendente; el
            // corte bajo barre a ras de las piernas
            case GUARD_THRUST -> line(player, 1.0, 1.5, 0, shoulder, aim, -0.25 * m, 0.5, sword + strike.reachBonus, 0.55, 1.5, SWORD, 1.0f);
            case RIPOSTE -> line(player, 1.5, 1.5, 0, shoulder - 0.1, aim, -0.3 * m, 0.5, sword + strike.reachBonus, 0.65, 1.7, SWORD, 1.0f);
            case GUARD_BREAKER -> swordSweep(player, 2, 3, 20 * m, -20 * m, -80 * m, sword, sword);
            case LOW_CUT -> lowSweep(player, 2, 3, 95 * m, -95 * m, 0, sword + 0.2, sword + 0.2);
            case LUNGE_STAB -> line(player, 2.5, 1.5, 0, shoulder - 0.15, aim, -0.3 * m, 0.5, sword + strike.reachBonus, 0.6, 1.6,
                    SWORD, 1.0f);
            // La ráfaga: cada estocada a su dirección y a su altura (un punto distinto cada vez, con su anillo)
            case FLURRY -> {
                for (int i = 0; i < strike.impactCount(); i++) {
                    line(player, strike.impactTick(i) - 1, 1, strike.impactAngle(i), shoulder, aim + StrikeShape.flurryOffset(i),
                            -0.3 * m, 0.5, sword + strike.reachBonus, 0.4, 1.0, SWORD, 0.9f);
                }
            }
            // La del salto, a ras de suelo y larga
            case JUMP_STAB -> line(player, 0.5, 1.5, 0, 0.45, 0.45, -0.15 * m, 0.6, sword + strike.reachBonus, 0.65, 1.9, SWORD, 1.0f);

            // ---- Espada según la postura. A dos manos: la diagonal (de arriba al lado del arma hasta abajo al otro), el barrido horizontal de
            // vuelta, el remate vertical y el ascendente (de abajo al lado del arma hasta arriba al otro). Salen algo más tarde: cargan más
            case TWO_HAND_DIAGONAL -> swordSweep(player, 2, 3, -90 * m, 85 * m, -40 * m, sweepForward, sweepSide);
            case TWO_HAND_SWEEP -> swordSweep(player, 2, 4, 95 * m, -95 * m, 0, sweepForward, sweepSide);
            case TWO_HAND_CLEAVE -> vertical(player, 4, 3, 110, -45, 1.55, -0.1 * m, 4 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.4);
            case TWO_HAND_RISING -> swordSweep(player, 3, 3, -95 * m, 65 * m, 50 * m, sword, sword);
            // A una mano: los cortes rápidos del costado (de fuera a dentro y el revés), el remate que sube y el tajo al pasar corriendo
            case QUICK_CUT_IN -> swordSweep(player, 1, 2, -80 * m, 60 * m, -8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case QUICK_CUT_OUT -> swordSweep(player, 1, 2, 60 * m, -80 * m, 8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case QUICK_RISE -> swordSweep(player, 1, 3, -80 * m, 50 * m, 50 * m, sword, sword);
            case RUNNING_CUT -> swordSweep(player, 2, 3, -95 * m, 70 * m, 28 * m, sweepForward, sweepSide);

            // ---- Hacha: los barridos, más abiertos y algo más tarde (la preparación es más larga); los de arriba abajo como el tajo desde arriba
            case AXE_SWING_R -> swordSweep(player, 4, 4, -100 * m, 100 * m, -8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case AXE_SWING_L -> swordSweep(player, 4, 4, 100 * m, -100 * m, 8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            // El torbellino es el giro normal: su estela de una vuelta, empezando cuando acaba de prepararse
            case AXE_WHIRL -> {
                spin(player, Config.SPIN_RADIUS.get(), 1, 10, false, player.yBodyRot, false, 4.0);
                if (Minecraft.getInstance().level != null) {
                    SweepMarks.add(Minecraft.getInstance().level, player.position(), Config.SPIN_RADIUS.get());
                }
            }
            case AXE_CHOP -> vertical(player, 6, 3, 110, -35, 1.5, -0.2 * m, 10 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.4);
            case AXE_SMASH, AXE_LEAP -> vertical(player, strike.impact - 3, 3, 110, -55, 1.6, -0.2 * m, 8 * m, 0.55, sword + 0.3, Ease.IN, SWORD,
                    1.0f, 3.6);
            // (en el aire: de arriba al lado del arma hasta abajo al otro)
            case AXE_AIR -> swordSweep(player, 3, 3, -60 * m, 60 * m, -58 * m, sword, sword);
            case AXE_RISING -> vertical(player, 5, 3, -40, 110, 1.3, -0.15 * m, -12 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.2);
            case HAFT_BASH -> vertical(player, 2, 2, 88, -14, 1.5, -0.2 * m, 0, 0.5, sword - 0.1, Ease.IN, SWORD, 0.95f, 2.8);

            // ---- Pico: los picotazos, arcos cortos de arriba abajo (cada uno algo girado hacia su lado); el de arriba abajo y el clavado,
            // como el hachazo vertical
            case PICK_PECK -> vertical(player, 2, 2, 95, -15, 1.5, -0.2 * m, 18 * m, 0.5, sword - 0.2, Ease.IN, SWORD, 0.9f, 2.8);
            case PICK_PECK_BACK -> vertical(player, 2, 2, 95, -15, 1.5, -0.2 * m, -18 * m, 0.5, sword - 0.2, Ease.IN, SWORD, 0.9f, 2.8);
            case PICK_OVERHEAD -> vertical(player, 5, 3, 110, -40, 1.5, -0.2 * m, 8 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.4);
            case PICK_IMPALE -> vertical(player, 5, 3, 105, -35, 1.5, -0.2 * m, 4 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.2);
            // ---- Pala: el paletazo, un barrido de lado; el barrido bajo, a ras de suelo; el empujón, recto; la palada, de abajo arriba
            case SHOVEL_SLAP -> swordSweep(player, 3, 3, -95 * m, 85 * m, -5 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case SHOVEL_SWEEP -> lowSweep(player, 3, 3, -95 * m, 95 * m, 0, sword + 0.1, sword + 0.1);
            case SHOVEL_THRUST -> line(player, 2, 1.5, 0, shoulder - 0.1, aim, 0.0, 0.5, sword + strike.reachBonus, 0.6, 1.6, SWORD, 0.9f);
            case SHOVEL_SCOOP -> vertical(player, 7, 3, -45, 115, 1.2, -0.15 * m, -10 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.2);
            // ---- Azada: las siegas, barridos muy abiertos (de guadaña); el gancho cae delante y tira hacia el cuerpo; la vuelta entera
            case HOE_REAP -> swordSweep(player, 3, 3, -110 * m, 100 * m, -12 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case HOE_REAP_BACK -> swordSweep(player, 3, 3, 110 * m, -100 * m, 12 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case HOE_HOOK -> vertical(player, 5, 3, 35, -55, 1.4, -0.2 * m, 0, 0.5, sweepForward, Ease.IN, SWORD, 0.95f, 3.0);
            case HOE_SPIN -> spin(player, sweepSide, 1, 8, false, player.yBodyRot, false, 4.0);
            // ---- Escudo en la mano: la puerta cae desde encima de la cabeza
            case SHIELD_DOOR -> vertical(player, 10, 3, 120, -20, 1.6, -0.1 * m, 0, 0.6, 1.8, Ease.IN, SWORD, 0.9f, 3.0);

            // ---- A mano: puñetazos rectos del hombro al punto apuntado (con su onda en la punta), ganchos en arco y golpes de
            // abajo arriba
            case JAB -> line(player, 1, 1, 0, shoulder, aim, 0.3, 0.4, fist, 0.45, 1.1, FIST, 0.9f);
            case CROSS -> line(player, 2, 1, 0, shoulder, aim, -0.3, 0.4, fist, 0.48, 1.2, FIST, 0.9f);
            case PALM -> line(player, 2, 1, 0, shoulder - 0.1, aim, -0.25, 0.4, fist, 0.55, 1.4, FIST, 0.9f);
            case DOUBLE_PALM -> line(player, 3, 2, 0, 1.3, 1.25, 0.0, 0.4, fist, 0.7, 2.0, FIST, 0.95f);
            case FLOW_PALM -> line(player, 2, 1, 0, shoulder - 0.15, aim, -0.15, 0.4, fist, 0.65, 1.7, FIST, 0.95f);
            case BODY_SHOT -> armSweep(player, 2, 2, 70, -10, 0.95, fist, FIST, 0.9f);
            case FLOW_BACKFIST -> armSweep(player, 3, 3, 140, -45, 1.4, fist, FIST, 0.95f);
            case FLOW_SIDE_KICK -> line(player, 3.5, 1.5, 0, 0.95, 1.05, 0.0, 0.45, fist, 0.7, 1.9, LEG, 1.0f);
            case FLOW_CRESCENT -> {
                Swing s = base(player, 2, LEG, 0.95f);
                s.from = -95.0;
                s.to = 70.0;
                s.tilt = 24.0;
                s.height = 1.25;
                s.inner = 0.45;
                s.bandWidth = 1.0;
                s.outer = fist;
                s.duration = 3.0;
                s.tail = 3.0;
                s.ease = Ease.OUT;
                addArc(s, true, 3);
            }
            case HOOK -> armSweep(player, 2, 2, 75, -15, 1.4, fist, FIST, 0.9f);
            case RIGHT_HOOK -> armSweep(player, 1, 2, -75, 15, 1.4, fist, FIST, 0.9f);
            case ELBOW -> armSweep(player, 2, 2, -60, 30, 1.35, fist, FIST, 0.85f);
            case UPPERCUT -> vertical(player, 3, 2, -35, 70, 1.15, -0.15, -20, 0.4, fist, Ease.OUT, FIST, 0.95f, 2.4);
            case RISING_KICK -> vertical(player, 4, 2, -60, 75, 0.85, 0.12, 18, 0.4, fist, Ease.OUT, FIST, 0.95f, 2.6);
            case AIR_SMASH -> vertical(player, 2, 2, 70, -60, 1.6, 0.0, 15, 0.4, fist + 0.3, Ease.IN, FIST, 1.0f, 2.6);
            case DROPKICK -> line(player, 2, 2, 0, 0.7, 0.75, 0.0, 0.5, fist + 0.3, 0.65, 1.7, FIST, 0.95f);
            // La barrida deslizándose: la estela de los tajos (la de los barridos de espada), baja, de izquierda a derecha, con más
            // alcance que un golpe normal (va con la pierna izquierda)
            case SLIDE_KICK -> lowSweep(player, 2, 4, 100 * m, -100 * m, 0, fist + 1.2, fist + 1.2);
            // La patada hacia arriba (trompo): dos rachas, una por pierna, hacia arriba y delante
            case DIVE_KICK -> {
                line(player, 3, 4, 0, 0.3, 1.6, -0.15, 0.4, fist + 1.0, 0.7, 1.8, LEG, 1.0f);
                line(player, 3, 4, 0, 0.3, 1.6, 0.15, 0.4, fist + 1.0, 0.7, 1.8, LEG, 1.0f);
            }            // Estilo ágil: patada frontal recta (al cuerpo) y pisotón en el aire
            case FRONT_KICK -> line(player, 2, 1, 0, 0.95, 0.95, -0.12, 0.45, fist, 0.5, 1.3, LEG, 0.95f);
            case AIR_STOMP -> vertical(player, 2, 2, 50, -70, 0.7, 0.0, 15, 0.4, fist + 0.3, Ease.IN, LEG, 1.0f, 2.6);
            // ---- Según hacia dónde se mira y en el aire
            // Al cielo: de abajo, delante, hasta pasar por encima de la cabeza (con algo más de alcance)
            case SKY_SLASH -> vertical(player, 2, 3, -30, 120, 1.3, -0.25 * m, -10 * m + FlickAim.turn(player), 0.55, sword + strike.reachBonus, Ease.OUT,
                    SWORD, 1.0f, 3.0);
            // Al suelo: desde arriba (por detrás de la cabeza) hasta clavarse en el suelo, delante
            case GROUND_SLASH -> vertical(player, 2, 3, 110, -65, 1.35, -0.25 * m, 15 * m + FlickAim.turn(player), 0.55, sword, Ease.IN, SWORD, 1.0f, 3.0);
            // En el aire: la media luna vertical, de detrás de la cabeza hasta abajo delante (el plano algo girado, como el tajo desde arriba)
            case AIR_SLASH -> vertical(player, 1, 3, 120, -50, 1.5, -0.2 * m, 14 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.2);
            // La estocada en picado al llegar abajo: de delante hacia abajo, clavándose
            case PLUNGE -> vertical(player, 0, 2, 70, -90, 1.2, -0.2 * m, 0, 0.4, sword * 0.8, Ease.IN, SWORD, 1.0f, 2.4);
            // El barrido al cielo en el aire: de abajo, delante, hasta pasar bien por encima de la cabeza (el reverso del picado), un
            // poco hacia el lado de la espada; más largo que el tajo al cielo
            case AIR_RISING -> vertical(player, 2, 4, -55, 150, 1.2, -0.3 * m, -8 * m + FlickAim.turn(player), 0.5, sword + strike.reachBonus,
                    Ease.OUT, SWORD, 1.0f, 3.4);
            case SKY_UPPERCUT -> vertical(player, 3, 2, -40, 115, 1.15, -0.15, -15 + FlickAim.turn(player), 0.4, fist + 0.4, Ease.OUT, FIST, 0.95f, 2.6);
            case HAMMER_FIST -> vertical(player, 2, 3, 100, -70, 1.35, 0.0, FlickAim.turn(player), 0.4, fist, Ease.IN, FIST, 1.0f, 2.6);
            // ---- Remates al suelo (mirando abajo a un derribado): arcos de arriba abajo que acaban en el suelo; las patadas, a ras de suelo
            case GROUND_STOMP -> vertical(player, 3, 2, 40, -80, 0.6, 0.0, 0, 0.3, fist, Ease.IN, LEG, 0.9f, 2.2);
            case JUMP_STOMP -> vertical(player, 4, 2, 40, -80, 0.6, 0.0, 0, 0.3, fist, Ease.IN, LEG, 0.9f, 2.2);
            case GROUND_TOE_KICK -> vertical(player, 2, 2, -70, 10, 0.5, 0.1 * m, 0, 0.3, fist + 0.2, Ease.OUT, LEG, 0.85f, 2.0);
            case GROUND_PUNT -> lowSweep(player, 3, 2, -70 * m, 60 * m, 0, fist + 0.4, fist + 0.4);
            case GROUND_POUND -> vertical(player, 4, 2, 100, -80, 1.2, 0.0, 0, 0.35, fist, Ease.IN, FIST, 1.0f, 2.6);
            case GROUND_STAB -> vertical(player, 4, 2, 100, -85, 1.4, -0.1 * m, 0, 0.5, sword, Ease.IN, SWORD, 1.0f, 3.0);
            case AXE_GROUND_CHOP -> vertical(player, 6, 3, 120, -85, 1.6, -0.15 * m, 4 * m, 0.55, sword + 0.2, Ease.IN, SWORD, 1.0f, 3.6);
            case PICK_GROUND_STRIKE -> vertical(player, 5, 2, 110, -80, 1.5, -0.2 * m, 6 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.2);
            case HOE_GROUND_STRIKE -> vertical(player, 5, 2, 110, -80, 1.5, -0.2 * m, -14 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.2);
            case SHOVEL_GROUND_SCOOP -> vertical(player, 5, 3, -80, 60, 1.0, -0.15 * m, -6 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.0);
            case SHIELD_CRUSH -> vertical(player, 6, 2, 110, -85, 1.5, 0.0, 0, 0.3, sword - 0.6, Ease.IN, FIST, 0.9f, 2.6);
            // ---- Lanzadores de las herramientas y el escudo (mirando arriba): de abajo arriba
            case PICK_UPPER -> vertical(player, 3, 3, -45, 115, 1.25, -0.15 * m, -8 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.2);
            case SHOVEL_UPPER -> vertical(player, 4, 3, -50, 115, 1.2, -0.15 * m, -4 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.2);
            case HOE_UPPER -> vertical(player, 3, 3, -45, 115, 1.25, -0.15 * m, -16 * m, 0.55, sword, Ease.OUT, SWORD, 1.0f, 3.2);
            // ---- Mazo: arcos anchos y gruesos que salen tarde (la preparación es la más larga); los de arriba abajo acaban en el suelo
            case MACE_SWING_R -> swordSweep(player, 5, 4, -108 * m, 104 * m, -8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case MACE_SWING_L -> swordSweep(player, 5, 4, 108 * m, -104 * m, 8 * m + FlickAim.tilt(player), sweepForward, sweepSide);
            case MACE_OVERHEAD -> vertical(player, 8, 3, 118, -45, 1.6, -0.2 * m, 6 * m, 0.62, sword + 0.2, Ease.IN, SWORD, 1.0f, 3.9);
            case MACE_UPPER -> vertical(player, 6, 3, -50, 122, 1.25, -0.15 * m, -6 * m, 0.62, sword, Ease.OUT, SWORD, 1.0f, 3.7);
            case MACE_SLAM -> vertical(player, strike.impact - 3, 3, 118, -62, 1.65, -0.2 * m, 6 * m, 0.62, sword + 0.3, Ease.IN, SWORD,
                    1.0f, 3.9);
            // ---- Tridente: barridos largos de agua
            case TIDE_SWEEP_R -> swordSweep(player, 4, 4, -112 * m, 108 * m, -8 * m + FlickAim.tilt(player), sweepForward + 0.6, sweepSide + 0.6);
            case TIDE_SWEEP_L -> swordSweep(player, 4, 4, 112 * m, -108 * m, 8 * m + FlickAim.tilt(player), sweepForward + 0.6, sweepSide + 0.6);
            case TIDE_THRUST -> line(player, 3.5, 1.5, 0, shoulder - 0.15, aim, -0.2 * m, 0.5, shaft, 0.7, 2.0, WATER, 1.0f);
            case TIDE_TWIRL -> spin(player, sweepSide + 0.6, 1, 11, false, player.yBodyRot, false, 4.0);
            case TIDE_RISE -> vertical(player, 5, 3, -50, 120, 1.25, -0.15 * m, -10 * m, 0.6, shaft, Ease.OUT, WATER, 1.0f, 3.8);
            case TIDE_CRASH -> vertical(player, 9, 3, 125, -60, 1.6, -0.15 * m, 6 * m, 0.6, shaft, Ease.IN, WATER, 1.0f, 4.2);
            case TIDE_AIR -> line(player, 3.5, 1.5, 0, 1.7, 0.35, -0.2 * m, 0.5, shaft - 0.5, 0.7, 2.0, WATER, 1.0f);
            case TIDE_STAB -> line(player, 2.5, 1.5, 0, shoulder - 0.15, aim, -0.2 * m, 0.5, shaft, 0.55, 1.6, WATER, 1.0f);
            case TIDE_STAB_LOW -> line(player, 2.5, 1.5, 0, 0.95, 0.4, -0.2 * m, 0.5, shaft, 0.55, 1.6, WATER, 1.0f);
            case TIDE_STAB_HIGH -> line(player, 2.5, 1.5, 0, 1.2, 2.3, -0.2 * m, 0.5, shaft, 0.55, 1.6, WATER, 1.0f);
            case TIDE_STAB_DOUBLE -> {
                line(player, 2.5, 1.5, 7 * m, shoulder - 0.15, aim, -0.2 * m, 0.5, shaft, 0.5, 1.4, WATER, 0.95f);
                line(player, 7.5, 1.5, -4 * m, shoulder - 0.15, aim, -0.2 * m, 0.5, shaft, 0.65, 2.0, WATER, 1.0f);
            }
            case TIDE_SLIDE -> {
                vertical(player, 3, 2, 60, -35, 1.0, -0.1 * m, 0, 0.5, shaft, Ease.IN, WATER, 0.9f, 2.6);
                line(player, 8.5, 1.5, 0, 0.9, 1.15, -0.14, 0.45, sword - 0.4, 0.75, 2.2, WATER, 1.0f);
                line(player, 8.5, 1.5, 0, 0.9, 1.15, 0.14, 0.45, sword - 0.4, 0.6, 1.6, WATER, 0.9f);
            }
            case TIDE_GROUND_STAB -> vertical(player, 5, 2, 95, -85, 1.5, -0.1 * m, 0, 0.5, sword, Ease.IN, WATER, 1.0f, 3.2);
            // ---- Quitarse al zombi de encima (ShakeOff), a la altura de la cabeza: los tajos, en arco; los empujones (tridente, escudo, arco), rectos
            case SHAKE_SWORD -> swordSweep(player, 6, 3, 90 * m, -75 * m, -42 * m, sword, sword, 1.9);
            case SHAKE_AXE -> vertical(player, 7, 3, 125, -45, 1.7, -0.2 * m, 0, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.6);
            case SHAKE_MACE -> vertical(player, 7, 3, -60, 120, 1.35, -0.1 * m, 0, 0.6, sword, Ease.OUT, SWORD, 1.0f, 3.9);
            case SHAKE_TRIDENT -> line(player, 7.5, 1.5, 0, 1.45, 2.9, -0.15 * m, 0.4, sword, 0.75, 2.2, WATER, 1.0f);
            case SHAKE_PICK -> vertical(player, 7, 3, 120, -40, 1.65, -0.2 * m, 26 * m, 0.55, sword, Ease.IN, SWORD, 1.0f, 3.2);
            case SHAKE_SHOVEL -> swordSweep(player, 6, 3, -90 * m, 85 * m, 0, sword, sword, 1.9);
            case SHAKE_HOE -> swordSweep(player, 4, 7, -330 * m, 30 * m, 0, sword, sword, 1.9);
            case SHAKE_SHIELD -> line(player, 5.5, 1.5, 0, 1.5, 2.3, 0.1 * m, 0.4, fist - 0.4, 0.9, 2.6, FIST, 1.0f);
            case SHAKE_BOW -> line(player, 5.5, 1.5, 0, 1.6, 1.9, 0.0, 0.4, fist - 0.5, 0.8, 2.2, FIST, 0.95f);
            case SHAKE_FISTS -> vertical(player, 8, 3, 125, -50, 1.5, 0.0, 0, 0.45, fist, Ease.IN, FIST, 1.0f, 3.0);
            case MACE_AIR -> swordSweep(player, 3, 3, -62 * m, 62 * m, -58 * m, sword, sword);
            case MACE_GROUND_SMASH -> vertical(player, 6, 3, 122, -88, 1.6, -0.15 * m, 4 * m, 0.62, sword + 0.2, Ease.IN, SWORD, 1.0f, 3.9);
            case SHIELD_UPPERCUT -> vertical(player, 3, 2, -40, 110, 1.15, 0.0, 0, 0.35, sword - 0.6, Ease.OUT, FIST, 0.95f, 2.6);
            default -> {
                // Barridos de pierna del estilo ágil: los arcos de LegTrail (que se encarga de las hojas y las marcas)
                for (LegTrail.Arc arc : LegTrail.arcsOf(strike)) {
                    if (!arc.trail()) {
                        continue;
                    }
                    double span = Math.max(1.0, Math.abs(arc.to() - arc.from()));
                    double duration = Math.max(1, arc.duration());
                    Swing s = base(player, arc.delay(), LEG, 0.95f);
                    s.from = arc.from();
                    s.to = arc.to();
                    s.height = arc.height();
                    s.inner = arc.inner();
                    s.bandWidth = 1.0;
                    s.outer = fist;
                    s.duration = duration;
                    s.tail = duration * Math.min(1.5, arc.tail() / span) + 1.0;
                    s.ease = Ease.OUT;
                    addArc(s, true, 2);
                }
            }
        }
        if (com.comfyghoster.comfyscombat.StabAim.directed(strike)) {
            assignStabs(strike, already, HitStop.localTime(player.getId(), FxClock.now()));
        }
    }

    // El giro (de espada o la patada giratoria): una o dos vueltas enteras con el radio del ataque y, al acabar, hilos de aire
    // que se abren en el borde (enseñan hasta dónde llegó sin dibujar un círculo perfecto)
    // Las rachas de una estocada dirigida: cada una es de un pinchazo (el que llega cuando ella acaba) y apunta a su enemigo al salir (aimAt)
    private static void assignStabs(Strike strike, int from, double now) {
        for (Swing s : SWINGS.subList(Math.min(from, SWINGS.size()), SWINGS.size())) {
            if (s.shape != Shape.LINE) {
                continue;
            }
            double at = s.start + s.duration - now;
            s.stab = 0;
            for (int i = 1; i < strike.impactCount(); i++) {
                if (Math.abs(strike.impactTick(i) - at) < Math.abs(strike.impactTick(s.stab) - at)) {
                    s.stab = i;
                }
            }
            s.strike = strike;
        }
    }

    // Al salir la racha: del hombro al punto del enemigo donde clava la punta
    private static void aimAt(Swing s, Entity owner) {
        Strike strike = s.strike;
        s.strike = null;
        if (!(owner instanceof net.minecraft.client.player.AbstractClientPlayer player)) {
            return;
        }
        LivingEntity target = StabGuide.target(player, s.stab);
        if (target == null) {
            return;
        }
        net.minecraft.world.phys.Vec3 to = StabGuide.point(strike, target, 1.0f).subtract(player.position());
        s.from = net.minecraft.util.Mth.wrapDegrees(s.yaw - Math.toDegrees(Math.atan2(-to.x, to.z)));
        s.endHeight = to.y;
        s.side *= 0.3;
        s.outer = Math.min(s.outer, Math.max(1.2, to.horizontalDistance() + 0.2));
    }

    public static void spin(Entity player, double radius, int turns, int spinTicks, boolean kick, float bodyYaw, boolean great) {
        spin(player, radius, turns, spinTicks, kick, bodyYaw, great, 0.0);
    }

    // El hachazo cargado: un tajo enorme de arriba abajo delante (más alto y largo el grande), con el color del aura de carga
    public static void cleave(LivingEntity player, boolean great) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        vertical(player, great ? 3 : 2, 2, 135, -60, great ? 2.0 : 1.7, -0.15, 0, 0.55, great ? 4.4 : 3.4, Ease.IN,
                ChargeFx.swordSpinColor(great), 1.0f, great ? 4.4 : 3.8);
    }

    // LA RÁFAGA ASCENDENTE (soltar el giro mirando arriba con espada): tres arcos hacia arriba, con el color del aura de carga (azul; dorado
    // la potente, que además los hace más grandes y anchos). Cada uno llega con su tajo (UpFlurry.slashTicks):
    //  1) por encima de la cabeza de DERECHA A IZQUIERDA (un plano de lado, apenas girado: empieza algo atrás y acaba algo delante)
    //  2) igual, de IZQUIERDA A DERECHA
    //  3) el vertical: de delante, a la altura del pecho, hasta muy arriba (pasando un poco por detrás de la cabeza), algo más alto y largo
    public static void upFlurry(LivingEntity player, boolean great) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        double m = player.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
        int[] slashes = com.comfyghoster.comfyscombat.UpFlurry.slashTicks(great);
        int[] color = ChargeFx.swordSpinColor(great);
        double reach = great ? 3.7 : 2.8;
        double band = great ? 2.0 : 1.45;
        flurryArc(player, slashes[0] - 1.6, 1.6, -95 * m, 12, 168, 1.45, 0.0, reach, band, color, great);
        flurryArc(player, slashes[1] - 1.6, 1.6, 95 * m, 12, 168, 1.45, 0.0, reach, band, color, great);
        flurryArc(player, slashes[2] - 2.0, 2.0, -6 * m, -25, 122, 1.6, -0.2 * m, reach * 1.18, band * 1.15, color, great);
    }

    // EL TAJAZO A LA CARRERA (soltar el giro corriendo con espada): un arco enorme delante, de arriba a la derecha hasta abajo a la izquierda, con
    // el color del aura de carga. Abarca lo mismo que golpea (RunSlash: alcance y abanico)
    public static void runSlash(LivingEntity player, boolean great) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        double m = player.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0;
        double half = com.comfyghoster.comfyscombat.RunSlash.HALF_ANGLE;
        Swing s = base(player, com.comfyghoster.comfyscombat.RunSlash.impactTick(great) - 1.5, ChargeFx.swordSpinColor(great), 1.0f);
        s.from = -(half + 12.0) * m;
        s.to = half * m;
        // (por debajo de los ojos: a su altura se vería de canto, casi invisible, en primera persona y desde detrás)
        s.tilt = -14.0 * m;
        s.height = 0.9;
        s.inner = 0.6;
        s.outer = com.comfyghoster.comfyscombat.RunSlash.reach(great);
        s.bandWidth = great ? 3.0 : 2.2;
        s.duration = 2.0;
        s.tail = great ? 5.0 : 4.0;
        s.fade = great ? 7.0 : 6.0;
        s.ease = Ease.OUT;
        addArc(s, true, great ? 12 : 7);
        // Y la hoja cayendo: una media luna plantada delante, de cara, de arriba a la derecha hasta abajo a la izquierda (se lee como un tajo
        // que cruza tanto desde los ojos como desde detrás o de frente)
        Swing fall = base(player, com.comfyghoster.comfyscombat.RunSlash.impactTick(great) - 2.0, ChargeFx.swordSpinColor(great), 1.0f);
        fall.vertical = true;
        fall.tilt = 78.0 * m;
        fall.from = 128.0;
        fall.to = -4.0;
        fall.height = 0.4;
        fall.side = (great ? -1.4 : -1.1) * m;
        fall.forward = great ? 2.6 : 2.0;
        fall.inner = 0.6;
        fall.outer = great ? 3.3 : 2.6;
        fall.bandWidth = great ? 1.5 : 1.1;
        fall.duration = 2.0;
        fall.tail = great ? 5.0 : 4.0;
        fall.fade = great ? 7.0 : 6.0;
        fall.ease = Ease.OUT;
        addArc(fall, true, great ? 7 : 4);
    }

    private static void flurryArc(LivingEntity player, double delay, double duration, double turn, double from, double to, double height,
            double side, double outer, double band, int[] color, boolean great) {
        Swing s = base(player, delay, color, 1.0f);
        s.vertical = true;
        s.tilt = turn;
        s.from = from;
        s.to = to;
        s.height = height;
        s.side = side;
        s.inner = 0.5;
        s.outer = outer;
        s.bandWidth = band;
        s.ease = Ease.OUT;
        s.duration = duration;
        s.tail = great ? 4.0 : 3.2;
        s.fade = great ? 6.0 : 5.0;
        addArc(s, true, great ? 6 : 3);
    }

    // (delay: ticks hasta que empieza la vuelta; el torbellino del hacha se prepara antes de girar)
    public static void spin(Entity player, double radius, int turns, int spinTicks, boolean kick, float bodyYaw, boolean great,
            double delay) {
        spin(player, radius, turns, spinTicks, kick, bodyYaw, great, delay, 0.0);
    }

    // (tilt: el plano del giro, ladeado; positivo = sube el lado izquierdo. El giro en el aire)
    public static void spin(Entity player, double radius, int turns, int spinTicks, boolean kick, float bodyYaw, boolean great,
            double delay, double tilt) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        // Las estelas blancas son solo del cuerpo a cuerpo; con espada, el giro lleva el color del aura de recarga (azul / dorado)
        int[] color = kick ? LEG : ChargeFx.swordSpinColor(great);
        // (35° de más: sale de la pose de carga con el torso girado)
        double total = 360.0 * turns + 35.0;
        Swing s = base(player, delay, color, 1.0f);
        s.yaw = bodyYaw;
        // El brazo va a la derecha del cuerpo y gira hacia la izquierda
        s.tilt = tilt;
        s.from = -90.0 - total;
        s.to = -90.0;
        s.ease = Ease.OUT;
        s.duration = spinTicks;
        s.tail = spinTicks * (turns > 1 ? 0.42 : 0.55);
        s.height = kick ? 0.45 : 1.0;
        s.inner = 0.6;
        s.bandWidth = turns > 1 ? 2.2 : 1.8;
        s.outer = radius + 0.15;
        s.fade = 6.0;
        addArc(s, true, 4);

        ThreadLocalRandom random = ThreadLocalRandom.current();
        // (con espada, bastantes más hilos de viento del color del aura)
        int wisps = kick ? 7 : great ? 24 : 16;
        for (int i = 0; i < wisps; i++) {
            Swing w = base(player, delay + spinTicks * 0.7 + random.nextDouble() * 2.0, color, 0.6f + 0.3f * random.nextFloat());
            w.yaw = bodyYaw;
            w.tilt = tilt;
            w.texture = WISP;
            w.band = 0.08 + 0.06 * random.nextDouble();
            w.from = random.nextDouble() * 360.0;
            w.to = w.from + (25.0 + 35.0 * random.nextDouble()) * (random.nextBoolean() ? 1.0 : -1.0);
            w.outer = radius + 0.1;
            w.inner = 0.0;
            w.radiusFactor = 0.92 + 0.08 * random.nextDouble();
            w.duration = 2.5 + 1.5 * random.nextDouble();
            w.tail = 3.0 + random.nextDouble();
            w.fade = 5.0;
            w.drift = 3.0;
            w.height = s.height + (random.nextDouble() - 0.5) * 0.4;
            w.ease = Ease.OUT;
            SWINGS.add(w);
        }
    }

    // El empujón con el escudo: un abanico rápido delante, hasta donde alcanza el empujón (llega unos ticks después de empezar
    // la animación, como en el servidor)
    public static void bash(LivingEntity player, boolean leftArm) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        Swing s = base(player, 3, SWORD, 0.95f);
        s.from = leftArm ? 80.0 : -80.0;
        s.to = -s.from;
        s.height = 1.0;
        s.inner = 0.6;
        s.bandWidth = 1.2;
        s.outer = Config.SHIELD_BASH_RADIUS.get() + 0.35;
        s.duration = 2.0;
        s.tail = 2.5;
        addArc(s, true, 3);
    }

    // La embestida cargada (ver Rush): el arco del golpe delante, que viaja con el cuerpo mientras se lanza. Espada: tajo horizontal amplio
    // de derecha a izquierda (blanco verdoso a carga completa); hacha: el tajo enorme de arriba abajo; escudo: el abanico del empujón;
    // pala: un barrido bajo, a ras de suelo
    public static void rush(LivingEntity player, int kind, float power) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        switch (kind) {
            case com.comfyghoster.comfyscombat.Rush.AXE -> vertical(player, 2, 2, 140, -55, 1.9, -0.1, 0, 0.55, 3.0 + power, Ease.IN,
                    power > 0.8f ? ChargeFx.swordSpinColor(false) : SWORD, 1.0f, 4.0);
            case com.comfyghoster.comfyscombat.Rush.SHIELD -> {
                Swing s = base(player, 2, SWORD, 0.9f);
                s.from = 55.0;
                s.to = -55.0;
                s.height = 1.0;
                s.inner = 0.5;
                s.bandWidth = 1.2;
                s.outer = 2.2;
                s.duration = 2.0;
                s.tail = 3.0;
                addArc(s, true, 4);
            }
            case com.comfyghoster.comfyscombat.Rush.SHOVEL -> {
                Swing s = base(player, 2, LEG, 1.0f);
                s.from = -95.0;
                s.to = 95.0;
                s.tilt = -18.0;
                s.height = 0.35;
                s.inner = 0.5;
                s.bandWidth = 1.5;
                s.outer = 2.9;
                s.duration = 3.0;
                s.tail = 3.4;
                addArc(s, true, 5);
            }
            default -> {
                Swing s = base(player, 2, power > 0.8f ? LEG : SWORD, 1.0f);
                s.from = -115.0;
                s.to = 115.0;
                s.height = 1.15;
                s.inner = 0.55;
                s.bandWidth = 1.7;
                s.outer = 3.3;
                s.duration = 2.5;
                s.tail = 3.6;
                addArc(s, true, 6);
            }
        }
    }

    public static void clear() {
        SWINGS.clear();
    }

    // ---- Formas de golpe

    private static void swordSweep(LivingEntity player, double delay, double duration, double from, double to, double tilt,
            double sweepForward, double sweepSide) {
        swordSweep(player, delay, duration, from, to, tilt, sweepForward, sweepSide, 1.45);
    }

    // (height = a qué altura pasa: 1,45 el pecho, 1,9 la cabeza)
    private static void swordSweep(LivingEntity player, double delay, double duration, double from, double to, double tilt,
            double sweepForward, double sweepSide, double height) {
        Swing s = base(player, delay, blade, 1.0f);
        s.from = from;
        s.to = to;
        s.tilt = tilt;
        s.height = height - LowStance.trailDrop(player);
        s.inner = 0.55;
        s.bandWidth = 1.3;
        s.sweepForward = sweepForward;
        s.sweepSide = sweepSide;
        s.outer = sweepSide;
        s.duration = duration;
        s.tail = 3.2;
        addArc(s, true, 3);
    }

    // Como swordSweep pero a ras de suelo (la barrida de patada deslizándose)
    private static void lowSweep(LivingEntity player, double delay, double duration, double from, double to, double tilt,
            double sweepForward, double sweepSide) {
        Swing s = base(player, delay, blade, 1.0f);
        s.from = from;
        s.to = to;
        s.tilt = tilt;
        s.height = 0.4;
        s.inner = 0.55;
        s.bandWidth = 1.3;
        s.sweepForward = sweepForward;
        s.sweepSide = sweepSide;
        s.outer = sweepSide;
        s.duration = duration;
        s.tail = 3.2;
        addArc(s, true, 3);
    }

    // Ganchos y codazos: un arco corto a la altura del hombro
    private static void armSweep(LivingEntity player, double delay, double duration, double from, double to, double height,
            double outer, int[] color, float alpha) {
        Swing s = base(player, delay, color, alpha);
        s.from = from;
        s.to = to;
        s.height = height;
        s.inner = 0.4;
        s.bandWidth = 0.9;
        s.outer = outer;
        s.duration = duration;
        s.tail = 2.2;
        s.fade = 4.0;
        addArc(s, true, 2);
    }

    // "turn": grados que se gira el plano del arco hacia la izquierda (0 = recto, de frente)
    private static void vertical(LivingEntity player, double delay, double duration, double from, double to, double height,
            double side, double turn, double inner, double outer, Ease ease, int[] color, float alpha, double tail) {
        Swing s = base(player, delay, color, alpha);
        s.vertical = true;
        s.tilt = turn;
        s.from = from;
        s.to = to;
        s.height = height - LowStance.trailDrop(player);
        s.side = side;
        s.inner = inner;
        s.outer = outer;
        s.bandWidth = color == SWORD ? 1.4 : 1.0;
        s.ease = ease;
        s.duration = duration;
        s.tail = tail;
        addArc(s, true, 2);
    }

    // Una racha recta hacia "angle" (grados a la izquierda de donde mira), de r0 a r1, y dos rachas finas paralelas que la
    // siguen un poco por detrás
    private static void line(LivingEntity player, double delay, double duration, double angle, double height, double endHeight,
            double side, double r0, double r1, double width, double ring, int[] color, float alpha) {
        Swing s = base(player, delay, color, alpha);
        s.shape = Shape.LINE;
        s.texture = WISP;
        s.from = angle;
        s.height = height - LowStance.trailDrop(player);
        s.endHeight = endHeight;
        s.side = side;
        s.inner = r0;
        s.outer = r1;
        s.width = width;
        s.ring = ring;
        s.duration = duration;
        s.tail = 2.2;
        s.fade = 4.0;
        s.ease = Ease.OUT;
        SWINGS.add(s);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 2; i++) {
            Swing thin = s.copy();
            thin.ring = 0.0;
            thin.width = width * 0.4;
            thin.offsetSide = (i == 0 ? 1.0 : -1.0) * width * (0.3 + 0.15 * random.nextDouble());
            thin.offsetUp = (random.nextDouble() - 0.5) * width * 0.8;
            thin.start += 0.3 + 0.4 * random.nextDouble();
            thin.tail = s.tail * 0.7;
            thin.alpha = s.alpha * 0.7f;
            thin.drift = 1.8;
            SWINGS.add(thin);
        }
    }

    // El aura de la carga del giro (ChargeFx), como en Zelda: un hilo de aire (o una estela fina, "streak") que da media vuelta
    // alrededor del cuerpo a esa altura, girando hacia la izquierda como el giro, y que el aire se lleva hacia fuera y arriba
    public static void chargeWisp(Entity owner, int[] color, float alpha, double radius, double height, boolean streak) {
        if (Config.TRAIL_OPACITY.get() <= 0.0) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Swing w = base(owner, 0.0, color, alpha);
        w.yaw = owner instanceof LivingEntity living ? living.yBodyRot : owner.getYRot();
        w.texture = streak ? STREAKS[random.nextInt(STREAKS.length)] : WISP;
        w.band = streak ? 0.22 + 0.12 * random.nextDouble() : 0.08 + 0.06 * random.nextDouble();
        w.from = random.nextDouble() * 360.0;
        w.to = w.from + 100.0 + 120.0 * random.nextDouble();
        w.outer = radius;
        w.inner = 0.0;
        w.radiusFactor = 0.9 + 0.15 * random.nextDouble();
        w.tilt = (random.nextDouble() - 0.5) * 24.0;
        w.duration = 3.5 + 2.5 * random.nextDouble();
        w.tail = 2.5 + 2.0 * random.nextDouble();
        w.fade = 4.0;
        w.drift = 2.2;
        w.height = height;
        w.ease = Ease.OUT;
        SWINGS.add(w);
    }

    private static Swing base(Entity owner, double delay, int[] color, float alpha) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Swing s = new Swing();
        s.owner = owner.getId();
        s.yaw = owner.getYRot();
        s.start = HitStop.localTime(owner.getId(), FxClock.now()) + delay;
        s.texture = STREAKS[random.nextInt(STREAKS.length)];
        s.color = color;
        s.alpha = alpha * Config.TRAIL_OPACITY.get().floatValue();
        s.phase = random.nextDouble() * 10.0;
        return s;
    }

    // La estela principal, su eco (otra textura, algo más adentro, separado del plano y un poco por detrás), la hebra del borde
    // de cara a la cámara y unos hilos sueltos
    private static void addArc(Swing main, boolean echo, int wisps) {
        SWINGS.add(main);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (echo) {
            Swing e = main.copy();
            for (int i = 0; i < STREAKS.length; i++) {
                if (STREAKS[i] == main.texture) {
                    e.texture = STREAKS[(i + 1) % STREAKS.length];
                }
            }
            e.start += 0.45;
            e.alpha *= 0.5f;
            e.inner = main.inner * 1.15;
            e.outer = main.outer * 0.965;
            e.sweepForward = main.sweepForward * 0.965;
            e.sweepSide = main.sweepSide * 0.965;
            e.normalOffset += 0.1;
            e.tail = main.tail * 0.85;
            e.phase += 3.0;
            SWINGS.add(e);
        }
        Swing rim = main.copy();
        rim.shape = Shape.RIM;
        rim.texture = WISP;
        rim.width = 0.16;
        rim.alpha *= 0.7f;
        rim.start += 0.15;
        rim.phase += 1.5;
        SWINGS.add(rim);
        for (int i = 0; i < wisps; i++) {
            Swing w = main.copy();
            w.texture = WISP;
            w.band = 0.07 + 0.06 * random.nextDouble();
            w.radiusFactor = 0.9 + 0.09 * random.nextDouble();
            w.start += 0.2 + random.nextDouble();
            w.tail = main.tail * (0.5 + 0.35 * random.nextDouble());
            w.alpha *= 0.6f + 0.35f * random.nextFloat();
            w.drift = 2.0 + 1.5 * random.nextDouble();
            w.normalOffset += (random.nextDouble() - 0.5) * 0.3;
            w.phase += 5.0 + i;
            SWINGS.add(w);
        }
    }

    // ---- Dibujo

    @SubscribeEvent
    static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || SWINGS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double now = FxClock.now();
        Vec3 camera = event.getCamera().getPosition();
        boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
        int localId = mc.player != null ? mc.player.getId() : -1;

        Iterator<Swing> iterator = SWINGS.iterator();
        while (iterator.hasNext()) {
            Swing s = iterator.next();
            double age = HitStop.localTime(s.owner, now) - s.start;
            if (level.getEntity(s.owner) == null || age > s.life() + 1.0) {
                iterator.remove();
            }
        }
        if (SWINGS.isEmpty()) {
            return;
        }
        PoseStack poseStack = event.getPoseStack() != null ? event.getPoseStack() : new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        // Una pasada por textura (así se dibujan juntas las que comparten textura)
        for (ResourceLocation texture : ALL_TEXTURES) {
            VertexConsumer buffer = null;
            for (Swing s : SWINGS) {
                if (s.texture != texture) {
                    continue;
                }
                double age = HitStop.localTime(s.owner, now) - s.start;
                Entity owner = level.getEntity(s.owner);
                if (age <= 0.0 || owner == null) {
                    continue;
                }
                if (s.strike != null) {
                    aimAt(s, owner);
                }
                if (buffer == null) {
                    buffer = buffers.getBuffer(FxRenderTypes.soft(texture));
                }
                float dim = firstPerson && s.owner == localId ? FIRST_PERSON_ALPHA : 1.0f;
                FxRenderTypes.shade = light(level, owner);
                Vec3 origin = owner.getPosition(partialTick);
                poseStack.pushPose();
                poseStack.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
                Matrix4f matrix = poseStack.last().pose();
                switch (s.shape) {
                    case ARC -> drawArc(buffer, matrix, s, age, dim);
                    case RIM -> drawRim(buffer, matrix, s, age, dim, camera.subtract(origin));
                    case LINE -> drawLine(buffer, matrix, s, age, dim, camera.subtract(origin));
                }
                poseStack.popPose();
            }
            if (buffer != null) {
                buffers.endBatch(FxRenderTypes.soft(texture));
            }
        }

        // Las ondas en la punta de las estocadas y los puñetazos
        VertexConsumer ringBuffer = null;
        for (Swing s : SWINGS) {
            if (s.shape != Shape.LINE || s.ring <= 0.0) {
                continue;
            }
            double ringAge = HitStop.localTime(s.owner, now) - s.start - s.duration;
            Entity owner = level.getEntity(s.owner);
            if (ringAge < 0.0 || ringAge > RING_TICKS || owner == null) {
                continue;
            }
            if (ringBuffer == null) {
                ringBuffer = buffers.getBuffer(FxRenderTypes.soft(RING));
            }
            float dim = firstPerson && s.owner == localId ? FIRST_PERSON_ALPHA : 1.0f;
            FxRenderTypes.shade = light(level, owner);
            Vec3 origin = owner.getPosition(partialTick);
            poseStack.pushPose();
            poseStack.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
            drawRing(ringBuffer, poseStack.last().pose(), s, ringAge / RING_TICKS, dim);
            poseStack.popPose();
        }
        if (ringBuffer != null) {
            buffers.endBatch(FxRenderTypes.soft(RING));
        }
        FxRenderTypes.shade = 1.0f;
    }

    // ---- Qué trozo del recorrido se ve: de la cola (tailTime) a la punta (headTime), en ticks desde que empieza el recorrido

    private static double headTime(Swing s, double age) {
        return Math.min(age, s.duration);
    }

    private static double tailTime(Swing s, double age) {
        if (age <= s.duration) {
            return Math.max(0.0, age - s.tail);
        }
        double atEnd = Math.max(0.0, s.duration - s.tail);
        return Math.min(s.duration, atEnd + RETRACT * (age - s.duration));
    }

    // Opacidad general: entera mientras el arma se mueve y luego se disipa
    private static float fadeAll(Swing s, double age) {
        return age <= s.duration ? 1.0f : 1.0f - (float) smooth((age - s.duration) / s.fade);
    }

    // Opacidad de un trozo: la punta entra suave y la cola se va apagando (la textura también se apaga hacia la cola)
    private static float alphaAt(Swing s, float dim, float fade, double fromHead, float u) {
        float headSoft = (float) (0.15 + 0.85 * smooth(fromHead / HEAD_SOFT_TICKS));
        return s.alpha * dim * fade * headSoft * (1.0f - 0.55f * u);
    }

    // Los ejes del arco: a (0°), b (90°), su normal n y el centro c, como {ax, ay, az, bx, by, bz, nx, ny, nz, cx, cy, cz}
    private static double[] basis(Swing s) {
        double yaw = Math.toRadians(s.yaw);
        // Delante y a la izquierda (en Minecraft, mirando con "yaw", delante es (-sen, cos) y la izquierda (cos, sen))
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double lx = Math.cos(yaw);
        double lz = Math.sin(yaw);
        double[] b = new double[12];
        b[0] = fx;
        b[1] = 0.0;
        b[2] = fz;
        if (s.vertical) {
            // El plano vertical, girado "tilt" grados a la izquierda alrededor del eje de arriba
            double turn = Math.toRadians(s.tilt);
            b[0] = fx * Math.cos(turn) + lx * Math.sin(turn);
            b[2] = fz * Math.cos(turn) + lz * Math.sin(turn);
            b[3] = 0.0;
            b[4] = 1.0;
            b[5] = 0.0;
            b[6] = lx * Math.cos(turn) - fx * Math.sin(turn);
            b[7] = 0.0;
            b[8] = lz * Math.cos(turn) - fz * Math.sin(turn);
        } else {
            double tilt = Math.toRadians(s.tilt);
            b[3] = lx * Math.cos(tilt);
            b[4] = Math.sin(tilt);
            b[5] = lz * Math.cos(tilt);
            b[6] = -lx * Math.sin(tilt);
            b[7] = Math.cos(tilt);
            b[8] = -lz * Math.sin(tilt);
        }
        b[9] = lx * s.side + fx * s.forward + b[6] * s.normalOffset;
        b[10] = s.height + b[7] * s.normalOffset;
        b[11] = lz * s.side + fz * s.forward + b[8] * s.normalOffset;
        return b;
    }

    // Dónde está la línea del arma (de dentro a fuera) cuando el recorrido iba por "t", tras "airAge" ticks en el aire:
    // {xIn, yIn, zIn, xOut, yOut, zOut}
    private static double[] arcPoints(Swing s, double[] b, double t, double airAge, int k) {
        double p = Mth.clamp(t / s.duration, 0.0, 1.0);
        double phi = Math.toRadians(s.from + (s.to - s.from) * ease(s.ease, p));
        double cos = Math.cos(phi);
        double sin = Math.sin(phi);
        double dx = b[0] * cos + b[3] * sin;
        double dy = b[1] * cos + b[4] * sin;
        double dz = b[2] * cos + b[5] * sin;
        // Radio de fuera (elipse en los barridos), con un temblor suave a lo largo del arco: nunca un círculo perfecto
        double reach = outerAt(s, cos, sin);
        double wobble = 0.5 + 0.5 * Math.sin(phi * 3.0 + s.phase) * Math.sin(phi * 1.7 + s.phase * 2.0);
        reach *= 1.0 - 0.035 * wobble;
        double rOut;
        double rIn;
        if (s.band > 0.0) {
            double r = reach * s.radiusFactor;
            rOut = r + s.band * 0.5;
            rIn = r - s.band * 0.5;
        } else {
            rOut = reach;
            // La banda va del borde de fuera hacia dentro (como mucho su ancho, si lo tiene) y con el tiempo se estrecha hacia el
            // borde (queda el alcance a la vista)
            double start = s.bandWidth > 0.0 ? Math.max(s.inner, rOut - s.bandWidth) : s.inner;
            rIn = Mth.lerp(Math.min(0.5, 0.07 * airAge), start, rOut);
        }
        // El aire se la lleva: hacia fuera, un poco hacia arriba y ondulando a los lados del plano
        double out = 0.02 * s.drift * airAge;
        double rise = 0.012 * s.drift * airAge;
        double sway = Math.sin(airAge * 0.9 + s.phase + k * 0.35) * 0.012 * s.drift * airAge;
        double ox = b[9] + dx * out + b[6] * sway;
        double oy = b[10] + dy * out + b[7] * sway + rise;
        double oz = b[11] + dz * out + b[8] * sway;
        return new double[] { ox + dx * rIn, oy + dy * rIn, oz + dz * rIn, ox + dx * rOut, oy + dy * rOut, oz + dz * rOut };
    }

    // Un arco: la banda que barre el arma, de dentro (v = 0) a fuera (v = 1)
    private static void drawArc(VertexConsumer buffer, Matrix4f matrix, Swing s, double age, float dim) {
        double head = headTime(s, age);
        double tail = tailTime(s, age);
        float fade = fadeAll(s, age);
        if (head - tail < 1.0E-3 || fade <= 0.0f) {
            return;
        }
        double[] b = basis(s);
        double[] prev = null;
        float prevU = 0.0f;
        float prevAlpha = 0.0f;
        for (int k = 0; k <= SAMPLES; k++) {
            double t = head - (head - tail) * k / SAMPLES;
            double[] point = arcPoints(s, b, t, age - t, k);
            float u = (float) k / SAMPLES;
            float alpha = alphaAt(s, dim, fade, head - t, u);
            if (prev != null) {
                FxRenderTypes.vertex(buffer, matrix, prev[0], prev[1], prev[2], prevU, 0.0f, s.color, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, prev[3], prev[4], prev[5], prevU, 1.0f, s.color, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, point[3], point[4], point[5], u, 1.0f, s.color, alpha);
                FxRenderTypes.vertex(buffer, matrix, point[0], point[1], point[2], u, 0.0f, s.color, alpha);
            }
            prev = point;
            prevU = u;
            prevAlpha = alpha;
        }
    }

    // La hebra del borde: sigue el borde de fuera del arco, con su ancho siempre de cara a la cámara
    private static void drawRim(VertexConsumer buffer, Matrix4f matrix, Swing s, double age, float dim, Vec3 cameraLocal) {
        double head = headTime(s, age);
        double tail = tailTime(s, age);
        float fade = fadeAll(s, age);
        if (head - tail < 1.0E-3 || fade <= 0.0f) {
            return;
        }
        double[] b = basis(s);
        double[][] edge = new double[SAMPLES + 1][];
        double[] times = new double[SAMPLES + 1];
        for (int k = 0; k <= SAMPLES; k++) {
            times[k] = head - (head - tail) * k / SAMPLES;
            double[] point = arcPoints(s, b, times[k], age - times[k], k);
            edge[k] = new double[] { point[3], point[4], point[5] };
        }
        strip(buffer, matrix, s, edge, times, head, fade, dim, cameraLocal);
    }

    // Una racha recta, de cara a la cámara: la punta va de r0 a r1 y la cola se queda atrás
    private static void drawLine(VertexConsumer buffer, Matrix4f matrix, Swing s, double age, float dim, Vec3 cameraLocal) {
        double head = headTime(s, age);
        double tail = tailTime(s, age);
        float fade = fadeAll(s, age);
        if (head - tail < 1.0E-3 || fade <= 0.0f) {
            return;
        }
        double yaw = Math.toRadians(s.yaw - s.from);
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        // A la izquierda de la racha (en horizontal)
        double px = dz;
        double pz = -dx;
        double yawBody = Math.toRadians(s.yaw);
        double bx = Math.cos(yawBody) * s.side + px * s.offsetSide;
        double by = s.height + s.offsetUp;
        double bz = Math.sin(yawBody) * s.side + pz * s.offsetSide;
        double[][] points = new double[SAMPLES + 1][];
        double[] times = new double[SAMPLES + 1];
        for (int k = 0; k <= SAMPLES; k++) {
            double t = head - (head - tail) * k / SAMPLES;
            times[k] = t;
            double p = Mth.clamp(t / s.duration, 0.0, 1.0);
            double r = s.inner + (s.outer - s.inner) * ease(s.ease, p);
            double airAge = age - t;
            double sway = Math.sin(airAge * 1.1 + s.phase + k * 0.4) * 0.01 * s.drift * airAge;
            double along = r + 0.02 * s.drift * airAge;
            // Del hombro al punto apuntado: la altura cambia a lo largo de la racha
            double y = by + slope(s, r) + 0.01 * s.drift * airAge;
            points[k] = new double[] { bx + dx * along + px * sway, y, bz + dz * along + pz * sway };
        }
        strip(buffer, matrix, s, points, times, head, fade, dim, cameraLocal);
    }

    // Una tira de cara a la cámara que pasa por estos puntos (de la punta a la cola), con el ancho de la estela (más estrecha
    // hacia la cola). La textura va a lo largo (u) y a lo ancho (v)
    private static void strip(VertexConsumer buffer, Matrix4f matrix, Swing s, double[][] points, double[] times, double head,
            float fade, float dim, Vec3 cameraLocal) {
        int count = points.length;
        double[] prevA = null;
        double[] prevB = null;
        float prevU = 0.0f;
        float prevAlpha = 0.0f;
        for (int k = 0; k < count; k++) {
            double[] p = points[k];
            // Dirección de la tira en este punto (con los vecinos)
            double[] from = points[Math.max(0, k - 1)];
            double[] to = points[Math.min(count - 1, k + 1)];
            double tx = to[0] - from[0];
            double ty = to[1] - from[1];
            double tz = to[2] - from[2];
            double vx = cameraLocal.x - p[0];
            double vy = cameraLocal.y - p[1];
            double vz = cameraLocal.z - p[2];
            double sx = ty * vz - tz * vy;
            double sy = tz * vx - tx * vz;
            double sz = tx * vy - ty * vx;
            double length = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (length < 1.0E-7) {
                // Sin dirección (la estela aún no se ha movido): de lado
                sx = 0.0;
                sy = 1.0;
                sz = 0.0;
                length = 1.0;
            }
            float u = (float) k / (count - 1);
            double half = s.width * 0.5 * (1.0 - 0.45 * u) / length;
            double[] a = { p[0] - sx * half, p[1] - sy * half, p[2] - sz * half };
            double[] c = { p[0] + sx * half, p[1] + sy * half, p[2] + sz * half };
            float alpha = alphaAt(s, dim, fade, head - times[k], u);
            if (prevA != null) {
                FxRenderTypes.vertex(buffer, matrix, prevA[0], prevA[1], prevA[2], prevU, 0.0f, s.color, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, prevB[0], prevB[1], prevB[2], prevU, 1.0f, s.color, prevAlpha);
                FxRenderTypes.vertex(buffer, matrix, c[0], c[1], c[2], u, 1.0f, s.color, alpha);
                FxRenderTypes.vertex(buffer, matrix, a[0], a[1], a[2], u, 0.0f, s.color, alpha);
            }
            prevA = a;
            prevB = c;
            prevU = u;
            prevAlpha = alpha;
        }
    }

    // La onda de aire en la punta de una racha: un anillo de cara a la dirección del golpe que se abre y se desvanece
    private static void drawRing(VertexConsumer buffer, Matrix4f matrix, Swing s, double progress, float dim) {
        double yaw = Math.toRadians(s.yaw - s.from);
        double dx = -Math.sin(yaw);
        double dz = Math.cos(yaw);
        double px = dz;
        double pz = -dx;
        double yawBody = Math.toRadians(s.yaw);
        double cx = Math.cos(yawBody) * s.side + dx * s.outer;
        double cy = s.height + slope(s, s.outer);
        double cz = Math.sin(yawBody) * s.side + dz * s.outer;
        double grow = 1.0 - (1.0 - progress) * (1.0 - progress);
        double size = s.ring * (0.4 + 0.75 * grow) * 0.5;
        float alpha = s.alpha * dim * (float) Math.pow(1.0 - progress, 1.3);
        // Los dos ejes del anillo: el de lado (horizontal) y el de arriba
        FxRenderTypes.vertex(buffer, matrix, cx - px * size, cy - size, cz - pz * size, 0.0f, 0.0f, s.color, alpha);
        FxRenderTypes.vertex(buffer, matrix, cx + px * size, cy - size, cz + pz * size, 1.0f, 0.0f, s.color, alpha);
        FxRenderTypes.vertex(buffer, matrix, cx + px * size, cy + size, cz + pz * size, 1.0f, 1.0f, s.color, alpha);
        FxRenderTypes.vertex(buffer, matrix, cx - px * size, cy + size, cz - pz * size, 0.0f, 1.0f, s.color, alpha);
    }

    // Cuánto sube (o baja) una racha recta a "r" bloques: de su altura de salida (el hombro) a la de la punta (el punto apuntado)
    private static double slope(Swing s, double r) {
        if (Double.isNaN(s.endHeight) || s.outer - s.inner < 1.0E-3) {
            return 0.0;
        }
        return (s.endHeight - s.height) * Mth.clamp((r - s.inner) / (s.outer - s.inner), 0.0, 1.0);
    }

    // Radio de fuera en una dirección del arco: fijo o, en los barridos, el de la elipse (corta al frente, larga a los lados;
    // lo que queda detrás usa el de los lados)
    private static double outerAt(Swing s, double cos, double sin) {
        if (s.sweepForward <= 0.0 || s.vertical) {
            return s.outer;
        }
        double f = Math.max(0.0, cos) / s.sweepForward;
        double side = sin / s.sweepSide;
        double sum = f * f + side * side;
        return sum < 1.0E-6 ? s.sweepSide : 1.0 / Math.sqrt(sum);
    }

    private static double ease(Ease ease, double p) {
        return switch (ease) {
            case LINEAR -> p;
            case IN -> p * p;
            case OUT -> 1.0 - (1.0 - p) * (1.0 - p);
            case IN_OUT -> p * p * (3.0 - 2.0 * p);
        };
    }

    // 0 a 1 con una curva suave (0 por debajo de 0 y 1 por encima de 1)
    private static double smooth(double x) {
        double t = Mth.clamp(x, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    // La luz que le da a las estelas de alguien (1 = sin contarla: ajuste)
    private static float light(ClientLevel level, Entity owner) {
        return Config.TRAIL_LIGHTING.get() ? WorldLight.of(level, owner) : 1.0f;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        SWINGS.clear();
        WorldLight.clear();
    }
}
