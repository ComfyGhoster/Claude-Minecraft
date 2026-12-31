#version 150

// LA MASCARA DE ENTIDADES (a media resolucion): donde la profundidad con entidades esta claramente mas cerca que la del terreno solo,
// hay una entidad. Cada pixel de esta imagen mira 4 pixeles de la pantalla (2x2): asi el borde sale suavizado (0, 0.25, 0.5...).
// r: cuanto es entidad, g: la distancia de la entidad / 64. (Sin el operador ternario: Veil lo rompe)
uniform sampler2D Sampler0;   // profundidad del terreno (antes de las entidades)
uniform sampler2D Sampler1;   // profundidad con las entidades (antes del agua)
uniform sampler2D Sampler2;   // profundidad final (con el agua y lo transparente)
uniform vec2 TexelSize;       // un pixel de la pantalla completa
uniform vec4 Proj;            // x: 1/P00, y: 1/P11, z: P22, w: P32

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

void main() {
    float cover = 0.0;
    float dist = 0.0;
    float dbgT = 0.0;
    float dbgE = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 o = vec2(mod(float(i), 2.0) - 0.5, floor(float(i) * 0.5) - 0.5) * TexelSize;
        vec2 uv = texCoord + o;
        float t = caLinearDepth(min(texture(Sampler0, uv).r, 0.99999), Proj);
        float e = caLinearDepth(min(texture(Sampler1, uv).r, 0.99999), Proj);
        float f = caLinearDepth(min(texture(Sampler2, uv).r, 0.99999), Proj);
        // Entidad: delante del terreno (un poco de margen, que crece con la distancia)
        float ent = step(0.04 + e * 0.004, t - e);
        // ...y sin nada transparente (agua, cristal) bastante mas cerca tapandola
        ent *= step(e - 0.4 - e * 0.02, f);
        cover += ent * 0.25;
        // (pruebas: b = terreno detras de lo final, a = entidades detras de lo final)
        dbgT += clamp((t - f) * 0.5, 0.0, 1.0) * 0.25;
        dbgE += clamp((e - f) * 0.5, 0.0, 1.0) * 0.25;
        dist = max(dist, ent * e);
    }
    fragColor = vec4(cover, min(dist / 64.0, 1.0), dbgT, dbgE);
}
