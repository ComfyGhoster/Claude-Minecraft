package com.comfyghoster.comfysmodmenu.client;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

// EL AVISO TRAS UN FALLO: otro programa aparte (con su propio "main"), porque un juego que no arranca no puede avisar. Lo abre CrashWatch solo
// si la última vez se cambiaron mods. Espera a que el juego se cierre y entonces:
//  - si falló (informe de fallo nuevo, Java caído, o no llegó al menú): enseña qué mods se cambiaron, cuáles salen en el informe, cuáles
//    conviene actualizar también, y un botón para volver a las versiones de antes
//  - si se jugó bien un rato: olvida los cambios y se cierra sin enseñar nada
// Solo lee changes.txt y el informe. No usa internet ni nada de Minecraft. Uso: CrashNotice <número de proceso> <carpeta comfysmodmenu>
public final class CrashNotice {
    // Un mod cambiado. kept y before están vacíos si es nuevo
    record Change(String id, String name, String from, String to, String kept, String before, String now) {
        boolean isNew() {
            return before.isEmpty();
        }
    }

    private static final Color BACK = new Color(0x262728);
    private static final Color PANEL = new Color(0x323334);
    private static final Color TEXT = new Color(0xF2F2F2);
    private static final Color SUBTEXT = new Color(0xB1B2B5);
    private static final Color GREEN = new Color(0x3C8527);
    private static final Color LIGHT_GREEN = new Color(0x8FD16E);
    private static final Color RED = new Color(0xFF6B5B);

    private final Path folder;
    private final List<Change> changes = new ArrayList<>();
    private final Set<String> hints = new LinkedHashSet<>();
    private final Map<String, String> texts = new HashMap<>();

    CrashNotice(Path folder) throws IOException {
        this.folder = folder;
        for (String line : Files.readAllLines(folder.resolve("changes.txt"), StandardCharsets.UTF_8)) {
            String[] p = line.split("\t", -1);
            if (p[0].equals("change") && p.length == 8) {
                changes.add(new Change(p[1], p[2], p[3], p[4], p[5], p[6], p[7]));
            } else if (p[0].equals("hint") && p.length == 2) {
                hints.add(p[1]);
            } else if (p[0].equals("text") && p.length == 3) {
                texts.put(p[1], p[2]);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        long started = System.currentTimeMillis() - 5000;
        ProcessHandle game = ProcessHandle.of(Long.parseLong(args[0])).orElse(null);
        if (game != null) {
            game.onExit().join();
        }
        Path folder = Path.of(args[1]);
        boolean menu = Files.exists(folder.resolve("session-menu"));
        boolean clean = Files.exists(folder.resolve("session-clean"));
        Path report = newest(folder.resolveSibling("crash-reports"), "*.txt", started);
        if (report == null) {
            report = newest(folder.getParent(), "hs_err_pid" + args[0] + ".log", started);
        }
        if (!menu || !clean && report != null) {
            CrashNotice notice = new CrashNotice(folder);
            Path found = report;
            if (!notice.changes.isEmpty()) {
                SwingUtilities.invokeLater(() -> notice.show(menu, found));
            }
        } else if (clean && Files.exists(folder.resolve("session-played"))) {
            Files.deleteIfExists(folder.resolve("changes.txt"));
        }
    }

    private static Path newest(Path folder, String glob, long since) throws IOException {
        Path best = null;
        if (Files.isDirectory(folder)) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, glob)) {
                for (Path file : files) {
                    long time = Files.getLastModifiedTime(file).toMillis();
                    if (time >= since && (best == null || time > Files.getLastModifiedTime(best).toMillis())) {
                        best = file;
                    }
                }
            }
        }
        return best;
    }

    private String text(String key) {
        return texts.getOrDefault(key, key);
    }

    // Los mods cambiados que salen en el fallo: NeoForge escribe de qué mod es cada línea ("TRANSFORMER/iris@1.8.12/..."). Lo de después de los
    // detalles del sistema no cuenta: ahí está la lista de todos los mods
    private Set<String> suspects(Path report) {
        Set<String> out = new LinkedHashSet<>();
        if (report != null) {
            try {
                String all = new String(Files.readAllBytes(report), StandardCharsets.UTF_8);
                int end = all.indexOf("-- System Details --");
                String trace = end > 0 ? all.substring(0, end) : all;
                for (Change c : changes) {
                    if (trace.contains("/" + c.id() + "@") || trace.contains("from mod " + c.id()) || trace.contains("(" + c.id() + ")")) {
                        out.add(c.id());
                    }
                }
            } catch (IOException e) {
                // (sin sospechosos)
            }
        }
        return out;
    }

    // ---- La ventana

    private void show(boolean menu, Path report) {
        JFrame frame = new JFrame("Comfy's Mod Menu");
        try (InputStream logo = CrashNotice.class.getResourceAsStream("/comfysmodmenu_logo.png")) {
            if (logo != null) {
                frame.setIconImage(ImageIO.read(logo));
            }
        } catch (IOException e) {
            // (sin icono)
        }
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(content(menu, report));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        frame.toFront();
    }

    JPanel content(boolean menu, Path report) {
        JPanel list = new JPanel();
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBackground(PANEL);
        list.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        list.add(label(text("changed"), TEXT, true, 14));
        Set<String> suspects = suspects(report);
        for (Change c : changes) {
            list.add(Box.createVerticalStrut(6));
            String what = c.isNew() ? c.to() + " (" + text("new") + ")" : c.from() + " → " + c.to();
            list.add(label(c.name() + "   " + what, TEXT, false, 13));
            if (suspects.contains(c.id())) {
                list.add(label(text("suspect"), RED, false, 12));
            }
        }
        if (!hints.isEmpty()) {
            list.add(Box.createVerticalStrut(16));
            list.add(label(text("hints"), LIGHT_GREEN, true, 14));
            for (String hint : hints) {
                list.add(Box.createVerticalStrut(6));
                list.add(label(hint, TEXT, false, 13));
            }
        }
        JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0x161617)));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setPreferredSize(new Dimension(560, Math.min(320, list.getPreferredSize().height + 4)));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);
        top.add(label(text("title"), TEXT, true, 18));
        top.add(Box.createVerticalStrut(6));
        JLabel status = label(text(menu ? "crashed" : "no_menu"), SUBTEXT, false, 13);
        top.add(status);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        if (report != null) {
            buttons.add(button(text("report"), false, b -> open(report)));
        }
        buttons.add(button(text("folder"), false, b -> open(folder.resolveSibling("mods"))));
        buttons.add(button(text("restore"), true, b -> {
            boolean ok = restore();
            status.setText(html(text(ok ? "restored" : "restore_failed")));
            status.setForeground(ok ? LIGHT_GREEN : RED);
            b.setEnabled(!ok);
        }));
        buttons.add(button(text("close"), false, b -> System.exit(0)));

        JPanel all = new JPanel(new BorderLayout(0, 14));
        all.setBackground(BACK);
        all.setBorder(BorderFactory.createEmptyBorder(16, 16, 14, 16));
        all.add(top, BorderLayout.NORTH);
        all.add(scroll, BorderLayout.CENTER);
        all.add(buttons, BorderLayout.SOUTH);
        return all;
    }

    private static String html(String text) {
        return "<html><body style='width:400px'>" + text.replace("&", "&amp;").replace("<", "&lt;") + "</body></html>";
    }

    private static JLabel label(String text, Color color, boolean bold, int size) {
        JLabel label = new JLabel(html(text));
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private static JButton button(String text, boolean primary, java.util.function.Consumer<JButton> action) {
        JButton button = new JButton(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                Color face = primary ? GREEN : new Color(0x4A4B4D);
                g2.setColor(!isEnabled() ? PANEL : getModel().isRollover() ? face.brighter() : face);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                g2.setColor(new Color(0x0C0C0D));
                g2.setStroke(new BasicStroke(1));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 6, 6);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setForeground(Color.WHITE);
        button.setFont(new Font(Font.SANS_SERIF, primary ? Font.BOLD : Font.PLAIN, 13));
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.accept(button));
        return button;
    }

    private static void open(Path path) {
        try {
            Desktop.getDesktop().open(path.toFile());
        } catch (IOException | RuntimeException e) {
            System.err.println(e);
        }
    }

    // ---- Volver a lo de antes: del último cambio al primero. Los nuevos se desactivan; los actualizados recuperan su archivo viejo. Nada se
    // borra: la versión que se quita pasa a old-versions. false = algo no se pudo (por ejemplo, el juego está abierto otra vez)
    boolean restore() {
        boolean ok = true;
        List<Change> reversed = new ArrayList<>(changes);
        Collections.reverse(reversed);
        for (Change c : reversed) {
            if (!Files.exists(Path.of(c.now()))) {
                // (ya no está: se cambió o se quitó a mano)
                continue;
            }
            if (c.isNew()) {
                ok &= ApplyAfterExit.done(List.of("disable", c.now()));
                continue;
            }
            Path kept = Path.of(c.kept());
            // (con otro nombre, por si la versión que se quita se llama igual y va a la misma carpeta)
            Path back = kept.resolveSibling(kept.getFileName() + ".back");
            try {
                Files.move(kept, back);
            } catch (IOException e) {
                ok = false;
                continue;
            }
            ApplyAfterExit.done(List.of("replace", c.now(), back.toString(), c.before(), kept.getParent().toString()));
            if (Files.exists(back)) {
                // (no se pudo: se deja como estaba)
                ok = false;
                try {
                    Files.move(back, kept);
                } catch (IOException e) {
                    System.err.println(e);
                }
            }
        }
        if (ok) {
            try {
                Files.deleteIfExists(folder.resolve("changes.txt"));
            } catch (IOException e) {
                System.err.println(e);
            }
        }
        return ok;
    }
}
