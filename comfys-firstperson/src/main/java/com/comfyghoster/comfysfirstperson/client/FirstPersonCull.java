package com.comfyghoster.comfysfirstperson.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

// RECORTE DE LA CABEZA en primera persona. Con el cuerpo entero se dibujan TODAS las capas del jugador (armadura, accesorios de Curios y
// Relics, alas, mochilas... de cualquier mod), pero lo que va en la cabeza (el casco, coronas, máscaras, orejas) rodea la cámara y taparía
// la vista. En vez de saber qué mod pone qué, esto mira DÓNDE cae cada cara: las posiciones que llegan aquí ya son relativas a la cámara
// (los ojos), así que se quitan las caras cuyo centro está a la altura de la cabeza (por encima del cuello) y pegadas a la cámara. Lo demás
// (pecho, piernas, botas, lo que cuelga del cinturón) pasa sin tocar
public final class FirstPersonCull implements MultiBufferSource {
    // (en bloques, desde los ojos: el cuello está unos 0,12 por debajo; la cabeza mide 0,5 de ancho)
    private static final float NECK_Y = -0.03f;
    private static final float HEAD_RADIUS = 0.34f;

    private final MultiBufferSource inner;

    // RECORTE QUE SIGUE A LA CABEZA (desde 2026-12-15): el cilindro de arriba, pegado a la cámara, dejaba ver el ala de los sombreros de
    // Curios, los cuernos del elfo (se abren hacia los lados) y la barba (cuelga por debajo de la barbilla). Ahora cada cara se mide también
    // en el espacio de la CABEZA del modelo (gira con ella) y en el del cuerpo:
    // - lo que rodea la cabeza (hasta 13 píxeles de modelo a cada lado y 22 hacia arriba) y está por encima del cuello del cuerpo
    // - y lo que cuelga delante de la barbilla (la barba), siempre que quede por delante del pecho
    // Así, al mirar abajo no se recortan el pecho ni la armadura (están por debajo del cuello y no por delante del pecho)
    // (solo para la prueba DevElfTest: comparar con el recorte de antes)
    public static boolean legacy;
    private final org.joml.Matrix4f toHead;
    private final org.joml.Matrix4f toModel;
    private final float neckY;
    private final org.joml.Vector3f tmp = new org.joml.Vector3f();

    FirstPersonCull(MultiBufferSource inner) {
        this(inner, null, null);
    }

    FirstPersonCull(MultiBufferSource inner, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.model.geom.ModelPart head) {
        this.inner = inner;
        if (pose != null && head != null) {
            org.joml.Matrix4f m = new org.joml.Matrix4f(pose.last().pose());
            toModel = new org.joml.Matrix4f(m).invert();
            m.translate(head.x / 16.0f, head.y / 16.0f, head.z / 16.0f);
            m.rotate(new org.joml.Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot));
            toHead = m.invert();
            neckY = head.y;
        } else {
            toHead = null;
            toModel = null;
            neckY = 0.0f;
        }
    }

    // ¿Esta cara (su centro, relativo a la cámara) es de la cabeza o de lo que lleva puesto en ella?
    private boolean onHead(float cx, float cy, float cz) {
        if (cy > NECK_Y && cx * cx + cz * cz < HEAD_RADIUS * HEAD_RADIUS) {
            return true;
        }
        if (toHead == null || legacy) {
            return false;
        }
        // (en píxeles del modelo: la cabeza va de y -8 a 0 sobre su pivote, el cuello; la cara mira hacia z negativo)
        toHead.transformPosition(cx, cy, cz, tmp);
        float hx = tmp.x * 16.0f;
        float hy = tmp.y * 16.0f;
        float hz = tmp.z * 16.0f;
        toModel.transformPosition(cx, cy, cz, tmp);
        float my = tmp.y * 16.0f - neckY;
        if (hy < 0.5f && hy > -22.0f && Math.abs(hx) < 13.0f && Math.abs(hz) < 13.0f && my < 1.0f) {
            return true;
        }
        // (la barba, y lo de debajo de la barbilla: al mirar abajo la barbilla se recoge y la barba se mete hacia el pecho, así que se mide
        // solo desde la cabeza: lo que cuelga bajo la barbilla y delante del cuello, hasta 5,6 píxeles hacia delante. El pecho, cuando se
        // ve (mirando de 60 a 90 grados abajo), queda siempre más lejos que eso)
        return hy >= 0.5f && hy < 10.0f && hz < -0.2f && hz > -5.6f && Math.abs(hx) < 6.5f;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        // (antes de pedir otro buffer, las caras pendientes se mandan: pedir otro tipo puede cerrar el anterior)
        flushPending();
        VertexConsumer out = inner.getBuffer(type);
        if (type.mode() != VertexFormat.Mode.QUADS) {
            return out;
        }
        Quads q = new Quads(out, this);
        made.add(q);
        return q;
    }

    // Guarda los 4 vértices de cada cara y solo los manda si la cara no está en la cabeza
    private static final class Quads implements VertexConsumer {
        private final VertexConsumer out;
        private final float[] pos = new float[12];
        private final int[] color = new int[16];
        private final float[] uv = new float[8];
        private final int[] uv1 = new int[8];
        private final int[] uv2 = new int[8];
        private final float[] normal = new float[12];
        // Qué se ha puesto en cada vértice (1 color, 2 uv, 4 uv1, 8 uv2, 16 normal)
        private final int[] set = new int[4];
        private int n = -1;

        private final FirstPersonCull owner;

        Quads(VertexConsumer out, FirstPersonCull owner) {
            this.out = out;
            this.owner = owner;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            n++;
            if (n == 4) {
                flush();
                n = 0;
            }
            pos[n * 3] = x;
            pos[n * 3 + 1] = y;
            pos[n * 3 + 2] = z;
            set[n] = 0;
            return this;
        }

        // Al llegar el 5.º vértice (o al acabar) se decide la cara anterior
        private void flush() {
            float cx = (pos[0] + pos[3] + pos[6] + pos[9]) * 0.25f;
            float cy = (pos[1] + pos[4] + pos[7] + pos[10]) * 0.25f;
            float cz = (pos[2] + pos[5] + pos[8] + pos[11]) * 0.25f;
            if (owner.onHead(cx, cy, cz)) {
                return;
            }
            for (int i = 0; i < 4; i++) {
                out.addVertex(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]);
                if ((set[i] & 1) != 0) {
                    out.setColor(color[i * 4], color[i * 4 + 1], color[i * 4 + 2], color[i * 4 + 3]);
                }
                if ((set[i] & 2) != 0) {
                    out.setUv(uv[i * 2], uv[i * 2 + 1]);
                }
                if ((set[i] & 4) != 0) {
                    out.setUv1(uv1[i * 2], uv1[i * 2 + 1]);
                }
                if ((set[i] & 8) != 0) {
                    out.setUv2(uv2[i * 2], uv2[i * 2 + 1]);
                }
                if ((set[i] & 16) != 0) {
                    out.setNormal(normal[i * 3], normal[i * 3 + 1], normal[i * 3 + 2]);
                }
            }
        }

        // (la última cara de una capa: se manda al terminar de dibujar las capas)
        void finish() {
            if (n == 3) {
                flush();
            }
            n = -1;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            if (n >= 0) {
                color[n * 4] = r;
                color[n * 4 + 1] = g;
                color[n * 4 + 2] = b;
                color[n * 4 + 3] = a;
                set[n] |= 1;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (n >= 0) {
                uv[n * 2] = u;
                uv[n * 2 + 1] = v;
                set[n] |= 2;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            if (n >= 0) {
                uv1[n * 2] = u;
                uv1[n * 2 + 1] = v;
                set[n] |= 4;
            }
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (n >= 0) {
                uv2[n * 2] = u;
                uv2[n * 2 + 1] = v;
                set[n] |= 8;
            }
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (n >= 0) {
                normal[n * 3] = x;
                normal[n * 3 + 1] = y;
                normal[n * 3 + 2] = z;
                set[n] |= 16;
            }
            return this;
        }
    }

    // Todas las capas creadas en este fotograma, para mandar su última cara al acabar
    private final java.util.List<Quads> made = new java.util.ArrayList<>();

    void finish() {
        flushPending();
        made.clear();
    }

    // Manda la última cara de cada buffer, pero sin olvidarlos: la armadura encantada pide DOS seguidos (el brillo y la tela) y escribe en los
    // dos a la vez. Si se olvidara el primero, al brillo le faltaría su última cara
    private void flushPending() {
        for (Quads q : made) {
            q.finish();
        }
    }
}
