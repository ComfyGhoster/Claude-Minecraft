package com.comfyghoster.comfystales.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.Race;
import com.comfyghoster.comfystales.RacePayloads;
import com.comfyghoster.comfystales.Races;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// La pantalla "Elige tu raza", a pantalla completa y con aire de cinemática (estilo selección de personaje de un RPG):
// - fondo oscuro con un degradado y un resplandor del color de la raza, y barras negras de cine arriba y abajo
// - el personaje en 3D, GRANDE, a la izquierda del centro, sobre un disco de musgo (se gira arrastrando con el clic izquierdo)
// - a la derecha, el texto: "Raza", el nombre en grande, la historia, los atributos, las habilidades y el botón dorado
// - abajo, una fila de 8 emblemas (los que aún no existen salen con candado); el elegido brilla
// El texto queda en la columna de la derecha y el personaje a la izquierda, para que no se tapen.
//
// Todo se dibuja a mano en las coordenadas de la ventana (las "escaladas" de Minecraft), sin los botones de Minecraft.
public class RaceScreen extends Screen {
    // Cuántos emblemas hay en la fila de abajo (las razas que existen y, para el resto, huecos con candado)
    private static final int SLOTS = 8;

    // Colores (RGB; el alfa se pone al dibujar)
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;
    private static final int TEXT_DIM = 0xA9A89A;
    private static final int TEXT_OFF = 0x62645E;
    private static final int SILVER = 0xC9D0D8;
    private static final int MOSS_DARK = 0x2E4A1E;
    private static final int MOSS = 0x3F6A2A;
    private static final int MOSS_LIGHT = 0x4F7F33;
    private static final int GREEN = 0xA6E37F;

    private static final ResourceLocation HEART_CONTAINER = ResourceLocation.withDefaultNamespace("hud/heart/container");
    private static final ResourceLocation HEART_FULL = ResourceLocation.withDefaultNamespace("hud/heart/full");

    private final boolean firstTime;
    private final RacePreview preview = new RacePreview();
    // Su propio fondo, distinto al del menú principal: el panorama "race" (cambiable con /comfystales panorama race)
    private final PanoramaBackdrop forest = new PanoramaBackdrop("race", 100.0f);
    private final List<Particle> particles = new ArrayList<>();
    private final RandomSource random = RandomSource.create();
    private Race selected;

    private long openedAt;
    private long lastFrame;
    private float textFade = 0.0f;
    // Color del resplandor (el de la raza elegida; cambia con un fundido al cambiar de raza)
    private float accentR = 0xE2;
    private float accentG = 0xB6;
    private float accentB = 0x5A;
    private float scroll;
    private float scrollTarget;
    private int contentHeight;
    private boolean everDragged;
    private boolean autoRun;
    private Race.Ability hoveredAbility;
    private Race.Ability lastAbility;
    private Component tooltip;
    private float fireflyTimer;
    private float leafTimer;
    private float sparkleTimer;
    private float emblemTimer;
    private float buttonHover;
    // Escala del personaje: se encoge mientras corre a saltitos para que los brincos quepan en la pantalla
    private float runScale = 1.0f;
    // Dónde ha quedado cada cosa en este fotograma (para el ratón)
    private int colX, colW, regionTop, regionBottom;
    private int abX, abW, abBottom;
    private int btnX, btnY, btnW, btnH;
    private int rowY, emblemSize, spanX, spanW;
    private int backX, backY, viewX, runX, iconsY;
    private int sceneRight;
    private float centerX, feetY, blockPx;
    // Solo para las capturas de prueba (DevPreview)
    String forcedPreview;

    public RaceScreen(boolean firstTime) {
        super(Component.translatable("screen.comfystales.title"));
        this.firstTime = firstTime;
        Race current = Races.byId(ClientRaces.race());
        this.selected = current != null ? current : Races.ALL.get(0);
        int accent = accentOf(selected);
        accentR = (accent >> 16) & 255;
        accentG = (accent >> 8) & 255;
        accentB = accent & 255;
    }

    private static int accentOf(Race race) {
        if (race == Races.ELF) {
            return 0x6BD97A;
        }
        return 0xE2B65A;
    }

    private int accent() {
        return (Math.round(accentR) << 16) | (Math.round(accentG) << 8) | Math.round(accentB);
    }

    @Override
    protected void init() {
        if (openedAt == 0L) {
            openedAt = Util.getMillis();
            preview.bow();
        }
    }

    private boolean isCurrent() {
        return selected != null && selected.id().equals(ClientRaces.race());
    }

    private void choose() {
        if (selected == null || isCurrent()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new RacePayloads.Choose(selected.id()));
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.0f));
        onClose();
    }

    private void select(Race race) {
        if (race == null || race == selected) {
            return;
        }
        selected = race;
        scrollTarget = 0.0f;
        textFade = 0.0f;
        lastAbility = null;
        preview.bow();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_STEP, 1.4f, 1.0f));
        playIntro(race);
    }

    // La frase de presentación de la raza (se corta la anterior si el jugador cambia rápido)
    private static net.minecraft.client.resources.sounds.SoundInstance introSound;

    private static void playIntro(Race race) {
        Minecraft minecraft = Minecraft.getInstance();
        if (introSound != null) {
            minecraft.getSoundManager().stop(introSound);
            introSound = null;
        }
        if (race == null) {
            return;
        }
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                com.comfyghoster.comfystales.ComfysTales.MODID, "select_" + race.id());
        introSound = SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(id), 1.0f, 1.0f);
        minecraft.getSoundManager().play(introSound);
    }

    @Override
    public void removed() {
        // Al salir de la pantalla se calla la frase si aún suena
        if (introSound != null) {
            Minecraft.getInstance().getSoundManager().stop(introSound);
            introSound = null;
        }
        super.removed();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Dibujo

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        float dt = lastFrame == 0L ? 0.0f : Math.min(0.1f, (now - lastFrame) / 1000.0f);
        lastFrame = now;
        float open = Mth.clamp((now - openedAt) / 900.0f, 0.0f, 1.0f);
        float ease = 1.0f - (1.0f - open) * (1.0f - open) * (1.0f - open);
        float time = (now - openedAt) / 1000.0f;
        textFade = Math.min(1.0f, textFade + dt * 2.5f);

        // El resplandor cambia poco a poco hacia el color de la raza elegida
        int target = accentOf(selected);
        float k = 1.0f - (float) Math.exp(-dt * 5.0f);
        accentR += (((target >> 16) & 255) - accentR) * k;
        accentG += (((target >> 8) & 255) - accentG) * k;
        accentB += ((target & 255) - accentB) * k;

        boolean running = (autoRun && hasPreview(selected)) || forcedPreview != null
                || (hoveredAbility != null && hoveredAbility.preview() != null);
        runScale += ((running ? 0.64f : 1.0f) - runScale) * (1.0f - (float) Math.exp(-dt * 6.0f));
        layout(ease);
        tooltip = null;
        preview.preview = forcedPreview != null ? forcedPreview : hoveredAbility != null ? hoveredAbility.preview() : running ? Races.PREVIEW_RUN : null;
        preview.elfLook = selected == Races.ELF;
        preview.showPedestal = false;
        preview.update(dt);
        scroll += (scrollTarget - scroll) * (1.0f - (float) Math.exp(-dt * 14.0f));

        drawBackground(g, time, dt);
        drawDisc(g, time);
        preview.render(g, centerX, feetY, blockPx, 150.0f);
        updateParticles(dt);
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 400.0f);
        for (Particle particle : particles) {
            particle.draw(g, 0, 0);
        }
        g.pose().popPose();

        drawColumn(g, mouseX, mouseY, dt);
        drawAbilities(g, mouseX, mouseY);
        drawEmblems(g, mouseX, mouseY, dt, time);
        drawBars(g, mouseX, mouseY, ease);

        // Fundido de entrada desde negro
        if (open < 1.0f) {
            g.fill(0, 0, width, height, (Math.round((1.0f - ease) * 255.0f) << 24));
        }
        if (tooltip != null) {
            g.renderTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    // Reparte la pantalla: barras de cine, personaje, columna de texto y fila de emblemas
    private int barH() {
        return Math.max(12, Math.round(height * 0.07f));
    }

    private void layout(float ease) {
        int bar = barH();
        int p = Math.max(1, Math.round(height / 260.0f));
        emblemSize = 16 * p;
        rowY = height - bar - emblemSize / 2 - 6;
        spanX = Math.round(width * 0.08f);
        spanW = Math.round(width * 0.68f);
        feetY = rowY - emblemSize / 2 - Math.round(height * 0.085f);
        blockPx = Math.min((feetY - bar - 6) / 1.95f, width * 0.17f) * runScale;
        centerX = width * 0.40f;
        abX = 12;
        abW = Math.max(70, Math.round(centerX - blockPx * 0.72f) - 12 - 12);
        abBottom = rowY - emblemSize / 2 - 8;
        colX = Math.round(width * 0.60f);
        colW = Math.min(Math.round(width * 0.34f), width - 14 - colX);
        sceneRight = colX - 8;
        btnH = Math.max(18, Math.round(height * 0.075f));
        btnW = colW;
        btnX = colX;
        btnY = rowY - emblemSize / 2 - 14 - btnH - 12;
        regionTop = Math.max(bar + 8, Math.round(height * 0.13f));
        regionBottom = btnY - 8;
        backX = width - 26;
        backY = bar + 7;
        iconsY = height - bar / 2 - 7;
        runX = width - 24;
        viewX = width - 46;
    }

    private void drawBackground(GuiGraphics g, float time, float dt) {
        int w = width;
        int h = height;
        int rgb = accent();
        // El bosque de fantasía (árboles que se mecen con el viento, hojas, esporas y mariposas)
        forest.render(g, w, h, time, dt);
        // Un velo suave del color de la raza sube desde abajo y un halo suave rodea al personaje
        g.fillGradient(0, Math.round(h * 0.55f), w, h, 0x00000000 | rgb, 0x30000000 | rgb);
        // La parte de abajo, más oscura: ahí van los emblemas y las notas pequeñas
        g.fillGradient(0, Math.round(h * 0.66f), w, h, 0x00000000, 0x80000000);
        // Sombreado detrás de las dos columnas de texto, para que se lean sobre el bosque (sin desenfocar nada)
        int shadeLeft = abX + abW + 26;
        for (int x = 0; x < shadeLeft; x++) {
            float f = 1.0f - x / (float) shadeLeft;
            g.fill(x, 0, x + 1, h, Math.round(0x8C * f) << 24);
        }
        int shadeRight = width - (colX - 44);
        for (int x = 0; x < shadeRight; x++) {
            float f = x / (float) shadeRight;
            g.fill(colX - 44 + x, 0, colX - 43 + x, h, Math.round(0x96 * Math.min(1.0f, f * 1.6f)) << 24);
        }
        float pulse = 0.85f + 0.15f * Mth.sin(time * 1.2f);
        float haloY = feetY - blockPx * 0.95f;
        for (int i = 0; i < 14; i++) {
            float f = 1.0f - i / 14.0f;
            ellipse(g, centerX, haloY, blockPx * (0.8f + 1.5f * f), blockPx * (1.0f + 1.7f * f), (Math.round(0x08 * pulse) << 24) | rgb);
        }
        // Bordes oscuros a los lados
        int edge = Math.round(w * 0.12f);
        for (int i = 0; i < edge; i++) {
            float f = 1.0f - i / (float) edge;
            int a = Math.round(0xB0 * f * f) << 24;
            g.fill(i, 0, i + 1, h, a);
            g.fill(w - 1 - i, 0, w - i, h, a);
        }
    }

    // Sombra suave bajo los pies (sin aro ni dibujo: solo oscurece un poco el suelo para que el personaje no flote)
    private void drawDisc(GuiGraphics g, float time) {
        float rx = blockPx * 0.9f;
        float ry = rx * 0.2f;
        float cy = feetY + ry * 0.15f;
        for (int i = 0; i < 6; i++) {
            float f = 1.0f - i / 6.0f;
            ellipse(g, centerX, cy, rx * (0.5f + 0.5f * f), ry * (0.5f + 0.5f * f), 0x18000000);
        }
    }

    private static int hash2(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    // Elipse rellena y transparente (fila a fila)
    private static void ellipse(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        int ri = Math.round(ry);
        for (int dy = -ri; dy <= ri; dy++) {
            float t = ry <= 0 ? 0 : dy / ry;
            float half = rx * (float) Math.sqrt(Math.max(0.0f, 1.0f - t * t));
            g.fill(Math.round(cx - half), Math.round(cy) + dy, Math.round(cx + half), Math.round(cy) + dy + 1, color);
        }
    }

    // Solo el borde de una elipse
    private static void ellipseRing(GuiGraphics g, float cx, float cy, float rx, float ry, int color) {
        int ri = Math.round(ry);
        // El borde: de cada fila, el tramo entre esta elipse y otra un poco más pequeña por dentro
        float innerRx = rx - 2.0f;
        float innerRy = ry - 1.5f;
        for (int dy = -ri; dy <= ri; dy++) {
            float t = ry <= 0 ? 0 : dy / ry;
            int outer = Math.round(rx * (float) Math.sqrt(Math.max(0.0f, 1.0f - t * t)));
            int inner = 0;
            if (Math.abs(dy) < innerRy) {
                float ti = dy / innerRy;
                inner = Math.round(innerRx * (float) Math.sqrt(Math.max(0.0f, 1.0f - ti * ti)));
            }
            int y = Math.round(cy) + dy;
            if (inner <= 0) {
                g.fill(Math.round(cx) - outer, y, Math.round(cx) + outer, y + 1, color);
            } else {
                g.fill(Math.round(cx) - outer, y, Math.round(cx) - inner, y + 1, color);
                g.fill(Math.round(cx) + inner, y, Math.round(cx) + outer, y + 1, color);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Columna de texto (derecha)

    private int a(int rgb) {
        int alpha = Math.max(5, Math.round(textFade * 255.0f));
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private void text(GuiGraphics g, Component text, int x, int y, int rgb, boolean shadow) {
        g.drawString(font, text, x, y, a(rgb), shadow);
    }

    private void drawColumn(GuiGraphics g, int mouseX, int mouseY, float dt) {
        hoveredAbility = null;
        if (selected == null) {
            return;
        }
        Race race = selected;
        int regionH = regionBottom - regionTop;
        int maxScroll = Math.max(0, contentHeight - regionH);
        scrollTarget = Mth.clamp(scrollTarget, 0.0f, maxScroll);
        scroll = Mth.clamp(scroll, 0.0f, maxScroll);
        boolean mouseIn = mouseX >= colX - 6 && mouseX < colX + colW + 6 && mouseY >= regionTop && mouseY < regionBottom;

        g.enableScissor(colX - 6, regionTop, colX + colW + 6, regionBottom);
        int y = regionTop - Math.round(scroll);
        int startY = y;
        int rgb = accent();

        // "Raza", el nombre en grande, una línea con un punto brillante y la historia
        text(g, Component.translatable("screen.comfystales.race_label"), colX, y, TEXT, true);
        y += 12;
        float s = Math.max(1.6f, height / 105.0f);
        g.pose().pushPose();
        g.pose().translate(colX, y, 0.0f);
        g.pose().scale(s, s, 1.0f);
        g.drawString(font, Component.translatable(race.nameKey()).withStyle(ChatFormatting.BOLD), 0, 0, a(0xFFFFFF), true);
        g.pose().popPose();
        y += Math.round(8 * s) + 6;
        glowLine(g, colX, y, colW, rgb);
        y += 9;
        List<FormattedCharSequence> lore = font.split(Component.translatable(race.nameKey() + ".lore"), colW);
        for (FormattedCharSequence line : lore) {
            g.drawString(font, line, colX, y, a(TEXT), true);
            y += 10;
        }
        y += 6;

        // Vida y rasgos
        Component life = Component.translatable("screen.comfystales.health");
        text(g, life, colX, y + 1, GOLD, true);
        int heartsX = colX + font.width(life) + 8;
        int step = race.hearts() > 1 ? Math.min(9, (colX + colW - 9 - heartsX) / (race.hearts() - 1)) : 9;
        for (int i = 0; i < race.hearts(); i++) {
            g.blitSprite(HEART_CONTAINER, heartsX + i * step, y, 9, 9);
            g.blitSprite(HEART_FULL, heartsX + i * step, y, 9, 9);
        }
        y += 14;
        for (int i = 0; i < race.traits(); i++) {
            List<FormattedCharSequence> lines = font.split(Component.translatable(race.nameKey() + ".trait." + i), colW - 10);
            g.fill(colX + 1, y + 3, colX + 4, y + 6, a(rgb));
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, colX + 9, y, a(TEXT), true);
                y += 10;
            }
            y += 1;
        }
        y += 6;

        contentHeight = y - startY;
        g.disableScissor();

        // Barra de desplazamiento si no cabe todo
        if (contentHeight > regionH) {
            int trackX = colX + colW + 3;
            g.fill(trackX, regionTop, trackX + 1, regionBottom, 0x40FFFFFF);
            int thumbH = Math.max(12, regionH * regionH / contentHeight);
            int thumbY = regionTop + Math.round((regionH - thumbH) * (scroll / Math.max(1, contentHeight - regionH)));
            g.fill(trackX - 1, thumbY, trackX + 2, thumbY + thumbH, a(rgb));
        }

        // El botón dorado y su nota
        boolean hover = !isCurrent() && inside(mouseX, mouseY, btnX, btnY, btnW, btnH);
        buttonHover += ((hover ? 1.0f : 0.0f) - buttonHover) * Math.min(1.0f, dt * 12.0f);
        goldButton(g, btnX, btnY, btnW, btnH,
                Component.translatable(isCurrent() ? "screen.comfystales.current" : "screen.comfystales.choose"), !isCurrent(), buttonHover);
        List<FormattedCharSequence> note = font.split(Component.translatable("screen.comfystales.choose_note"), colW);
        for (int i = 0; i < note.size() && i < 2; i++) {
            g.drawString(font, note.get(i), btnX, btnY + btnH + 4 + i * 9, a(TEXT_DIM), true);
        }
    }

    // Habilidades: columna de la izquierda (el personaje queda en medio y el texto de la raza a la derecha). Una fila por
    // habilidad y, debajo, la descripción de la que tiene el ratón encima (pasar el ratón también la enseña en el personaje)
    private void drawAbilities(GuiGraphics g, int mouseX, int mouseY) {
        if (selected == null) {
            return;
        }
        Race race = selected;
        int rgb = accent();
        int x = abX;
        int w = abW;
        int y = regionTop;
        g.enableScissor(0, regionTop - 2, abX + abW + 8, abBottom);
        text(g, Component.translatable("screen.comfystales.abilities"), x, y, GOLD, true);
        y += 12;
        fadeLine(g, x, y, w);
        y += 6;
        if (race.abilities().isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("screen.comfystales.no_abilities")
                    .withStyle(ChatFormatting.ITALIC), w)) {
                g.drawString(font, line, x, y, a(TEXT_DIM), true);
                y += 10;
            }
        }
        for (Race.Ability ability : race.abilities()) {
            boolean hovered = mouseX >= x - 3 && mouseX < x + w + 3 && mouseY >= y - 1 && mouseY < y + 19;
            if (hovered) {
                hoveredAbility = ability;
                lastAbility = ability;
                g.fill(x - 3, y - 1, x + w + 3, y + 19, (0x26 << 24) | rgb);
                g.fill(x - 3, y - 1, x - 1, y + 19, a(rgb));
            }
            g.renderItem(new ItemStack(ability.icon()), x + 1, y + 1);
            Component kind = Component.translatable("screen.comfystales.kind." + ability.kind().name().toLowerCase(Locale.ROOT));
            text(g, kind, x + 22, y, kindColor(ability.kind(), false), false);
            Component name = Component.translatable(race.abilityKey(ability));
            text(g, name, x + 22, y + 9, kindColor(ability.kind(), true), true);
            if (ability.preview() != null) {
                // Un ojito: "pasa el ratón para verla en el personaje"
                int ex = x + w - 8;
                g.fill(ex, y + 8, ex + 5, y + 9, a(GREEN));
                g.fill(ex + 1, y + 7, ex + 4, y + 10, a(GREEN));
                g.fill(ex + 2, y + 8, ex + 3, y + 9, a(0x0B0D0A));
            }
            y += 21;
        }
        if (!race.abilities().isEmpty()) {
            y += 4;
            Race.Ability shown = hoveredAbility != null ? hoveredAbility : lastAbility;
            Component desc = shown != null ? Component.translatable(race.abilityKey(shown) + ".desc")
                    : Component.translatable("screen.comfystales.ability_hover").withStyle(ChatFormatting.ITALIC);
            for (FormattedCharSequence line : font.split(desc, w)) {
                g.drawString(font, line, x, y, a(shown != null ? TEXT : TEXT_DIM), true);
                y += 10;
            }
            y += 6;
            for (FormattedCharSequence line : font.split(Component.translatable("screen.comfystales.ability_hint"), w)) {
                g.drawString(font, line, x, y, a(TEXT_DIM), true);
                y += 9;
            }
        }
        g.disableScissor();
    }

    // Línea fina que se desvanece a la derecha (bajo el título de la columna de habilidades)
    private void fadeLine(GuiGraphics g, int x, int y, int w) {
        for (int i = 0; i < w; i++) {
            float f = 1.0f - i / (float) w;
            g.fill(x + i, y, x + i + 1, y + 1, (Math.max(4, Math.round(f * 0x80 * textFade)) << 24) | 0xFFFFFF);
        }
    }

    private static int kindColor(Race.Kind kind, boolean name) {
        return switch (kind) {
            case PASSIVE -> name ? GOLD : 0xB9C7A2;
            case ACTIVE -> name ? GREEN : 0x8FC46E;
            case WEAKNESS -> name ? 0xE8A08F : 0xC98777;
        };
    }

    // Línea fina que se desvanece en los extremos, con un punto brillante en el medio
    private void glowLine(GuiGraphics g, int x, int y, int w, int rgb) {
        int fade = Math.min(30, w / 3);
        for (int i = 0; i < w; i++) {
            float f = 1.0f;
            if (i < fade) {
                f = i / (float) fade;
            } else if (i >= w - fade) {
                f = (w - 1 - i) / (float) fade;
            }
            g.fill(x + i, y, x + i + 1, y + 1, (Math.max(4, Math.round(f * 0x90 * textFade)) << 24) | 0xFFFFFF);
        }
        int mid = x + w / 2;
        g.fill(mid - 3, y - 1, mid + 4, y + 2, (Math.round(0x38 * textFade) << 24) | rgb);
        g.fill(mid - 1, y - 2, mid + 2, y + 3, (Math.round(0x50 * textFade) << 24) | rgb);
        g.fill(mid - 1, y - 1, mid + 2, y + 2, a(0xFFFFFF));
    }

    // Botón dorado con degradado, como el de la referencia (con borde pixelado y brillo arriba)
    private void goldButton(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, float hover) {
        int top = enabled ? lerpRgb(0xF2C75A, 0xFFDD78, hover) : 0x5C5C54;
        int bottom = enabled ? lerpRgb(0xB27A16, 0xD8961E, hover) : 0x3A3A34;
        if (enabled && hover > 0.01f) {
            ellipse(g, x + w / 2.0f, y + h / 2.0f, w * 0.62f, h * 1.1f, (Math.round(0x1E * hover) << 24) | 0xFFC850);
        }
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, a(0x0A0803));
        g.fillGradient(x, y, x + w, y + h, a(top), a(bottom));
        g.fill(x, y, x + w, y + 1, enabled ? a(0xFFF3C0) : a(0x80807A));
        g.fill(x, y + h - 1, x + w, y + h, 0x50000000);
        g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2 + 1, enabled ? a(0xFFF6DC) : a(0xA0A094));
    }

    private static int lerpRgb(int a, int b, float t) {
        t = Mth.clamp(t, 0.0f, 1.0f);
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gr = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (gr << 8) | bl;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Fila de emblemas (abajo)

    private int emblemCenterX(int index) {
        return spanX + Math.round((index + 0.5f) * spanW / SLOTS);
    }

    private void drawEmblems(GuiGraphics g, int mouseX, int mouseY, float dt, float time) {
        int rgb = accent();
        // La línea fina por la que pasan los emblemas
        for (int i = 0; i < spanW + 40; i++) {
            float f = Math.min(1.0f, Math.min(i, spanW + 39 - i) / 30.0f);
            g.fill(spanX - 20 + i, rowY, spanX - 19 + i, rowY + 1, (Math.round(0x55 * f) << 24) | 0xFFFFFF);
        }
        int p = emblemSize / 16;
        for (int i = 0; i < SLOTS; i++) {
            Race race = i < Races.ALL.size() ? Races.ALL.get(i) : null;
            int cx = emblemCenterX(i);
            boolean isSelected = race != null && race == selected;
            boolean hovered = inside(mouseX, mouseY, cx - emblemSize / 2 - 4, rowY - emblemSize / 2 - 4, emblemSize + 8, emblemSize + 8);
            if (hovered) {
                tooltip = race != null ? Component.translatable(race.nameKey())
                        : Component.translatable("screen.comfystales.locked").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
            }
            int x0 = cx - emblemSize / 2;
            int y0 = rowY - emblemSize / 2;
            if (isSelected) {
                float pulse = 0.6f + 0.4f * Mth.sin(time * 2.4f);
                for (int r = 3; r >= 1; r--) {
                    ellipse(g, cx, rowY, emblemSize * (0.45f + 0.28f * r), emblemSize * (0.45f + 0.28f * r),
                            (Math.round(0x16 * pulse) << 24) | rgb);
                }
            }
            int kind = race == null ? 2 : race == Races.ELF ? 1 : 0;
            int main;
            int dark;
            int light;
            if (isSelected) {
                main = lerpRgb(rgb, 0xFFFFFF, 0.45f);
                dark = lerpRgb(rgb, 0x000000, 0.72f);
                light = 0xFFFFFF;
            } else if (race == null) {
                main = hovered ? 0x80858C : 0x555A61;
                dark = 0x24272C;
                light = 0x80858C;
            } else {
                main = hovered ? 0xFFFFFF : SILVER;
                dark = 0x39404A;
                light = 0xFFFFFF;
            }
            drawEmblem(g, kind, x0, y0, p, main, dark, light);
            // Marca bajo el elegido
            if (isSelected) {
                g.fill(cx - 3, rowY + emblemSize / 2 + 3, cx + 4, rowY + emblemSize / 2 + 4, (0xFF << 24) | rgb);
            }
        }
        // Chispitas que suben del emblema elegido
        emblemTimer += dt * 5.0f;
        while (emblemTimer >= 1.0f) {
            emblemTimer -= 1.0f;
            int index = Math.max(0, Races.ALL.indexOf(selected));
            add(SPARKLE, emblemCenterX(index) + (random.nextFloat() - 0.5f) * emblemSize * 1.3f, rowY + (random.nextFloat() - 0.5f) * emblemSize,
                    0.0f, -9.0f - random.nextFloat() * 6.0f, 0.5f + random.nextFloat() * 0.5f, rgb);
        }
    }

    // Emblemas dibujados con fórmulas, píxel a píxel (p = lado de cada píxel). kind: 0 humano (escudo), 1 elfo (hoja), 2 candado
    private static void drawEmblem(GuiGraphics g, int kind, int x0, int y0, int p, int main, int dark, int light) {
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = emblemPixel(kind, x, y);
                if (v == 0) {
                    continue;
                }
                int c = v == 1 ? main : v == 2 ? light : dark;
                g.fill(x0 + x * p, y0 + y * p, x0 + (x + 1) * p, y0 + (y + 1) * p, 0xFF000000 | c);
            }
        }
    }

    // 0 = nada, 1 = color principal, 2 = claro, 3 = oscuro
    private static int emblemPixel(int kind, int x, int y) {
        switch (kind) {
            case 0 -> {
                // Escudo con una cruz
                float dx = Math.abs(x - 7.5f);
                float hw = y <= 8 ? 5.5f : 5.5f * (1.0f - (y - 8) / 7.5f);
                if (y < 1 || y > 15 || dx > hw) {
                    return 0;
                }
                boolean border = dx > hw - 1.1f || y == 1 || y >= 15 || (y > 8 && dx > hw - 1.6f);
                if (border) {
                    return 1;
                }
                if ((dx < 0.9f && y >= 3 && y <= 12) || (y >= 4 && y <= 5 && dx < 3.2f)) {
                    return 2;
                }
                return 3;
            }
            case 1 -> {
                // Hoja en diagonal con su nervio y el rabito
                float px = x;
                float py = 15 - y;
                float s = (px + py) / 1.4142f;
                float d = (px - py) / 1.4142f;
                float halfWidth = s >= 3.0f && s <= 19.0f ? 4.4f * (float) Math.sin(Math.PI * (s - 3.0f) / 16.0f) : 0.0f;
                if (s < 3.0f && s >= 0.0f && Math.abs(d) < 0.8f) {
                    return 1;
                }
                if (Math.abs(d) <= halfWidth) {
                    return Math.abs(d) < 0.8f ? 2 : 1;
                }
                return 0;
            }
            default -> {
                // Candado: arco arriba y cuerpo con ojo de cerradura
                float dx = x - 7.5f;
                float dy = y - 7.5f;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (y <= 8 && dist <= 4.2f && dist >= 2.6f) {
                    return 1;
                }
                if (x >= 3 && x <= 12 && y >= 8 && y <= 14) {
                    boolean key = (x == 7 || x == 8) && y >= 10 && y <= 12;
                    return key ? 3 : 1;
                }
                return 0;
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Barras de cine y controles de las esquinas

    private void drawBars(GuiGraphics g, int mouseX, int mouseY, float ease) {
        int bar = Math.round(barH() * ease);
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
        int rgb = accent();
        // Arriba: el título a un lado y la raza que ya tienes
        int ty = (barH() - 8) / 2;
        if (ease > 0.6f) {
            g.drawString(font, Component.translatable("screen.comfystales.title").withStyle(ChatFormatting.BOLD), 10, ty, 0xFF000000 | GOLD, true);
            Race current = Races.byId(ClientRaces.race());
            if (current != null) {
                Component yours = Component.translatable("screen.comfystales.your_race",
                        Component.translatable(current.nameKey()).withStyle(style -> style.withColor(rgb)));
                g.drawString(font, yours, width - 12 - font.width(yours), ty, 0xFF000000 | TEXT_DIM, false);
            }
        }
        // Flecha de volver (arriba a la derecha, bajo la barra)
        boolean backHover = inside(mouseX, mouseY, backX - 4, backY - 4, 26, 18);
        int ac = backHover ? 0xFFFFFFFF : 0xFFC9D0D8;
        for (int c = 0; c < 5; c++) {
            g.fill(backX + c, backY + 5 - c, backX + c + 1, backY + 6 + c, ac);
        }
        g.fill(backX + 3, backY + 4, backX + 17, backY + 7, ac);
        if (backHover) {
            tooltip = Component.translatable(firstTime ? "screen.comfystales.later" : "screen.comfystales.close");
        }
        // Abajo a la derecha: cambiar de vista y activar la animación
        if (ease > 0.6f) {
            boolean viewHover = inside(mouseX, mouseY, viewX - 3, iconsY - 3, 20, 20);
            drawViewIcon(g, viewX, iconsY, viewHover ? 0xFFFFFFFF : 0xFFC9D0D8);
            if (viewHover) {
                tooltip = Component.translatable("screen.comfystales.view_tip");
            }
            boolean runHover = hasPreview(selected) && inside(mouseX, mouseY, runX - 3, iconsY - 3, 20, 20);
            drawRunToggle(g, runX, iconsY, autoRun, hasPreview(selected), runHover, rgb);
            if (runHover) {
                tooltip = Component.translatable("screen.comfystales.run_tip");
            }
            // Pista para girar, abajo a la izquierda (se va al girar por primera vez)
            if (!everDragged) {
                int pa = Math.round((0.55f + 0.25f * Mth.sin(Util.getMillis() / 400.0f)) * 255.0f);
                g.drawString(font, Component.translatable("screen.comfystales.drag_hint"), 10, height - barH() / 2 - 4, (pa << 24) | TEXT, false);
            }
        }
    }

    // Icono de "girar el personaje": dos flechas curvas formando un círculo
    // Icono de "cambiar de vista": un ojo en píxeles
    private static final String[] EYE = {
            "...#######...",
            ".##.......##.",
            "#....###....#",
            "#...#####...#",
            "#....###....#",
            ".##.......##.",
            "...#######...",
    };

    private static void drawViewIcon(GuiGraphics g, int x, int y, int color) {
        for (int row = 0; row < EYE.length; row++) {
            for (int col = 0; col < EYE[row].length(); col++) {
                if (EYE[row].charAt(col) == '#') {
                    g.fill(x + col + 1, y + row + 3, x + col + 2, y + row + 4, color);
                }
            }
        }
    }

    // El interruptor de la carrera: una pastilla con un círculo que se mueve
    private static void drawRunToggle(GuiGraphics g, int x, int y, boolean on, boolean enabled, boolean hover, int rgb) {
        int base = !enabled ? 0xFF3A3D42 : on ? (0xFF000000 | rgb) : hover ? 0xFFE0E5EA : 0xFFC9D0D8;
        g.fill(x, y + 3, x + 16, y + 11, base);
        g.fill(x + 1, y + 2, x + 15, y + 3, base);
        g.fill(x + 1, y + 11, x + 15, y + 12, base);
        int kx = on ? x + 9 : x + 1;
        g.fill(kx, y + 4, kx + 6, y + 10, 0xFF0B0D10);
        g.fill(kx + 1, y + 3, kx + 5, y + 11, 0xFF0B0D10);
    }

    private static boolean hasPreview(Race race) {
        if (race == null) {
            return false;
        }
        for (Race.Ability ability : race.abilities()) {
            if (ability.preview() != null) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Partículas (en coordenadas de la pantalla)

    private static final int FIREFLY = 0;
    private static final int LEAF = 1;
    private static final int SPARKLE = 2;
    private static final int PUFF = 3;
    private static final int[] LEAF_COLORS = {0xFF6FA94A, 0xFF8CC35A, 0xFF4F8A35, 0xFFE7A6C8, 0xFFF0C3DA};

    private void updateParticles(float dt) {
        int bar = barH();
        fireflyTimer += dt * 6.0f;
        while (fireflyTimer >= 1.0f) {
            fireflyTimer -= 1.0f;
            add(FIREFLY, random.nextFloat() * width, height * (0.3f + random.nextFloat() * 0.6f),
                    (random.nextFloat() - 0.5f) * 5.0f, -2.0f - random.nextFloat() * 4.0f, 3.0f + random.nextFloat() * 2.5f, 0xE4F79A);
        }
        if (selected == Races.ELF) {
            leafTimer += dt * 2.0f;
            while (leafTimer >= 1.0f) {
                leafTimer -= 1.0f;
                add(LEAF, random.nextFloat() * width, bar + random.nextFloat() * 10.0f, (random.nextFloat() - 0.5f) * 6.0f,
                        7.0f + random.nextFloat() * 6.0f, 9.0f, LEAF_COLORS[random.nextInt(LEAF_COLORS.length)]);
            }
        }
        sparkleTimer += dt * 3.0f;
        while (sparkleTimer >= 1.0f) {
            sparkleTimer -= 1.0f;
            add(SPARKLE, centerX + (random.nextFloat() - 0.5f) * blockPx * 1.9f, feetY - random.nextFloat() * blockPx * 2.1f,
                    0.0f, -1.5f, 0.8f + random.nextFloat() * 0.5f, 0xF4F8E4);
        }
        // Cada saltito suelta unas hojitas de los pies
        if (preview.landed) {
            for (int i = 0; i < 4; i++) {
                add(PUFF, centerX + (random.nextFloat() - 0.5f) * blockPx * 0.6f, feetY - 1.0f,
                        (random.nextFloat() - 0.5f) * 22.0f, -8.0f - random.nextFloat() * 10.0f, 0.6f + random.nextFloat() * 0.3f,
                        LEAF_COLORS[random.nextInt(3)]);
            }
        }
        particles.removeIf(p -> !p.update(dt, width, height));
    }

    private void add(int kind, float x, float y, float vx, float vy, float life, int color) {
        if (particles.size() < 220) {
            particles.add(new Particle(kind, x, y, vx, vy, life, color & 0xFFFFFF, random.nextFloat() * 10.0f));
        }
    }

    private static final class Particle {
        final int kind;
        float x;
        float y;
        float vx;
        float vy;
        final float life;
        final int rgb;
        final float seed;
        float age;

        Particle(int kind, float x, float y, float vx, float vy, float life, int rgb, float seed) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.life = life;
            this.rgb = rgb;
            this.seed = seed;
        }

        boolean update(float dt, int w, int h) {
            age += dt;
            x += vx * dt;
            y += vy * dt;
            if (kind == LEAF) {
                x += Mth.sin(age * 2.2f + seed) * 9.0f * dt;
            } else if (kind == FIREFLY) {
                x += Mth.sin(age * 1.7f + seed) * 4.0f * dt;
            } else if (kind == PUFF) {
                vy += 40.0f * dt;
            }
            return age < life && y > -4 && y < h + 4 && x > -4 && x < w + 4;
        }

        void draw(GuiGraphics g, int ox, int oy) {
            float t = age / life;
            int px = ox + Math.round(x);
            int py = oy + Math.round(y);
            switch (kind) {
                case FIREFLY -> {
                    float a = Mth.sin(Mth.PI * t) * (0.6f + 0.4f * Mth.sin(age * 6.0f + seed));
                    g.fill(px - 1, py - 1, px + 2, py + 2, (Math.round(a * 0x45) << 24) | rgb);
                    g.fill(px, py, px + 1, py + 1, (Math.round(a * 0xFF) << 24) | rgb);
                }
                case LEAF -> {
                    int a = Math.round(Math.min(1.0f, (1.0f - t) * 4.0f) * 0xE0) << 24;
                    if (((int) (age * 3.0f + seed)) % 2 == 0) {
                        g.fill(px, py, px + 2, py + 1, a | rgb);
                    } else {
                        g.fill(px, py, px + 1, py + 2, a | rgb);
                    }
                }
                case SPARKLE -> {
                    float size = Mth.sin(Mth.PI * t) * 2.4f;
                    int arm = Math.round(size);
                    int c = (Math.round(Mth.sin(Mth.PI * t) * 0xE0) << 24) | rgb;
                    g.fill(px, py, px + 1, py + 1, c);
                    if (arm > 0) {
                        g.fill(px - arm, py, px, py + 1, c);
                        g.fill(px + 1, py, px + 1 + arm, py + 1, c);
                        g.fill(px, py - arm, px + 1, py, c);
                        g.fill(px, py + 1, px + 1, py + 1 + arm, c);
                    }
                }
                default -> g.fill(px, py, px + 1, py + 1, (Math.round((1.0f - t) * 0xFF) << 24) | rgb);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ratón y teclado

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (inside(mouseX, mouseY, backX - 4, backY - 4, 26, 18)) {
                click();
                onClose();
                return true;
            }
            if (inside(mouseX, mouseY, btnX, btnY, btnW, btnH) && !isCurrent()) {
                click();
                choose();
                return true;
            }
            for (int i = 0; i < SLOTS; i++) {
                int cx = emblemCenterX(i);
                if (inside(mouseX, mouseY, cx - emblemSize / 2 - 4, rowY - emblemSize / 2 - 4, emblemSize + 8, emblemSize + 8)) {
                    if (i < Races.ALL.size()) {
                        select(Races.ALL.get(i));
                    }
                    return true;
                }
            }
            if (inside(mouseX, mouseY, viewX - 3, iconsY - 3, 20, 20)) {
                click();
                // Frente -> perfil -> espalda -> frente
                float next = preview.targetYaw;
                float current = Mth.wrapDegrees(preview.yaw);
                if (Math.abs(current) < 45.0f) {
                    next = RacePreview.PROFILE;
                } else if (Math.abs(current - RacePreview.PROFILE) < 45.0f) {
                    next = RacePreview.BACK;
                } else {
                    next = RacePreview.FRONT;
                }
                preview.targetYaw = preview.nearest(next);
                everDragged = true;
                return true;
            }
            if (hasPreview(selected) && inside(mouseX, mouseY, runX - 3, iconsY - 3, 20, 20)) {
                click();
                autoRun = !autoRun;
                return true;
            }
            // Mantener el clic en la zona del personaje (a la izquierda de la columna de texto) = girarlo
            if (mouseX < sceneRight && mouseY > barH() && mouseY < rowY - emblemSize / 2 - 6) {
                preview.dragging = true;
                everDragged = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (preview.dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            // Arrastrar a la derecha gira al personaje hacia la derecha (como girar una figura con la mano)
            preview.yaw -= (float) dragX * 1.4f;
            preview.targetYaw = preview.yaw;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (preview.dragging && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            preview.dragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= colX - 6 && mouseX < colX + colW + 6 && mouseY >= regionTop && mouseY < regionBottom) {
            scrollTarget -= (float) scrollY * 16.0f;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            choose();
            return true;
        }
        // Flechas: pasar de una raza a otra
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) {
            int index = Math.max(0, Races.ALL.indexOf(selected));
            int next = Mth.clamp(index + (keyCode == GLFW.GLFW_KEY_LEFT ? -1 : 1), 0, Races.ALL.size() - 1);
            select(Races.ALL.get(next));
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Para las capturas de prueba

    void devView(float angle) {
        preview.targetYaw = preview.nearest(angle);
    }

    void devSelect(Race race) {
        selected = race;
        textFade = 0.0f;
        preview.bow();
    }

    void devBow() {
        preview.bow();
    }

    float devAir() {
        return preview.devAir();
    }

    void devScroll(float amount) {
        scrollTarget = amount;
    }
}
