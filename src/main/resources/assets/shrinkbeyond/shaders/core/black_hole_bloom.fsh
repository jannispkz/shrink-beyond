#version 330
#extension GL_ARB_separate_shader_objects : require

// Spreads bright light sideways or up and down, one direction at a time.

uniform sampler2D Sampler0;

layout(std140) uniform Spread {
    vec2 Step;
    float Threshold;
    float Strength;
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

vec3 take(vec2 uv) {
    vec3 colour = texture(Sampler0, uv).rgb;
    float brightest = max(colour.r, max(colour.g, colour.b));
    return colour * max(brightest - Threshold, 0.0) / max(brightest, 0.001);
}

void main() {
    float weight[7] = float[](0.159, 0.147, 0.118, 0.081, 0.048, 0.024, 0.01);
    vec3 sum = take(texCoord) * weight[0];
    for (int i = 1; i < 7; i++) {
        sum += (take(texCoord + Step * float(i)) + take(texCoord - Step * float(i))) * weight[i];
    }
    fragColor = vec4(sum * Strength, 1.0);
}
