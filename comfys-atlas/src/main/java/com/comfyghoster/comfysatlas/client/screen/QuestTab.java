package com.comfyghoster.comfysatlas.client.screen;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.client.ClientQuests;
import com.comfyghoster.comfysatlas.quest.QuestDefinition;
import com.comfyghoster.comfysatlas.quest.QuestObjective;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// LA SECCIÓN DE MISIONES, con estilo de diario escrito a mano:
//  - página IZQUIERDA: el título, un buscador subrayado a tinta, "Activas" / "Completadas" y la lista de misiones agrupada por
//    categoría (cada categoría se pliega y despliega con su flechita)
//  - página DERECHA: la misión elegida: título, descripción, los OBJETIVOS con casillas que se marcan (y el texto se tacha) al
//    cumplirse, y las RECOMPENSAS como objetos en marcos de madera. Las completadas llevan un sello de lacre
//  - adornos propios en las esquinas: una rama con hojas y bayas, una pluma y el sello
public class QuestTab implements AtlasScreen.Tab {
    private static final int ROW = 12;
    private static ResourceLocation selected;
    private static boolean showCompleted;
    private static final Set<String> COLLAPSED = new HashSet<>();

    private final AtlasScreen screen;
    private EditBox search;
    private int scroll;
    // El desplazamiento de la página derecha (si la misión es larga) y su altura total del último dibujo
    private int detailScroll;
    private int detailHeight;
    @Nullable
    private ResourceLocation detailFor;
    private int builtVersion = -1;
    private String builtFilter = "";
    private boolean builtCompleted;
    private final List<Row> rows = new ArrayList<>();

    // Una fila de la lista: una categoría o una misión
    private record Row(@Nullable String category, Component label, @Nullable ClientQuests.Quest quest, int count) {
    }

    public QuestTab(AtlasScreen screen) {
        this.screen = screen;
    }

    @Override
    public Component name() {
        return Component.translatable("comfysatlas.tab.quests");
    }

    @Override
    public int color() {
        return 0x4E7A3A;
    }

    @Override
    public void init(AtlasScreen screen) {
        Font font = Minecraft.getInstance().font;
        String old = search != null ? search.getValue() : "";
        search = new EditBox(font, screen.leftX + 26, screen.pageY + 31, screen.pageW - 40, 10, Component.translatable("comfysatlas.quests.search"));
        search.setBordered(false);
        search.setTextColor(BookArt.INK);
        search.setTextColorUneditable(BookArt.INK_SOFT);
        search.setHint(Component.translatable("comfysatlas.quests.search").withColor(BookArt.INK_FADED & 0xFFFFFF));
        search.setValue(old);
        search.setMaxLength(40);
        search.visible = screen.currentTab() == 1;
        screen.addTabWidget(search);
    }

    @Override
    public void tick() {
        search.visible = screen.currentTab() == 1;
    }

    private int listTop() {
        return screen.pageY + 62;
    }

    private int listBottom() {
        return screen.pageY + screen.pageH - 8;
    }

    // Rehace la lista si cambiaron las misiones, el filtro o la pestaña
    private void rebuild() {
        String filter = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (builtVersion == ClientQuests.version && filter.equals(builtFilter) && builtCompleted == showCompleted) {
            return;
        }
        builtVersion = ClientQuests.version;
        builtFilter = filter;
        builtCompleted = showCompleted;
        rows.clear();
        Map<String, List<ClientQuests.Quest>> byCategory = new LinkedHashMap<>();
        Map<String, Component> names = new LinkedHashMap<>();
        for (ClientQuests.Quest quest : ClientQuests.all()) {
            if (quest.state().completed != showCompleted) {
                continue;
            }
            QuestDefinition def = quest.def();
            if (!filter.isEmpty() && !def.title().getString().toLowerCase(Locale.ROOT).contains(filter)
                    && !def.description().getString().toLowerCase(Locale.ROOT).contains(filter)
                    && !def.category().getString().toLowerCase(Locale.ROOT).contains(filter)) {
                continue;
            }
            String key = def.category().getString();
            names.putIfAbsent(key, def.category());
            byCategory.computeIfAbsent(key, k -> new ArrayList<>()).add(quest);
        }
        byCategory.forEach((key, list) -> {
            rows.add(new Row(key, names.get(key), null, list.size()));
            if (!COLLAPSED.contains(key)) {
                for (ClientQuests.Quest quest : list) {
                    rows.add(new Row(null, quest.def().title(), quest, 0));
                }
            }
        });
        // Si no hay ninguna elegida (o la elegida ya no está en esta lista), la primera
        if (selected == null || rows.stream().noneMatch(r -> r.quest != null && r.quest.def().id().equals(selected))) {
            rows.stream().filter(r -> r.quest != null).findFirst().ifPresent(r -> selected = r.quest.def().id());
        }
        clampScroll();
    }

    private void clampScroll() {
        int max = Math.max(0, rows.size() * ROW - (listBottom() - listTop()));
        scroll = Mth.clamp(scroll, 0, max);
    }

    private int count(boolean completed) {
        int n = 0;
        for (ClientQuests.Quest quest : ClientQuests.all()) {
            if (quest.state().completed == completed) {
                n++;
            }
        }
        return n;
    }

    // ---------- dibujo ----------

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        rebuild();
        Font font = Minecraft.getInstance().font;
        renderList(g, font, mouseX, mouseY);
        renderDetail(g, font, mouseX, mouseY);
    }

    private void renderList(GuiGraphics g, Font font, int mouseX, int mouseY) {
        int x = screen.leftX, w = screen.pageW, top = screen.pageY;
        // Adornos: una rama en la esquina de arriba a la izquierda y la pluma abajo a la derecha (debajo de la lista)
        BookArt.deco(g, BookArt.BRANCH, x + 2, top + 2, 40, 40, false, 0.95f);
        BookArt.deco(g, BookArt.QUILL, x + w - 30, top + screen.pageH - 54, 24, 48, false, 0.75f);
        // Título y adorno
        Component title = Component.translatable("comfysatlas.quests.title");
        g.drawString(font, title, x + w / 2 - font.width(title) / 2, top + 9, BookArt.INK, false);
        BookArt.flourish(g, x + w / 2, top + 19, Math.min(96, w - 60));
        // Buscador: una lupa y una línea a tinta
        BookArt.icon(g, x + 14, top + 30, 18, 0, 9, 9);
        g.fill(x + 14, top + 42, x + w - 12, top + 43, 0x903B2A1A);
        // Activas / Completadas
        Component active = Component.translatable("comfysatlas.quests.active", count(false));
        Component done = Component.translatable("comfysatlas.quests.completed", count(true));
        int ay = top + 48;
        int ax = x + 14, dx = x + w / 2 + 2;
        drawFilter(g, font, active, ax, ay, !showCompleted, mouseX, mouseY);
        drawFilter(g, font, done, dx, ay, showCompleted, mouseX, mouseY);
        // La lista
        int lt = listTop(), lb = listBottom();
        g.enableScissor(x, lt, x + w, lb);
        int y = lt - scroll;
        if (rows.isEmpty()) {
            Component empty = Component.translatable(showCompleted ? "comfysatlas.quests.none_completed" : "comfysatlas.quests.none_active");
            BookArt.wrapped(g, font, empty, x + 16, lt + 6, w - 32, BookArt.INK_FADED, 10);
        }
        for (Row row : rows) {
            if (y + ROW >= lt && y < lb) {
                boolean hover = mouseX >= x + 8 && mouseX < x + w - 8 && mouseY >= y && mouseY < y + ROW && mouseY >= lt && mouseY < lb;
                if (row.category != null) {
                    boolean collapsed = COLLAPSED.contains(row.category);
                    BookArt.icon(g, x + 12, y + 2, collapsed ? 27 : 34, 0, 7, 7);
                    Component label = row.label.copy().append(Component.literal(" (" + row.count + ")"));
                    g.drawString(font, label, x + 22, y + 2, hover ? BookArt.INK : BookArt.INK_RED, false);
                } else {
                    boolean isSelected = row.quest.def().id().equals(selected);
                    if (isSelected) {
                        // Un lavado de tinta suave y un marcapáginas rojo pequeño
                        g.fill(x + 10, y, x + w - 10, y + ROW, 0x283B2A1A);
                        g.fill(x + 10, y, x + 12, y + ROW, 0xFF8A2A22);
                    } else if (hover) {
                        g.fill(x + 10, y, x + w - 10, y + ROW, 0x143B2A1A);
                    }
                    ItemStack icon = iconOf(row.quest.def());
                    g.pose().pushPose();
                    g.pose().translate(x + 16, y + 1, 0);
                    g.pose().scale(0.625f, 0.625f, 1);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                    String text = font.plainSubstrByWidth(row.label.getString(), w - 46);
                    if (text.length() < row.label.getString().length()) {
                        text = font.plainSubstrByWidth(row.label.getString(), w - 52) + "…";
                    }
                    g.drawString(font, text, x + 29, y + 2, isSelected ? BookArt.INK : BookArt.INK_SOFT, false);
                    if (row.quest.state().completed) {
                        BookArt.icon(g, x + w - 22, y + 1, 9, 0, 9, 9);
                    }
                }
            }
            y += ROW;
        }
        g.disableScissor();
        // Barra de desplazamiento fina, a lápiz
        int total = rows.size() * ROW, view = lb - lt;
        if (total > view) {
            int barH = Math.max(12, view * view / total);
            int barY = lt + (view - barH) * scroll / Math.max(1, total - view);
            g.fill(x + w - 7, lt, x + w - 6, lb, 0x303B2A1A);
            g.fill(x + w - 8, barY, x + w - 5, barY + barH, 0x903B2A1A);
        }
    }

    private void drawFilter(GuiGraphics g, Font font, Component text, int x, int y, boolean on, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + font.width(text) && mouseY >= y - 1 && mouseY < y + 10;
        g.drawString(font, text, x, y, on ? BookArt.INK : (hover ? BookArt.INK_SOFT : BookArt.INK_FADED), false);
        if (on) {
            g.fill(x, y + 9, x + font.width(text), y + 10, BookArt.INK_RED);
        }
    }

    private static ItemStack iconOf(QuestDefinition def) {
        if (def.icon() != null) {
            return new ItemStack(def.icon());
        }
        for (QuestObjective objective : def.objectives()) {
            if (objective.displayItem() != null) {
                return new ItemStack(objective.displayItem());
            }
        }
        return new ItemStack(Items.WRITABLE_BOOK);
    }

    private void renderDetail(GuiGraphics g, Font font, int mouseX, int mouseY) {
        int x = screen.rightX + 14, w = screen.pageW - 26, top = screen.pageY + 10;
        int bottom = screen.pageY + screen.pageH - 6;
        ClientQuests.Quest quest = selected != null ? ClientQuests.get(selected) : null;
        if (quest == null) {
            Component empty = Component.translatable("comfysatlas.quests.pick");
            int ew = font.width(empty);
            g.drawString(font, empty, screen.rightX + screen.pageW / 2 - ew / 2, screen.pageY + screen.pageH / 2 - 4, BookArt.INK_FADED, false);
            return;
        }
        if (!quest.def().id().equals(detailFor)) {
            detailFor = quest.def().id();
            detailScroll = 0;
        }
        QuestDefinition def = quest.def();
        g.enableScissor(screen.rightX + 4, screen.pageY + 2, screen.rightX + screen.pageW - 2, bottom);
        int y = top - detailScroll;
        // Título (y sello si está completada)
        int titleW = quest.state().completed ? w - 26 : w;
        y += BookArt.wrapped(g, font, def.title(), x, y, titleW, BookArt.INK, 10);
        if (quest.state().completed) {
            BookArt.deco(g, BookArt.SEAL, x + w - 22, top - 4 - detailScroll, 24, 24, false, 1f);
        }
        Component category = def.category();
        g.drawString(font, category, x, y + 1, BookArt.INK_FADED, false);
        y += 12;
        BookArt.flourish(g, x + w / 2, y, Math.min(96, w));
        y += 11;
        // Descripción
        y += BookArt.wrapped(g, font, def.description(), x, y, w, BookArt.INK_SOFT, 9);
        y += 5;
        // Objetivos
        g.drawString(font, Component.translatable("comfysatlas.quests.objectives"), x, y, BookArt.INK_RED, false);
        y += 10;
        g.fill(x, y, x + w, y + 1, 0x603B2A1A);
        y += 4;
        Component hover = null;
        BlockPos hoverPos = null;
        for (QuestObjective objective : def.objectives()) {
            boolean done = quest.done(objective) || quest.state().completed;
            BookArt.icon(g, x, y, done ? 9 : 0, 0, 9, 9);
            String progress = objective.count() > 1 ? quest.progress(objective) + "/" + objective.count() : "";
            int pw = progress.isEmpty() ? 0 : font.width(progress) + 4;
            boolean located = objective.type() == QuestObjective.Type.LOCATION && objective.pos() != null && Minecraft.getInstance().level != null;
            int textW = w - 14 - pw - (located ? 12 : 0);
            List<FormattedCharSequence> lines = font.split(objective.text(), textW);
            int ly = y + 1;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + 13, ly, done ? BookArt.INK_FADED : BookArt.INK, false);
                if (done) {
                    // Tachado a tinta
                    g.fill(x + 12, ly + 4, x + 14 + font.width(line), ly + 5, 0xB03B2A1A);
                }
                ly += 10;
            }
            if (!progress.isEmpty()) {
                g.drawString(font, progress, x + w - font.width(progress), y + 1, done ? BookArt.INK_FADED : BookArt.INK_SOFT, false);
            }
            if (located) {
                int fx = x + w - pw - 11;
                BookArt.icon(g, fx - 3, y - 4, 16, 40, 16, 16);
                if (mouseX >= fx - 1 && mouseX < fx + 9 && mouseY >= y - 3 && mouseY < y + 10) {
                    hover = Component.translatable("comfysatlas.quests.show_on_map");
                    hoverPos = objective.resolvedPos(Minecraft.getInstance().level);
                }
            }
            y = Math.max(y + 12, ly + 2);
        }
        lastHoverPos = hoverPos;
        y += 3;
        // Recompensas
        if (!def.rewardItems().isEmpty() || def.rewardXp() > 0) {
            g.drawString(font, Component.translatable("comfysatlas.quests.rewards"), x, y, BookArt.INK_RED, false);
            y += 10;
            g.fill(x, y, x + w, y + 1, 0x603B2A1A);
            y += 5;
            int fx = x;
            ItemStack hoverStack = null;
            for (ItemStack stack : def.rewardItems()) {
                BookArt.icon(g, fx, y, 0, 16, 22, 22);
                g.renderItem(stack, fx + 3, y + 3);
                g.renderItemDecorations(font, stack, fx + 3, y + 3);
                if (mouseX >= fx && mouseX < fx + 22 && mouseY >= y && mouseY < y + 22) {
                    hoverStack = stack;
                }
                fx += 25;
            }
            if (def.rewardXp() > 0) {
                BookArt.icon(g, fx, y, 0, 16, 22, 22);
                BookArt.icon(g, fx + 3, y + 3, 24, 16, 16, 16);
                String xp = String.valueOf(def.rewardXp());
                g.pose().pushPose();
                g.pose().translate(0, 0, 200);
                g.drawString(font, xp, fx + 20 - font.width(xp), y + 13, 0xFFE8F8A0, true);
                g.pose().popPose();
                if (mouseX >= fx && mouseX < fx + 22 && mouseY >= y && mouseY < y + 22) {
                    hover = Component.translatable("comfysatlas.quests.xp", def.rewardXp());
                }
            }
            y += 24;
            g.disableScissor();
            if (hoverStack != null) {
                g.renderTooltip(font, hoverStack, mouseX, mouseY);
            }
        } else {
            g.disableScissor();
        }
        detailHeight = y + detailScroll - top + 4;
        // Si no cabe todo: una flechita de tinta abajo (se baja con la rueda)
        if (detailHeight > bottom - top && detailScroll < detailHeight - (bottom - top)) {
            BookArt.icon(g, screen.rightX + screen.pageW - 14, bottom - 8, 34, 0, 7, 7);
        }
        if (quest.state().completed) {
            Component stamp = Component.translatable("comfysatlas.quests.done_stamp");
            g.drawString(font, stamp, x, bottom - 12, BookArt.INK_RED, false);
        }
        if (hover != null) {
            g.renderTooltip(font, hover, mouseX, mouseY);
        }
    }

    @Nullable
    private BlockPos lastHoverPos;

    // ---------- entrada ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = screen.leftX, w = screen.pageW;
        // Ver en el mapa
        if (lastHoverPos != null) {
            screen.showOnMap(lastHoverPos);
            return true;
        }
        // Activas / Completadas
        int ay = screen.pageY + 48;
        if (my >= ay - 1 && my < ay + 10) {
            if (mx >= x + 14 && mx < x + w / 2) {
                setCompleted(false);
                return true;
            }
            if (mx >= x + w / 2 + 2 && mx < x + w - 8) {
                setCompleted(true);
                return true;
            }
        }
        // La lista
        int lt = listTop(), lb = listBottom();
        if (mx >= x + 8 && mx < x + w - 8 && my >= lt && my < lb) {
            int index = (int) ((my - lt + scroll) / ROW);
            if (index >= 0 && index < rows.size()) {
                Row row = rows.get(index);
                if (row.category != null) {
                    if (!COLLAPSED.remove(row.category)) {
                        COLLAPSED.add(row.category);
                    }
                    builtVersion = -1;
                    screen.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.25f);
                } else if (!row.quest.def().id().equals(selected)) {
                    selected = row.quest.def().id();
                    screen.play(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.6f);
                }
                return true;
            }
        }
        return false;
    }

    private void setCompleted(boolean completed) {
        if (showCompleted != completed) {
            showCompleted = completed;
            selected = null;
            scroll = 0;
            screen.play(SoundEvents.BOOK_PAGE_TURN, 1.2f, 0.6f);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (x >= screen.leftX && x < screen.leftX + screen.pageW && y >= listTop() && y < listBottom()) {
            scroll -= (int) (amount * ROW * 2);
            clampScroll();
            return true;
        }
        if (x >= screen.rightX && x < screen.rightX + screen.pageW && y >= screen.pageY && y < screen.pageY + screen.pageH) {
            int max = Math.max(0, detailHeight - (screen.pageH - 16));
            detailScroll = Math.max(0, Math.min(max, detailScroll - (int) (amount * 14)));
            return true;
        }
        return false;
    }

    // (para las pruebas)
    public static void select(ResourceLocation id) {
        selected = id;
    }

    public static void setShowCompleted(boolean completed) {
        showCompleted = completed;
    }
}
