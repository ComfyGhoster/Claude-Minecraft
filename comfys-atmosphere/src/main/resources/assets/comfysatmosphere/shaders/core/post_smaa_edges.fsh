#version 150

// Comfy's Atmosphere: SUAVIZADO DE BORDES, modo SMAA, pasada 1 de 3: los BORDES. Implementacion propia de la idea publica del
// "antialiasing morfologico" (MLAA de Reshetov, SMAA de Jimenez et al.). Cada pixel guarda si hay borde con su vecino de la IZQUIERDA (r)
// y con el de ARRIBA (g). Para valer, un borde tiene que cumplir tres cosas:
// 1) un salto de luz claro (THRESHOLD);
// 2) no quedar eclipsado por un salto mucho mayor justo al lado (si no, una linea muy marcada arrastraria a las flojas de alrededor);
// 3) ser un borde GEOMETRICO segun la profundidad (silueta o arista): el dibujo de las texturas no se marca, para no emborronar el pixel
//    art.
// Reglas: sin el operador ternario (Veil lo rompe) y sin samplers como parametros de funciones.

uniform sampler2D Sampler0; // la imagen del mundo
uniform sampler2D Sampler1; // su profundidad

// x: plano cercano, y: plano lejano
uniform vec4 AaParams;

#moj_import <comfysatmosphere:atmosphere_edges.glsl>

in vec2 texCoord;

out vec4 fragColor;

// El salto de luz minimo para que haya borde
const float THRESHOLD = 0.05;

ivec2 imageSize;

float lumaAt(ivec2 q) {
    return caLuma(texelFetch(Sampler0, clamp(q, ivec2(0), imageSize - 1), 0).rgb);
}

float depthAt(ivec2 q) {
    return caInverseDistance(texelFetch(Sampler1, clamp(q, ivec2(0), imageSize - 1), 0).r, AaParams.xy);
}

// El salto de luz entre los pixeles a y b
float jump(ivec2 a, ivec2 b) {
    return abs(lumaAt(a) - lumaAt(b));
}

// Si es geometrico el borde entre p y su vecino p - dir. "own": ese mismo borde. "near": uno de los dos bordes de al lado en la misma
// linea (a veces el salto de color y el de profundidad no caen en el mismo sitio: una silueta con un pixel claro de luz de borde)
vec2 geometry(ivec2 p, ivec2 dir) {
    float before3 = depthAt(p - dir * 3);
    float before2 = depthAt(p - dir * 2);
    float before1 = depthAt(p - dir);
    float here = depthAt(p);
    float after1 = depthAt(p + dir);
    float after2 = depthAt(p + dir * 2);
    float own = step(0.2, caGeometricEdge(before2, before1, here, after1));
    float near = step(0.2, max(caGeometricEdge(before3, before2, before1, here), caGeometricEdge(before1, here, after1, after2)));
    return vec2(own, near);
}

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    imageSize = textureSize(Sampler0, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    ivec2 toLeft = ivec2(-1, 0);
    ivec2 toTop = ivec2(0, 1);
    float jumpLeft = jump(p, p + toLeft);
    float jumpTop = jump(p, p + toTop);
    // 1) Ningun salto claro: ni borde a la izquierda ni arriba
    if (max(jumpLeft, jumpTop) < THRESHOLD) {
        fragColor = vec4(0.0, 0.0, 0.0, 1.0);
        return 0;
    }
    // 2) El mayor salto de la zona: los dos de este pixel, los otros dos de su cruz y los que siguen a la izquierda y arriba. Un borde
    //    sigue en pie si mide al menos la mitad de ese mayor salto
    float peak = max(max(jumpLeft, jumpTop), max(max(jump(p, p - toLeft), jump(p, p - toTop)),
            max(jump(p + toLeft, p + toLeft * 2), jump(p + toTop, p + toTop * 2))));
    float leftEdge = 0.0;
    float topEdge = 0.0;
    // 3) Y por la profundidad: el borde que ES geometrico vale siempre (aunque su salto sea flojo al lado de otro); el que esta JUNTO
    //    a uno geometrico, solo si ademas es de los fuertes
    if (jumpLeft >= THRESHOLD) {
        vec2 g = geometry(p, -toLeft);
        float strong = 0.0;
        if (2.0 * jumpLeft >= peak) {
            strong = 1.0;
        }
        leftEdge = max(g.x, g.y * strong);
    }
    if (jumpTop >= THRESHOLD) {
        vec2 g = geometry(p, -toTop);
        float strong = 0.0;
        if (2.0 * jumpTop >= peak) {
            strong = 1.0;
        }
        topEdge = max(g.x, g.y * strong);
    }
    fragColor = vec4(leftEdge, topEdge, 0.0, 1.0);
    return 0;
}

void main() {
    shadePixel();
}
