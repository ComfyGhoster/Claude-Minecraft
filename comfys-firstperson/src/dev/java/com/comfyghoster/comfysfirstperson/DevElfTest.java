package com.comfyghoster.comfysfirstperson;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// PRUEBA (con run/comfysfirstperson-elfo.txt): el elfo (estilo ágil de Combat) pegando patadas en primera persona, y montado a caballo
// (quieto, al trote y al galope). Capturas fp-elfo-*.png y fp-caballo-*.png
final class DevElfTest {
    private DevElfTest() {
    }

    private static void click(Minecraft mc) {
        InputConstants.Key key = mc.options.keyAttack.getKey();
        KeyMapping.click(key);
    }

    // (el golpe de ahora, para el nombre de la captura)
    private static String strike(net.minecraft.client.player.AbstractClientPlayer p) {
        try {
            return String.valueOf(Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator")
                    .getMethod("currentStrike", net.minecraft.client.player.AbstractClientPlayer.class).invoke(null, p));
        } catch (ReflectiveOperationException e) {
            return "?";
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void longBeard(net.minecraft.client.player.AbstractClientPlayer p) {
        try {
            Object sup = Class.forName("com.comfyghoster.comfystales.ModAttachments").getField("APPEARANCE").get(null);
            var type = (net.neoforged.neoforge.attachment.AttachmentType) ((java.util.function.Supplier<?>) sup).get();
            Object a = p.getData(type);
            a = a.getClass().getMethod("withCustom", boolean.class).invoke(a, true);
            a = a.getClass().getMethod("withFemale", boolean.class).invoke(a, false);
            a = a.getClass().getMethod("withBeardStyle", int.class).invoke(a, 6);
            p.setData(type, a);
            // (y que sea ELFO de verdad, con sus cuernos: en el servidor, como si lo hubiera creado en la pantalla de Tales)
            var server = Minecraft.getInstance().getSingleplayerServer();
            Object look = a;
            if (server != null) {
                server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
                    try {
                        Object can = Class.forName("com.comfyghoster.comfystales.ModAttachments").getField("CAN_CHOOSE").get(null);
                        sp.setData((net.neoforged.neoforge.attachment.AttachmentType) ((java.util.function.Supplier<?>) can).get(), true);
                        Class<?> races = Class.forName("com.comfyghoster.comfystales.ServerRaces");
                        races.getMethod("create", net.minecraft.server.level.ServerPlayer.class, String.class, look.getClass()).invoke(null, sp,
                                "elf", look);
                    } catch (ReflectiveOperationException e) {
                        ComfysFirstPerson.LOGGER.warn("[DevElfTest] no se pudo hacer elfo: {}", e.toString());
                    }
                }));
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysFirstPerson.LOGGER.warn("[DevElfTest] no se pudo poner la barba: {}", e.toString());
        }
    }

    static void tick(Minecraft mc, int t) {
        mc.options.pauseOnLostFocus = false;
        if (t >= 3 && mc.screen != null) {
            mc.setScreen(null);
        }
        var p = mc.player;
        var server = mc.getSingleplayerServer();
        if (t == 15 && server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.stopRiding()));
        }
        if (t == 20) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setYRot(0.0f);
            p.setXRot(5.0f);
            try {
                Class<?> style = Class.forName("com.comfyghoster.comfyscombat.Strike$Style");
                Object agile = style.getField("AGILE").get(null);
                Class.forName("com.comfyghoster.comfyscombat.Styles").getMethod("setLocal", style).invoke(null, agile);
            } catch (ReflectiveOperationException e) {
                ComfysFirstPerson.LOGGER.warn("[DevElfTest] no se pudo poner el estilo ágil: {}", e.toString());
            }
            // (barba larga: para ver que ni la barba ni los cuernos se ven desde los ojos)
            longBeard(p);
        }
        // Combo de patadas: un clic cada 9 ticks y capturas seguidas
        if (t >= 30 && t < 120 && (t - 30) % 9 == 0) {
            click(mc);
        }
        if (t >= 31 && t < 120 && (t - 31) % 3 == 0) {
            DevFirstPersonTest.shot(mc, "elfo-" + (t - 30));
        }
        // Mirando abajo: barrido bajo; mirando arriba: patada alta
        if (t == 125) {
            p.setXRot(60.0f);
        }
        if (t == 128 || t == 148) {
            click(mc);
        }
        if (t > 128 && t < 142 && t % 3 == 0) {
            DevFirstPersonTest.shot(mc, "elfo-abajo-" + (t - 128));
        }
        if (t == 146) {
            p.setXRot(-50.0f);
        }
        if (t > 148 && t < 162 && t % 3 == 0) {
            DevFirstPersonTest.shot(mc, "elfo-arriba-" + (t - 148));
        }
        // Mirando a los pies (donde colgaría la barba) y de frente en tercera persona (para ver que lleva barba y cuernos)
        if (t == 162) {
            p.setXRot(88.0f);
        }
        if (t == 165) {
            DevFirstPersonTest.shot(mc, "elfo-pies");
            com.comfyghoster.comfysfirstperson.client.FirstPersonCull.legacy = true;
        }
        if (t == 168) {
            DevFirstPersonTest.shot(mc, "elfo-pies-viejo");
            com.comfyghoster.comfysfirstperson.client.FirstPersonCull.legacy = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            p.setXRot(10.0f);
        }
        if (t == 169) {
            DevFirstPersonTest.shot(mc, "elfo-3p");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
        // A caballo
        if (t == 170) {
            p.setXRot(10.0f);
            if (server != null) {
                server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> {
                    Horse h = EntityType.HORSE.create(sp.serverLevel());
                    if (h == null) {
                        return;
                    }
                    h.moveTo(sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), 0.0f);
                    h.setTamed(true);
                    h.equipSaddle(new ItemStack(Items.SADDLE), null);
                    sp.serverLevel().addFreshEntity(h);
                    sp.startRiding(h, true);
                }));
            }
        }
        if (t == 180 || t == 190 || t == 210) {
            p.setXRot(12.0f);
            p.xRotO = 12.0f;
        }
        if (t == 185) {
            DevFirstPersonTest.shot(mc, "caballo-quieto");
        }
        if (t == 186) {
            mc.options.keyUp.setDown(true);
        }
        if (t == 200 || t == 202 || t == 204) {
            DevFirstPersonTest.shot(mc, "caballo-trote-" + (t - 200));
        }
        if (t == 206) {
            mc.options.keySprint.setDown(true);
            p.setSprinting(true);
        }
        if (t >= 222 && t <= 230 && t % 2 == 0) {
            DevFirstPersonTest.shot(mc, "caballo-galope-" + (t - 222));
        }
        if (t == 232) {
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        }
        // Humano a puñetazos y con espada: NO deben verse las piernas (capturas fp-puno-*.png y fp-espada-*.png)
        if (t == 236 && server != null) {
            server.execute(() -> server.getPlayerList().getPlayers().forEach(sp -> sp.stopRiding()));
        }
        if (t == 242) {
            p.setXRot(5.0f);
            try {
                Class<?> style = Class.forName("com.comfyghoster.comfyscombat.Strike$Style");
                Class.forName("com.comfyghoster.comfyscombat.Styles").getMethod("setLocal", style).invoke(null, style.getField("DEFAULT").get(null));
            } catch (ReflectiveOperationException e) {
                ComfysFirstPerson.LOGGER.warn("[DevElfTest] estilo: {}", e.toString());
            }
        }
        if (t >= 250 && t < 300 && (t - 250) % 9 == 0) {
            click(mc);
        }
        if (t >= 251 && t < 300 && (t - 251) % 3 == 0) {
            DevFirstPersonTest.shot(mc, "puno-" + (t - 250));
        }
        if (t == 302) {
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        }
        if (t >= 310 && t < 360 && (t - 310) % 12 == 0) {
            click(mc);
        }
        if (t >= 311 && t < 360 && (t - 311) % 3 == 0) {
            DevFirstPersonTest.shot(mc, "espada-" + (t - 310));
        }
        // Patada giratoria en el aire (el elfo, sin nada en la mano): saltar y patear; una captura por tick a mitad de giro (fp-giro-*.png)
        if (t == 362) {
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.setXRot(5.0f);
            try {
                Class<?> style = Class.forName("com.comfyghoster.comfyscombat.Strike$Style");
                Class.forName("com.comfyghoster.comfyscombat.Styles").getMethod("setLocal", style).invoke(null, style.getField("AGILE").get(null));
            } catch (ReflectiveOperationException e) {
                ComfysFirstPerson.LOGGER.warn("[DevElfTest] estilo: {}", e.toString());
            }
        }
        if (t == 372 || t == 392) {
            p.jumpFromGround();
        }
        if (t == 374 || t == 394) {
            click(mc);
        }
        if ((t > 374 && t <= 386) || (t > 394 && t <= 406)) {
            DevFirstPersonTest.shot(mc, "giro-" + t + "-" + strike(p));
        }
        if (t == 420 && !new java.io.File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
            mc.stop();
        }
    }
}
