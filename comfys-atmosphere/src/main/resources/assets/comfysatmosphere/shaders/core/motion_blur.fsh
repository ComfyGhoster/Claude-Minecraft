#version 150

// Cada pixel se emborrona a lo largo del camino que ha hecho en la pantalla desde el fotograma anterior (por moverse o girar la camara)
uniform sampler2D Sampler0;   // la imagen del mundo
uniform sampler2D Sampler1;   // la profundidad de cada pixel
uniform mat4 Reproject;       // de la pantalla de ahora a la del fotograma anterior
uniform vec4 Blur;            // x: cuanto se alarga el camino, y: lo mas largo que puede ser, z: el maximo de muestras (se usan segun lo largo del camino), w: patada en primera persona (0 a 1)

in vec2 texCoord;

out vec4 fragColor;

// Un numero "al azar" entre 0 y 1 para cada pixel, sin dibujo visible (hash sin senos, estable en cualquier grafica)
float pixelHash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

void main() {
    // Donde estaba este punto del mundo en el fotograma anterior
    float depth = texture(Sampler1, texCoord).r;
    vec4 before = Reproject * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
    vec2 path = (texCoord - (before.xy / before.w * 0.5 + 0.5)) * Blur.x;
    // Durante una PATADA en primera persona, lo muy cercano (la pierna, a menos de ~1,5 bloques: profundidad > ~0,965 con el plano
    // cercano de Minecraft) casi no se emborrona
    path *= 1.0 - Blur.w * 0.85 * smoothstep(0.955, 0.97, depth);
    float length2 = dot(path, path);
    if (length2 > Blur.y * Blur.y) {
        path *= Blur.y / sqrt(length2);
    }
    // Varias muestras a lo largo del camino, con un pequeno desplazamiento distinto en cada pixel para que no se vean escalones.
    // ARREGLO DE LAS FRANJAS (2026-12-21): antes eran siempre 8 muestras y el desplazamiento salia de un ruido "interleaved gradient"
    // (el de Jimenez). Ese ruido tiene un dibujo MUY ordenado (cambia casi igual en cada fila y columna) y sin TAA que lo promedie se veia
    // tal cual: con un camino de ~40 px las muestras quedaban a 5 px unas de otras y cada pixel las corria entre 0 y 5 px siguiendo ese
    // dibujo -> rayas finas fijas en la pantalla ("de televisor viejo") al mover la camara. Ahora:
    //  1) el numero de muestras depende de lo largo que es el camino EN PIXELES (una cada ~2,5 px, entre 4 y Blur.z), asi el
    //     desplazamiento nunca pasa de un par de pixeles
    //  2) el desplazamiento sale de un ruido sin dibujo (hash), que como mucho deja un grano finisimo, no lineas
    vec2 pathPx = path * vec2(textureSize(Sampler0, 0));
    float wanted = ceil(length(pathPx) / 2.5);
    int samples = int(clamp(wanted, 4.0, max(Blur.z, 4.0)));
    float jitter = pixelHash(gl_FragCoord.xy);
    // (solo para las pruebas de DevTests: Blur.z negativo = como antes, 8 muestras fijas y el ruido ordenado, para comparar)
    if (Blur.z < 0.0) {
        samples = int(-Blur.z);
        jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    }
    vec3 sum = vec3(0.0);
    for (int i = 0; i < samples; i++) {
        float t = (float(i) + jitter) / float(samples) - 0.5;
        sum += texture(Sampler0, clamp(texCoord + path * t, vec2(0.0), vec2(1.0))).rgb;
    }
    fragColor = vec4(sum / float(samples), 1.0);
}
