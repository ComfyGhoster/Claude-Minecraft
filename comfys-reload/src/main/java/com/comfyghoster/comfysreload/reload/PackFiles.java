package com.comfyghoster.comfysreload.reload;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.comfyghoster.comfysreload.mixin.CompositePackResourcesAccessor;
import com.comfyghoster.comfysreload.mixin.PathPackResourcesAccessor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.CompositePackResources;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.neoforged.neoforge.resource.EmptyPackResources;

// LISTAR TODOS LOS ARCHIVOS de un paquete de recursos (todo lo que hay en assets/<espacio>/...). Minecraft solo sabe listar una
// carpeta concreta (p.ej. "textures"), no "todo", así que se mira dentro según el tipo de paquete:
// - carpeta suelta (PathPackResources): se recorre la carpeta assets/
// - .zip (FilePackResources): se recorren las entradas del zip
// - con overlays (CompositePackResources): cada paquete de la pila
// - paquete vacío de NeoForge: nada
// Cualquier otro tipo (de algún mod) devuelve false: entonces no se sabe qué tiene y se hace la recarga completa
final class PackFiles {
    private static final String ASSETS = PackType.CLIENT_RESOURCES.getDirectory();

    private PackFiles() {
    }

    static boolean list(PackResources pack, Consumer<ResourceLocation> out) throws Exception {
        if (pack instanceof CompositePackResources composite) {
            for (PackResources part : ((CompositePackResourcesAccessor) composite).comfysreload$getStack()) {
                if (!list(part, out)) {
                    return false;
                }
            }
            return true;
        }
        if (pack instanceof PathPackResources path) {
            listFolder(((PathPackResourcesAccessor) path).comfysreload$getRoot().resolve(ASSETS), out);
            return true;
        }
        if (pack instanceof FilePackResources zip) {
            return listZip(zip, out);
        }
        if (pack instanceof EmptyPackResources) {
            return true;
        }
        return false;
    }

    // assets/<espacio>/<ruta> → espacio:ruta
    private static void listFolder(Path assets, Consumer<ResourceLocation> out) throws Exception {
        if (!Files.isDirectory(assets)) {
            return;
        }
        try (var namespaces = Files.list(assets)) {
            for (Path nsDir : namespaces.toList()) {
                if (!Files.isDirectory(nsDir)) {
                    continue;
                }
                String namespace = nsDir.getFileName().toString();
                if (!ResourceLocation.isValidNamespace(namespace)) {
                    continue;
                }
                try (var files = Files.walk(nsDir)) {
                    files.filter(Files::isRegularFile).forEach(file -> {
                        String rel = nsDir.relativize(file).toString().replace('\\', '/');
                        ResourceLocation loc = ResourceLocation.tryBuild(namespace, rel);
                        if (loc != null) {
                            out.accept(loc);
                        }
                    });
                }
            }
        }
    }

    // Los campos internos del zip no son públicos: se leen por reflexión (los nombres son los de Mojang, iguales en el juego normal)
    private static Field zipAccessField;
    private static Field prefixField;
    private static Method getZipMethod;

    private static boolean listZip(FilePackResources pack, Consumer<ResourceLocation> out) throws Exception {
        if (zipAccessField == null) {
            zipAccessField = FilePackResources.class.getDeclaredField("zipFileAccess");
            zipAccessField.setAccessible(true);
            prefixField = FilePackResources.class.getDeclaredField("prefix");
            prefixField.setAccessible(true);
            Class<?> access = Class.forName("net.minecraft.server.packs.FilePackResources$SharedZipFileAccess");
            getZipMethod = access.getDeclaredMethod("getOrCreateZipFile");
            getZipMethod.setAccessible(true);
        }
        Object access = zipAccessField.get(pack);
        String prefix = (String) prefixField.get(pack);
        ZipFile zip = (ZipFile) getZipMethod.invoke(access);
        if (zip == null) {
            return true;
        }
        String start = (prefix.isEmpty() ? "" : prefix + "/") + ASSETS + "/";
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) {
                continue;
            }
            String name = entry.getName();
            if (!name.startsWith(start)) {
                continue;
            }
            String rest = name.substring(start.length());
            int slash = rest.indexOf('/');
            if (slash <= 0) {
                continue;
            }
            String namespace = rest.substring(0, slash);
            if (!ResourceLocation.isValidNamespace(namespace)) {
                continue;
            }
            ResourceLocation loc = ResourceLocation.tryBuild(namespace, rest.substring(slash + 1));
            if (loc != null) {
                out.accept(loc);
            }
        }
        return true;
    }

    // (para el registro)
    static String describe(List<PackResources> packs) {
        StringBuilder sb = new StringBuilder();
        for (PackResources pack : packs) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(pack.packId());
        }
        return sb.toString();
    }
}
