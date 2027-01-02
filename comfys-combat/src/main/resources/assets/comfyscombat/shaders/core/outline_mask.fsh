#version 150

// Borra el contorno donde hay algo mas cerca que Limit (ver OutlineOcclusion)
uniform sampler2D DepthSampler;
uniform float Limit;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    if (texture(DepthSampler, texCoord).r >= Limit) {
        discard;
    }
    fragColor = vec4(0.0);
}
