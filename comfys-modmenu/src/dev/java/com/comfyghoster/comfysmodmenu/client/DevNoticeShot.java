package com.comfyghoster.comfysmodmenu.client;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.JFrame;

// Prueba de CrashNotice sin el juego. Uso: DevNoticeShot <carpeta comfysmodmenu> <informe o "-"> <imagen de salida> [restore]
public final class DevNoticeShot {
    public static void main(String[] args) throws Exception {
        CrashNotice notice = new CrashNotice(Path.of(args[0]));
        JFrame frame = new JFrame();
        frame.setContentPane(notice.content(!args[1].equals("-"), args[1].equals("-") ? null : Path.of(args[1])));
        frame.pack();
        BufferedImage image = new BufferedImage(frame.getContentPane().getWidth(), frame.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
        frame.getContentPane().paint(image.getGraphics());
        ImageIO.write(image, "png", Path.of(args[2]).toFile());
        if (args.length > 3) {
            System.out.println("restaurado: " + notice.restore());
        }
        System.exit(0);
    }
}
