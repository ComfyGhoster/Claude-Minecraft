package com.comfyghoster.comfysmodmenu.client;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

// LA DESCRIPCIÓN DE MODRINTH (en Markdown, a veces con HTML) convertida en líneas para dibujar, de forma sencilla:
// títulos (#) en negrita y verde, listas con viñeta, citas, separadores, negrita, cursiva, código, ENLACES que se pueden pulsar. Las IMÁGENES no se
// descargan (la página es ligera): quedan como enlace "[imagen]". Las insignias ([![...](...)](...)) se quedan como enlace con su texto
final class Markdown {
    // Una línea ya lista: texto (o null), una imagen (o null) o un separador
    record Line(FormattedCharSequence text, String image, boolean separator, int height) {
    }

    private static final Pattern IMG_TAG = Pattern.compile("(?is)<img[^>]*?src\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>");
    private static final Pattern A_TAG = Pattern.compile("(?is)<a[^>]*?href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>");
    private static final Pattern ENTITY = Pattern.compile("&#(?:[xX]([0-9a-fA-F]{1,6})|(\\d{1,7}));");
    private static final Pattern BADGE = Pattern.compile("\\[!\\[([^\\]]*)\\]\\(([^)]*)\\)\\]\\(([^)]*)\\)");
    private static final Pattern INLINE = Pattern.compile("!\\[([^\\]]*)\\]\\(([^)\\s]+)[^)]*\\)|\\[([^\\]]+)\\]\\(([^)\\s]+)[^)]*\\)|\\*\\*(.+?)\\*\\*|__(.+?)__|`([^`]+)`|\\*([^*\\s][^*]*?)\\*");

    private Markdown() {
    }

    static List<Line> render(String source, Font font, int width, int text, int accent, int subtext) {
        List<Line> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        String md = clean(source);
        boolean code = false;
        StringBuilder paragraph = new StringBuilder();
        for (String raw : md.split("\\r?\\n")) {
            String line = raw.stripTrailing();
            if (line.strip().startsWith("```")) {
                flush(out, paragraph, font, width, text, accent);
                code = !code;
                continue;
            }
            if (code) {
                for (FormattedCharSequence seq : font.split(Component.literal(line.isEmpty() ? " " : line).withStyle(s -> s.withColor(subtext)), width)) {
                    out.add(new Line(seq, null, false, 10));
                }
                continue;
            }
            String t = line.strip();
            if (t.isEmpty()) {
                flush(out, paragraph, font, width, text, accent);
                addGap(out);
                continue;
            }
            if (t.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                flush(out, paragraph, font, width, text, accent);
                out.add(new Line(null, null, true, 8));
                continue;
            }
            Matcher heading = Pattern.compile("^(#{1,6})\\s+(.*)$").matcher(t);
            if (heading.matches()) {
                flush(out, paragraph, font, width, text, accent);
                addGap(out);
                MutableComponent c = inline(heading.group(2).replaceAll("#+$", "").strip(), text, accent, out, font, width);
                c.withStyle(s -> s.withBold(true).withColor(accent));
                for (FormattedCharSequence seq : font.split(c, width)) {
                    out.add(new Line(seq, null, false, 11));
                }
                out.add(new Line(null, null, false, 3));
                continue;
            }
            Matcher bullet = Pattern.compile("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$").matcher(line);
            if (bullet.matches()) {
                flush(out, paragraph, font, width, text, accent);
                int indent = Math.min(3, bullet.group(1).length() / 2) * 8;
                String mark = bullet.group(2).matches("\\d+[.)]") ? bullet.group(2) + " " : "\u2022 ";
                MutableComponent c = inline(bullet.group(3), text, accent, out, font, width);
                int markW = font.width(mark);
                List<FormattedCharSequence> lines = font.split(c, width - indent - markW);
                for (int i = 0; i < lines.size(); i++) {
                    FormattedCharSequence prefix = Component.literal(" ".repeat(indent / 4) + (i == 0 ? mark : ""))
                            .withStyle(s -> s.withColor(accent)).getVisualOrderText();
                    FormattedCharSequence pad = i == 0 ? prefix : spaces(font, indent + markW);
                    out.add(new Line(FormattedCharSequence.composite(pad, lines.get(i)), null, false, 10));
                }
                continue;
            }
            if (t.startsWith(">")) {
                flush(out, paragraph, font, width, text, accent);
                MutableComponent c = inline(t.replaceFirst("^>+\\s*", ""), subtext, accent, out, font, width);
                c.withStyle(s -> s.withItalic(true));
                for (FormattedCharSequence seq : font.split(c, width - 8)) {
                    out.add(new Line(FormattedCharSequence.composite(Component.literal("\u258F ").withStyle(s -> s.withColor(accent))
                            .getVisualOrderText(), seq), null, false, 10));
                }
                continue;
            }
            if (paragraph.length() > 0) {
                paragraph.append(' ');
            }
            paragraph.append(t);
        }
        flush(out, paragraph, font, width, text, accent);
        // (sin huecos sobrantes al principio)
        while (!out.isEmpty() && out.get(0).text() == null && out.get(0).image() == null && !out.get(0).separator()) {
            out.remove(0);
        }
        return out;
    }

    private static FormattedCharSequence spaces(Font font, int width) {
        int n = Math.max(0, Math.round(width / (float) Math.max(1, font.width(" "))));
        return Component.literal(" ".repeat(n)).getVisualOrderText();
    }

    private static void addGap(List<Line> out) {
        if (!out.isEmpty() && (out.get(out.size() - 1).text() != null || out.get(out.size() - 1).image() != null)) {
            out.add(new Line(null, null, false, 5));
        }
    }

    private static void flush(List<Line> out, StringBuilder paragraph, Font font, int width, int text, int accent) {
        if (paragraph.length() == 0) {
            return;
        }
        MutableComponent c = inline(paragraph.toString(), text, accent, out, font, width);
        paragraph.setLength(0);
        for (FormattedCharSequence seq : font.split(c, width)) {
            out.add(new Line(seq, null, false, 10));
        }
    }

    // El texto de una línea con su formato. Las imágenes que aparezcan se añaden como líneas aparte (después del texto)
    private static MutableComponent inline(String s, int text, int accent, List<Line> out, Font font, int width) {
        MutableComponent result = Component.empty().withStyle(st -> st.withColor(text));
        Matcher m = INLINE.matcher(s);
        int last = 0;
        while (m.find()) {
            if (m.start() > last) {
                result.append(Component.literal(s.substring(last, m.start())));
            }
            if (m.group(2) != null) {
                // (las imágenes del texto no se descargan: queda un enlace "[imagen]" para verla en el navegador)
                String url = m.group(2);
                Style link = Style.EMPTY.withColor(accent);
                if (url.startsWith("http")) {
                    link = link.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url));
                }
                result.append(Component.translatable("comfysmodmenu.image").withStyle(link));
            } else if (m.group(4) != null) {
                String url = m.group(4);
                Style link = Style.EMPTY.withColor(accent).withUnderlined(true);
                if (url.startsWith("http")) {
                    link = link.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, url));
                }
                result.append(Component.literal(m.group(3)).withStyle(link));
            } else if (m.group(5) != null || m.group(6) != null) {
                // (dentro de la negrita puede haber enlaces: se lee igual)
                result.append(inline(m.group(5) != null ? m.group(5) : m.group(6), text, accent, out, font, width).withStyle(st -> st.withBold(true)));
            } else if (m.group(7) != null) {
                result.append(Component.literal(m.group(7)).withStyle(st -> st.withColor(0xFF9A9CA0)));
            } else if (m.group(8) != null) {
                result.append(inline(m.group(8), text, accent, out, font, width).withStyle(st -> st.withItalic(true)));
            }
            last = m.end();
        }
        if (last < s.length()) {
            result.append(Component.literal(s.substring(last)));
        }
        return result;
    }

    // Limpia el HTML más común de las descripciones
    private static String clean(String s) {
        s = BADGE.matcher(s).replaceAll("[$1]($3)");
        // (imágenes dentro del texto de un enlace: se quitan, queda el enlace con su texto)
        String before;
        do {
            before = s;
            s = s.replaceAll("\\[([^\\[\\]]*)!\\[([^\\]]*)\\]\\([^)]*\\)([^\\[\\]]*)\\]\\(", "[$1$2$3](");
        } while (!s.equals(before));
        // (un enlace que solo tiene una imagen dentro se queda sin texto: se enseña a qué sitio lleva)
        s = A_TAG.matcher(s).replaceAll(m -> Matcher.quoteReplacement("[" + m.group(2).replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").strip() + "](" + m.group(1) + ")"));
        s = s.replaceAll("(?<!!)\\[\\s*\\]\\((https?://(?:www\\.)?([^/)\\s]+)[^)]*)\\)", "[$2]($1)");
        s = IMG_TAG.matcher(s).replaceAll("\n![]($1)\n");
        s = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</?(p|div|center|h\\d)[^>]*>", "\n").replaceAll("(?s)<!--.*?-->", "");
        s = s.replaceAll("<[^>]+>", "");
        // Los símbolos escritos con su número (&#183; o &#xB7;)
        s = ENTITY.matcher(s).replaceAll(m -> {
            int code = m.group(1) != null ? Integer.parseInt(m.group(1), 16) : Integer.parseInt(m.group(2));
            return Matcher.quoteReplacement(Character.isValidCodePoint(code) && code >= 32 ? Character.toString(code) : "");
        });
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&quot;", "\"")
                .replace("&#39;", "'");
    }
}
