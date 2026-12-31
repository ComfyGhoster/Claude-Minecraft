package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.Snapshot.TypeRow;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña ENTIDADES: los tipos de entidad (mobs, objetos tirados, flechas...) y de bloques con datos (cofres, hornos, máquinas...) que
// más tiempo gastan. Para cada uno: cuántos hay, cuánto tardan en dibujarse (ms por fotograma) y en pensar (ms por tick) y de qué mod son.
// Arriba, la suma por mod: así se ve enseguida si un mod de criaturas o de máquinas pesa mucho
public class EntitiesTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.ARMOR_STAND);
    private static final int ROW_H = 13;
    private static final int MAX_ROWS = 25;

    private Snapshot cachedFor;
    private int cachedWidth = -1;
    private List<FormattedCharSequence> intro = List.of();
    private String[][] entityCells = new String[0][];
    private String[][] blockCells = new String[0][];
    private String[][] modCells = new String[0][];

    public EntitiesTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "entities";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public void onSnapshot(Snapshot s) {
        cachedFor = null;
    }

    private void prepare(Snapshot s, int width) {
        if (cachedFor == s && cachedWidth == width) {
            return;
        }
        cachedFor = s;
        cachedWidth = width;
        intro = font().split(Component.translatable(s.server ? "comfysmonitor.entities.intro" : "comfysmonitor.entities.intro_client"), width - 14);
        entityCells = cells(s.entities);
        blockCells = cells(s.blockEntities);
        int n = Math.min(6, s.entityMods.length);
        modCells = new String[n][];
        for (int i = 0; i < n; i++) {
            Snapshot.NamespaceRow r = s.entityMods[i];
            modCells[i] = new String[] { r.modName(), Fmt.dec(r.count(), 0), ms(r.renderMs()), ms(r.tickMs()) };
        }
    }

    private String[][] cells(TypeRow[] rows) {
        int n = Math.min(MAX_ROWS, rows.length);
        String[][] out = new String[n][];
        for (int i = 0; i < n; i++) {
            TypeRow r = rows[i];
            if (r.cacheName == null) {
                r.cacheName = displayName(r);
            }
            out[i] = new String[] { r.cacheName, r.modName, Fmt.dec(Math.max(r.renderCount, r.tickCount), 0), ms(r.renderMs),
                    ms(r.tickMs) };
        }
        return out;
    }

    // Milisegundos con 2 decimales; lo que casi no gasta sale como "<0,01" (mejor que un 0,00 que parece que no se midió)
    private static String ms(float v) {
        if (v <= 0.0f) {
            return "0";
        }
        return v < 0.01f ? "<" + Fmt.dec(0.01, 2) : Fmt.dec(v, 2);
    }

    // El nombre para enseñar: el traducido de la entidad; los bloques con datos no tienen, así que se arregla su id ("chest" -> "Chest")
    private static String displayName(TypeRow r) {
        try {
            if (!r.block && r.type instanceof EntityType<?> type) {
                return type.getDescription().getString();
            }
        } catch (Throwable ignored) {
            // (se usa el id)
        }
        String path = r.id.substring(r.id.indexOf(':') + 1).replace('_', ' ');
        return path.isEmpty() ? r.id : Character.toUpperCase(path.charAt(0)) + path.substring(1);
    }

    @Override
    public String badge(Snapshot s) {
        return Tr.fmt("comfysmonitor.entities.badge", Fmt.dec(s.entitiesRendered, 0));
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.entities.subtitle");
    }

    private int tableHeight(int rows) {
        return SECTION_H + ROW_H + Math.max(1, rows) * ROW_H + 10;
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(s, width);
        return noteHeight(intro) + 6 + tableHeight(modCells.length) + tableHeight(entityCells.length) + tableHeight(blockCells.length);
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        prepare(s, x1 - x0);
        note(intro, x0, y0, x1, false);
        int y = y0 + noteHeight(intro) + 6;
        String[] typeHeaders = { Tr.get("comfysmonitor.entities.col_type"), Tr.get("comfysmonitor.entities.col_mod"),
                Tr.get("comfysmonitor.entities.col_count"), Tr.get("comfysmonitor.entities.col_render"), Tr.get("comfysmonitor.entities.col_tick") };
        String[] modHeaders = { Tr.get("comfysmonitor.entities.col_mod"), Tr.get("comfysmonitor.entities.col_count"),
                Tr.get("comfysmonitor.entities.col_render"), Tr.get("comfysmonitor.entities.col_tick") };
        y = table(Tr.get("comfysmonitor.entities.by_mod"), modHeaders, modCells, x0, y, x1, true);
        y = table(Tr.get("comfysmonitor.entities.entities"), typeHeaders, entityCells, x0, y, x1, false);
        table(Tr.get("comfysmonitor.entities.blocks"), typeHeaders, blockCells, x0, y, x1, false);
    }

    // Una tabla: título, cabeceras y filas (las columnas de números van alineadas a la derecha)
    private int table(String title, String[] headers, String[][] rows, int x0, int y, int x1, boolean byMod) {
        Look.Theme t = t();
        section(title, null, x0, y, x1);
        y += SECTION_H;
        int[] right = columns(x0, x1, byMod);
        if (visible(y, ROW_H)) {
            for (int c = 0; c < headers.length; c++) {
                if (c < (byMod ? 1 : 2)) {
                    int left = c == 0 ? x0 + 6 : right[c - 1] + 8;
                    g().drawString(font(), headers[c], left, y + 2, t.subtext, false);
                } else {
                    Look.textRight(g(), font(), headers[c], right[c], y + 2, t.subtext);
                }
            }
            boolean overHeader = over(x0, y, x1, y + ROW_H);
            if (overHeader) {
                ui.tooltip(font().split(Component.translatable("comfysmonitor.entities.units"), 220));
            }
        }
        y += ROW_H;
        if (rows.length == 0) {
            if (visible(y, ROW_H)) {
                g().drawString(font(), Tr.get("comfysmonitor.entities.empty"), x0 + 6, y + 2, t.subtext, false);
            }
            y += ROW_H;
        }
        for (int i = 0; i < rows.length; i++) {
            if (visible(y, ROW_H)) {
                String[] cells = rows[i];
                if (i % 2 == 0) {
                    g().fill(x0 + 2, y, x1 - 2, y + ROW_H, t.bar);
                }
                for (int c = 0; c < cells.length; c++) {
                    boolean text = c < (byMod ? 1 : 2);
                    if (text) {
                        int left = c == 0 ? x0 + 6 : right[c - 1] + 8;
                        int room = right[c] - left - 4;
                        g().drawString(font(), Look.fit(font(), cells[c], room), left, y + 2, c == 0 ? t.text : t.subtext, false);
                    } else {
                        Look.textRight(g(), font(), cells[c], right[c], y + 2, t.text);
                    }
                }
            }
            y += ROW_H;
        }
        return y + 10;
    }

    // Dónde acaba cada columna
    private static int[] columns(int x0, int x1, boolean byMod) {
        int w = x1 - x0;
        if (byMod) {
            return new int[] { x0 + w - 170, x0 + w - 116, x0 + w - 58, x1 - 6 };
        }
        return new int[] { x0 + w - 270, x0 + w - 170, x0 + w - 116, x0 + w - 58, x1 - 6 };
    }
}
