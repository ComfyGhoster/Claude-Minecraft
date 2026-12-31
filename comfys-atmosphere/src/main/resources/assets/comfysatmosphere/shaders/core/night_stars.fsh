#version 150

// Comfy's Atmosphere: cada estrella es un PUNTO NITIDO de tamano fijo en pixeles (desde 2026-12-12; idea tomada del aspecto de Trace,
// escrito desde cero): tres niveles de brillo, dos colores (blanco frio y blanco calido) y un parpadeo tranquilo y discreto: solo 4 de
// cada 10 estrellas, que bajan a la mitad un momento de vez en cuando. Las galaxias lejanas siguen siendo manchitas pixeladas con brazos.
// Sin operadores ternarios (Veil los rompe)
uniform vec4 Sky;       // x: cuanto se ve, y: brillo (opciones), z: luna, w: tiempo en segundos
uniform vec3 StarTint;  // tinte de las estrellas (rojizo en luna de sangre; blanco normalmente)

in vec2 corner;
in vec4 tint;
in float height;
in float radiusPx;
in float halfPx;
flat in float kind;

out vec4 fragColor;

void main() {
    float phase = tint.a;
    float t = Sky.w;
    // El brillo por tamano: diminutas 0,45, medianas 0,75, grandes 1
    float level = 0.45 + 0.3 * step(1.0, radiusPx) + 0.25 * step(1.6, radiusPx);
    vec3 cold = vec3(0.85, 0.90, 1.0);
    vec3 warm = vec3(1.0, 0.94, 0.84);
    vec3 col = mix(cold, warm, step(0.6, fract(phase * 37.3)));
    // Un disco con el borde suavizado medio pixel (asi una estrella de 0,75 px se ve como un punto tenue, no desaparece)
    float d = length(corner) * halfPx;
    float cover = clamp(radiusPx + 0.5 - d, 0.0, 1.0);
    // Parpadeo: 4 de cada 10 estrellas, a ratos (un cuarto del tiempo) a la mitad
    float blink = step(fract(phase * 53.1), 0.4) * step(0.75, fract(t * 0.25 + phase * 17.0));
    vec3 c = col * level * cover * (1.0 - 0.5 * blink);
    if (kind > 1.5) {
        vec2 a = abs(corner);
        float box = max(a.x, a.y);
        vec2 q = floor(corner * 7.0 + 0.5) / 7.0;
        float r2 = dot(q, q);
        float r = sqrt(r2);
        float arms = 0.55 + 0.45 * sin(2.0 * atan(q.y, q.x) + r * 9.0);
        c = tint.rgb * (exp(-r2 * 40.0) * vec3(1.0, 0.86, 0.62) * 0.9 + exp(-r2 * 5.0) * arms * vec3(0.7, 0.8, 1.0) * 0.35);
        c *= step(box, 0.95);
    }
    float horizon = smoothstep(-0.04, 0.16, height);
    c *= StarTint * horizon * Sky.x * Sky.y * mix(1.0, Sky.z, 0.5);
    fragColor = vec4(c, 1.0);
}
