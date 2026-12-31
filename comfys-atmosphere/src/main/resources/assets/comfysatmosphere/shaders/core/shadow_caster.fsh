#version 150

// Los huecos de las texturas (hojas, flores, rejas) dejan pasar la luz: ahi no se guarda nada
uniform sampler2D Sampler0;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    if (textureLod(Sampler0, texCoord0, 0.0).a < 0.5) {
        discard;
    }
    fragColor = vec4(1.0);
}
