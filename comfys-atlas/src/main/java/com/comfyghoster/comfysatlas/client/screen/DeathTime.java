package com.comfyghoster.comfysatlas.client.screen;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

// LA HORA REAL DE UNA MUERTE, escrita como la escribe tu ordenador (24 horas o a. m./p. m., y el orden del día y el mes)
final class DeathTime {
    private DeathTime() {
    }

    // Completa, al pasar el ratón: fecha y hora con segundos
    static String full(long time) {
        return clean(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).format(at(time)));
    }

    private static ZonedDateTime at(long time) {
        return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault());
    }

    // (Java separa "p. m." con espacios especiales que la letra de Minecraft no dibuja bien)
    private static String clean(String text) {
        return text.replace('\u202F', ' ').replace('\u00A0', ' ');
    }
}
