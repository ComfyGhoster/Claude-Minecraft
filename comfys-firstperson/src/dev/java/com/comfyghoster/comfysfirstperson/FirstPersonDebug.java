package com.comfyghoster.comfysfirstperson;

import net.minecraft.client.player.AbstractClientPlayer;

// (Solo pruebas; antes estaba en src/main e iba en el jar) El estado del jugador tumbado, al registro
final class FirstPersonDebug {
    private FirstPersonDebug() {
    }

    static void log(AbstractClientPlayer p, String what) {
        ComfysFirstPerson.LOGGER.info("[DevSwimTest] {}: pose={} nadar={} gatear={} swimAmount={} ojos={} bajado={}", what, p.getPose(),
                p.isVisuallySwimming(), p.isVisuallyCrawling(), String.format("%.2f", p.getSwimAmount(1.0f)),
                String.format("%.2f", p.getEyeHeight()), com.comfyghoster.comfysfirstperson.client.CrawlHands.proneDrop(p, 1.0f));
    }
}
