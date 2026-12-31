package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.client.Tr;
import com.comfyghoster.comfysmonitor.core.Fmt;
import com.comfyghoster.comfysmonitor.core.Hotspots;
import com.comfyghoster.comfysmonitor.core.LogSpam;
import com.comfyghoster.comfysmonitor.core.NetStats;
import com.comfyghoster.comfysmonitor.core.Snapshot;
import com.comfyghoster.comfysmonitor.core.WorldStats;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Pestaña MUNDO: lo que pasa "alrededor" del juego, por mod:
// - PARTÍCULAS: cuántas hay vivas, cuántas se crean por segundo, quién las crea y de qué tipo, y lo que tardan en pensar y dibujarse
// - SONIDOS: cuántos por segundo y de quién (un mod que "llena" el juego de sonidos se ve aquí)
// - RED: paquetes que llegan y salen (por mod y por tipo) y los KB por segundo (en un servidor de verdad)
// - REGISTRO: quién escribe más líneas en latest.log, cuántos avisos y errores, y el mensaje que más se repite
// - PUNTOS CALIENTES: los chunks con más entidades, objetos y máquinas (y, en un mundo de un jugador, lo que tardan), con "Ir allí"
// Todo viene calculado una vez por segundo por el muestreador: aquí solo se dibuja (y solo las filas que se ven)
public class WorldTab extends Tab {
    private static final ItemStack ICON = new ItemStack(Items.FIREWORK_ROCKET);
    private static final int ROW_H = 13;
    private static final String[] GO_HOVER = new String[16];

    static {
        for (int i = 0; i < GO_HOVER.length; i++) {
            GO_HOVER[i] = "world-go:" + i;
        }
    }

    private WorldStats.View worldFor;
    private NetStats.View netFor;
    private LogSpam.View logFor;
    private Hotspots.View hotFor;
    private int cachedWidth = -1;
    private List<FormattedCharSequence> intro = List.of();
    private String[] particleTiles = new String[8];
    private String[][] particleMods = new String[0][];
    private String[][] particleTypes = new String[0][];
    private String soundNote = "";
    private String[][] soundMods = new String[0][];
    private String[][] soundTypes = new String[0][];
    private String netNote = "";
    private String[][] netMods = new String[0][];
    private String[][] netTypes = new String[0][];
    private String logNote = "";
    private String[][] logMods = new String[0][];
    private String[][] logMessages = new String[0][];
    private String hotNote = "";
    private String[][] hotRows = new String[0][];
    private Hotspots.Spot[] spots = new Hotspots.Spot[0];
    // (cabeceras de las tablas y huecos de trabajo: se preparan una vez, así no se crea nada en cada fotograma)
    private String[][] headers = new String[9][];
    private String[] tileLabels = new String[4];
    private final int[] colRight = new int[8];
    private final int[] textLeft = new int[8];
    private final int[] textRoom = new int[8];

    public WorldTab(MonitorScreen ui) {
        super(ui);
    }

    @Override
    public String key() {
        return "world";
    }

    @Override
    public ItemStack icon() {
        return ICON;
    }

    @Override
    public String badge(Snapshot s) {
        return Tr.fmt("comfysmonitor.world.badge", WorldStats.view.particlesActive());
    }

    @Override
    public String subtitle(Snapshot s) {
        return Tr.get("comfysmonitor.world.subtitle");
    }

    @Override
    public void onSelected() {
        Hotspots.request();
    }

    private void prepare(int width) {
        WorldStats.View w = WorldStats.view;
        NetStats.View n = NetStats.view;
        LogSpam.View l = LogSpam.view;
        Hotspots.View h = Hotspots.view;
        if (w == worldFor && n == netFor && l == logFor && h == hotFor && width == cachedWidth) {
            return;
        }
        if (width != cachedWidth) {
            intro = font().split(Component.translatable("comfysmonitor.world.intro"), width - 14);
            prepareHeaders();
        }
        worldFor = w;
        netFor = n;
        logFor = l;
        hotFor = h;
        cachedWidth = width;
        // Partículas
        particleTiles[0] = Fmt.dec(w.particlesActive(), 0);
        particleTiles[1] = Tr.fmt("comfysmonitor.world.max", Fmt.dec(w.particlesActiveMax(), 0));
        particleTiles[2] = Fmt.dec(w.particlesPerSec(), 0);
        particleTiles[3] = Tr.get("comfysmonitor.world.per_second");
        particleTiles[4] = Fmt.dec(w.particleTickMs(), 2) + " ms";
        particleTiles[5] = Tr.get("comfysmonitor.world.per_tick");
        particleTiles[6] = Fmt.dec(w.particleRenderMs(), 2) + " ms";
        particleTiles[7] = Tr.get("comfysmonitor.world.per_frame");
        particleMods = keyRows(w.particleMods(), false);
        particleTypes = keyRows(w.particleTypes(), true);
        soundNote = Tr.fmt("comfysmonitor.world.sounds_note", Fmt.dec(w.soundsPerSec(), 1));
        soundMods = keyRows(w.soundMods(), false);
        soundTypes = keyRows(w.soundTypes(), true);
        // Red
        netNote = n.bytesKnown() ? Tr.fmt("comfysmonitor.world.net_note", Fmt.dec(n.inPerSec(), 0), Fmt.dec(n.outPerSec(), 0), Fmt.dec(n.inKbs(), 1),
                Fmt.dec(n.outKbs(), 1)) : Tr.fmt("comfysmonitor.world.net_note_local", Fmt.dec(n.inPerSec(), 0), Fmt.dec(n.outPerSec(), 0));
        netMods = netRows(n.mods(), false, n.bytesKnown());
        netTypes = netRows(n.rows(), true, n.bytesKnown());
        // Registro
        logNote = LogSpam.installed() ? Tr.fmt("comfysmonitor.world.log_note", Fmt.dec(l.linesPerMin(), 0), Fmt.dec(l.minutes(), 1))
                : Tr.get("comfysmonitor.world.log_off");
        logMods = new String[l.mods().length][];
        for (int i = 0; i < logMods.length; i++) {
            LogSpam.ModRow r = l.mods()[i];
            logMods[i] = new String[] { r.mod(), Fmt.dec(r.linesPerMin(), 0), Fmt.dec(r.warns(), 0), Fmt.dec(r.errors(), 0), Fmt.dec(r.lines(), 0) };
        }
        logMessages = new String[l.messages().length][];
        for (int i = 0; i < logMessages.length; i++) {
            LogSpam.MsgRow r = l.messages()[i];
            logMessages[i] = new String[] { (r.error() ? "✖ " : "⚠ ") + r.text(), r.mod(), "×" + Fmt.dec(r.count(), 0) };
        }
        // Puntos calientes
        spots = h == null ? new Hotspots.Spot[0] : h.spots();
        hotNote = h == null ? Tr.get("comfysmonitor.world.hot_wait")
                : Tr.fmt(h.server() ? "comfysmonitor.world.hot_note" : "comfysmonitor.world.hot_note_client", h.totalEntities(), h.totalBlockEntities());
        hotRows = new String[spots.length][];
        for (int i = 0; i < spots.length; i++) {
            Hotspots.Spot sp = spots[i];
            hotRows[i] = new String[] { sp.x() + ", " + sp.z(), sp.topEntity(), Fmt.dec(sp.entities(), 0), Fmt.dec(sp.items(), 0),
                    Fmt.dec(sp.blockEntities(), 0), h.server() ? Fmt.dec(sp.tickMs(), 2) : "-" };
        }
    }

    private void prepareHeaders() {
        String mod = Tr.get("comfysmonitor.world.col_mod");
        String perSec = Tr.get("comfysmonitor.world.col_per_sec");
        String share = Tr.get("comfysmonitor.world.col_share");
        String in = Tr.get("comfysmonitor.world.col_in");
        String out = Tr.get("comfysmonitor.world.col_out");
        headers[0] = new String[] { mod, perSec, share };
        headers[1] = new String[] { Tr.get("comfysmonitor.world.col_type"), mod, perSec, share };
        headers[2] = new String[] { Tr.get("comfysmonitor.world.col_sound"), mod, perSec, share };
        headers[3] = new String[] { mod, in, out, "KB/s" };
        headers[4] = new String[] { Tr.get("comfysmonitor.world.col_packet"), mod, in, out, "KB/s" };
        headers[5] = new String[] { mod, Tr.get("comfysmonitor.world.col_per_min"), Tr.get("comfysmonitor.world.col_warn"),
                Tr.get("comfysmonitor.world.col_error"), Tr.get("comfysmonitor.world.col_total") };
        headers[6] = new String[] { Tr.get("comfysmonitor.world.col_message"), mod, Tr.get("comfysmonitor.world.col_times") };
        headers[7] = new String[] { Tr.get("comfysmonitor.world.col_where"), Tr.get("comfysmonitor.world.col_most"),
                Tr.get("comfysmonitor.world.col_entities"), Tr.get("comfysmonitor.world.col_items"), Tr.get("comfysmonitor.world.col_blocks"),
                Tr.get("comfysmonitor.world.col_ms") };
        tileLabels = new String[] { Tr.get("comfysmonitor.world.tile_active"), Tr.get("comfysmonitor.world.tile_created"),
                Tr.get("comfysmonitor.world.tile_tick"), Tr.get("comfysmonitor.world.tile_render") };
    }

    private static String[][] keyRows(WorldStats.KeyRow[] rows, boolean withMod) {
        String[][] out = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            WorldStats.KeyRow r = rows[i];
            out[i] = withMod ? new String[] { r.name(), r.mod(), Fmt.dec(r.perSec(), 1), Fmt.dec(r.pct(), 0) + " %" }
                    : new String[] { r.name(), Fmt.dec(r.perSec(), 1), Fmt.dec(r.pct(), 0) + " %" };
        }
        return out;
    }

    private static String[][] netRows(NetStats.NetRow[] rows, boolean withMod, boolean bytes) {
        String[][] out = new String[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            NetStats.NetRow r = rows[i];
            String kb = bytes ? Fmt.dec(r.kbPerSec(), 1) : "-";
            out[i] = withMod ? new String[] { r.name(), r.mod(), Fmt.dec(r.inPerSec(), 1), Fmt.dec(r.outPerSec(), 1), kb }
                    : new String[] { r.name(), Fmt.dec(r.inPerSec(), 1), Fmt.dec(r.outPerSec(), 1), kb };
        }
        return out;
    }

    private int tableHeight(int rows) {
        return SECTION_H + ROW_H + Math.max(1, rows) * ROW_H + 8;
    }

    @Override
    public int height(Snapshot s, int width) {
        prepare(width);
        int h = noteHeight(intro) + 6;
        h += SECTION_H + 4 + TILE_H + 8 + tableHeight(particleMods.length) + tableHeight(particleTypes.length);
        h += SECTION_H + 4 + tableHeight(soundMods.length) + tableHeight(soundTypes.length);
        h += SECTION_H + 4 + tableHeight(netMods.length) + tableHeight(netTypes.length);
        h += SECTION_H + 4 + tableHeight(logMods.length) + tableHeight(logMessages.length);
        h += SECTION_H + 4 + tableHeight(hotRows.length);
        return h;
    }

    @Override
    public void render(Snapshot s, int x0, int y0, int x1) {
        Hotspots.request();
        prepare(x1 - x0);
        Look.Theme t = t();
        note(intro, x0, y0, x1, false);
        int y = y0 + noteHeight(intro) + 6;
        // ---- PARTÍCULAS
        big(Tr.get("comfysmonitor.world.particles"), null, x0, y, x1);
        y += SECTION_H + 4;
        WorldStats.View w = worldFor;
        int activeColor = w.particlesActive() >= 8000 ? t.danger : w.particlesActive() >= 4000 ? t.warn : t.accentText;
        for (int i = 0; i < 4; i++) {
            int tx = tileX(x0, x1, 4, i);
            tile(tx, y, tx + tileW(x0, x1, 4), tileLabels[i], particleTiles[i * 2], i == 0 ? activeColor : t.text, particleTiles[i * 2 + 1], -1, 0);
        }
        y += TILE_H + 8;
        y = table(Tr.get("comfysmonitor.world.who_creates"), Tr.get("comfysmonitor.world.who_note"),
                headers[0], particleMods, 1, x0, y, x1, false);
        y = table(Tr.get("comfysmonitor.world.by_type"), null, headers[1], particleTypes, 2, x0, y, x1, false);
        // ---- SONIDOS
        big(Tr.get("comfysmonitor.world.sounds"), soundNote, x0, y, x1);
        y += SECTION_H + 4;
        y = table(Tr.get("comfysmonitor.world.who_plays"), null, headers[0], soundMods, 1, x0, y, x1, false);
        y = table(Tr.get("comfysmonitor.world.by_sound"), null, headers[2], soundTypes, 2, x0, y, x1, false);
        // ---- RED
        big(Tr.get("comfysmonitor.world.network"), netNote, x0, y, x1);
        y += SECTION_H + 4;
        y = table(Tr.get("comfysmonitor.world.net_by_mod"), null, headers[3], netMods, 1, x0, y, x1, false);
        y = table(Tr.get("comfysmonitor.world.net_by_type"), null, headers[4], netTypes, 2, x0, y, x1, false);
        // ---- REGISTRO
        big(Tr.get("comfysmonitor.world.log"), logNote, x0, y, x1);
        y += SECTION_H + 4;
        y = table(Tr.get("comfysmonitor.world.log_by_mod"), null, headers[5], logMods, 1, x0, y, x1, false);
        y = table(Tr.get("comfysmonitor.world.log_messages"), null, headers[6], logMessages, 2, x0, y, x1, false);
        // ---- PUNTOS CALIENTES
        big(Tr.get("comfysmonitor.world.hotspots"), hotNote, x0, y, x1);
        y += SECTION_H + 4;
        table(Tr.get("comfysmonitor.world.hot_title"), Tr.get("comfysmonitor.world.hot_hint"), headers[7], hotRows, 2, x0, y, x1, true);
    }

    // Un título grande de sección (como el de las pestañas, pero más pequeño) con una nota a la derecha
    private void big(String title, String note, int x0, int y, int x1) {
        if (!visible(y, SECTION_H + 4)) {
            return;
        }
        Look.Theme t = t();
        g().fill(x0, y + 1, x1, y + SECTION_H + 1, t.bar);
        g().fill(x0, y + 1, x0 + 3, y + SECTION_H + 1, t.accent);
        Look.heading(g(), font(), title, x0 + 8, y + 6, 1.0f, t.text);
        if (note != null && !note.isEmpty()) {
            int room = x1 - x0 - Look.headingWidth(font(), title) - 24;
            Look.textRight(g(), font(), Look.fit(font(), note, room), x1 - 6, y + 6, t.subtext);
        }
    }

    // Una tabla: título, cabeceras y filas. "textCols" = cuántas columnas son de texto (a la izquierda); las demás son números (a la
    // derecha). "goButtons": la última columna lleva un botón "Ir allí" (puntos calientes)
    private static final int WHERE_W = 72;

    private int table(String title, String note, String[] headers, String[][] rows, int textCols, int x0, int y, int x1, boolean goButtons) {
        Look.Theme t = t();
        section(title, note, x0, y, x1);
        y += SECTION_H;
        int right = goButtons ? x1 - 52 : x1 - 6;
        for (int c = headers.length - 1; c >= textCols; c--) {
            colRight[c] = right;
            right -= !goButtons ? 50 : c == headers.length - 1 ? 46 : 44;
        }
        // Las columnas de texto se reparten el sitio que queda (la primera, el doble)
        int textRight = right + 6;
        int textW = textRight - (x0 + 6);
        int share = textCols == 1 ? textW : textW / (textCols + 1);
        int lx = x0 + 6;
        for (int c = 0; c < textCols; c++) {
            // (en la tabla de puntos calientes, las coordenadas ocupan poco y "lo que más hay" mucho)
            int w = textCols == 1 ? textW : goButtons ? (c == 0 ? WHERE_W : textW - WHERE_W) : c == 0 ? share * 2 : share;
            textLeft[c] = lx;
            textRoom[c] = w - 6;
            lx += w;
        }
        if (visible(y, ROW_H)) {
            for (int c = 0; c < headers.length; c++) {
                if (c < textCols) {
                    g().drawString(font(), Look.fit(font(), headers[c], textRoom[c]), textLeft[c], y + 2, t.subtext, false);
                } else {
                    Look.textRight(g(), font(), headers[c], colRight[c], y + 2, t.subtext);
                }
            }
        }
        y += ROW_H;
        if (rows.length == 0) {
            if (visible(y, ROW_H)) {
                g().drawString(font(), Tr.get("comfysmonitor.world.empty"), x0 + 6, y + 2, t.subtext, false);
            }
            y += ROW_H;
        }
        for (int i = 0; i < rows.length; i++) {
            if (visible(y, ROW_H)) {
                String[] cells = rows[i];
                if (i % 2 == 0) {
                    g().fill(x0 + 2, y, x1 - 2, y + ROW_H, t.bar);
                }
                for (int c = 0; c < cells.length && c < headers.length; c++) {
                    if (c < textCols) {
                        g().drawString(font(), Look.fit(font(), cells[c], textRoom[c]), textLeft[c], y + 2, c == 0 ? t.text : t.subtext, false);
                    } else {
                        Look.textRight(g(), font(), cells[c], colRight[c], y + 2, t.text);
                    }
                }
                if (goButtons && i < GO_HOVER.length) {
                    boolean can = canTeleport();
                    int bx = x1 - 46;
                    boolean overGo = over(bx, y, bx + 42, y + ROW_H - 1);
                    Look.button(g(), bx, y + 1, 42, ROW_H - 2, ui.hover(GO_HOVER[i], overGo && can), ui.pressed(GO_HOVER[i]), false, can);
                    String go = Tr.get("comfysmonitor.world.go");
                    g().drawString(font(), Look.fit(font(), go, 38), bx + (42 - Math.min(38, font().width(go))) / 2, y + 2, can ? t.text : t.disabled, false);
                    if (overGo) {
                        ui.tooltip(font().split(Component.translatable(can ? "comfysmonitor.world.go.tooltip" : "comfysmonitor.world.go.no_permission"), 220));
                    }
                }
            }
            y += ROW_H;
        }
        return y + 8;
    }

    private static boolean canTeleport() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.hasPermissions(2);
    }

    @Override
    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        // Solo hay botones en la tabla de puntos calientes (la última): se busca su fila
        int y = y0 + height(s, x1 - x0) - (tableHeight(hotRows.length)) + SECTION_H + ROW_H;
        int bx = x1 - 46;
        if (mouseX < bx || mouseX >= bx + 42) {
            return false;
        }
        for (int i = 0; i < spots.length && i < GO_HOVER.length; i++) {
            if (mouseY >= y && mouseY < y + ROW_H) {
                if (!canTeleport()) {
                    return true;
                }
                Hotspots.Spot sp = spots[i];
                ui.press(GO_HOVER[i]);
                try {
                    Minecraft mc = Minecraft.getInstance();
                    mc.player.connection.sendCommand("tp @s " + sp.x() + " " + (sp.y() + 1) + " " + sp.z());
                    ui.notice(Tr.fmt("comfysmonitor.world.went", sp.x(), sp.y() + 1, sp.z()), true);
                } catch (Throwable t) {
                    ui.notice(Tr.get("comfysmonitor.world.go_failed"), false);
                }
                return true;
            }
            y += ROW_H;
        }
        return false;
    }

    // (pruebas) dónde empieza cada sección, para desplazar la lista y hacer capturas
    public int devOffset(String section) {
        int y = noteHeight(intro) + 6;
        if (section.equals("particles")) {
            return y;
        }
        y += SECTION_H + 4 + TILE_H + 8 + tableHeight(particleMods.length) + tableHeight(particleTypes.length);
        if (section.equals("sounds")) {
            return y;
        }
        y += SECTION_H + 4 + tableHeight(soundMods.length) + tableHeight(soundTypes.length);
        if (section.equals("network")) {
            return y;
        }
        y += SECTION_H + 4 + tableHeight(netMods.length) + tableHeight(netTypes.length);
        if (section.equals("log")) {
            return y;
        }
        y += SECTION_H + 4 + tableHeight(logMods.length) + tableHeight(logMessages.length);
        return y;
    }

    public Hotspots.Spot[] devSpots() {
        return spots;
    }
}
