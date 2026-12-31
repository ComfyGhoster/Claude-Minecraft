// Comfy's Atmosphere: funciones comunes de los shaders de pantalla (se meten con #moj_import <comfysatmosphere:atmosphere_common.glsl>).
// Reglas: ASCII puro, sin el operador ternario (Veil lo rompe), sin samplers como parametros y sin llamar "noise2" a nada.
// Todas empiezan por "ca" para no chocar con los nombres de cada shader.

// La distancia de verdad (bloques, a lo largo de la vista) de un valor del bufer de profundidad (0 a 1). proj = (1/P00, 1/P11, P22, P32)
// de la matriz de proyeccion: solo se usan z y w
float caLinearDepth(float d, vec4 proj) {
    return proj.w / (d * 2.0 - 1.0 + proj.z);
}

// Un numero de 0 a 1 distinto en cada pixel, repartido sin grumos: para desplazar un poco cada rayo y que no se vean escalones
float caDither(vec2 pixel) {
    return fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
}

// Cuanto se ve algo A TRAVES DE LA NIEBLA: 1 = sin niebla, 0 = tapado del todo. dist = distancia a lo largo de la vista (caLinearDepth);
// fog = (inicio, fin, 1/P00, 1/P11). La niebla es una ESFERA alrededor de la camara: en las esquinas de la pantalla la distancia real es
// mayor que la de la vista, por eso se corrige con la direccion del pixel
float caFogClear(vec2 uv, float dist, vec4 fog) {
    float real = dist * length(vec3((uv * 2.0 - 1.0) * fog.zw, 1.0));
    return 1.0 - smoothstep(fog.x, fog.y, real);
}
