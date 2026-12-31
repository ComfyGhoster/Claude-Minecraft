#version 150

// Comfy's Atmosphere: la PRIMERA pasada de las nubes (solo profundidad, sin color). Antes se usaba aqui el mismo programa que la
// segunda pasada, con toda la luz (sol, dispersion, contraluz, neblina...), y la grafica lo calculaba para nada: en esta pasada no se
// pinta. Ahora solo se hace lo unico que cambia el resultado: quitar los puntos que en la segunda pasada saldrian invisibles (el borde
// lejano que se desvanece y el interior cuando la camara esta dentro de una nube), para que no tapen lo que hay detras.
// 0.42 = la opacidad mas baja que puede tener una cara en la segunda pasada (mismo umbral que alli). Sin operadores ternarios (Veil)
uniform vec4 Fade;

in vec3 relPos;

out vec4 fragColor;

void main() {
    float dist = length(relPos.xz);
    float alpha = (1.0 - smoothstep(mix(Fade.x, Fade.y, 0.7), Fade.y, dist)) * 0.42 * (1.0 - Fade.w);
    if (alpha <= 0.003) {
        discard;
    }
    fragColor = vec4(1.0);
}
