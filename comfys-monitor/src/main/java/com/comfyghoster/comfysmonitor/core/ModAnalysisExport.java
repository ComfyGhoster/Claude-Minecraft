package com.comfyghoster.comfysmonitor.core;

import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.stream.JsonWriter;

// El MAPA DEL MODPACK en archivo: un .txt para leerlo con calma (en el idioma del juego) y un .json con lo mismo para otros programas
final class ModAnalysisExport {
    private ModAnalysisExport() {
    }

    static String text(ModAnalysis.Result r) {
        StringBuilder b = new StringBuilder(64 * 1024);
        ModAnalysis.Overview o = r.overview();
        b.append("=============================================================\n");
        b.append(" COMFY'S MONITOR · ").append(L.get("comfysmonitor.analysis.export_title")).append('\n');
        b.append("=============================================================\n");
        b.append(L.f("comfysmonitor.analysis.export_head", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(r.builtMs())), o.mods(),
                o.libraries(), o.clientOnly(), Fmt.dec(o.jarBytes() / 1048576.0, 0))).append("\n\n");
        b.append("== ").append(L.get("comfysmonitor.analysis.content_total")).append(" ==\n");
        b.append(content(o.content())).append("\n\n");
        b.append("== ").append(L.get("comfysmonitor.analysis.by_area")).append(" ==\n");
        for (Map.Entry<String, List<String>> e : o.byArea().entrySet()) {
            b.append(L.get("comfysmonitor.analysis.area." + e.getKey())).append(" (").append(e.getValue().size()).append("): ")
                    .append(String.join(", ", e.getValue())).append('\n');
        }
        b.append('\n');
        b.append("== ").append(L.get("comfysmonitor.analysis.every_tick")).append(" (").append(o.everyTick().size()).append(") ==\n")
                .append(String.join(", ", o.everyTick())).append("\n\n");
        b.append("== ").append(L.get("comfysmonitor.analysis.every_frame")).append(" (").append(o.everyFrame().size()).append(") ==\n")
                .append(String.join(", ", o.everyFrame())).append("\n\n");
        b.append("== ").append(L.get("comfysmonitor.analysis.top_libs")).append(" ==\n");
        for (String[] lib : o.topLibraries()) {
            b.append(L.f("comfysmonitor.analysis.lib_used_by", lib[0], lib[1])).append('\n');
        }
        b.append('\n');
        b.append("== ").append(L.get("comfysmonitor.analysis.unused_libs")).append(" ==\n");
        b.append(o.unusedLibraries().isEmpty() ? "-" : String.join(", ", o.unusedLibraries())).append('\n');
        b.append(L.get("comfysmonitor.analysis.unused_note")).append("\n\n");
        b.append("== ").append(L.get("comfysmonitor.analysis.missing_optional")).append(" ==\n");
        for (String[] m : o.missingOptional()) {
            b.append(m[0]).append(": ").append(m[1]).append('\n');
        }
        b.append("\n== ").append(L.get("comfysmonitor.analysis.mods_one_by_one")).append(" ==\n");
        for (ModAnalysis.Mod m : r.mods()) {
            b.append('\n').append(m.name()).append(" (").append(m.id()).append(") ").append(m.version());
            if (!m.file().isEmpty()) {
                b.append(" · ").append(m.file());
            }
            if (m.jarBytes() > 0) {
                b.append(" · ").append(Fmt.dec(m.jarBytes() / 1048576.0, 1)).append(" MB");
            }
            if (m.clientOnly()) {
                b.append(" · ").append(L.get("comfysmonitor.analysis.client_only"));
            }
            if (m.library()) {
                b.append(" · ").append(L.get("comfysmonitor.analysis.library"));
            }
            b.append('\n');
            b.append("  ").append(m.summary()).append('\n');
            if (!m.description().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.description")).append(": ").append(m.description()).append('\n');
            }
            if (!m.content().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.adds")).append(": ").append(content(m.content())).append('\n');
            }
            if (!m.hooks().isEmpty()) {
                List<String> hooks = new ArrayList<>();
                for (Map.Entry<String, Integer> e : m.hooks().entrySet()) {
                    hooks.add(L.get("comfysmonitor.analysis.hook." + e.getKey()) + " ×" + e.getValue());
                }
                b.append("  ").append(L.get("comfysmonitor.analysis.hooks")).append(": ").append(String.join(", ", hooks)).append('\n');
            }
            if (m.mixins() > 0) {
                List<String> areas = new ArrayList<>();
                for (String a : m.areas().keySet()) {
                    areas.add(L.get("comfysmonitor.analysis.area." + a));
                }
                b.append("  ").append(L.f("comfysmonitor.analysis.patches_line", m.mixins(), String.join(", ", areas), String.join(", ", m.mixinTargets())))
                        .append('\n');
            }
            List<String> needs = new ArrayList<>();
            List<String> optional = new ArrayList<>();
            for (ModAnalysis.Dep d : m.deps()) {
                (d.required() ? needs : optional).add(d.name() + (d.installed() ? "" : " ✗"));
            }
            if (!needs.isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.needs")).append(": ").append(String.join(", ", needs)).append('\n');
            }
            if (!optional.isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.optional")).append(": ").append(String.join(", ", optional)).append('\n');
            }
            if (!m.dependents().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.used_by")).append(": ").append(String.join(", ", m.dependents())).append('\n');
            }
            if (!m.keybinds().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.keys")).append(": ").append(String.join(", ", m.keybinds())).append('\n');
            }
            if (!m.configs().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.configs")).append(": ").append(String.join(", ", m.configs())).append('\n');
            }
            if (!m.commands().isEmpty()) {
                b.append("  ").append(L.get("comfysmonitor.analysis.commands")).append(": ").append(String.join(", ", m.commands())).append('\n');
            }
            if (m.perf().level() >= 0) {
                b.append("  ").append(L.f("comfysmonitor.analysis.cost_line", L.get("comfysmonitor.analysis.cost." + m.perf().level()),
                        Fmt.dec(m.perf().cpuPct(), 1), m.perf().stutters(), Fmt.dec(m.perf().particlesPerSec(), 0), Fmt.dec(m.perf().logPerMin(), 0))).append('\n');
            }
            if (m.online() != null) {
                b.append("  Modrinth: ").append(m.online().title()).append(" · ").append(String.join(", ", m.online().categories()));
                if (m.online().update()) {
                    b.append(" · ").append(L.f("comfysmonitor.analysis.update", m.online().latest()));
                }
                b.append('\n');
            }
            if (!m.url().isEmpty()) {
                b.append("  ").append(m.url()).append('\n');
            }
        }
        return b.toString();
    }

    static String content(Map<String, Integer> content) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> e : content.entrySet()) {
            parts.add(e.getValue() + " " + L.get("comfysmonitor.analysis.content." + e.getKey()).toLowerCase(Locale.ROOT));
        }
        return parts.isEmpty() ? "-" : String.join(", ", parts);
    }

    static String json(ModAnalysis.Result r) throws java.io.IOException {
        StringWriter text = new StringWriter();
        JsonWriter w = new JsonWriter(text);
        w.setIndent(" ");
        w.beginObject();
        w.name("built").value(r.builtMs());
        ModAnalysis.Overview o = r.overview();
        w.name("mods").value(o.mods());
        w.name("libraries").value(o.libraries());
        w.name("unusedLibraries").beginArray();
        for (String s : o.unusedLibraries()) {
            w.value(s);
        }
        w.endArray();
        w.name("list").beginArray();
        for (ModAnalysis.Mod m : r.mods()) {
            w.beginObject();
            w.name("id").value(m.id());
            w.name("name").value(m.name());
            w.name("version").value(m.version());
            w.name("file").value(m.file());
            w.name("bytes").value(m.jarBytes());
            w.name("sha1").value(m.sha1());
            w.name("clientOnly").value(m.clientOnly());
            w.name("library").value(m.library());
            w.name("summary").value(m.summary());
            w.name("content").beginObject();
            for (Map.Entry<String, Integer> e : m.content().entrySet()) {
                w.name(e.getKey()).value(e.getValue());
            }
            w.endObject();
            w.name("hooks").beginObject();
            for (Map.Entry<String, Integer> e : m.hooks().entrySet()) {
                w.name(e.getKey()).value(e.getValue());
            }
            w.endObject();
            w.name("mixins").value(m.mixins());
            w.name("areas").beginArray();
            for (String a : m.areas().keySet()) {
                w.value(a);
            }
            w.endArray();
            w.name("requires").beginArray();
            for (ModAnalysis.Dep d : m.deps()) {
                if (d.required()) {
                    w.value(d.id());
                }
            }
            w.endArray();
            w.name("optional").beginArray();
            for (ModAnalysis.Dep d : m.deps()) {
                if (!d.required()) {
                    w.value(d.id());
                }
            }
            w.endArray();
            w.name("usedBy").beginArray();
            for (String d : m.dependents()) {
                w.value(d);
            }
            w.endArray();
            w.name("cost").value(m.perf().level());
            w.endObject();
        }
        w.endArray();
        w.endObject();
        w.close();
        return text.toString();
    }
}
