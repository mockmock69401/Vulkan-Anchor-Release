//2026-12-20: the composite's sparkling snow. SnowSparkleMath.java mirrors it (SnowSparkleTest
// compares the constants and counts the grains). Snow is what the chunk builder marks (FoliageMarker.SNOW_ALPHA), so white concrete, wool
// and iron never sparkle; an LOD has Distant Horizons' material instead (lodSnow). It draws a snow layer a whole block high, so its snow
// also covers the layers near the camera, and takes the grains too.
// THE TONE: sunlit snow was drawn close to the screen's white, where no grain can show. It takes a cool white whose brightness levels off
// (SPARKLE_TONE), fully under a high sun and SPARKLE_TONE_LOW of it under a low one, so a sunset's gold stays on the snow. Not in the shade.
// Grains need the light itself: none in the shade.
// THE GRAINS: cells on the face, under half of them with a grain, anywhere in its cell, that shows for some directions h halfway between the light and the eye
// (SPARKLE_TURN, SPARKLE_DUTY): it keeps still while the eye does, and flashes on and off as the eye moves. A grain is round on the screen
// whatever the face's slant, SPARKLE_WORLD_RADIUS wide up close and never under a pixel or so (SPARKLE_RADIUS_MIN), so grains get smaller
// with the distance and do not flicker. The cells follow the pixel's size (two levels blended: no visible step), after the idea of
// multilevel grids in Zirr and Kaplanyan 2016 ("Real-time Rendering of Procedural Multiscale Materials"); written here from scratch.
// 2026-12-20: nearly every cell had its grain, in the middle half of
// it, so their rows showed. Genshin's lie as at random (a nearest neighbour 1.02 times as far as chance puts it): a grain takes any place
// of its cell, so the neighbours' are looked at too, and its place comes from hashes of its own (its flash's made the rows again).
//The includer declares, before importing this: galaxyHash (galaxy.glsl).

const float SPARKLE_WORLD_RADIUS = 0.0036;//blocks
const float SPARKLE_RADIUS_MIN = 0.5;//pixels
const float SPARKLE_RADIUS_MAX = 0.88;
const float SPARKLE_AREA = 95.0;//a cell's area on the screen, in squares of the grain's radius
const float SPARKLE_CHANCE = 0.45;//the cells with a grain
const float SPARKLE_REACH = 2.6;//a grain's light is under a hundredth past this many of its radii
const float SPARKLE_TURN = 26.0;//flashes as h moves by 1
const float SPARKLE_DUTY = 0.5;//the share of a flash's turn a grain shows
const float SPARKLE_START = 35.0;//blocks: the grains fade out from here
const float SPARKLE_END = 80.0;
const float SPARKLE_SEEN_MIN = 0.1;//the cosine a face is taken to be seen at, at least
const float SPARKLE_LEVEL_MIN = -8.0;
const float SPARKLE_GAIN = 15.4;//the light of a grain at strength 1
const float SPARKLE_MOON = 0.25;//the share of it by moonlight
const vec3 SPARKLE_COOL = vec3(0.85, 1.0, 1.25);//the grains' colour by day (SPARKLE_SUN of it the sun's)
const float SPARKLE_SUN = 0.15;
const vec3 SPARKLE_TONE_COLOUR = vec3(0.56, 0.96, 1.98);
const float SPARKLE_TONE = 0.68;//the luminance the sunlit snow levels off at
const float SPARKLE_TONE_SHARE = 0.9;
const float SPARKLE_TONE_LOW = 0.3;

//Sunlit snow's colour: lit toned down by share (0..1: the strength, the direct light and the day), high the sun's height term (0 low .. 1)
vec3 sparkleTone(vec3 lit, float share, float high) {
    float own = max(dot(lit, vec3(0.2126, 0.7152, 0.0722)), 0.0);
    return mix(lit, SPARKLE_TONE_COLOUR*(own/(1.0 + own/SPARKLE_TONE)),
            SPARKLE_TONE_SHARE*clamp(share, 0.0, 1.0)*mix(SPARKLE_TONE_LOW, 1.0, clamp(high, 0.0, 1.0)));
}

//One level's grain at q (blocks on the face): cells of 2^level blocks, pixel the blocks a pixel spans, radius the grain's in pixels
float sparkleLevel(vec2 q, int face, float level, float pixel, float radius, vec3 h, vec3 dir) {
    float cell = exp2(level);
    vec2 at = q/cell;
    vec2 base = floor(at - 0.5);
    float s = 0.0;
    for (int k = 0; k < 4; k++) {
        vec2 c = base + vec2(float(k & 1), float(k >> 1));
        ivec3 id = ivec3(ivec2(c), int(level)*8 + face);
        if (galaxyHash(id) > SPARKLE_CHANCE) {
            continue;
        }
        vec2 o = (at - c - vec2(galaxyHash(id + ivec3(0, 0, 8192)), galaxyHash(id + ivec3(0, 0, 16384))))*cell;
        //The offset on the face, less its part along the view: round on the screen
        vec3 offset = face == 0 ? vec3(o.x, 0.0, o.y) : (face == 1 ? vec3(0.0, o.y, o.x) : vec3(o.x, o.y, 0.0));
        float far = length(offset - dir*dot(offset, dir))/(pixel*radius);
        if (far > SPARKLE_REACH) {
            continue;
        }
        vec3 r = vec3(galaxyHash(id + ivec3(0, 0, 1024)), galaxyHash(id + ivec3(0, 0, 2048)), galaxyHash(id + ivec3(0, 0, 4096)));
        vec3 axis = normalize(r*2.0 - 1.0 + vec3(1e-3));
        float turn = abs(fract(dot(h, axis)*SPARKLE_TURN + r.z*7.0) - 0.5)*2.0;
        float own = fract(r.x*13.0);
        float d = far/(0.85 + 0.35*own);
        s = max(s, smoothstep(1.0 - SPARKLE_DUTY, 1.0, turn)*(0.3 + 0.7*own*own)*exp(-d*d));
    }
    return s;
}

//The grains' light (0: none) at pos (blocks, world axes), n the surface's normal, dir camera to surface and l toward the light (unit), dist
// from the camera and pixelAngle the angle a pixel spans
float snowSparkle(vec3 pos, vec3 n, vec3 dir, vec3 l, float dist, float pixelAngle) {
    if (dist >= SPARKLE_END) {
        return 0.0;
    }
    vec3 an = abs(n);
    int face = an.y > 0.5 ? 0 : (an.x > an.z ? 1 : 2);
    vec2 q = face == 0 ? pos.xz : (face == 1 ? pos.zy : pos.xy);
    float pixel = max(dist*pixelAngle, 1e-5);
    float seen = max(abs(dot(n, dir)), SPARKLE_SEEN_MIN);
    float radius = clamp(SPARKLE_WORLD_RADIUS/pixel*0.8, SPARKLE_RADIUS_MIN, SPARKLE_RADIUS_MAX);
    float level = max(log2(pixel*radius*sqrt(SPARKLE_AREA/seen)), SPARKLE_LEVEL_MIN);
    float k = floor(level);
    float f = level - k;
    vec3 h = normalize(l - dir + vec3(1e-5));
    float s = sparkleLevel(q, face, k, pixel, radius, h, dir)*(1.0 - f) + sparkleLevel(q, face, k + 1.0, pixel, radius, h, dir)*f;
    //More toward the light, as ice does
    float toward = clamp(dot(dir, l)*0.5 + 0.5, 0.0, 1.0);
    return s*(0.6 + 0.9*toward*toward)*(1.0 - smoothstep(SPARKLE_START, SPARKLE_END, dist));
}
