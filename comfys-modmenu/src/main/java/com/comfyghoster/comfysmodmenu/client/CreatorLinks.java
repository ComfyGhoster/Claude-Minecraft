package com.comfyghoster.comfysmodmenu.client;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiGraphics;

// DÓNDE APOYAR Y SEGUIR AL CREADOR de un mod (la sección "Buy me a Coffee" de la tienda). Salen de su página de Modrinth: las casillas que rellenó
// (donaciones, Discord, wiki, código) y los perfiles que enlaza en su descripción. Solo perfiles y canales: un vídeo o un mensaje suelto puede ser de otro
final class CreatorLinks {
    // Las redes, en el orden en que salen (primero las de apoyar). Cada icono: su color y un dibujo de 8x8 encima
    enum Network {
        COFFEE("Buy Me a Coffee", true, 0xFFDD00, 0x3A2A12, "(www\\.)?buymeacoffee\\.com/[^/]+",
                "..w..w..", "...w..w.", "........", "wwwwww..", "wwwwwww.", "wwwwww.w", "wwwwwww.", ".wwww..."),
        KOFI("Ko-fi", true, 0xFF5E5B, 0xFFFFFF, "(www\\.)?ko-fi\\.com/[^/]+",
                "........", "wwwwww..", "w.ww.www", "w....w.w", "ww..wwww", "wwwwww..", ".wwww...", "........"),
        PATREON("Patreon", true, 0xF0443C, 0xFFFFFF, "(www\\.)?patreon\\.com/.+",
                "w..www..", "w.wwwww.", "w.wwwww.", "w.wwwww.", "w..www..", "w.......", "w.......", "w......."),
        PAYPAL("PayPal", true, 0x1F4FA8, 0xFFFFFF, "(www\\.)?paypal\\.(me/.+|com/(paypalme|donate).*)",
                "..wwww..", "..w...w.", ".w....w.", ".w...w..", ".wwww...", ".w......", "w.......", "w......."),
        SPONSORS("GitHub Sponsors", true, 0xDB61A2, 0xFFFFFF, "github\\.com/sponsors/[^/]+",
                "........", ".ww..ww.", "wwwwwwww", "wwwwwwww", ".wwwwww.", "..wwww..", "...ww...", "........"),
        DONATE("", true, 0xE2493B, 0xFFFFFF, null,
                "........", ".ww..ww.", "wwwwwwww", "wwwwwwww", ".wwwwww.", "..wwww..", "...ww...", "........"),
        DISCORD("Discord", false, 0x5865F2, 0xFFFFFF, "(www\\.)?(discord\\.gg/.+|discord\\.com/invite/.+|dsc\\.gg/.+)",
                "........", ".w....w.", ".wwwwww.", "wwwwwwww", "ww.ww.ww", "wwwwwwww", ".w.ww.w.", "........"),
        YOUTUBE("YouTube", false, 0xFF0033, 0xFFFFFF, "(www\\.|m\\.)?youtube\\.com/(@|c/|channel/|user/).+",
                "........", "..w.....", "..www...", "..wwwww.", "..wwwww.", "..www...", "..w.....", "........"),
        TIKTOK("TikTok", false, 0x161616, 0xFFFFFF, "(www\\.)?tiktok\\.com/@[^/]+/?",
                "...ww...", "...www..", "...wwww.", "...w.ww.", "..ww....", ".w.w....", ".w.w....", "..w....."),
        REDDIT("Reddit", false, 0xFF4500, 0xFFFFFF, "(www\\.|old\\.)?reddit\\.com/(r|u|user)/[^/]+/?",
                ".....ww.", "....w...", ".wwwwww.", "w.wwww.w", "wwwwwwww", "w.wwww.w", ".w....w.", "..wwww.."),
        TWITCH("Twitch", false, 0x9146FF, 0xFFFFFF, "(www\\.)?twitch\\.tv/[^/]+/?",
                "wwwwwwww", "w......w", "w..w.w.w", "w..w.w.w", "w......w", "www.wwww", "..ww....", "..w....."),
        INSTAGRAM("Instagram", false, 0xD62E74, 0xFFFFFF, "(www\\.)?instagram\\.com/(?!p/|reel/)[^/]+/?",
                "wwwwwwww", "w.....ww", "w..ww..w", "w.w..w.w", "w.w..w.w", "w..ww..w", "w......w", "wwwwwwww"),
        X("X", false, 0x161616, 0xFFFFFF, "(www\\.)?(twitter|x)\\.com/(?!intent|share|home|search)[^/]+/?",
                "w......w", ".w....w.", "..w..w..", "...ww...", "...ww...", "..w..w..", ".w....w.", "w......w"),
        BLUESKY("Bluesky", false, 0x1185FE, 0xFFFFFF, "bsky\\.app/profile/[^/]+/?",
                "........", "ww....ww", "www..www", ".wwwwww.", "..wwww..", ".wwwwww.", ".ww..ww.", "........"),
        WEBSITE("", false, 0x2F9E8F, 0xFFFFFF, null,
                "..wwww..", ".w.ww.w.", "w..ww..w", "wwwwwwww", "w..ww..w", ".w.ww.w.", "..wwww..", "........"),
        WIKI("Wiki", false, 0x6B7A8F, 0xFFFFFF, null,
                "........", "www..www", "w..ww..w", "w..ww..w", "w..ww..w", "www..www", "...ww...", "........"),
        GITHUB("GitHub", false, 0x24292F, 0xFFFFFF, null,
                "w......w", "ww....ww", "wwwwwwww", "w.wwww.w", "wwwwwwww", ".wwwwww.", "..w..w..", "..w..w.."),
        CURSEFORGE("CurseForge", false, 0xF16436, 0xFFFFFF, "(www\\.)?curseforge\\.com/members/[^/]+.*",
                "........", "wwwwwwww", ".wwwwww.", "..wwww..", "...ww...", "..wwww..", ".wwwwww.", "........"),
        MODRINTH("Modrinth", false, 0x16A651, 0xFFFFFF, null,
                "..wwww..", ".w....w.", "w..ww..w", "w.w....w", "w..ww..w", "w....w.w", ".w....w.", "..wwww..");

        // El nombre, igual en todos los idiomas (vacío: se traduce)
        final String label;
        final boolean support;
        private final int back;
        private final int ink;
        private final Pattern address;
        private final String[] art;
        private RemoteImages.Image image;

        Network(String label, boolean support, int back, int ink, String address, String... art) {
            this.label = label;
            this.support = support;
            this.back = back;
            this.ink = ink;
            this.address = address == null ? null : Pattern.compile(address, Pattern.CASE_INSENSITIVE);
            this.art = art;
        }

        // 12x12: un cuadro de su color con las esquinas redondas y el dibujo dentro. Siempre desde el hilo de dibujo
        void draw(GuiGraphics g, int x, int y) {
            if (image == null) {
                String[] rows = new String[ShopIcons.SIZE];
                for (int j = 0; j < rows.length; j++) {
                    StringBuilder row = new StringBuilder();
                    for (int i = 0; i < ShopIcons.SIZE; i++) {
                        int edge = Math.min(Math.min(i, 11 - i) + Math.min(j, 11 - j), 9);
                        boolean in = i >= 2 && i < 10 && j >= 2 && j < 10 && art[j - 2].charAt(i - 2) == 'w';
                        row.append(edge < 2 ? '.' : in ? 'w' : 'b');
                    }
                    rows[j] = row.toString();
                }
                image = ShopIcons.bake("network/" + name().toLowerCase(Locale.ROOT), String.format("b%06X w%06X", back, ink), rows);
            }
            g.blit(image.texture(), x, y, ShopIcons.SIZE, ShopIcons.SIZE, 0.0f, 0.0f, image.width(), image.height(), image.width(), image.height());
        }
    }

    record Link(Network network, String url) {
    }

    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"'()\\[\\]]+");
    // Su propia página: lo dice el texto del enlace
    private static final Pattern WEBSITE = Pattern.compile("(?i)\\[[^\\]]*(website|web ?site|homepage|home page|p[aá]gina web|sitio web)[^\\]]*\\]\\((https?://[^)\\s]+)");

    private CreatorLinks() {
    }

    // De la ficha de Modrinth (la respuesta de su API). Uno de cada red: el primero que aparece
    static List<Link> read(JsonObject project) {
        Map<Network, String> found = new EnumMap<>(Network.class);
        if (project.has("donation_urls") && project.get("donation_urls").isJsonArray()) {
            for (JsonElement e : project.getAsJsonArray("donation_urls")) {
                String url = Modrinth.str(e.getAsJsonObject(), "url");
                Network known = networkOf(url);
                add(found, known != null ? known : Network.DONATE, url);
            }
        }
        add(found, Network.DISCORD, Modrinth.str(project, "discord_url"));
        String source = Modrinth.str(project, "source_url");
        if (source != null && source.toLowerCase(Locale.ROOT).contains("//github.com/")) {
            add(found, Network.GITHUB, source);
        }
        String body = Modrinth.str(project, "body");
        if (body != null) {
            Matcher own = WEBSITE.matcher(body);
            if (own.find()) {
                add(found, Network.WEBSITE, own.group(2));
            }
            Matcher urls = URL.matcher(body);
            while (urls.find()) {
                String url = urls.group().replaceAll("[.,;:!*_]+$", "");
                Network network = networkOf(url);
                if (network != null && own(network, url, body.substring(Math.max(0, urls.start() - 70), urls.start()), project)) {
                    add(found, network, url);
                }
            }
        }
        add(found, Network.WIKI, Modrinth.str(project, "wiki_url"));
        String group = Modrinth.str(project, "organization");
        if (group != null) {
            add(found, Network.MODRINTH, "https://modrinth.com/organization/" + group);
        }
        List<Link> links = new ArrayList<>();
        found.forEach((network, url) -> links.add(new Link(network, url)));
        return links;
    }

    // ¿Es suyo? En las descripciones también se enlaza a otros (el que hizo un dibujo, otro mod...): tiene que llamarse parecido al mod o decirlo el texto
    private static final Pattern MINE = Pattern.compile("(?i)\\b(follow|subscribe|support|my|our|me on|join|s[ií]gue|sígueme|suscr[ií]b|apoya|mi|nuestr[oa])\\b");

    private static boolean own(Network network, String url, String before, JsonObject project) {
        if (network == Network.DISCORD || url.contains("youtube.com/channel/") || MINE.matcher(before).find()) {
            return true;
        }
        String handle = plain(url.replaceAll("[?#].*$", "").replaceAll("/+$", "").replaceAll("^.*/", ""));
        for (String field : new String[] { "slug", "title" }) {
            String name = plain(String.valueOf(Modrinth.str(project, field)));
            if (handle.length() >= 4 && name.length() >= 4 && (name.contains(handle.substring(0, Math.min(handle.length(), 8))) || handle.contains(name))) {
                return true;
            }
        }
        // (o igual que su cuenta de GitHub)
        String source = plain(String.valueOf(Modrinth.str(project, "source_url")));
        return handle.length() >= 4 && source.contains(handle);
    }

    private static String plain(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    // Con su página de Modrinth al final, que la tienen todos
    static List<Link> of(Shop.Entry entry) {
        Collection<Link> own = entry.project().links();
        List<Link> links = new ArrayList<>(own);
        if (own.stream().noneMatch(l -> l.network() == Network.MODRINTH)) {
            boolean named = entry.author() != null && entry.author().matches("[\\w.-]{1,40}");
            links.add(new Link(Network.MODRINTH, named ? "https://modrinth.com/user/" + entry.author() : entry.project().pageUrl()));
        }
        return links;
    }

    // De un mod instalado: los de su página de Modrinth, si está, o la web que dice el propio mod
    static List<Link> of(ModEntry entry) {
        Modrinth.Project project = Modrinth.get(entry).project();
        List<Link> links = new ArrayList<>();
        if (project != null) {
            links.addAll(project.links());
            if (links.stream().noneMatch(l -> l.network() == Network.MODRINTH)) {
                links.add(new Link(Network.MODRINTH, project.pageUrl()));
            }
        } else if (entry.url != null && host(entry.url) != null) {
            Network known = networkOf(entry.url);
            links.add(new Link(known != null ? known : Network.WEBSITE, entry.url));
        }
        return links;
    }

    private static void add(Map<Network, String> found, Network network, String url) {
        if (url != null && host(url) != null) {
            found.putIfAbsent(network, url);
        }
    }

    private static Network networkOf(String url) {
        String host = url == null ? null : host(url);
        if (host == null) {
            return null;
        }
        String address = url.substring(url.indexOf("://") + 3).replaceAll("[?#].*$", "");
        for (Network network : Network.values()) {
            if (network.address != null && network.address.matcher(address).matches()) {
                return network;
            }
        }
        return null;
    }

    // null si no es una dirección web normal (con usuario o rara: no se enseña)
    private static String host(String url) {
        try {
            URI uri = URI.create(url.trim());
            boolean web = "https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme());
            return web && uri.getUserInfo() == null ? uri.getHost() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
