#version 150

// Comfy's Atmosphere: la parte CARA de los efectos de profundidad, a MEDIA RESOLUCION (la cuarta parte de los pixeles):
//  - Oclusion ambiental (12 muestras) y rebote de color
//  - Sombras de contacto (un rayo de hasta 14 pasos hacia el sol)
// Antes iba a resolucion completa junto con los contornos y costaba 11-16 ms en una grafica integrada (AMD 780M). Son efectos suaves
// (oscurecen rincones, no dibujan lineas finas): a media resolucion no se nota y cuestan la cuarta parte. Luego post_depth los amplia
// respetando los bordes de los objetos y dibuja los contornos, que si necesitan la resolucion completa.
// El resultado no es un color, sino CUANTO MULTIPLICAR el color de cada punto (rgb, guardado a la mitad: 0.5 = no cambia nada; asi caben
// tambien los rebotes que aclaran). Sin operadores ternarios (Veil los rompe)
uniform sampler2D Sampler0;     // la imagen del mundo (resolucion completa)
uniform sampler2D Sampler1;     // la profundidad (resolucion completa)
uniform vec2 TexelSize;         // el tamano de un pixel de la imagen COMPLETA
uniform vec4 Proj;              // x: 1/P00, y: 1/P11, z: P22, w: P32 (de la matriz de proyeccion)
uniform vec4 Fx;                // x: oclusion (fuerza), y: sombras de contacto (fuerza), z: rebote de color (fuerza)
uniform vec4 SunView;           // xyz: hacia el sol en la camara; w: cuanta luz de sol hay (0 de noche o con lluvia)

uniform vec4 FogRange;          // la niebla: x inicio, y fin, z y w: 1/P00 y 1/P11 (ver caFogClear)

#moj_import <comfysatmosphere:atmosphere_common.glsl>

in vec2 texCoord;

out vec4 fragColor;

float depthAt(vec2 uv) {
    return caLinearDepth(texture(Sampler1, uv).r, Proj);
}

vec3 viewPos(vec2 uv, float dist) {
    return vec3((uv * 2.0 - 1.0) * Proj.xy * dist, -dist);
}

// (todo el pixel va en una funcion que devuelve un numero, sin "return;" vacios: el procesador de GLSL de Veil (Sable) falla
// con un "return;" vacio en los shaders que usan #moj_import, y se los salta con un error en el registro)
int shadePixel() {
    // LAS RAYAS DE TELEVISOR (2026-12-30): el centro de un pixel de media resolucion cae JUSTO en la esquina de 4 pixeles de la pantalla, y
    // el redondeo elegia uno u otro segun la fila y la columna: filas enteras salian mas claras o mas oscuras (en Medio, Alto y Maximo).
    // Ahora cada pixel de aqui corresponde siempre al mismo de los cuatro, leido en su centro exacto
    vec2 at = (vec2(ivec2(gl_FragCoord.xy) * 2) + 0.5) * TexelSize;
    float raw = texture(Sampler1, at).r;
    if (raw >= 0.99999) {
        fragColor = vec4(0.5, 0.5, 0.5, 1.0);
        return 0;
    }
    float d0 = caLinearDepth(raw, Proj);
    // Lo que tapa la niebla no lleva sombras: el mundo ya la tiene puesta y se pintarian ENCIMA (motas oscuras en los arboles del fondo,
    // 2026-12-29). Al cuadrado, para que se apaguen antes que lo que se ve. Y se acaban a 72 bloques (antes 100): mas lejos, los huecos
    // entre las hojas miden un pixel y la oclusion solo era ruido
    float clear = caFogClear(at, d0, FogRange);
    float near = (1.0 - smoothstep(28.0, 72.0, d0)) * clear * clear;
    if (near <= 0.0) {
        fragColor = vec4(0.5, 0.5, 0.5, 1.0);
        return 0;
    }
    vec3 p0 = viewPos(at, d0);

    // La orientacion de la superficie, con los vecinos de la imagen completa (el lado mas parecido, para no equivocarse en los bordes)
    float dx1 = depthAt(at + vec2(TexelSize.x, 0.0));
    float dx2 = depthAt(at - vec2(TexelSize.x, 0.0));
    float dy1 = depthAt(at + vec2(0.0, TexelSize.y));
    float dy2 = depthAt(at - vec2(0.0, TexelSize.y));
    vec3 px = viewPos(at + vec2(TexelSize.x, 0.0), dx1) - p0;
    vec3 nx = p0 - viewPos(at - vec2(TexelSize.x, 0.0), dx2);
    vec3 py = viewPos(at + vec2(0.0, TexelSize.y), dy1) - p0;
    vec3 ny = p0 - viewPos(at - vec2(0.0, TexelSize.y), dy2);
    vec3 ex = mix(nx, px, step(abs(dx1 - d0), abs(dx2 - d0)));
    vec3 ey = mix(ny, py, step(abs(dy1 - d0), abs(dy2 - d0)));
    vec3 n = cross(ex, ey);
    n /= max(length(n), 1.0e-12);
    n = n * sign(dot(n, -p0));

    float rot = caOrder4(ivec2(gl_FragCoord.xy)) * 6.2832;
    vec3 mult = vec3(1.0);

    // ---- Oclusion ambiental y rebote de color (los mismos calculos que antes iban en post_depth)
    if (Fx.x > 0.0 || Fx.z > 0.0) {
        float radius = 0.7;
        float bias = 0.03 + d0 * 0.004;
        float occlusion = 0.0;
        vec3 bounce = vec3(0.0);
        float taken = 0.0;
        vec3 helper = mix(vec3(0.0, 1.0, 0.0), vec3(1.0, 0.0, 0.0), step(0.9, abs(n.y)));
        vec3 tangent = cross(n, helper);
        tangent /= max(length(tangent), 1.0e-6);
        vec3 bitangent = cross(n, tangent);
        // (Fx.w = 1: recorte. De lejos, donde la oclusion ya casi no se nota, con la mitad de muestras)
        int samples = 12;
        if (Fx.w > 0.5 && near < 0.45) {
            samples = 6;
        }
        float total = float(samples);
        for (int i = 0; i < 12; i++) {
            if (i >= samples) {
                break;
            }
            float fi = float(i) + 0.5;
            float a = rot + fi * 2.39996;
            float r = sqrt(fi / total);
            vec3 dir = tangent * cos(a) * r + bitangent * sin(a) * r + n * sqrt(max(0.0, 1.0 - r * r)) * 0.9;
            vec3 sp = p0 + dir * radius * (0.3 + 0.7 * fi / total);
            vec2 suv = (sp.xy / (-sp.z * Proj.xy)) * 0.5 + 0.5;
            float sd = depthAt(suv);
            float diff = -sp.z - sd;
            float range = smoothstep(0.0, 1.0, radius / max(abs(d0 - sd), 0.001));
            float hitAo = step(bias, diff) * range;
            occlusion += hitAo;
            // (el color de lo de alrededor solo hace falta si hay rebote y algo que rebote)
            if (Fx.z > 0.0 && hitAo > 0.0) {
                bounce += texture(Sampler0, suv).rgb * hitAo;
            }
            taken += hitAo;
        }
        occlusion = occlusion / total;
        mult *= 1.0 - clamp(occlusion * Fx.x * 1.15, 0.0, 0.85) * near;
        if (taken > 0.5) {
            vec3 avg = bounce / taken;
            mult *= 1.0 + avg * occlusion * Fx.z * 1.5 * near;
        }
    }

    // ---- Sombras de contacto: un rayo hacia el sol (solo con sol)
    // (una cara de espaldas al sol no recibe su luz: seguir el rayo no cambiaria nada)
    float lit = max(dot(n, SunView.xyz), 0.0);
    if (Fx.y > 0.0 && SunView.w > 0.01 && (lit > 0.004 || Fx.w < 0.5)) {
        float hit = 0.0;
        float step0 = 0.09 + 0.012 * d0;
        for (int i = 1; i <= 14; i++) {
            float t = (float(i) + caOrder4(ivec2(gl_FragCoord.xy) + ivec2(1, 2))) * step0;
            vec3 sp = p0 + SunView.xyz * t;
            if (sp.z > -0.05) {
                break;
            }
            vec2 suv = (sp.xy / (-sp.z * Proj.xy)) * 0.5 + 0.5;
            if (suv.x < 0.0 || suv.x > 1.0 || suv.y < 0.0 || suv.y > 1.0) {
                break;
            }
            float diff = -sp.z - depthAt(suv);
            hit = max(hit, step(0.03, diff) * (1.0 - smoothstep(0.1, 0.55, diff)));
            // (ya esta tapado del todo: no puede estarlo mas)
            if (hit > 0.999) {
                break;
            }
        }
        mult *= 1.0 - hit * lit * SunView.w * Fx.y * 0.55 * near;
    }

    fragColor = vec4(clamp(mult * 0.5, 0.0, 1.0), 1.0);
    return 0;
}

void main() {
    shadePixel();
}
