#version 150

// Comfy's Atmosphere: las estrellas del cielo nocturno. Desde 2026-12-12 (idea tomada del aspecto de Trace, escrito desde cero) cada
// estrella tiene un TAMANO FIJO EN PIXELES de pantalla, sea cual sea el campo de vision o la resolucion: nitidas y pequenas. Las 4 esquinas
// llegan en el centro de la estrella y aqui se abren en la pantalla. En la textura: la esquina (-1 a 1) y el tipo (sumado a la u de 4 en
// 4: 0 estrella, 1 estrella brillante, 2 galaxia lejana, que conserva su tamano en el cielo). En el color: su color y, en el alfa, la fase
in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Up;
uniform vec4 Sky;       // w: tiempo en segundos
uniform vec2 ScreenSize;

out vec2 corner;
out vec4 tint;
out float height;
out float radiusPx;
out float halfPx;
flat out float kind;

void main() {
    float k = floor((UV0.x + 1.0) * 0.25 + 0.001);
    kind = k;
    corner = vec2(UV0.x - 4.0 * k, UV0.y);
    tint = Color;
    height = dot(normalize(Position), Up);
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // Tres tamanos: la mayoria diminutas (0,75 px de radio), algunas medianas (1,25) y pocas grandes (1,9); las brillantes, grandes
    float pick = fract(Color.a * 91.7);
    float r = 0.75 + 0.5 * step(0.7, pick) + 0.65 * step(0.92, pick);
    r = mix(r, 1.9, step(0.5, k) * (1.0 - step(1.5, k)));
    // (escala con la resolucion: a 1080p, tal cual)
    r *= max(1.0, ScreenSize.y / 1080.0);
    radiusPx = r;
    // El cuadradito se abre un poco mas que la estrella (minimo 1,5 px) para que nunca se quede sin pixeles que pintar
    float h = max(r + 0.75, 1.5);
    halfPx = h;
    vec2 open = corner * h * 2.0 / max(ScreenSize, vec2(1.0)) * gl_Position.w;
    gl_Position.xy += open * (1.0 - step(1.5, k));
}
