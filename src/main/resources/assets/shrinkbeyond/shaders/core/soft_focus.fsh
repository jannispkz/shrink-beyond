#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;

// All of these in texture positions
layout(std140) uniform Focus {
    // Where the picture this belongs to is among the others
    vec2 Corner;
    vec2 Size;
    // How far to look around
    vec2 Blur;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const int TAPS = 24;

void main() {
    // Stays inside the picture this belongs to, because the one next to it looks in another direction.
    vec2 edge = 0.5 / vec2(textureSize(Sampler0, 0));
    vec2 low = Corner + edge;
    vec2 high = Corner + Size - edge;
    vec2 middle = Corner + texCoord * Size;

    vec3 sum = vec3(0.0);
    for (int i = 0; i < TAPS; i++) {
        // Spread evenly over a circle.
        float angle = float(i) * 2.399963;
        float away = sqrt((float(i) + 0.5) / float(TAPS));
        sum += texture(Sampler0, clamp(middle + vec2(cos(angle), sin(angle)) * away * Blur, low, high)).rgb;
    }
    fragColor = vec4(sum / float(TAPS), 1.0);
}
