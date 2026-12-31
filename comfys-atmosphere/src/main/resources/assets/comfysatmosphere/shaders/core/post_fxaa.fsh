#version 150

// Comfy's Atmosphere: SUAVIZADO DE BORDES, modo FXAA (una sola pasada). Implementacion propia de la idea publica del "antialiasing
// rapido aproximado" (FXAA, de T. Lottes), escrita a nuestra manera: se trabaja pixel a pixel (sin muestras bilineales), cada lado del
// escalon se busca por separado y solo se suaviza donde la PROFUNDIDAD dice que hay un borde geometrico (silueta o arista).
// Pasos: 1) poco contraste o borde que no es geometrico (el dibujo de una textura): nada, solo el enfoque suave (AaParams.z);
// 2) se mira si el borde corre en horizontal o en vertical; 3) se camina a lo largo del borde hacia cada lado hasta donde acaba el
// escalon; 4) cuanto mas cerca del final del escalon esta el pixel, mas toma del vecino del otro lado del borde.
// Reglas: sin el operador ternario (Veil lo rompe) y sin samplers como parametros de funciones.

uniform sampler2D Sampler0; // la imagen del mundo
uniform sampler2D Sampler1; // su profundidad

// x: plano cercano, y: plano lejano, z: fuerza del enfoque (0-1), w: 1 = pintar en rojo donde se suaviza (pruebas)
uniform vec4 AaParams;

uniform vec4 FogRange;          // la niebla: x inicio, y fin, z y w: 1/P00 y 1/P11 (ver caFogClear)

#moj_import <comfysatmosphere:atmosphere_common.glsl>
#moj_import <comfysatmosphere:atmosphere_edges.glsl>

in vec2 texCoord;

out vec4 fragColor;

ivec2 imageSize;

vec3 colorAt(ivec2 q) {
    return texelFetch(Sampler0, clamp(q, ivec2(0), imageSize - 1), 0).rgb;
}

float lumaAt(ivec2 q) {
    return caLuma(colorAt(q));
}

float depthAt(ivec2 q) {
    return caInverseDistance(texelFetch(Sampler1, clamp(q, ivec2(0), imageSize - 1), 0).r, AaParams.xy);
}

// Lo geometrico que es el pixel q en la direccion dir: el mayor de sus dos bordes (con el vecino de antes y con el de despues)
float geometryAlong(ivec2 q, ivec2 dir) {
    float back2 = depthAt(q - dir * 2);
    float back1 = depthAt(q - dir);
    float here = depthAt(q);
    float next1 = depthAt(q + dir);
    float next2 = depthAt(q + dir * 2);
    return max(caGeometricEdge(back2, back1, here, next1), caGeometricEdge(back1, here, next1, next2));
}

// Cuanto se "dobla" la luz en tres pixeles seguidos (segunda diferencia): grande donde hay una raya o un escalon
float bend(float before, float middle, float after) {
    return abs(before - 2.0 * middle + after);
}

// El largo del paso numero i al caminar por el borde: los primeros de un pixel y luego cada vez mas largos (hasta ~40 pixeles en total)
int stride(int i) {
    int size = 1;
    if (i >= 5) {
        size = 2;
    }
    if (i >= 9) {
        size = 4;
    }
    if (i >= 11) {
        size = 8;
    }
    return size;
}

// Camina desde p por la direccion dir (a lo largo del borde) mirando la pareja de pixeles p + k*dir y su vecino del otro lado (side).
// Para cuando la luma media de la pareja se aleja de "level" mas que "tolerance". Devuelve la distancia recorrida (x) y cuanto se
// alejo al final (y, con signo)
vec2 walkEdge(ivec2 p, ivec2 dir, ivec2 side, float level, float tolerance) {
    int k = 0;
    float drift = 0.0;
    for (int i = 0; i < 12; i++) {
        k += stride(i);
        ivec2 q = p + dir * k;
        drift = 0.5 * (lumaAt(q) + lumaAt(q + side)) - level;
        if (abs(drift) >= tolerance) {
            break;
        }
    }
    return vec2(float(k), drift);
}

// El color final (en pruebas: la imagen oscurecida y en rojo lo que se suaviza)
vec4 finish(vec3 c, float red) {
    if (AaParams.w > 0.5) {
        return vec4(mix(c * 0.35, vec3(1.0, 0.0, 0.0), clamp(red, 0.0, 1.0)), 1.0);
    }
    return vec4(c, 1.0);
}

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    imageSize = textureSize(Sampler0, 0);
    ivec2 p = ivec2(gl_FragCoord.xy);
    vec3 center = colorAt(p);
    vec3 up = colorAt(p + ivec2(0, 1));
    vec3 down = colorAt(p + ivec2(0, -1));
    vec3 right = colorAt(p + ivec2(1, 0));
    vec3 left = colorAt(p + ivec2(-1, 0));
    vec3 base = center;
    if (AaParams.z > 0.001) {
    // El enfoque tampoco actua en la niebla: realza justo lo de poco contraste y volvia a sacar el grano del fondo (2026-12-29)
        float away = 1.0 / caInverseDistance(texelFetch(Sampler1, p, 0).r, AaParams.xy);
        base = caSharpen(center, up, down, right, left, AaParams.z * caFogClear(texCoord, away, FogRange));
    }

    // 1) Contraste de la cruz de alrededor: si es poco, no hay escalon que se note
    float yC = caLuma(center);
    float yU = caLuma(up);
    float yD = caLuma(down);
    float yR = caLuma(right);
    float yL = caLuma(left);
    float brightest = max(yC, max(max(yU, yD), max(yR, yL)));
    float darkest = min(yC, min(min(yU, yD), min(yR, yL)));
    float contrast = brightest - darkest;
    if (contrast < max(0.03, brightest * 0.1)) {
        fragColor = finish(base, 0.0);
        return 0;
    }
    // ...y tiene que ser un borde geometrico: si no, es el dibujo de una textura y no se toca
    float mask = smoothstep(0.12, 0.3, max(geometryAlong(p, ivec2(1, 0)), geometryAlong(p, ivec2(0, 1))));
    if (mask <= 0.0) {
        fragColor = finish(base, 0.0);
        return 0;
    }

    // Lineas finas (de un pixel): cuanto se aparta el pixel de la media ponderada de sus 8 vecinos (la cruz cuenta doble)
    float yUL = lumaAt(p + ivec2(-1, 1));
    float yUR = lumaAt(p + ivec2(1, 1));
    float yDL = lumaAt(p + ivec2(-1, -1));
    float yDR = lumaAt(p + ivec2(1, -1));
    float neighbourhood = (2.0 * (yU + yD + yR + yL) + yUL + yUR + yDL + yDR) / 12.0;
    float thin = smoothstep(0.0, 1.0, clamp(abs(neighbourhood - yC) / contrast, 0.0, 1.0));
    thin = thin * thin * 0.6;

    // 2) Hacia donde corre el borde: si la luz se dobla mas de arriba a abajo, el borde va de izquierda a derecha
    float acrossRows = bend(yUL, yL, yDL) + 2.0 * bend(yU, yC, yD) + bend(yUR, yR, yDR);
    float acrossColumns = bend(yUL, yU, yUR) + 2.0 * bend(yL, yC, yR) + bend(yDL, yD, yDR);
    ivec2 along = ivec2(1, 0);
    ivec2 normal = ivec2(0, 1);
    float yBefore = yD;
    float yAfter = yU;
    vec3 cBefore = down;
    vec3 cAfter = up;
    if (acrossColumns > acrossRows) {
        along = ivec2(0, 1);
        normal = ivec2(1, 0);
        yBefore = yL;
        yAfter = yR;
        cBefore = left;
        cAfter = right;
    }
    // El otro lado del borde: el vecino (de los dos de la normal) con el que mas cambia la luz
    ivec2 side = normal;
    float yOther = yAfter;
    vec3 cOther = cAfter;
    if (abs(yBefore - yC) >= abs(yAfter - yC)) {
        side = -normal;
        yOther = yBefore;
        cOther = cBefore;
    }
    float level = 0.5 * (yOther + yC);
    float tolerance = 0.25 * max(abs(yBefore - yC), abs(yAfter - yC));

    // 3) Hasta donde llega el escalon hacia cada lado (el final queda entre el ultimo paso y el anterior: medio paso menos)
    vec2 back = walkEdge(p, -along, side, level, tolerance);
    vec2 ahead = walkEdge(p, along, side, level, tolerance);
    float toBack = max(back.x - 0.5, 0.5);
    float toAhead = max(ahead.x - 0.5, 0.5);

    // 4) Solo se mezcla si el final mas cercano "gira" hacia el lado contrario al del pixel (si no, el pixel ya esta en su sitio)
    bool centerDarker = (yC - level) < 0.0;
    float nearestDrift = ahead.y;
    if (toBack < toAhead) {
        nearestDrift = back.y;
    }
    float amount = 0.0;
    if ((nearestDrift < 0.0) != centerDarker) {
        amount = 0.5 - min(toBack, toAhead) / (toBack + toAhead);
    }
    amount = max(amount, thin);
    vec3 result = mix(base, mix(center, cOther, amount), mask);
    fragColor = finish(result, mask * amount * 2.0);
    return 0;
}

void main() {
    shadePixel();
}
