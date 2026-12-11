// How big the player is compared to normal.
uniform float shrinkbeyond_scale;

// Where this is, as seen from the camera, and counted in pixels from the corner of its part of the world.
in vec3 shrinkbeyond_position;
in vec3 shrinkbeyond_pixel;

// Half as wide as the gap between two pixels, in pixels.
uniform float shrinkbeyond_gap_size;

// Pictures of the real world around someone who got too small for it, and how much of the fog looks like them.
uniform sampler2D shrinkbeyond_place;
uniform float shrinkbeyond_haze;

// On the land on top of a single pixel: the shade each pixel had in the real world, and which one is below the camera.
uniform float shrinkbeyond_big_pixels;
uniform sampler2D shrinkbeyond_shades;
uniform vec2 shrinkbeyond_below;

// Pictures of the world the player was in a moment ago. They hide everything further away than this.
uniform sampler2D shrinkbeyond_before;
uniform float shrinkbeyond_reach;

float shrinkbeyond_random(vec2 cell, uint size) {
    uvec2 spot = uvec2(ivec2(cell)) * uvec2(1597334673u, 3812015801u);
    uint mixed = (spot.x ^ spot.y ^ (size * 2654435769u)) * 1597334673u;
    mixed = (mixed ^ (mixed >> 15u)) * 2246822519u;
    return float(mixed >> 16u) / 65535.0 - 0.5;
}

// Looks into the gap around every pixel. It has no bottom, so it only gets darker the further down you can see.
vec3 shrinkbeyond_gap(vec3 color, float gap) {
    vec3 facing = abs(normalize(cross(dFdx(shrinkbeyond_position), dFdy(shrinkbeyond_position))));
    // Plants stand at an angle.
    if (max(max(facing.x, facing.y), facing.z) < 0.99) {
        return color;
    }
    vec3 sight = normalize(shrinkbeyond_position);
    vec3 step = fwidth(shrinkbeyond_position) * 16.0;
    bool x = facing.x > 0.9;
    bool y = facing.y > 0.9;
    vec2 face = x ? shrinkbeyond_pixel.zy : y ? shrinkbeyond_pixel.xz : shrinkbeyond_pixel.xy;
    vec2 along = x ? sight.zy : y ? sight.xz : sight.xy;
    vec2 footprint = (x ? step.zy : y ? step.xz : step.xy) + 1.0e-6;
    float into = x ? abs(sight.x) : y ? abs(sight.y) : abs(sight.z);

    vec2 across = face - round(face);
    vec2 cover = clamp((gap - abs(across)) / footprint + 0.5, 0.0, 1.0) * min(vec2(1.0), 2.0 * gap / footprint);
    if (max(cover.x, cover.y) <= 0.0) {
        return color;
    }
    vec2 walls = max(gap - across * sign(along), 0.0) / max(abs(along), vec2(1.0e-4));
    float ray = cover.x > 0.0 && cover.y > 0.0 ? max(walls.x, walls.y) : cover.x > 0.0 ? walls.x : walls.y;
    float depth = ray * into;
    vec2 hit = face + along * ray;
    vec2 spot = vec2(cover.x > cover.y ? hit.y : hit.x, depth);
    float grain = 1.0 + 0.3 * shrinkbeyond_random(floor(spot * 64.0), 9u);
    return mix(color, color * grain * 0.75 * exp(-depth * 7.0), max(cover.x, cover.y));
}

// The smaller the player, the finer the lighter and darker spots in every pixel of a block.
float shrinkbeyond_grain(vec2 texel, float finest) {
    float screen = max(length(dFdx(texel)), length(dFdy(texel)));
    float grain = 0.0;
    for (int i = 2; i <= 8; i++) {
        float finer = finest - float(i);
        float spots = exp2(float(i));
        // Spots that are smaller than a pixel of the screen would only flicker.
        float strength = clamp(finer + 1.0, 0.0, 1.0) * max(0.16 - 0.04 * max(finer, 0.0), 0.07) * clamp(1.5 - spots * screen, 0.0, 1.0);
        if (strength > 0.0) {
            grain += shrinkbeyond_random(floor(texel * spots), uint(i)) * strength;
        }
    }
    return grain;
}

// A pixel that became a land of its own still looks like it did before, with only a hint of the texture of a whole block.
vec4 shrinkbeyond_shade(vec4 color, sampler2D atlas, vec2 position) {
    vec2 spot = shrinkbeyond_position.xz / 64.0 + shrinkbeyond_below;
    vec3 calm = mix(color.rgb, textureLod(atlas, position, 4.0).rgb, 0.7);
    vec3 facing = abs(normalize(cross(dFdx(shrinkbeyond_position), dFdy(shrinkbeyond_position))));
    float grain = shrinkbeyond_grain(facing.y > 0.5 ? spot : vec2(spot.x + spot.y, shrinkbeyond_pixel.y / 1024.0), 8.0);
    return vec4(calm * texelFetch(shrinkbeyond_shades, ivec2(floor(spot)) & 31, 0).rgb * 2.0 * (1.0 + grain), color.a);
}

vec4 shrinkbeyond_pixels(vec4 color, sampler2D atlas, vec2 position) {
    if (shrinkbeyond_big_pixels > 0.0) {
        return shrinkbeyond_shade(color, atlas, position);
    }
    if (shrinkbeyond_scale <= 0.0 || shrinkbeyond_scale > 0.9) {
        return color;
    }
    // 4 for tiny players and 8 for specks.
    float finest = -log2(shrinkbeyond_scale);
    vec2 texel = position * vec2(textureSize(atlas, 0));
    // Spots are only for texels that look like one big plain square. A little block that someone built shows a whole
    // texture in the space of one such square, so it has detail enough.
    vec3 across = dFdx(shrinkbeyond_position);
    vec3 down = dFdy(shrinkbeyond_position);
    float squeezed = (dot(dFdx(texel), dFdx(texel)) + dot(dFdy(texel), dFdy(texel))) / max(dot(across, across) + dot(down, down), 1.0e-20);
    // Texels in the length of one block, for a player of this size: 1 for a normal block, 16 for a little one.
    if (sqrt(squeezed) * shrinkbeyond_scale < 8.0) {
        color.rgb *= 1.0 + shrinkbeyond_grain(texel, finest);
    }

    float gap = shrinkbeyond_gap_size * clamp(finest - 7.0, 0.0, 1.0);
    return HAS_GAPS && gap > 0.0 ? vec4(shrinkbeyond_gap(color.rgb, gap), color.a) : color;
}

// The colour in this direction. South, west and north are below east, up and down.
vec3 shrinkbeyond_picture(sampler2D pictures, vec3 direction) {
    vec3 size = abs(direction);
    float ahead = max(max(size.x, size.y), size.z);
    vec2 picture;
    vec2 spot;
    if (size.y == ahead) {
        picture = vec2(direction.y > 0.0 ? 1.0 : 2.0, 1.0);
        spot = vec2(-direction.x, direction.y > 0.0 ? -direction.z : direction.z);
    } else if (size.z == ahead) {
        picture = vec2(direction.z > 0.0 ? 0.0 : 2.0, 0.0);
        spot = vec2(direction.z > 0.0 ? -direction.x : direction.x, direction.y);
    } else {
        picture = direction.x > 0.0 ? vec2(0.0, 1.0) : vec2(1.0, 0.0);
        spot = vec2(direction.x > 0.0 ? direction.z : -direction.z, direction.y);
    }
    float edge = 1.5 / float(textureSize(pictures, 0).x);
    return textureLod(pictures, (picture + clamp(spot / ahead * 0.5 + 0.5, edge, 1.0 - edge)) / vec2(3.0, 2.0), 0.0).rgb;
}

vec4 shrinkbeyond_fog(vec4 fog) {
    return shrinkbeyond_haze > 0.0 ? vec4(mix(fog.rgb, shrinkbeyond_picture(shrinkbeyond_place, shrinkbeyond_position), shrinkbeyond_haze), fog.a) : fog;
}

vec4 shrinkbeyond_arrive(vec4 color) {
    if (shrinkbeyond_reach <= 0.0) {
        return color;
    }
    float hidden = smoothstep(shrinkbeyond_reach * 0.4, shrinkbeyond_reach, length(shrinkbeyond_position));
    return vec4(mix(color.rgb, shrinkbeyond_picture(shrinkbeyond_before, shrinkbeyond_position), hidden), color.a);
}
