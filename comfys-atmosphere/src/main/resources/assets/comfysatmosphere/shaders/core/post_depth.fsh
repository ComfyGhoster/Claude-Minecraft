#version 150

// Comfy's Atmosphere: efectos con la PROFUNDIDAD de la escena (sin ternarios: Veil los rompe). Desde 2026-12-12 en DOS pasadas: la
// oclusion, el rebote y las sombras de contacto se calculan a media resolucion en post_depth_ao (eran 11-16 ms de grafica en la 780M) y
// aqui solo se amplian a resolucion completa:
//  - Oclusion ambiental: los rincones, las junturas y los pies de los objetos se oscurecen (la luz ambiente no llega bien).
//  - Rebote de color: lo que se oscurece en un rincon toma algo del color de lo que tiene alrededor (como la luz que rebota).
//  - Sombras de contacto: se sigue un rayo desde cada punto hacia el sol; si algo lo tapa muy cerca, ahi hay sombra fina (lo que el
//    mapa de sombras no alcanza: hierba, bordes, cosas pequenas).
uniform sampler2D Sampler0;     // la imagen del mundo
uniform sampler2D Sampler1;     // la profundidad
uniform sampler2D Sampler2;     // oclusion + rebote + sombras de contacto, a media resolucion (post_depth_ao): cuanto multiplicar el color
uniform vec2 TexelSize;
uniform vec4 Proj;              // x: 1/P00, y: 1/P11, z: P22, w: P32 (de la matriz de proyeccion)
uniform vec4 Fx;                // x: oclusion (fuerza), y: sombras de contacto (fuerza), z: rebote de color (fuerza), w: 1 = hay Sampler2 que aplicar
#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    vec3 color = texture(Sampler0, texCoord).rgb;
    float raw = texture(Sampler1, texCoord).r;
    if (raw >= 0.99999) {
        fragColor = vec4(color, 1.0);
        return 0;
    }
    float d0 = caLinearDepth(raw, Proj);
    vec3 result = color;

    // ---- Oclusion, rebote de color y sombras de contacto: vienen YA CALCULADAS a media resolucion (post_depth_ao, Sampler2) y aqui se
    // amplian. Se mezclan los 4 puntos de media resolucion de alrededor (como un filtro lineal), pero cada uno cuenta menos cuanto mas
    // distinta es su distancia de la de este punto: asi la sombra de una hoja no se "mancha" sobre el cielo o el fondo de detras
    if (Fx.w > 0.5) {
        // (cada punto de media resolucion, ya alisado, es la media de los pixeles de alrededor del 2i + 1. Todo en pixeles enteros: ver
        // las rayas de televisor en post_depth_ao)
        vec2 f = (floor(gl_FragCoord.xy) - 1.0) * 0.5;
        vec2 base = floor(f);
        vec2 fr = f - base;
        vec3 sum = vec3(0.0);
        float weights = 0.0;
        for (int i = 0; i < 4; i++) {
            vec2 o = vec2(mod(float(i), 2.0), floor(float(i) * 0.5));
            ivec2 q = clamp(ivec2(base + o), ivec2(0), textureSize(Sampler2, 0) - 1);
            float bil = mix(1.0 - fr.x, fr.x, o.x) * mix(1.0 - fr.y, fr.y, o.y);
            float di = caLinearDepth(texelFetch(Sampler1, q * 2, 0).r, Proj);
            float w = bil / (abs(di - d0) + 0.02 + d0 * 0.01) + 0.0001;
            sum += texelFetch(Sampler2, q, 0).rgb * w;
            weights += w;
        }
        result *= (sum / weights) * 2.0;
    }

    fragColor = vec4(result, 1.0);
    return 0;
}

void main() {
    shadePixel();
}
