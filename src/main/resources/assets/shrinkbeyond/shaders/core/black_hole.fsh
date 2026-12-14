#version 330
#extension GL_ARB_separate_shader_objects : require

// A black hole, drawn the way it would really look: the light of every spot of the screen is followed backwards past it,
// and bent the way gravity bends it. Distances are counted in radii of the event horizon.

uniform sampler2D Sampler0;   // what is behind the hole, which is the stars

layout(std140) uniform Lens {
    mat4 ToWorld;             // from a spot of the screen to a direction from the camera
    mat4 ToScreen;            // and back
    vec3 Eye;                 // where the camera is, seen from the middle of the hole
    float Age;                // seconds since it showed up
    vec3 DiskUp;              // the way the disk of matter around it faces
    float Shine;              // 0 to 1 while it appears
    vec3 DiskSide;            // and a direction within that disk
    float Pull;               // 0 to 1 while it pulls the camera in
};

layout(location = 0) in vec2 texCoord;

layout(location = 0) out vec4 fragColor;

const float INNER = 2.6;
const float OUTER = 12.0;
const float ESCAPE = 40.0;
const int STEPS = 300;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + vec3(0.1, 0.2, 0.3));
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash(i + vec3(0.0, 0.0, 0.0)), hash(i + vec3(1.0, 0.0, 0.0)), f.x),
            mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
        mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x),
            mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y),
        f.z);
}

float clumps(vec3 p) {
    float sum = 0.0;
    float weight = 0.55;
    for (int i = 0; i < 4; i++) {
        sum += weight * noise(p);
        p = p * 2.07 + vec3(1.7, 9.2, 4.1);
        weight *= 0.5;
    }
    return sum;
}

// Stars for the directions that point off the screen, which have no picture.
vec3 faraway(vec3 direction) {
    vec3 cell = direction * 190.0;
    float h = hash(floor(cell));
    float spot = smoothstep(0.42, 0.05, length(fract(cell) - 0.5));
    return vec3(step(0.993, h) * spot * (h - 0.993) * 120.0);
}

vec3 behind(vec3 direction) {
    vec4 at = ToScreen * vec4(direction, 0.0);
    if (at.w > 0.0) {
        vec2 uv = at.xy / at.w * 0.5 + 0.5;
        if (uv == clamp(uv, 0.0, 1.0)) {
            return texture(Sampler0, uv).rgb;
        }
    }
    return faraway(direction);
}

// From a dull red through orange to white, the hotter the whiter.
vec3 heat(float t) {
    vec3 colour = mix(vec3(0.32, 0.04, 0.01), vec3(1.0, 0.36, 0.05), smoothstep(0.1, 0.5, t));
    colour = mix(colour, vec3(1.0, 0.7, 0.32), smoothstep(0.5, 0.85, t));
    return mix(colour, vec3(1.0, 0.95, 0.88), smoothstep(0.85, 1.25, t));
}

// What the disk looks like at a spot, and how much of what is behind it that hides.
vec4 matter(vec3 hit, vec3 flight) {
    float r = length(hit);
    // It circles the hole, a good part of the speed of light on the inside.
    vec3 along = normalize(cross(DiskUp, hit));
    float speed = min(0.62, sqrt(0.5 / (r - 1.0)));
    // Light coming from matter that flies towards the eye is brighter and bluer, from matter flying away it is dim.
    float shift = sqrt(1.0 - speed * speed) / (1.0 - speed * dot(along, -normalize(flight)));
    shift *= sqrt(1.0 - 1.0 / r);

    float angle = atan(dot(hit, cross(DiskUp, DiskSide)), dot(hit, DiskSide));
    // The inside goes round faster, which winds everything into streaks.
    float turn = angle + Age * 5.0 / pow(r, 1.5) + log(r) * 2.5;
    vec2 around = vec2(cos(turn), sin(turn));
    float puffs = clumps(vec3(around * 2.4, r * 1.1));
    float streaks = clumps(vec3(around * 0.9, r * 4.5));
    float lines = noise(vec3(around * 0.6, r * 9.0));
    float dense = clamp(smoothstep(0.3, 0.75, puffs) * 0.55 + smoothstep(0.32, 0.72, streaks) * 0.75 + (lines - 0.5) * 0.35, 0.0, 1.0);

    float edge = smoothstep(INNER, INNER + 0.4, r) * (1.0 - smoothstep(OUTER * 0.45, OUTER, r + (puffs - 0.5) * 3.0));
    float temperature = pow(INNER / r, 0.75) * shift * 1.05;
    float bright = pow(INNER / r, 1.7) * pow(shift, 3.2) * 3.2 * (0.2 + 1.35 * dense);
    return vec4(heat(temperature) * bright, edge * clamp(0.3 + 0.85 * dense, 0.0, 1.0));
}

void main() {
    // While it pulls, the whole view twists around it.
    vec2 spot = texCoord * 2.0 - 1.0;
    float twist = Pull * Pull * 1.8 * exp(-dot(spot, spot) * 1.6);
    spot = mat2(cos(twist), sin(twist), -sin(twist), cos(twist)) * spot;

    vec4 far = ToWorld * vec4(spot, 1.0, 1.0);
    vec3 direction = normalize(far.xyz / far.w);
    vec3 p = Eye;
    vec3 v = direction;
    vec3 sweep = cross(p, v);
    float h2 = dot(sweep, sweep);
    float away = length(Eye);
    float closest = sqrt(h2);
    bool inward = dot(Eye, direction) < 0.0;

    vec3 light = vec3(0.0);
    float cover = 0.0;
    bool swallowed = away < 1.05;

    if (!swallowed && (away < OUTER * 1.3 || inward && closest < OUTER * 1.3)) {
        float haze = 0.0;
        float rim = 0.0;
        int i = 0;
        for (; i < STEPS; i++) {
            float r2 = dot(p, p);
            float r = sqrt(r2);
            if (r < 1.0) {
                swallowed = true;
                break;
            }
            if (r > ESCAPE && dot(p, v) > 0.0) {
                break;
            }
            float dt = clamp(0.065 * r, 0.025, 1.5);
            vec3 a = -1.5 * h2 * p / (r2 * r2 * r);
            vec3 next = p + v * dt + 0.5 * a * dt * dt;
            float n2 = dot(next, next);
            vec3 b = -1.5 * h2 * next / (n2 * n2 * sqrt(n2));
            vec3 flight = v + 0.5 * (a + b) * dt;

            float before = dot(p, DiskUp);
            float after = dot(next, DiskUp);
            if (before * after < 0.0) {
                vec3 hit = mix(p, next, before / (before - after));
                float where = length(hit);
                if (where > INNER && where < OUTER) {
                    vec4 m = matter(hit, flight);
                    light += (1.0 - cover) * m.rgb * m.a;
                    cover += (1.0 - cover) * m.a;
                }
            }
            // The thin gas above and below the disk glows a little, and light piles up just outside the hole.
            haze += (1.0 - cover) * dt * exp(-before * before * 2.2) * smoothstep(OUTER, INNER + 0.5, r) * smoothstep(1.6, INNER, r);
            rim += (1.0 - cover) * dt * exp(-abs(r - 1.52) * 9.0);

            p = next;
            v = flight;
            if (cover > 0.995) {
                break;
            }
        }
        // Light that is still circling after all this is never getting out.
        swallowed = swallowed || (i == STEPS && length(p) < 4.0);
        light += vec3(1.0, 0.45, 0.14) * haze * 0.07 + vec3(1.0, 0.78, 0.5) * rim * 0.09;
    } else if (!swallowed && inward) {
        // Further out, light only bends a little towards it.
        vec3 towards = -normalize(Eye - direction * dot(Eye, direction));
        float bend = 2.0 / max(closest, 1.0) * (1.0 - smoothstep(25.0, 60.0, closest));
        v = normalize(direction + towards * tan(bend));
    }

    vec3 back = swallowed ? vec3(0.0) : behind(normalize(v));
    // Keeps the brightest parts from turning into flat white.
    vec3 glow = vec3(1.0) - exp(-light * 1.25);
    fragColor = vec4(glow + back * (1.0 - cover), Shine);
}
