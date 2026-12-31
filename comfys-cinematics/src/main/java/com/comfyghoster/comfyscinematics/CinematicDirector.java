package com.comfyghoster.comfyscinematics;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// El director: lleva el estado de todo (esperando el terreno -> pantalla de carga -> cinemática -> nada) y mueve la cámara.
// - Al entrar a un mundo, espera a que Minecraft termine de recibir el terreno (su pantalla "Cargando terreno") y SOLO entonces
//   pone nuestra pantalla de carga: negro y "Cargando..". Se queda unos instantes (minLoadingTicks) hasta que el mundo y sus
//   chunks estén dibujados, para que la cinemática no se entrecorte, y entonces arranca.
// - La cámara es una entidad invisible (solo en tu ordenador) que se mueve CADA FOTOGRAMA (no cada tick) siguiendo un camino
//   suave: por eso no va a saltos. Mientras la cámara no es tu personaje, él no se mueve ni recibe órdenes.
// - Todo el rato, la pantalla (CinematicOverlay) se dibuja ENCIMA de todo y ScreenGuard guarda las ventanas de otros mods para
//   enseñarlas cuando acaba
public final class CinematicDirector {
    public enum State { IDLE, WAIT_TERRAIN, LOADING, PLAYING, RESPAWN_WAIT, FALLING, LANDED, GETUP, RUSH }

    // La interfaz se esconde una sola vez por secuencia (carga + cinemática, o muerte + reaparición) y se devuelve como estaba
    private static boolean guiHiddenByUs;
    // Tras la cinemática de la muerte: se reaparece solo y se espera al jugador nuevo
    private static net.minecraft.world.entity.player.Player deadPlayer;
    private static int respawnWait;

    // ---- La caída del cielo de la primera vez que se entra a un mundo: cae en pose de estrella (puede moverse mientras cae), aterriza,
    // queda tumbado, se levanta y la cámara se acerca hasta su cabeza. Lo dispara el servidor (FirstFallServer: sube al jugador al cielo
    // y avisa con StartFallPayload) y es el jugador de verdad el que cae (invulnerable mientras dura): así su aterrizaje y su sonido
    // (Comfy's Movements y Comfy's Voice) son los reales, y los demás lo ven en tiempo real. Fases: FALLING (cayendo, con varios planos
    // y subtítulos), LANDED (tumbado), GETUP (levantándose) y RUSH (la cámara se mete en su cabeza y se le devuelve el control)
    private static StartFallPayload pendingFall;
    private static boolean fallTeleported;
    private static int fallWait;
    private static int landedTicks;
    private static int getUpTicks;
    private static int rushTicks;
    private static int readyStreak;
    // Comfy's Tales está haciendo (o hizo) su entrada al mundo: nuestra cinemática va justo después
    private static boolean talesEntry;
    // Inclinación de lado de la cámara (grados) en este fotograma
    private static double roll;
    private static Vec3 landSpot = Vec3.ZERO;
    private static float landYaw;
    private static float landPitch;
    private static Vec3 lastCameraPos = Vec3.ZERO;
    private static Vec3 lastCameraLook = Vec3.ZERO;
    private static double steerX;
    private static double steerZ;
    private static final double FALL_SPEED = 2.6;
    private static final double FALL_RAMP = 0.09;
    // Cuánto puede moverse de lado mientras cae (bloques por tick)
    private static final double STEER_SPEED = 0.6;
    private static final int LIE_TICKS = 46;
    private static final int RUSH_TICKS = 28;
    // Cada cuántos ticks cambia el plano mientras cae
    private static final int SHOT_TICKS = 34;
    // En qué tick de la caída sale cada frase
    private static final int[] LINE_TICKS = { 8, 34, 60, 86, 112 };
    private static final int LINE_DURATION_TICKS = 60;
    private static State state = State.IDLE;
    private static Cinematic current;
    private static long playTicks;
    private static int loadingTicks;
    private static boolean joinPending;
    private static ArmorStand camera;
    private static boolean oldHideGui;
    private static float lastYaw;
    private static double fovScale = 1.0;
    // Para cortar la de la horda si te hacen daño
    private static float healthAtStart;
    // La vista (primera o tercera persona) que había antes de la cinemática. Mientras se ve, la cámara de Minecraft va en "primera
    // persona" (si no, Minecraft la echaría 4 bloques hacia atrás de nuestra cámara invisible); al acabar se devuelve la de antes
    private static CameraType typeBefore;
    // La vista a la que se vuela al acabar la secuencia de entrar al mundo: la que el jugador tenía la última vez (Comfy's Camera)
    private static String handoffView;
    // Campo de visión del último plano de la caída (para el traspaso)
    private static double lastFov = 1.0;
    private static final CinematicOverlay OVERLAY = new CinematicOverlay();

    private CinematicDirector() {
    }

    public static State state() {
        return state;
    }

    public static boolean blocking() {
        return state != State.IDLE;
    }

    public static Cinematic current() {
        return current;
    }

    // Tiempo de la cinemática (ticks, con la fracción del fotograma), o -1 si no hay
    public static double time(float partial) {
        boolean falling = isFallState();
        if (state == State.FALLING && !fallTeleported) {
            return -1.0;
        }
        return state == State.PLAYING || falling ? playTicks + partial : -1.0;
    }

    private static boolean isFallState() {
        return state == State.FALLING || state == State.LANDED || state == State.GETUP || state == State.RUSH;
    }

    // Lo recibe el cliente cuando el servidor lo sube al cielo para la caída (ver FirstFallServer)
    static void onFallStart(StartFallPayload payload) {
        pendingFall = payload;
    }

    private static void sendStage(int mode) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(new FallStagePayload(mode));
    }

    // Pone una pose de la caída (a ti y, por el servidor, a los demás)
    private static void setPose(LocalPlayer player, int mode) {
        FallPose.apply(player, mode);
        sendStage(mode);
    }

    // Cuánto asoman las franjas negras (1 = del todo, 0 = fuera): al acabar la cinemática de la caída se retiran despacio
    public static double barOpenness() {
        if (state == State.RUSH) {
            return Mth.clamp(1.0 - (rushTicks - (rushLength() - 14)) / 14.0, 0.0, 1.0);
        }
        return 1.0;
    }

    // Lo que dura el final de la caída: con Comfy's Camera solo se retiran las franjas (luego vuela Camera); sin ella, el lanzamiento
    // a la cabeza de siempre
    private static int rushLength() {
        return CameraCompat.available() ? 14 : RUSH_TICKS;
    }

    // ---- Entrar al mundo
    @SubscribeEvent
    static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft mc = Minecraft.getInstance();
        reset(mc);
        if (Config.JOIN_CINEMATIC.get()) {
            joinPending = true;
            state = State.WAIT_TERRAIN;
        }
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        pendingFall = null;
        reset(Minecraft.getInstance());
        ScreenGuard.clear();
    }

    // Empieza una cinemática (la de la horda la pide HordeWatcher). false si ya hay una
    public static boolean play(Cinematic cinematic) {
        Minecraft mc = Minecraft.getInstance();
        if (state == State.PLAYING || state == State.WAIT_TERRAIN || mc.player == null) {
            return false;
        }
        current = cinematic;
        playTicks = 0;
        lastYaw = Float.NaN;
        healthAtStart = mc.player.getHealth();
        hideGui(mc);
        // (tras la muerte hay un jugador nuevo: la cámara vieja ya no sirve)
        camera = null;
        takeCamera(mc);
        state = State.PLAYING;
        mc.setOverlay(OVERLAY);
        return true;
    }

    // Cambia la cinemática en marcha por otra SIN devolver la cámara al jugador ni enseñar la interfaz: la del teletransporte espera
    // tapada por la luz a que llegue el terreno y entonces pasa al vuelo (TeleportFx). false si no hay ninguna en marcha
    static boolean switchTo(Cinematic next) {
        if (state != State.PLAYING || camera == null || current == null) {
            return false;
        }
        current = next;
        playTicks = 0;
        lastYaw = Float.NaN;
        return true;
    }

    private static void takeCamera(Minecraft mc) {
        if (camera == null) {
            camera = new ArmorStand(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ());
            camera.setInvisible(true);
        }
        // Se guarda la vista del jugador (una sola vez por secuencia: la muerte y la reaparición son dos cinemáticas seguidas) y la
        // cámara de Minecraft pasa a "primera persona" mientras dure: así se ve exactamente desde nuestra cámara invisible
        if (typeBefore == null) {
            typeBefore = mc.options.getCameraType();
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        placeAtPlayer(mc);
        mc.setCameraEntity(camera);
    }

    // La cámara en la vista normal del jugador (para el momento de espera y para el traspaso al final)
    private static void placeAtPlayer(Minecraft mc) {
        LocalPlayer p = mc.player;
        setCamera(p.getEyePosition(), p.getYRot(), p.getXRot());
    }

    private static void setCamera(Vec3 eye, float yaw, float pitch) {
        double y = eye.y - camera.getEyeHeight();
        camera.setPos(eye.x, y, eye.z);
        camera.xo = camera.xOld = eye.x;
        camera.yo = camera.yOld = y;
        camera.zo = camera.zOld = eye.z;
        // (en las criaturas, Minecraft toma la dirección de la cabeza para la cámara)
        camera.setYRot(yaw);
        camera.yRotO = yaw;
        camera.setYHeadRot(yaw);
        camera.yHeadRotO = yaw;
        camera.setYBodyRot(yaw);
        camera.yBodyRotO = yaw;
        camera.setXRot(pitch);
        camera.xRotO = pitch;
    }

    // Acaba la cinemática (o la omiten): la cámara vuelve al jugador, vuelve la interfaz y se enseñan las ventanas guardadas
    public static void finish() {
        Minecraft mc = Minecraft.getInstance();
        boolean wasPlaying = state == State.PLAYING;
        // Dónde acabó la cámara (para que el traspaso de Comfy's Camera salga justo de ahí)
        boolean fromCamera = camera != null && mc.player != null && mc.player.isAlive() && mc.getCameraEntity() == camera;
        Vec3 from = fromCamera ? camera.getEyePosition() : null;
        float fromYaw = fromCamera ? camera.getYRot() : 0.0f;
        float fromPitch = fromCamera ? camera.getXRot() : 0.0f;
        float fromRoll = (float) roll;
        double fromFov = fovScale;
        String target = handoffView != null ? handoffView : typeBefore != null ? typeBefore.name() : null;
        // (aquí la cámara vuelve al jugador y se devuelve la vista de antes)
        reset(mc);
        if (target != null && mc.player != null) {
            handOff(mc, fromCamera, from, fromYaw, fromPitch, fromRoll, fromFov, target);
        }
        if (wasPlaying) {
            ComfysCinematics.LOGGER.info("Cinematic finished");
        }
        ScreenGuard.release();
    }

    // El traspaso al jugador: con Comfy's Camera, la cámara vuela suave (como un dron, sin tirones) desde la última toma hasta su vista:
    // sus ojos (y entonces primera persona, sin salto) o el hombro de la tercera persona. Sin Camera, se pone la vista directamente
    private static void handOff(Minecraft mc, boolean fromCamera, Vec3 from, float yaw, float pitch, float roll, double fov, String target) {
        if (fromCamera) {
            double distance = from.distanceTo(mc.player.getEyePosition());
            // Más lejos, algo más largo (entre 0,7 y 2 segundos)
            int ticks = (int) Mth.clamp(14 + distance * 4.0, 14, 40);
            if (CameraCompat.begin(from.x, from.y, from.z, yaw, pitch, roll, fov, target, ticks)) {
                return;
            }
        }
        try {
            mc.options.setCameraType(CameraType.valueOf(target));
        } catch (IllegalArgumentException e) {
            // (un nombre raro: se queda la vista que haya)
        }
    }

    private static void hideGui(Minecraft mc) {
        if (!guiHiddenByUs) {
            oldHideGui = mc.options.hideGui;
            guiHiddenByUs = true;
        }
        mc.options.hideGui = true;
    }

    // ---- Morir: en vez de la ventana de "Reaparecer / salir al menú", una cinemática, reaparecer solo y otra cinemática.
    // Lo llama ScreenGuard al ver que Minecraft va a abrir la pantalla de muerte. Devuelve true si nos encargamos (entonces la
    // pantalla de muerte se cancela). En modo extremo (hardcore) no: ahí la pantalla de muerte es parte del juego
    static boolean handleDeath() {
        Minecraft mc = Minecraft.getInstance();
        // Se entra a un mundo con el jugador YA MUERTO (se guardó muerto): la cinemática de entrada esperaba el terreno y retenía la
        // ventana de morir en cada tick, y el juego se quedaba para siempre en "Generando terreno". Se cancela la entrada y la ventana
        // de "Has muerto" se abre como siempre
        if (state == State.WAIT_TERRAIN || state == State.LOADING) {
            ComfysCinematics.LOGGER.info("Joined the world dead: skipping the join cinematic so the death screen can open");
            finish();
            return false;
        }
        if (!Config.DEATH_CINEMATIC.get() || mc.player == null || mc.level == null || mc.level.getLevelData().isHardcore()
                || state == State.WAIT_TERRAIN || state == State.LOADING || state == State.RESPAWN_WAIT
                || (state == State.PLAYING && current != null && current.id().equals("death"))) {
            return state == State.RESPAWN_WAIT || (state == State.PLAYING && current != null && current.id().equals("death"));
        }
        if (state == State.PLAYING) {
            // una cinemática en marcha (la de la horda): se corta en seco
            state = State.IDLE;
        }
        return play(Cinematics.death(mc.player.position(), mc.player.getYRot(), mc.player.getXRot()));
    }

    // Acabó la cinemática de la muerte: se reaparece y se espera (en negro) al jugador nuevo
    private static void beginRespawn(Minecraft mc) {
        deadPlayer = mc.player;
        respawnWait = 0;
        current = null;
        state = State.RESPAWN_WAIT;
        mc.player.respawn();
    }

    private static void reset(Minecraft mc) {
        if (isFallState()) {
            if (mc.player != null) {
                FallPose.apply(mc.player, 0);
            }
            sendStage(0);
        }
        fallTeleported = false;
        readyStreak = 0;
        if (guiHiddenByUs) {
            mc.options.hideGui = oldHideGui;
            guiHiddenByUs = false;
        }
        deadPlayer = null;
        if (mc.player != null && mc.getCameraEntity() == camera) {
            mc.setCameraEntity(mc.player);
        }
        // La vista de antes de la cinemática (si al acabar hay traspaso, Comfy's Camera la cambia después)
        if (typeBefore != null) {
            mc.options.setCameraType(typeBefore);
            typeBefore = null;
        }
        handoffView = null;
        lastFov = 1.0;
        if (mc.getOverlay() == OVERLAY) {
            mc.setOverlay(null);
        }
        state = State.IDLE;
        current = null;
        camera = null;
        joinPending = false;
        loadingTicks = 0;
        fovScale = 1.0;
        roll = 0.0;
        talesEntry = false;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        switch (state) {
            case WAIT_TERRAIN -> {
                // Comfy's Tales hace su entrada (carga con portal, cruce y destello, en primera persona): se espera sin tapar nada
                // (solo se esconde la interfaz) y, al acabar, el terreno ya está listo y la cinemática arranca desde los ojos
                if (TalesCompat.entryActive()) {
                    talesEntry = true;
                    hideGui(mc);
                    return;
                }
                if (talesEntry && !(mc.screen instanceof ReceivingLevelScreen) && !(mc.screen instanceof ProgressScreen)
                        && !TalesCompat.creatingCharacter()) {
                    talesEntry = false;
                    joinPending = false;
                    state = State.IDLE;
                    if (pendingFall != null && startFirstFall(mc)) {
                        return;
                    }
                    if (play(Cinematics.joinWorldAfterTales(mc.player.position(), mc.player.getYRot(), mc.player.getXRot(),
                            CameraCompat.available()))) {
                        // al acabar, la cámara vuela a la vista que tenía el jugador la última vez (Comfy's Camera)
                        handoffView = CameraCompat.takeSavedView();
                        ThoughtsCompat.joinWorld();
                    } else {
                        finish();
                    }
                    return;
                }
                // Minecraft sigue con su pantalla de "cargando terreno": cuando se cierra, empieza la nuestra. Y si es un mundo nuevo, después
                // de crear el personaje (Comfy's Tales)
                if (!talesEntry && !(mc.screen instanceof ReceivingLevelScreen) && !(mc.screen instanceof ProgressScreen)
                        && !TalesCompat.creatingCharacter()) {
                    state = State.LOADING;
                    loadingTicks = 0;
                    hideGui(mc);
                    takeCamera(mc);
                    mc.setOverlay(OVERLAY);
                }
            }
            case LOADING -> {
                loadingTicks++;
                placeAtPlayer(mc);
                // Se espera (en negro) a que el terreno esté cargado y dibujado: lo que tarde, tarda
                if (terrainReady(mc, loadingTicks) && mc.screen == null) {
                    LocalPlayer p = mc.player;
                    joinPending = false;
                    if (pendingFall != null && startFirstFall(mc)) {
                        return;
                    }
                    Cinematic cinematic = Cinematics.joinWorld(p.position(), p.getYRot(), p.getXRot(), CameraCompat.available());
                    state = State.IDLE;
                    if (!play(cinematic)) {
                        finish();
                        return;
                    }
                    handoffView = CameraCompat.takeSavedView();
                    // la voz de entrada al mundo de Comfy's Thoughts suena mientras se ve la cinemática
                    ThoughtsCompat.joinWorld();
                }
            }
            case PLAYING -> {
                playTicks++;
                boolean skip = current.skippable() && playTicks > 20 && (isDown(mc, 32) || isDown(mc, 256));
                // (la de la horda y la del teletransporte se cortan si te hacen daño: no te pueden pegar sin que lo veas)
                boolean hurt = (current.id().equals("horde") || Cinematics.isTeleport(current)) && mc.player.getHealth() < healthAtStart;
                if (skip || hurt || playTicks >= current.lengthTicks()) {
                    if (current.id().equals("death")) {
                        beginRespawn(mc);
                    } else {
                        finish();
                    }
                }
            }
            case FALLING, LANDED, GETUP, RUSH -> tickFall(mc);
            case RESPAWN_WAIT -> {
                // El jugador nuevo ya existe y vive: se espera a que su mundo esté dibujado y empieza la cinemática de reaparecer
                respawnWait++;
                // Con nuestra pantalla encima, Minecraft no actualiza su "cargando terreno" y no se cerraría nunca: se hace aquí
                if (mc.screen instanceof ReceivingLevelScreen loading) {
                    loading.tick();
                    // si aun así no se cierra, se cierra aquí (el mundo se sigue cargando por detrás de la pantalla negra)
                    if (respawnWait >= 25 && mc.player != deadPlayer && mc.player.isAlive()) {
                        mc.setScreen(null);
                    }
                }
                if (mc.player != deadPlayer && mc.player.isAlive()) {
                    if (terrainReady(mc, respawnWait) && mc.screen == null) {
                        LocalPlayer p = mc.player;
                        state = State.IDLE;
                        if (play(Cinematics.respawn(p.position(), p.getYRot(), p.getXRot()))) {
                            ThoughtsCompat.respawn();
                        } else {
                            finish();
                        }
                    }
                } else if (respawnWait > 1200) {
                    // algo falló: se devuelve el control
                    finish();
                }
            }
            default -> {
                // El servidor subió al jugador al cielo y el aviso llegó tarde (la carga ya había acabado): la caída empieza ya
                if (pendingFall != null && state == State.IDLE && mc.screen == null) {
                    startFirstFall(mc);
                }
            }
        }
    }

    // ¿Ya está cargado el terreno? Un porcentaje de los chunks de alrededor cargados (terrainReadyPercent) y todo lo cargado ya dibujado, durante
    // unos ticks seguidos. Nunca por segundos fijos (solo un mínimo y un máximo de seguridad): que tarde lo que tenga que tardar
    private static boolean terrainReady(Minecraft mc, int waited) {
        if (waited >= Config.LOADING_TIMEOUT_SECONDS.get() * 20) {
            return true;
        }
        int radius = mc.options.getEffectiveRenderDistance();
        double expected = (2.0 * radius + 1.0) * (2.0 * radius + 1.0);
        boolean enough = mc.level.getChunkSource().getLoadedChunksCount() >= expected * Config.TERRAIN_READY_PERCENT.get() / 100.0;
        boolean drawn = mc.levelRenderer.hasRenderedAllSections();
        readyStreak = enough && drawn ? readyStreak + 1 : 0;
        return waited >= Config.MIN_LOADING_TICKS.get() && readyStreak >= 5;
    }

    // Empieza la cinemática de la caída (el servidor ya subió al jugador al cielo): false si no se pudo (entonces, la cinemática normal)
    private static boolean startFirstFall(Minecraft mc) {
        LocalPlayer p = mc.player;
        StartFallPayload start = pendingFall;
        if (p == null || start == null) {
            return false;
        }
        pendingFall = null;
        landSpot = new Vec3(start.x(), start.y(), start.z());
        landYaw = start.yaw();
        landPitch = start.pitch();
        if (state == State.IDLE) {
            // (el aviso llegó tarde: nada la había preparado)
            hideGui(mc);
            takeCamera(mc);
            mc.setOverlay(OVERLAY);
        }
        current = new Cinematic("first_fall", java.util.List.of(new Keyframe(0, 0, 0, 0, 0, 0, 0, 1.0), new Keyframe(1.0E7, 0, 0, 0, 0, 0, 0, 1.0)),
                true, 14, 0, false, landSpot, landYaw);
        playTicks = 0;
        fallWait = 0;
        fallTeleported = false;
        steerX = 0.0;
        steerZ = 0.0;
        lastYaw = Float.NaN;
        state = State.FALLING;
        // al acabar, la cámara vuela a la vista que tenía el jugador la última vez (Comfy's Camera)
        handoffView = CameraCompat.takeSavedView();
        return true;
    }

    // Cada tick de la caída, el tiempo tumbado, el levantarse y el acercamiento a la cabeza
    private static void tickFall(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!p.isAlive()) {
            finish();
            return;
        }
        switch (state) {
            case FALLING -> {
                if (!fallTeleported) {
                    // Esperando a que el servidor lo suba al cielo (todo sigue en negro)
                    if (p.getY() > landSpot.y + 30.0) {
                        fallTeleported = true;
                        playTicks = 0;
                        setPose(p, 1);
                    } else if (++fallWait > 200) {
                        finish();
                    }
                    return;
                }
                playTicks++;
                // Cae rápido (se acelera al empezar) y se puede mover mientras cae: las teclas de andar lo empujan de lado, respecto a la
                // cámara (adelante = alejándose de ella)
                double fall = -Math.min(FALL_SPEED, FALL_RAMP * playTicks + 0.05);
                float camYaw = Float.isNaN(lastYaw) ? landYaw : lastYaw;
                double yawRad = camYaw * Mth.DEG_TO_RAD;
                double forward = (mc.options.keyUp.isDown() ? 1.0 : 0.0) - (mc.options.keyDown.isDown() ? 1.0 : 0.0);
                double right = (mc.options.keyRight.isDown() ? 1.0 : 0.0) - (mc.options.keyLeft.isDown() ? 1.0 : 0.0);
                double wantX = -Math.sin(yawRad) * forward - Math.cos(yawRad) * right;
                double wantZ = Math.cos(yawRad) * forward - Math.sin(yawRad) * right;
                double length = Math.sqrt(wantX * wantX + wantZ * wantZ);
                if (length > 1.0) {
                    wantX /= length;
                    wantZ /= length;
                }
                steerX += (wantX * STEER_SPEED - steerX) * 0.18;
                steerZ += (wantZ * STEER_SPEED - steerZ) * 0.18;
                // (con la cámara fuera del jugador, Minecraft no le aplica su física: se le mueve aquí, con colisiones, y sigue enviando su
                // posición al servidor. Y se actualiza su posición anterior: si no, se dibuja con la de hace muchos ticks y se queda atrás)
                p.setOldPosAndRot();
                p.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(steerX, fall, steerZ));
                p.setDeltaMovement(steerX, fall, steerZ);
                for (int i = 0; i < LINE_TICKS.length; i++) {
                    if (playTicks == LINE_TICKS[i]) {
                        ThoughtsCompat.say(Component.translatable("comfyscinematics.fall." + (i + 1)), LINE_DURATION_TICKS);
                    }
                }
                if (playTicks > 15 && p.onGround()) {
                    // Aterriza: queda tumbado. El sonido de la caída alta lo pone Comfy's Voice con el aterrizaje
                    state = State.LANDED;
                    landedTicks = 0;
                    setPose(p, 2);
                } else if (playTicks > 20 * 60) {
                    finish();
                }
            }
            case LANDED -> {
                playTicks++;
                if (++landedTicks >= LIE_TICKS) {
                    state = State.GETUP;
                    getUpTicks = 0;
                    setPose(p, 3);
                }
            }
            case GETUP -> {
                playTicks++;
                if (++getUpTicks >= FallPose.GET_UP_TICKS) {
                    state = State.RUSH;
                    rushTicks = 0;
                    setPose(p, 0);
                }
            }
            case RUSH -> {
                playTicks++;
                if (++rushTicks >= rushLength()) {
                    finish();
                }
            }
            default -> {
            }
        }
    }

    // La cámara de la caída en cada fotograma. Cayendo, VARIOS PLANOS que cambian cada pocos ticks (general orbitando, desde abajo mirando
    // hacia arriba, de lado, desde arriba mirando al suelo y primer plano de la cara); tumbado, un plano bajo que se acerca; levantándose,
    // un plano medio que gira; y al final se acerca acelerando hasta su cabeza (justo donde está la vista normal)
    private static void frameFall(Minecraft mc, float partial) {
        LocalPlayer p = mc.player;
        // La posición del jugador en este fotograma, interpolada igual que se dibuja su cuerpo
        Vec3 pos = new Vec3(Mth.lerp((double) partial, p.xo, p.getX()), Mth.lerp((double) partial, p.yo, p.getY()),
                Mth.lerp((double) partial, p.zo, p.getZ()));
        if (state == State.RUSH && CameraCompat.available()) {
            // Con Comfy's Camera: el último plano se queda quieto mientras se retiran las franjas, y luego Camera vuela hasta la vista
            // del jugador (sus ojos o el hombro: la que tenía la última vez)
            fovScale = lastFov;
            aimCamera(lastCameraPos, lastCameraLook);
            return;
        }
        if (state == State.RUSH) {
            double s = Mth.clamp((rushTicks + partial) / RUSH_TICKS, 0.0, 1.0);
            double e = Math.pow(s, 2.2);
            Vec3 eye = p.getEyePosition(partial);
            Vec3 view = Vec3.directionFromRotation(landPitch, landYaw);
            Vec3 lookEnd = eye.add(view.scale(40.0));
            Vec3 camera = lastCameraPos.lerp(eye, e);
            Vec3 look = lastCameraLook.lerp(lookEnd, Math.pow(s, 1.6));
            fovScale = s < 0.8 ? Mth.lerp(s / 0.8, 0.92, 1.08) : Mth.lerp((s - 0.8) / 0.2, 1.08, 1.0);
            aimCamera(camera, look);
            return;
        }
        float yawRad = landYaw * Mth.DEG_TO_RAD;
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double rx = -Math.cos(yawRad);
        double rz = -Math.sin(yawRad);
        Vec3 camera;
        Vec3 look;
        double fov;
        if (state == State.FALLING) {
            double t = playTicks + partial;
            int shot = (int) (t / SHOT_TICKS) % 5;
            double angle;
            switch (shot) {
                case 0 -> {
                    // general, dando vueltas despacio alrededor
                    angle = 0.5 + t * 0.02;
                    camera = pos.add(fx * Math.cos(angle) * 8.5 + rx * Math.sin(angle) * 8.5, 2.2, fz * Math.cos(angle) * 8.5 + rz * Math.sin(angle) * 8.5);
                    look = pos.add(0.0, 0.5, 0.0);
                    fov = 1.0;
                }
                case 1 -> {
                    // desde abajo, mirando hacia arriba (con las nubes y el cielo detrás)
                    camera = pos.add(fx * 2.4, -2.8, fz * 2.4);
                    look = pos.add(0.0, 0.6, 0.0);
                    fov = 0.9;
                }
                case 2 -> {
                    // de lado, plano medio que gira
                    angle = 1.4 + t * 0.03;
                    camera = pos.add(fx * Math.cos(angle) * 4.2 + rx * Math.sin(angle) * 4.2, 0.6, fz * Math.cos(angle) * 4.2 + rz * Math.sin(angle) * 4.2);
                    look = pos.add(0.0, 0.5, 0.0);
                    fov = 0.95;
                }
                case 3 -> {
                    // desde arriba, mirando al jugador y al suelo que se acerca
                    camera = pos.add(-fx * 0.9, 5.5, -fz * 0.9);
                    look = pos;
                    fov = 1.0;
                }
                default -> {
                    // primer plano de la cara, de frente
                    camera = pos.add(fx * 3.0, 0.3, fz * 3.0);
                    look = pos.add(0.0, 0.9, 0.0);
                    fov = 0.8;
                }
            }
        } else if (state == State.LANDED) {
            // plano bajo, a ras de suelo, que se acerca despacio al jugador tumbado
            double s = Mth.clamp((landedTicks + partial) / LIE_TICKS, 0.0, 1.0);
            double distance = Mth.lerp(s, 3.6, 2.5);
            camera = pos.add(fx * distance, 0.45, fz * distance);
            look = pos.add(0.0, 0.3, 0.0);
            fov = 0.9;
        } else {
            // levantándose: plano medio que gira un poco y sube con él
            double s = Mth.clamp((getUpTicks + partial) / FallPose.GET_UP_TICKS, 0.0, 1.0);
            double angle = s * 0.6;
            camera = pos.add(fx * Math.cos(angle) * 3.0 + rx * Math.sin(angle) * 3.0, Mth.lerp(s, 0.8, 1.4),
                    fz * Math.cos(angle) * 3.0 + rz * Math.sin(angle) * 3.0);
            look = pos.add(0.0, Mth.lerp(s, 0.4, 1.1), 0.0);
            fov = 0.95;
        }
        lastCameraPos = camera;
        lastCameraLook = look;
        fovScale = fov;
        lastFov = fov;
        aimCamera(camera, look);
    }
    // Pone la cámara en "pos" mirando a "look" (con el giro continuo, sin saltos de 360 grados)
    private static void aimCamera(Vec3 pos, Vec3 look) {
        Vec3 d = look.subtract(pos);
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        if (!Float.isNaN(lastYaw)) {
            while (yaw - lastYaw > 180.0f) {
                yaw -= 360.0f;
            }
            while (yaw - lastYaw < -180.0f) {
                yaw += 360.0f;
            }
        }
        lastYaw = yaw;
        setCamera(pos, yaw, pitch);
    }

    private static boolean isDown(Minecraft mc, int key) {
        return InputConstants.isKeyDown(mc.getWindow().getWindow(), key);
    }

    // ---- La cámara, en cada fotograma
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (isFallState() && camera != null && mc.player != null) {
            frameFall(mc, event.getPartialTick().getGameTimeDeltaPartialTick(false));
            return;
        }
        if (state != State.PLAYING || camera == null || mc.player == null || current == null) {
            return;
        }
        double t = Mth.clamp(playTicks + event.getPartialTick().getGameTimeDeltaPartialTick(false), 0.0, current.lengthTicks());
        double[] v = sample(current, t);
        float yawRad = current.yaw() * Mth.DEG_TO_RAD;
        double fx = -Math.sin(yawRad);
        double fz = Math.cos(yawRad);
        double rx = -Math.cos(yawRad);
        double rz = -Math.sin(yawRad);
        Vec3 o = current.origin();
        Vec3 pos = new Vec3(o.x + fx * v[0] + rx * v[1], o.y + v[2], o.z + fz * v[0] + rz * v[1]);
        Vec3 look = new Vec3(o.x + fx * v[3] + rx * v[4], o.y + v[5], o.z + fz * v[3] + rz * v[4]);
        Vec3 d = look.subtract(pos);
        double horizontal = Math.sqrt(d.x * d.x + d.z * d.z);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, horizontal));
        // el giro continuo: sin saltos de 360° al cruzar el sur
        if (!Float.isNaN(lastYaw)) {
            while (yaw - lastYaw > 180.0f) {
                yaw -= 360.0f;
            }
            while (yaw - lastYaw < -180.0f) {
                yaw += 360.0f;
            }
        }
        lastYaw = yaw;
        fovScale = v[6];
        roll = v[7];
        setCamera(pos, yaw, pitch);
    }

    // Menos de esto entre dos claves = cambio de toma
    private static final double CUT = 0.05;

    // La inclinación de lado de la cámara (la de los giros tipo dron)
    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (state == State.PLAYING && roll != 0.0) {
            event.setRoll(event.getRoll() + (float) roll);
        }
    }

    // El campo de visión de la cinemática (1 = el normal)
    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if ((state == State.PLAYING || isFallState()) && fovScale != 1.0) {
            event.setFOV(event.getFOV() * fovScale);
        }
    }

    // El camino: una curva suave (Catmull-Rom) por los fotogramas clave. Devuelve {adelante, derecha, arriba, mirada adelante,
    // mirada derecha, mirada arriba, fov}
    private static double[] sample(Cinematic c, double t) {
        var keys = c.keys();
        int n = keys.size();
        int i = 0;
        while (i < n - 2 && t > keys.get(i + 1).tick()) {
            i++;
        }
        double t0 = keys.get(i).tick();
        double t1 = keys.get(i + 1).tick();
        double s = t1 > t0 ? Mth.clamp((t - t0) / (t1 - t0), 0.0, 1.0) : 1.0;
        double[] p1 = values(keys.get(i));
        double[] p2 = values(keys.get(i + 1));
        // Un cambio de toma (dos claves casi en el mismo tick): salto directo, y la curva de cada toma no mira a la otra
        if (t1 - t0 < CUT) {
            return p2;
        }
        double[] p0 = i > 0 && t0 - keys.get(i - 1).tick() >= CUT ? values(keys.get(i - 1)) : p1;
        double[] p3 = i + 2 < n && keys.get(i + 2).tick() - t1 >= CUT ? values(keys.get(i + 2)) : p2;
        double[] out = new double[8];
        for (int k = 0; k < out.length; k++) {
            double s2 = s * s;
            double s3 = s2 * s;
            out[k] = 0.5 * ((2.0 * p1[k]) + (-p0[k] + p2[k]) * s + (2.0 * p0[k] - 5.0 * p1[k] + 4.0 * p2[k] - p3[k]) * s2
                    + (-p0[k] + 3.0 * p1[k] - 3.0 * p2[k] + p3[k]) * s3);
        }
        return out;
    }

    private static double[] values(Keyframe k) {
        return new double[] { k.forward(), k.right(), k.up(), k.lookForward(), k.lookRight(), k.lookUp(), k.fov(), k.roll() };
    }

    static Component loadingText() {
        return Component.translatable("comfyscinematics.loading");
    }
}