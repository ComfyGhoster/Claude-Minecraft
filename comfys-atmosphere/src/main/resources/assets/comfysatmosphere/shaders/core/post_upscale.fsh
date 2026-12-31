#version 150

// Comfy's Atmosphere: LA RESOLUCION 3D. Pasa la imagen del mundo (dibujada mas pequena o mas grande) al tamano de la pantalla.
// - Mas pequena: filtro bicubico (Catmull-Rom), bastante mas nitido que el normal ("bilineal"), con tope para que no salgan halos.
// - Mas grande: la media de 4 puntos (bordes mas limpios).
// Sin ternarios ni texturas como parametro (algunos mods reescriben los shaders y lo rompen)
uniform sampler2D Sampler0;   // la imagen, leida suavizada
uniform vec4 Scale;           // xy: tamano de la imagen, zw: tamano de la pantalla

in vec2 texCoord;

out vec4 fragColor;

void main() {
    if (Scale.x > Scale.z) {
        vec2 o = 0.25 / Scale.zw;
        vec3 m = texture(Sampler0, texCoord + o).rgb + texture(Sampler0, texCoord - o).rgb
                + texture(Sampler0, texCoord + vec2(o.x, -o.y)).rgb + texture(Sampler0, texCoord + vec2(-o.x, o.y)).rgb;
        fragColor = vec4(m * 0.25, 1.0);
    } else {
        vec2 at = texCoord * Scale.xy;
        vec2 center = floor(at - 0.5) + 0.5;
        vec2 f = at - center;
        vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
        vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
        vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
        vec2 w3 = f * f * (-0.5 + 0.5 * f);
        vec2 w12 = w1 + w2;
        vec2 t0 = (center - 1.0) / Scale.xy;
        vec2 t3 = (center + 2.0) / Scale.xy;
        vec2 t12 = (center + w2 / w12) / Scale.xy;
        // (las cuatro esquinas pesan casi nada: se dejan fuera)
        float a = w12.x * w0.y;
        float b = w0.x * w12.y;
        float c = w12.x * w12.y;
        float d = w3.x * w12.y;
        float e = w12.x * w3.y;
        vec3 sum = texture(Sampler0, vec2(t12.x, t0.y)).rgb * a + texture(Sampler0, vec2(t0.x, t12.y)).rgb * b
                + texture(Sampler0, t12).rgb * c + texture(Sampler0, vec2(t3.x, t12.y)).rgb * d
                + texture(Sampler0, vec2(t12.x, t3.y)).rgb * e;
        sum /= a + b + c + d + e;
        // El tope: nunca mas claro ni mas oscuro que los 4 puntos de alrededor
        ivec2 i = ivec2(center);
        ivec2 last = ivec2(Scale.xy) - 1;
        vec3 q0 = texelFetch(Sampler0, clamp(i, ivec2(0), last), 0).rgb;
        vec3 q1 = texelFetch(Sampler0, clamp(i + ivec2(1, 0), ivec2(0), last), 0).rgb;
        vec3 q2 = texelFetch(Sampler0, clamp(i + ivec2(0, 1), ivec2(0), last), 0).rgb;
        vec3 q3 = texelFetch(Sampler0, clamp(i + ivec2(1, 1), ivec2(0), last), 0).rgb;
        fragColor = vec4(clamp(sum, min(min(q0, q1), min(q2, q3)), max(max(q0, q1), max(q2, q3))), 1.0);
    }
}
