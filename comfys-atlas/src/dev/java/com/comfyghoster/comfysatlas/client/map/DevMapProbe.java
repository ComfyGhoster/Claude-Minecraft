package com.comfyghoster.comfysatlas.client.map;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfysatlas.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

// Para DevAtlasTest: lee los colores del mapa de la mano casilla a casilla
public final class DevMapProbe {
    private static Map<Long, int[]> last = new HashMap<>();

    private DevMapProbe() {
    }

    // { sitios vistos también la vez anterior, los que han cambiado de color, los que habrían cambiado leyendo el bloque de cada momento }
    public static int[] compare() {
        float zoom = (float) (double) Config.HAND_ZOOM.get();
        var player = Minecraft.getInstance().player;
        double px = Math.floor(player.getX() * zoom) / zoom, pz = Math.floor(player.getZ() * zoom) / zoom;
        Map<Long, int[]> now = new HashMap<>();
        int seen = 0, changed = 0, old = 0;
        for (int y = -40; y < 40; y++) {
            for (int x = -80; x < 80; x++) {
                double wx = px + (x + 0.5) / zoom, wz = pz + (y + 0.5) / zoom;
                long key = (long) Mth.floor(wx * zoom) << 32 | Mth.floor(wz * zoom) & 0xFFFFFFFFL;
                int[] colors = { StillMap.at(wx, wz), MapStore.sample(Mth.floor(player.getX() + (x + 0.5) / zoom), Mth.floor(player.getZ() + (y + 0.5) / zoom)) };
                now.put(key, colors);
                int[] before = last.get(key);
                if (before != null && before[0] != 0 && before[1] != 0) {
                    seen++;
                    changed += before[0] != colors[0] ? 1 : 0;
                    old += before[1] != colors[1] ? 1 : 0;
                }
            }
        }
        last = now;
        return new int[] { seen, changed, old };
    }

    // { el del mapa del HUD, el de la mano }
    public static int[] colors(BlockPos pos) {
        return new int[] { MapStore.sample(pos.getX(), pos.getZ()), StillMap.at(pos.getX() + 0.5, pos.getZ() + 0.5) };
    }
}
