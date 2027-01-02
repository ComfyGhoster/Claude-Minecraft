package com.comfyghoster.comfysmodmenu.client;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

// EL TENDERO: un aldeano detrás del mostrador (el pie de la ventana) en la portada de la tienda. Aquí está lo que HACE; el dibujo es de VillagerArt.
//  - Al abrir la tienda sube y saluda. Luego va a lo suyo: pasea por el mostrador, lanza una esmeralda al aire, limpia, saluda, refunfuña... Respira,
//    parpadea y sigue el ratón con los ojos y la cabeza
//  - Si el ratón se acerca se agacha y solo asoma los ojos: no tapa nunca lo que se quiere pulsar
//  - Al ir a ver mods da un saltito, levanta los brazos y se tira hacia abajo. Si se vuelve a medio caer, sube desde donde estuviera
final class Shopkeeper {
    private enum Doing { REST, WAVE, TOSS, WIPE, WALK, GRUMBLE }

    private static final int W = VillagerArt.W;
    private static final int H = VillagerArt.H;
    // Lo que ocupa el cuerpo a cada lado del centro, y lo que asoma agachado
    private static final int HALF = 42;
    private static final float PEEK = 40.0f;
    private static final float HIDDEN = H + 6.0f;
    // Se dibuja de nuevo 20 veces por segundo, como una animación hecha a mano
    private static final float FRAME = 1.0f / 20.0f;
    private static final float WALK_SPEED = 42.0f;
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysModMenu.MODID, "shopkeeper");

    // (una sola imagen para todas las veces que se abre la tienda)
    private static DynamicTexture texture;
    private static final VillagerArt ART = new VillagerArt();

    private final VillagerArt.Pose pose = new VillagerArt.Pose();
    private final RandomSource random = RandomSource.create();
    // Cuánto está hundido detrás del mostrador (0 = de pie) y a qué velocidad baja (píxeles por segundo)
    private float sunk = HIDDEN;
    private float speed;
    private boolean wasShown;
    private float waiting = 0.35f;
    // Dónde está en el mostrador: 0 = a la izquierda del todo, 1 = a la derecha
    private float place = Float.NaN;
    private float goal;
    private Doing doing = Doing.WAVE;
    private float doingFor;
    private float doingTime = 2.2f;
    private float time;
    private float nextBlink = 2.0f;
    private float untilFrame;
    private float walk;

    // left, right: por dónde puede ir su centro; floor: el borde del mostrador
    void draw(GuiGraphics g, boolean shown, int left, int right, int floor, int mouseX, int mouseY, float dt, float night) {
        if (Float.isNaN(place)) {
            place = goal = right;
        }
        place = Mth.clamp(place, left, right);
        if (wasShown && !shown) {
            speed = Math.min(speed, 0.0f) - 190.0f;
        } else if (shown && !wasShown && sunk >= HIDDEN) {
            start(Doing.WAVE, 2.2f);
        }
        wasShown = shown;
        if (shown && waiting > 0.0f) {
            waiting -= dt;
            return;
        }
        int x = Math.round(place);
        boolean near = mouseX > x - HALF - 6 && mouseX < x + HALF + 6 && mouseY > floor - H && mouseY < floor;
        move(shown, near, dt);
        if (!shown && sunk >= HIDDEN) {
            return;
        }
        act(shown, near, left, right, dt);
        untilFrame -= dt;
        if (untilFrame <= 0.0f || texture == null) {
            untilFrame = FRAME;
            look(mouseX - x, mouseY - (floor - H + 38 + sunk), shown);
            ART.paint(pose);
            upload();
        }
        int y = floor - H + Math.round(sunk);
        float shade = 1.0f - 0.16f * night;
        ModMenuScreen.clip(g, x - W / 2, floor - H - 30, x + W / 2, floor);
        g.setColor(shade, shade, shade, 1.0f);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(TEXTURE, x - W / 2, y, 0.0f, 0.0f, W, H, W, H);
        if (sunk < 0.0f) {
            // (al saltar sube por encima del mostrador: la última fila del dibujo sigue hacia abajo)
            g.blit(TEXTURE, x - W / 2, y + H, W, Mth.ceil(-sunk) + 1, 0.0f, H - 1.0f, W, 1, W, H);
        }
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        g.disableScissor();
    }

    private void move(boolean shown, boolean near, float dt) {
        for (float rest = dt; rest > 0.0f; rest -= 0.008f) {
            float h = Math.min(rest, 0.008f);
            if (shown) {
                speed += (((near ? H - PEEK : 0.0f) - sunk) * 150.0f - speed * 15.0f) * h;
            } else {
                speed += 1500.0f * h;
            }
            sunk += speed * h;
        }
        if (!shown && sunk > HIDDEN) {
            sunk = HIDDEN;
            speed = 0.0f;
        }
    }

    private void start(Doing next, float seconds) {
        doing = next;
        doingFor = 0.0f;
        doingTime = seconds;
    }

    // Lo que está haciendo, y elegir lo siguiente
    private void act(boolean shown, boolean near, int left, int right, float dt) {
        time += dt;
        doingFor += dt;
        // ---- Lo de siempre: respirar y parpadear
        float breath = (float) Math.sin(time * 2.0f);
        pose.breath = 0.8f + 0.8f * breath;
        nextBlink -= dt;
        pose.blink = nextBlink < 0.0f ? 1.0f : nextBlink < 0.05f ? 0.5f : 0.0f;
        if (nextBlink < -0.11f) {
            // (a veces parpadea dos veces seguidas)
            nextBlink = random.nextInt(5) == 0 ? 0.18f : 1.8f + random.nextFloat() * 3.2f;
        }
        // Hacia dónde van los brazos y el cuerpo: cruzados por delante si no hace nada
        float leftArm = 0.22f;
        float leftElbow = 1.85f;
        float rightArm = 0.22f;
        float rightElbow = 1.85f;
        float lean = 0.012f * (float) Math.sin(time * 0.9f);
        float tilt = 0.02f * (float) Math.sin(time * 0.7f);
        float brow = 0.0f;
        float mouth = 0.0f;
        float smile = 0.35f;
        float bob = 0.0f;
        pose.prop = VillagerArt.NOTHING;
        float t = doingFor;
        if (!shown) {
            // ¡Allá va!
            leftArm = rightArm = 2.65f + 0.12f * (float) Math.sin(time * 40.0f);
            leftElbow = rightElbow = 0.35f;
            brow = 1.7f;
            mouth = 1.0f;
            pose.blink = 0.0f;
        } else if (near) {
            // Agachado, asomando los ojos
            brow = 0.8f + 0.3f * breath;
        } else {
            switch (doing) {
                case WAVE -> {
                    rightArm = 2.35f;
                    rightElbow = 0.45f + 0.5f * (float) Math.sin(t * 11.0f);
                    lean = -0.04f;
                    tilt = 0.05f;
                    smile = 1.0f;
                    mouth = t < 0.9f ? 0.5f : 0.0f;
                    brow = 1.0f;
                }
                case TOSS -> {
                    // La esmeralda sube y baja; la mano la acompaña y la recoge
                    float turn = (t * 1.25f) % 1.0f;
                    float up = 4.0f * turn * (1.0f - turn);
                    pose.prop = VillagerArt.GEM;
                    pose.toss = 30.0f * up;
                    pose.spin = t * 9.0f;
                    rightArm = 0.4f;
                    rightElbow = -2.2f + 0.25f * (1.0f - up);
                    tilt = 0.04f;
                    smile = 0.8f;
                    brow = 0.6f * up;
                }
                case WIPE -> {
                    float rub = (float) Math.sin(t * 6.5f);
                    pose.prop = VillagerArt.RAG;
                    rightArm = 0.75f + 0.28f * rub;
                    rightElbow = 0.85f + 0.3f * rub;
                    lean = 0.05f + 0.025f * rub;
                    bob = 3.0f;
                }
                case WALK -> {
                    float way = Math.signum(goal - place);
                    place += way * Math.min(Math.abs(goal - place), WALK_SPEED * dt);
                    walk += dt * 7.5f;
                    bob = -2.2f * Math.abs((float) Math.sin(walk));
                    lean = 0.05f * way + 0.03f * (float) Math.sin(walk);
                    leftArm = 0.25f + 0.3f * (float) Math.sin(walk);
                    rightArm = 0.25f - 0.3f * (float) Math.sin(walk);
                    leftElbow = rightElbow = 0.55f;
                    if (Math.abs(goal - place) < 0.5f) {
                        doingFor = doingTime;
                    }
                }
                case GRUMBLE -> {
                    // "Hrmm": niega con la cabeza, con la boca moviéndose
                    tilt = 0.07f * (float) Math.sin(t * 7.0f);
                    mouth = 0.45f + 0.45f * (float) Math.sin(t * 13.0f);
                    brow = -0.9f;
                    smile = -0.5f;
                }
                default -> {
                }
            }
        }
        if (shown && doingFor >= doingTime) {
            next(left, right);
        }
        // Todo va hacia su sitio poco a poco: así de una cosa a otra no hay saltos
        float k = 1.0f - (float) Math.exp(-dt * (shown ? 11.0f : 26.0f));
        pose.leftArm += (leftArm - pose.leftArm) * k;
        pose.leftElbow += (leftElbow - pose.leftElbow) * k;
        pose.rightArm += (rightArm - pose.rightArm) * k;
        pose.rightElbow += (rightElbow - pose.rightElbow) * k;
        pose.lean += (lean - pose.lean) * k;
        pose.headTilt += (tilt - pose.headTilt) * k;
        pose.brow += (brow - pose.brow) * k;
        pose.mouth += (Math.max(0.0f, mouth) - pose.mouth) * k;
        pose.smile += (smile - pose.smile) * k;
        pose.bob += (bob - pose.bob) * k;
    }

    private void next(int left, int right) {
        // (entre una cosa y otra, un descanso)
        if (doing != Doing.REST) {
            start(Doing.REST, 1.2f + random.nextFloat() * 2.2f);
            return;
        }
        switch (random.nextInt(9)) {
            case 0, 1, 2 -> {
                // A otro sitio del mostrador, que no esté al lado
                do {
                    goal = left + random.nextFloat() * (right - left);
                } while (Math.abs(goal - place) < (right - left) * 0.18f);
                start(Doing.WALK, 20.0f);
            }
            case 3, 4 -> start(Doing.TOSS, 3.2f);
            case 5, 6 -> start(Doing.WIPE, 3.0f);
            case 7 -> start(Doing.GRUMBLE, 1.4f);
            default -> start(Doing.WAVE, 1.8f);
        }
    }

    // Los ojos y la cabeza: a la esmeralda, hacia donde anda, a lo que limpia o, si no, al ratón
    private void look(float dx, float dy, boolean shown) {
        float x = Mth.clamp(dx / 130.0f, -1.0f, 1.0f);
        float y = Mth.clamp(dy / 110.0f, -1.0f, 1.0f);
        if (!shown) {
            x = 0.0f;
            y = 0.6f;
        } else if (doing == Doing.TOSS) {
            x = 0.55f;
            y = 0.5f - pose.toss / 24.0f;
        } else if (doing == Doing.WALK) {
            x = Math.signum(goal - place) * 0.9f;
            y = 0.0f;
        } else if (doing == Doing.WIPE) {
            x = 0.6f;
            y = 0.9f;
        }
        pose.lookX += (x - pose.lookX) * 0.35f;
        pose.lookY += (y - pose.lookY) * 0.35f;
    }

    private static void upload() {
        if (texture == null) {
            texture = new DynamicTexture(W, H, true);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
        }
        NativeImage image = texture.getPixels();
        if (image == null) {
            return;
        }
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int c = ART.pixels[y * W + x];
                // (ARGB a ABGR, como lo guarda Minecraft)
                image.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF);
            }
        }
        texture.upload();
    }

    // Para las pruebas
    void devDo(String what) {
        if (what.equals("WALK")) {
            goal = place - 190.0f;
        }
        start(Doing.valueOf(what), what.equals("WALK") ? 20.0f : 3.0f);
    }
}
