package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.resources.ResourceLocation;

// RED: cuántos paquetes llegan y salen de cada tipo (y cuántos bytes, cuando hay una conexión de verdad). Los paquetes "de mods" son
// paquetes personalizados con un id propio ("mimod:sincroniza_algo"): por su espacio de nombres se sabe de qué mod son.
// Los parches que lo apuntan van en los hilos de red (Netty) y en el de dibujo: por eso los contadores aguantan varios hilos a la vez.
// En un mundo de un jugador la conexión es "de memoria" (no se convierten a bytes): ahí solo hay recuentos
public final class NetStats {
    private NetStats() {
    }

    static final class Row {
        final String name;
        final int mod;
        final boolean payload;
        final LongAdder in = new LongAdder();
        final LongAdder out = new LongAdder();
        final LongAdder inBytes = new LongAdder();
        final LongAdder outBytes = new LongAdder();
        long lastIn;
        long lastOut;
        long lastInBytes;
        long lastOutBytes;
        float inRate;
        float outRate;
        float inBytesRate;
        float outBytesRate;

        Row(String name, int mod, boolean payload) {
            this.name = name;
            this.mod = mod;
            this.payload = payload;
        }
    }

    private static final ConcurrentHashMap<ResourceLocation, Row> ROWS = new ConcurrentHashMap<>();
    private static final int MAX_ROWS = 600;

    // El "tipo" de un paquete: el id del paquete, o el del contenido si es un paquete personalizado de un mod
    private static Row row(Packet<?> packet) {
        try {
            ResourceLocation id;
            boolean payload = false;
            if (packet instanceof ClientboundCustomPayloadPacket p) {
                id = p.payload().type().id();
                payload = true;
            } else if (packet instanceof ServerboundCustomPayloadPacket p) {
                id = p.payload().type().id();
                payload = true;
            } else {
                id = packet.type().id();
            }
            Row r = ROWS.get(id);
            if (r == null) {
                if (ROWS.size() >= MAX_ROWS) {
                    return null;
                }
                boolean isPayload = payload;
                r = ROWS.computeIfAbsent(id, k -> new Row(k.toString(), ModResolver.ofNamespace(k.getNamespace()), isPayload));
            }
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void received(Packet<?> packet) {
        if (!Monitor.on || packet == null) {
            return;
        }
        if (packet instanceof ClientboundBundlePacket bundle) {
            // (un "paquete de paquetes": se cuentan los de dentro)
            for (Packet<?> sub : bundle.subPackets()) {
                Row r = row(sub);
                if (r != null) {
                    r.in.increment();
                }
            }
            return;
        }
        Row r = row(packet);
        if (r != null) {
            r.in.increment();
        }
    }

    public static void sent(Packet<?> packet) {
        if (!Monitor.on || packet == null) {
            return;
        }
        Row r = row(packet);
        if (r != null) {
            r.out.increment();
        }
    }

    // (con el mundo abierto a LAN, el servidor de dentro usa el mismo lector y escritor: solo se cuenta el sentido del CLIENTE)
    public static void receivedBytes(Object packet, int bytes) {
        if (!Monitor.on || bytes <= 0 || !(packet instanceof Packet<?> p) || p.type().flow() != PacketFlow.CLIENTBOUND) {
            return;
        }
        Row r = row(p);
        if (r != null) {
            r.inBytes.add(bytes);
        }
    }

    public static void sentBytes(Packet<?> packet, int bytes) {
        if (!Monitor.on || bytes <= 0 || packet.type().flow() != PacketFlow.SERVERBOUND) {
            return;
        }
        Row r = row(packet);
        if (r != null) {
            r.outBytes.add(bytes);
        }
    }

    // ---- La vista del panel
    public record NetRow(String name, String mod, boolean payload, float inPerSec, float outPerSec, float kbPerSec, long total) {
    }

    public record View(float inPerSec, float outPerSec, float inKbs, float outKbs, boolean bytesKnown, NetRow[] rows, NetRow[] mods) {
    }

    public static volatile View view = new View(0, 0, 0, 0, false, new NetRow[0], new NetRow[0]);

    // Botón "Reiniciar" (hilo del muestreador)
    static void clear() {
        ROWS.clear();
        view = new View(0, 0, 0, 0, false, new NetRow[0], new NetRow[0]);
    }

    // Una vez por segundo (hilo del muestreador)
    static void second(boolean publish) {
        float in = 0;
        float out = 0;
        float inKb = 0;
        float outKb = 0;
        List<NetRow> rows = publish ? new ArrayList<>() : null;
        float[] modIn = publish ? new float[ModResolver.MAX] : null;
        float[] modOut = publish ? new float[ModResolver.MAX] : null;
        float[] modKb = publish ? new float[ModResolver.MAX] : null;
        long[] modTotal = publish ? new long[ModResolver.MAX] : null;
        for (Row r : ROWS.values()) {
            long i = r.in.sum();
            long o = r.out.sum();
            long ib = r.inBytes.sum();
            long ob = r.outBytes.sum();
            r.inRate += ((i - r.lastIn) - r.inRate) * 0.25f;
            r.outRate += ((o - r.lastOut) - r.outRate) * 0.25f;
            r.inBytesRate += ((ib - r.lastInBytes) - r.inBytesRate) * 0.25f;
            r.outBytesRate += ((ob - r.lastOutBytes) - r.outBytesRate) * 0.25f;
            r.lastIn = i;
            r.lastOut = o;
            r.lastInBytes = ib;
            r.lastOutBytes = ob;
            in += r.inRate;
            out += r.outRate;
            inKb += r.inBytesRate / 1024.0f;
            outKb += r.outBytesRate / 1024.0f;
            if (publish) {
                float kb = (r.inBytesRate + r.outBytesRate) / 1024.0f;
                if (r.inRate + r.outRate >= 0.05f) {
                    rows.add(new NetRow(r.name, ModResolver.name(r.mod), r.payload, r.inRate, r.outRate, kb, i + o));
                }
                if (r.mod >= 0 && r.mod < ModResolver.MAX) {
                    modIn[r.mod] += r.inRate;
                    modOut[r.mod] += r.outRate;
                    modKb[r.mod] += kb;
                    modTotal[r.mod] += i + o;
                }
            }
        }
        if (publish) {
            rows.sort((a, b) -> Float.compare(b.inPerSec() + b.outPerSec(), a.inPerSec() + a.outPerSec()));
            List<NetRow> mods = new ArrayList<>();
            for (int m = 0; m < ModResolver.count(); m++) {
                if (modIn[m] + modOut[m] >= 0.05f) {
                    mods.add(new NetRow(ModResolver.name(m), ModResolver.id(m), m >= ModResolver.FIRST_MOD, modIn[m], modOut[m], modKb[m], modTotal[m]));
                }
            }
            mods.sort((a, b) -> Float.compare(b.inPerSec() + b.outPerSec(), a.inPerSec() + a.outPerSec()));
            view = new View(in, out, inKb, outKb, inKb + outKb > 0.01f, rows.subList(0, Math.min(15, rows.size())).toArray(new NetRow[0]),
                    mods.subList(0, Math.min(8, mods.size())).toArray(new NetRow[0]));
        }
    }
}
