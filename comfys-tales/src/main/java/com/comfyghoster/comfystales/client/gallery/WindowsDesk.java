package com.comfyghoster.comfystales.client.gallery;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.NativeImage;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;

import net.minecraft.Util;

// EL PORTAPAPELES de Windows, para copiar una foto. Java lo tiene en java.awt, pero Minecraft arranca Java "sin escritorio" (headless)
// y ahí no funciona. Se le pide directamente a Windows con JNA, una librería que Minecraft ya trae.
// En otros sistemas el botón de copiar no sale
final class WindowsDesk {
    private static final int CF_DIB = 8;
    private static final int GMEM_MOVEABLE = 2;

    private WindowsDesk() {
    }

    interface User extends StdCallLibrary {
        User INSTANCE = Native.load("user32", User.class, W32APIOptions.DEFAULT_OPTIONS);

        boolean OpenClipboard(Pointer window);

        boolean EmptyClipboard();

        Pointer SetClipboardData(int format, Pointer memory);

        boolean CloseClipboard();

        int RegisterClipboardFormat(String name);
    }

    interface Kernel extends StdCallLibrary {
        Kernel INSTANCE = Native.load("kernel32", Kernel.class, W32APIOptions.DEFAULT_OPTIONS);

        Pointer GlobalAlloc(int flags, com.sun.jna.platform.win32.BaseTSD.SIZE_T size);

        Pointer GlobalLock(Pointer memory);

        boolean GlobalUnlock(Pointer memory);

        Pointer GlobalFree(Pointer memory);
    }

    static boolean available() {
        return Util.getPlatform() == Util.OS.WINDOWS;
    }

    // Copia la foto entera: como imagen de Windows (para Paint, Word, WhatsApp...) y como PNG tal cual (Discord, navegadores)
    static boolean copy(Path file, long window) throws IOException {
        byte[] png = Files.readAllBytes(file);
        byte[] dib;
        try (NativeImage image = NativeImage.read(Files.newInputStream(file))) {
            dib = dib(image);
        }
        User user = User.INSTANCE;
        boolean open = false;
        // (otro programa puede tener el portapapeles abierto un instante)
        for (int i = 0; i < 10 && !(open = user.OpenClipboard(new Pointer(window))); i++) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                return false;
            }
        }
        if (!open) {
            return false;
        }
        try {
            user.EmptyClipboard();
            boolean ok = put(CF_DIB, dib);
            put(user.RegisterClipboardFormat("PNG"), png);
            return ok;
        } finally {
            user.CloseClipboard();
        }
    }

    // Si Windows acepta la memoria, pasa a ser suya; si no, hay que liberarla
    private static boolean put(int format, byte[] data) {
        Pointer memory = Kernel.INSTANCE.GlobalAlloc(GMEM_MOVEABLE, new com.sun.jna.platform.win32.BaseTSD.SIZE_T(data.length));
        if (memory == null) {
            return false;
        }
        Pointer start = Kernel.INSTANCE.GlobalLock(memory);
        if (start != null) {
            start.write(0, data, 0, data.length);
            Kernel.INSTANCE.GlobalUnlock(memory);
            if (User.INSTANCE.SetClipboardData(format, memory) != null) {
                return true;
            }
        }
        Kernel.INSTANCE.GlobalFree(memory);
        return false;
    }

    // Un mapa de bits de Windows: 40 bytes de cabecera y los píxeles en azul-verde-rojo, de la fila de abajo a la de arriba
    private static byte[] dib(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        int row = (w * 3 + 3) / 4 * 4;
        java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(40 + row * h).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        out.putInt(40).putInt(w).putInt(h).putShort((short) 1).putShort((short) 24).putInt(0).putInt(row * h);
        byte[] bytes = out.array();
        for (int y = 0; y < h; y++) {
            int at = 40 + row * (h - 1 - y);
            for (int x = 0; x < w; x++) {
                int abgr = image.getPixelRGBA(x, y);
                bytes[at++] = (byte) (abgr >> 16);
                bytes[at++] = (byte) (abgr >> 8);
                bytes[at++] = (byte) abgr;
            }
        }
        return bytes;
    }
}
