package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Advisor;
import com.comfyghoster.comfysmonitor.core.Advisor.Advice;
import com.comfyghoster.comfysmonitor.core.MixinOverlap;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña CONSEJOS: una lista de cosas concretas para que el juego vaya mejor. Cada consejo es una tarjeta con su gravedad (Crítico en
// rojo, Importante en ámbar, Sugerencia en verde) y su título; al pulsarla se abre: "Por qué", "Qué hacer" (pasos) y "Datos" (los
// números del monitor que lo demuestran). Si hay algo que pegar (argumentos de Java), un botón "Copiar".
// Los consejos se calculan en un hilo aparte (Advisor): aquí solo se dibujan. Los textos largos se cortan en líneas una sola vez
public class AdviceTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.WRITABLE_BOOK);
    private static final int HEADER_H = 26;
    private static final int GAP = 4;
    private static final int STICKY_H = 22;

    private final Set<String> open = new HashSet<>();
    private boolean firstOpened;
    private Advisor.Result cachedFor;
    private int cachedWidth = -1;
    private int openVersion;
    private int cachedOpenVersion = -1;
    private Card[] cards = new Card[0];
    private List<FormattedCharSequence> intro = List.of();
    private String summaryText = "";
    // La lista de partes de Minecraft que parchean 2 mods o más (de MixinOverlap)
    private String[] mixinRows = new String[0];
    private String[] mixinTips = new String[0];
    private boolean[] mixinHot = new boolean[0];
    private static final int MIXIN_ROW_H = 12;
    private static final String[] HOVER = new String[64];
    private static final String[] COPY_HOVER = new String[64];

    static {
        for (int i = 0; i < HOVER.length; i++) {
            HOVER[i] = "advice:" + i;
            COPY_HOVER[i] = "advice-copy:" + i;
        }
    }

    // Una tarjeta con sus textos ya cortados en líneas
    private static final class Card {
        Advice advice;
        String chip;
        String category;
        boolean expanded;
        List<FormattedCharSequence> why = List.of();
        List<FormattedCharSequence> steps = List.of();
        List<FormattedCharSequence> evidence = List.of();
        int height;
    }

    public AdviceTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "advice";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public void onSelected() {
        Advisor.refreshAsync(false);
    }

    @Override
    public String badge(Snapshot s) {
        Advisor.Result r = Advisor.result;
        if (r == null) {
            return Tr.get(Advisor.busy ? "comfysmonitor.advice.badge_busy" : "comfysmonitor.advice.badge_none");
        }
        if (r.critical() > 0) {
            return Tr.fmt("comfysmonitor.advice.badge_critical", r.critical());
        }
        if (r.important() > 0) {
            return Tr.fmt("comfysmonitor.advice.badge_important", r.important());
        }
        return r.items().isEmpty() ? Tr.get("comfysmonitor.advice.badge_ok") : Tr.fmt("comfysmonitor.advice.badge_suggestions", r.suggestions());
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.advice.subtitle");
    }

    private void prepare(int width) {
        Advisor.Result r = Advisor.result;
        if (r == cachedFor && width == cachedWidth && openVersion == cachedOpenVersion) {
            return;
        }
        if (r != cachedFor && r != null && !firstOpened && !r.items().isEmpty()) {
            // (la primera vez se abre el primer consejo, para que se vea cómo es)
            firstOpened = true;
            open.add(r.items().get(0).id());
        }
        cachedFor = r;
        cachedWidth = width;
        cachedOpenVersion = openVersion;
        if (r == null) {
            cards = new Card[0];
            intro = List.of();
            summaryText = Tr.get("comfysmonitor.advice.analyzing");
            return;
        }
        summaryText = Tr.fmt("comfysmonitor.advice.summary", r.critical(), r.important(), r.suggestions());
        List<String> notes = new ArrayList<>();
        if (r.source() != null) {
            notes.add(Tr.fmt("comfysmonitor.advice.dev_source", r.source(), r.mods()));
        }
        if (r.items().isEmpty()) {
            notes.add(Tr.get("comfysmonitor.advice.none"));
        }
        if (r.source() == null && !r.mixinsRead() && MixinOverlap.error != null) {
            notes.add(Tr.get("comfysmonitor.advice.mixins_unreadable"));
        }
        intro = notes.isEmpty() ? List.of() : wrap(String.join(" ", notes), width - 14);
        var targets = r.source() == null && MixinOverlap.result != null ? MixinOverlap.result : List.<MixinOverlap.Target>of();
        int mn = Math.min(14, targets.size());
        mixinRows = new String[mn];
        mixinTips = new String[mn];
        mixinHot = new boolean[mn];
        for (int i = 0; i < mn; i++) {
            MixinOverlap.Target mt = targets.get(i);
            mixinRows[i] = Tr.fmt("comfysmonitor.advice.mixin_row", mt.simpleName(), mt.mods().length, String.join(", ", mt.mods()));
            mixinTips[i] = mt.className() + " · " + String.join(", ", mt.mods());
            mixinHot[i] = mt.hot();
        }
        int textW = width - 22;
        Card[] out = new Card[Math.min(64, r.items().size())];
        for (int i = 0; i < out.length; i++) {
            Card c = new Card();
            c.advice = r.items().get(i);
            c.chip = Tr.get("comfysmonitor.advice.sev." + c.advice.severity());
            c.category = Tr.get("comfysmonitor.advice.cat." + c.advice.category());
            c.expanded = open.contains(c.advice.id());
            c.height = HEADER_H;
            if (c.expanded) {
                c.why = wrap(c.advice.why(), textW);
                List<FormattedCharSequence> steps = new ArrayList<>();
                int n = 1;
                for (String step : c.advice.steps()) {
                    steps.addAll(font().split(Component.literal(n++ + ". " + step), textW - 8));
                }
                c.steps = steps;
                c.evidence = c.advice.evidence() == null || c.advice.evidence().isEmpty() ? List.of() : wrap(c.advice.evidence(), textW);
                c.height += 4 + 12 + c.why.size() * 10 + 4 + 12 + c.steps.size() * 10 + 4;
                if (!c.evidence.isEmpty()) {
                    c.height += 12 + c.evidence.size() * 10 + 4;
                }
                if (c.advice.copy() != null) {
                    c.height += 20;
                }
                c.height += 4;
            }
            out[i] = c;
        }
        cards = out;
    }

    @Override
    public int stickyHeight() {
        return STICKY_H;
    }

    @Override
    public void renderSticky(Snapshot s, int x0, int y, int x1) {
        Look.Theme t = t();
        g().fill(x0, y, x1, y + STICKY_H, t.bar);
        g().fill(x0, y + STICKY_H - 1, x1, y + STICKY_H, t.separator);
        Advisor.Result r = Advisor.result;
        // Las cuentas: rojo, ámbar y verde
        int tx = x0 + 6;
        if (r == null || Advisor.busy) {
            g().drawString(font(), Tr.get("comfysmonitor.advice.analyzing"), tx, y + 7, t.subtext, false);
        } else {
            tx = count(tx, y, r.critical(), "comfysmonitor.advice.count_critical", t.danger);
            tx = count(tx, y, r.important(), "comfysmonitor.advice.count_important", t.warn);
            count(tx, y, r.suggestions(), "comfysmonitor.advice.count_suggestions", t.accentText);
        }
        // Actualizar
        int bw = 78;
        int bx = x1 - 4 - bw;
        int by = y + 3;
        boolean over = ui.mouseX() >= bx && ui.mouseX() < bx + bw && ui.mouseY() >= by && ui.mouseY() < by + 16;
        Look.button(g(), bx, by, bw, 16, ui.hover("advice-refresh", over && !Advisor.busy), ui.pressed("advice-refresh"), false, !Advisor.busy);
        String label = Tr.get("comfysmonitor.advice.refresh");
        g().drawString(font(), label, bx + (bw - font().width(label)) / 2, by + 6, Advisor.busy ? t.disabled : t.text, false);
        if (over) {
            ui.tooltip(font().split(Component.translatable("comfysmonitor.advice.refresh.tooltip"), 220));
        }
    }

    private int count(int x, int y, int n, String key, int color) {
        Look.Theme t = t();
        g().fill(x, y + 8, x + 5, y + 13, n > 0 ? color : t.disabled);
        String text = Tr.fmt(key, n);
        g().drawString(font(), text, x + 8, y + 7, n > 0 ? t.text : t.subtext, false);
        return x + 8 + font().width(text) + 12;
    }

    @Override
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1) {
        int bw = 78;
        int bx = x1 - 4 - bw;
        if (mouseX >= bx && mouseX < bx + bw && mouseY >= y + 3 && mouseY < y + 19 && !Advisor.busy) {
            ui.press("advice-refresh");
            Advisor.refreshAsync(true);
            return true;
        }
        return false;
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(width);
        int h = intro.isEmpty() ? 2 : noteHeight(intro) + 4;
        for (Card c : cards) {
            h += c.height + GAP;
        }
        if (mixinRows.length > 0) {
            h += 8 + SECTION_H + mixinRows.length * MIXIN_ROW_H;
        }
        return h + 6;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(x1 - x0);
        Look.Theme t = t();
        int y = y0;
        if (!intro.isEmpty()) {
            note(intro, x0, y, x1, false);
            y += noteHeight(intro) + 4;
        } else {
            y += 2;
        }
        if (Advisor.result == null) {
            if (visible(y, 20)) {
                g().drawString(font(), Tr.get("comfysmonitor.advice.analyzing"), x0 + 6, y + 6, t.subtext, false);
            }
            return;
        }
        for (int i = 0; i < cards.length; i++) {
            Card c = cards[i];
            if (visible(y, c.height)) {
                drawCard(i, c, x0, y, x1);
            }
            y += c.height + GAP;
        }
        // Las partes de Minecraft que tocan varios mods (las "calientes", en ámbar)
        if (mixinRows.length > 0) {
            y += 8;
            section(Tr.get("comfysmonitor.advice.mixin_section"), Tr.get("comfysmonitor.advice.mixin_section_note"), x0, y, x1);
            y += SECTION_H;
            for (int i = 0; i < mixinRows.length; i++) {
                if (visible(y, MIXIN_ROW_H)) {
                    g().fill(x0 + 4, y + 3, x0 + 8, y + 7, mixinHot[i] ? t.warn : t.disabled);
                    g().drawString(font(), Look.fit(font(), mixinRows[i], x1 - x0 - 18), x0 + 12, y + 1, mixinHot[i] ? t.text : t.subtext, false);
                    if (over(x0, y, x1, y + MIXIN_ROW_H)) {
                        ui.tooltip(font().split(Component.literal(mixinTips[i]), 280));
                    }
                }
                y += MIXIN_ROW_H;
            }
        }
    }

    private void drawCard(int i, Card c, int x0, int y, int x1) {
        Look.Theme t = t();
        int sev = c.advice.severity();
        int color = sev == Advisor.CRITICAL ? t.danger : sev == Advisor.IMPORTANT ? t.warn : t.accent;
        int soft = sev == Advisor.CRITICAL ? t.dangerSoft : sev == Advisor.IMPORTANT ? t.warnSoft : t.accentSoft;
        Look.card(g(), x0, y, x1, y + c.height);
        boolean overHeader = over(x0, y, x1, y + HEADER_H);
        float h = ui.hover(HOVER[i], overHeader);
        if (h > 0.01f) {
            g().fill(x0 + 1, y + 1, x1 - 1, y + HEADER_H - 1, Look.withAlpha(t.rowHover, h));
        }
        // La raya de la gravedad
        g().fill(x0 + 1, y + 1, x0 + 4, y + c.height - 1, color);
        // La etiqueta (Crítico / Importante / Sugerencia)
        int chipW = font().width(c.chip) + 8;
        g().fill(x0 + 9, y + 4, x0 + 9 + chipW, y + 14, soft);
        g().drawString(font(), c.chip, x0 + 13, y + 5, sev == Advisor.SUGGESTION ? t.accentText : color, false);
        int titleX = x0 + 9 + chipW + 6;
        int room = x1 - titleX - 18;
        g().drawString(font(), Component.literal(Look.fit(font(), c.advice.title(), room)).withStyle(ChatFormatting.BOLD), titleX, y + 5, t.text, false);
        g().drawString(font(), Look.fit(font(), c.category, x1 - x0 - 30), x0 + 9, y + 16, t.subtext, false);
        Look.icon(g(), c.expanded ? Look.ARROW_OPEN : Look.ARROW_RIGHT, x1 - 12, y + 10, t.subtext);
        if (overHeader && !c.expanded && font().width(c.advice.title()) > room) {
            ui.tooltip(font().split(Component.literal(c.advice.title()), 260));
        }
        if (!c.expanded) {
            return;
        }
        int tx = x0 + 11;
        int ly = y + HEADER_H + 4;
        g().fill(tx, ly - 3, x1 - 6, ly - 2, t.separator);
        ly = section(tx, ly, Tr.get("comfysmonitor.advice.why"), c.why, t.header);
        ly = section(tx, ly, Tr.get("comfysmonitor.advice.what"), c.steps, t.text);
        if (!c.evidence.isEmpty()) {
            ly = section(tx, ly, Tr.get("comfysmonitor.advice.evidence"), c.evidence, t.subtext);
        }
        if (c.advice.copy() != null) {
            String label = Tr.get("comfysmonitor.advice.copy");
            int bw = font().width(label) + 16;
            boolean overCopy = over(tx, ly, tx + bw, ly + 16);
            Look.button(g(), tx, ly, bw, 16, ui.hover(COPY_HOVER[i], overCopy), ui.pressed(COPY_HOVER[i]), true, true);
            g().drawString(font(), label, tx + 8, ly + 6, 0xFFFFFFFF, false);
            if (overCopy) {
                ui.tooltip(font().split(Component.literal(c.advice.copy()), 280));
            }
        }
    }

    private int section(int x, int y, String title, List<FormattedCharSequence> lines, int color) {
        Look.heading(g(), font(), title, x, y + 1, 1.0f, t().header);
        y += 12;
        for (FormattedCharSequence line : lines) {
            if (visible(y, 10)) {
                g().drawString(font(), line, x + 2, y, color, false);
            }
            y += 10;
        }
        return y + 4;
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        int y = y0 + (intro.isEmpty() ? 2 : noteHeight(intro) + 4);
        for (int i = 0; i < cards.length; i++) {
            Card c = cards[i];
            if (mouseY >= y && mouseY < y + HEADER_H) {
                // Abrir / cerrar la tarjeta
                if (c.expanded) {
                    open.remove(c.advice.id());
                } else {
                    open.add(c.advice.id());
                }
                openVersion++;
                ui.playSound(SoundEvents.UI_BUTTON_CLICK.value(), c.expanded ? 0.9f : 1.2f, 0.4f);
                return true;
            }
            if (c.expanded && c.advice.copy() != null) {
                int copyY = y + c.height - 4 - 20;
                int bw = font().width(Tr.get("comfysmonitor.advice.copy")) + 16;
                if (mouseX >= x0 + 11 && mouseX < x0 + 11 + bw && mouseY >= copyY && mouseY < copyY + 16) {
                    ui.press(COPY_HOVER[i]);
                    try {
                        Minecraft.getInstance().keyboardHandler.setClipboard(c.advice.copy());
                        ui.notice(Tr.get("comfysmonitor.advice.copied"), true);
                    } catch (Throwable ignored) {
                        ui.notice(Tr.get("comfysmonitor.advice.copy_failed"), false);
                    }
                    return true;
                }
            }
            y += c.height + GAP;
        }
        return false;
    }

    // (pruebas) abre todos los consejos de una categoría, o el que tenga ese id
    public void devOpen(String idOrCategory) {
        Advisor.Result r = Advisor.result;
        if (r == null) {
            return;
        }
        for (Advice a : r.items()) {
            if (a.id().equals(idOrCategory) || a.category().equals(idOrCategory) || a.id().startsWith(idOrCategory)) {
                open.add(a.id());
            }
        }
        openVersion++;
    }

    public void devCloseAll() {
        open.clear();
        openVersion++;
    }

    // (pruebas) dónde empieza la lista de partes del juego que tocan varios mods
    public int devMixinOffset() {
        int y = intro.isEmpty() ? 2 : noteHeight(intro) + 4;
        for (Card c : cards) {
            y += c.height + GAP;
        }
        return y;
    }

    public int devMixinRows() {
        return mixinRows.length;
    }

    // (pruebas) dónde empieza la primera tarjeta de esa categoría (para desplazar la lista hasta ella)
    public int devOffsetOf(String idOrCategory) {
        int y = intro.isEmpty() ? 2 : noteHeight(intro) + 4;
        for (Card c : cards) {
            if (c.advice.id().startsWith(idOrCategory) || c.advice.category().equals(idOrCategory)) {
                return y;
            }
            y += c.height + GAP;
        }
        return 0;
    }
}
