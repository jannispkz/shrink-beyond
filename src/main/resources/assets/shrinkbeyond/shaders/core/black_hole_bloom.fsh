#version 150

// Spreads bright light sideways or up and down, one direction at a time.

uniform sampler2D Sampler0;
uniform vec2 Step;
uniform float Threshold;
uniform float Strength;

in vec2 screen;

out vec4 fragColor;

vec3 take(vec2 uv) {
    vec3 colour = texture(Sampler0, uv).rgb;
    float brightest = max(colour.r, max(colour.g, colour.b));
    return colour * max(brightest - Threshold, 0.0) / max(brightest, 0.001);
}

void main() {
    vec2 uv = screen * 0.5 + 0.5;
    float weight[7] = float[](0.159, 0.147, 0.118, 0.081, 0.048, 0.024, 0.01);
    vec3 sum = take(uv) * weight[0];
    for (int i = 1; i < 7; i++) {
        sum += (take(uv + Step * float(i)) + take(uv - Step * float(i))) * weight[i];
    }
    fragColor = vec4(sum * Strength, 1.0);
}
