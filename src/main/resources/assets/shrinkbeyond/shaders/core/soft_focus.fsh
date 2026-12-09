#version 150

uniform sampler2D Sampler0;
// How far to look around, in texture positions
uniform vec2 Blur;

in vec2 texCoord0;

out vec4 fragColor;

const vec2 PICTURES = vec2(3.0, 2.0);
const int TAPS = 24;

void main() {
    // Stays inside the picture this belongs to, because the one next to it looks in another direction.
    vec2 picture = floor(texCoord0 * PICTURES);
    vec2 edge = 0.5 / vec2(textureSize(Sampler0, 0));
    vec2 low = picture / PICTURES + edge;
    vec2 high = (picture + 1.0) / PICTURES - edge;

    vec3 sum = vec3(0.0);
    for (int i = 0; i < TAPS; i++) {
        // Spread evenly over a circle.
        float angle = float(i) * 2.399963;
        float away = sqrt((float(i) + 0.5) / float(TAPS));
        sum += texture(Sampler0, clamp(texCoord0 + vec2(cos(angle), sin(angle)) * away * Blur, low, high)).rgb;
    }
    fragColor = vec4(sum / float(TAPS), 1.0);
}
