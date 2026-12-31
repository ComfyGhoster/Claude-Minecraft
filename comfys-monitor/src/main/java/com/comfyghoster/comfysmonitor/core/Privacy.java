package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// PRIVACIDAD: los informes se comparten (en un foro, con el autor de un mod...). Todo texto que venga de fuera del monitor (el error de un
// crash, un aviso del registro, un argumento de Java) pasa por aquí antes de guardarse: se quitan las rutas de tu carpeta personal (llevan
// tu nombre de usuario del sistema), las direcciones IP y cualquier clave de sesión
public final class Privacy {
    private Privacy() {
    }

    // C:\Users\nombre, /home/nombre, /Users/nombre (con cualquiera de las dos barras; el nombre puede llevar espacios)
    private static final Pattern USER_FOLDER = Pattern
            .compile("(?i)((?:\\b[a-z]:)?[\\\\/]+(?:users|home|documents and settings)[\\\\/]+)"
                    + "(?:[^\\\\/\\r\\n\"'<>|:;]{1,60}(?=[\\\\/])|[^\\\\/\\s\"'<>|:;,)\\]]+)");
    // (con @ o . delante es la versión de un mod en la pila del error, no una dirección)
    private static final Pattern IPV4 = Pattern.compile("(?<![\\w.@+-])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\w.-])(?::\\d{1,5})?");
    private static final Pattern IPV6 = Pattern.compile("\\[[0-9a-fA-F:]*:[0-9a-fA-F:]*:[0-9a-fA-F:%.]*\\](?::\\d{1,5})?");
    private static final Pattern HOST = Pattern.compile("(UnknownHostException: )[^\\s,;]+");
    private static final Pattern SECRET = Pattern.compile("(?i)(access_?token|session_?id|api_?key|password)([\"']?\\s*[=: ]\\s*[\"']?)[^\\s\"',;]+");

    public static String clean(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        try {
            String s = SECRET.matcher(text).replaceAll("$1$2<oculto>");
            // La carpeta personal de verdad (el nombre puede llevar espacios, y la carpeta puede estar en otro sitio)
            String home = System.getProperty("user.home");
            if (home != null && home.length() > 3) {
                s = replaceFolder(s, home);
                s = replaceFolder(s, home.replace('\\', '/'));
            }
            s = USER_FOLDER.matcher(s).replaceAll("$1<usuario>");
            s = IPV4.matcher(s).replaceAll("<ip>");
            s = IPV6.matcher(s).replaceAll("<ip>");
            return HOST.matcher(s).replaceAll("$1<servidor>");
        } catch (Throwable t) {
            // (ante la duda, mejor sin el texto que con datos personales)
            return "<oculto>";
        }
    }

    private static String replaceFolder(String text, String folder) {
        return Pattern.compile(Pattern.quote(folder) + "(?![\\w-])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text)
                .replaceAll(Matcher.quoteReplacement("<carpeta personal>"));
    }

    // Una ruta dentro de la carpeta del juego, escrita desde ella ("crash-reports/crash-....txt")
    static String relative(File file, File gameDir) {
        try {
            return gameDir.toPath().toAbsolutePath().normalize().relativize(file.toPath().toAbsolutePath().normalize()).toString().replace('\\', '/');
        } catch (Throwable t) {
            return file.getName();
        }
    }

    // ¿Es un argumento de Java que habla solo de memoria o del recolector? (-Xlog, -XX:HeapDumpPath, -Xbootclasspath... llevan rutas)
    static boolean plainJavaArg(String arg) {
        if (!arg.startsWith("-X") || arg.indexOf('/') >= 0 || arg.indexOf('\\') >= 0) {
            return false;
        }
        String lower = arg.toLowerCase(Locale.ROOT);
        return !lower.startsWith("-xlog") && !lower.startsWith("-xbootclasspath") && !lower.contains("path=") && !lower.contains("file=");
    }
}
