//2026-12-20: the composite's leaves and
// plants in the shade. FoliageLightMath.java mirrors it (FoliageLightTest compares the constants). Leaves are what the chunk builder marks
// (FoliageMarker.LEAVES_ALPHA, set by terrain.vsh from the wind's mark), plants its plant mark, an LOD's leaves Distant Horizons' material.
// THE LEAST LIGHT: a leaf gets at least FOLIAGE_LEAST of the light an open shade has, whatever the leaves around it take (the sky level
// falls by one a leaf, and the ambient occlusion lies over that), by day and where some sky reaches (FOLIAGE_SKY_LOW..HIGH: not in caves).
// THE TEXELS: a leaf's darkest texels are lifted toward FOLIAGE_TEXEL (linear luminance), in the shade alone, so a sunlit crown keeps its
// depth; none is darkened.
// THE GAPS: the black between the leaves was not theirs but what lies behind them, earth and logs deep in their shade. A dark pixel most of
// whose surroundings are nearer leaves (foliageGapTap: FOLIAGE_TAPS taps on three rings a few leaf texels wide) is lifted to a dimmed shade
// of those leaves. The edge of a crown has leaves on one side alone, so nothing is drawn around it.

const float FOLIAGE_LEAST = 1.25;
const float FOLIAGE_TEXEL = 0.11;
const float FOLIAGE_TEXEL_MAX = 1.9;
const float FOLIAGE_SHARE = 0.556;//how much of both strength 1 gives (2 at most 1)
const float FOLIAGE_SKY_LOW = 1.0;
const float FOLIAGE_SKY_HIGH = 6.0;
const int FOLIAGE_TAPS = 14;
const int FOLIAGE_FIRST_TAPS = 5;//no leaf among these: no gap
const float FOLIAGE_GAP_DARK = 0.11;//a pixel is dark below this share of a white texel in the open shade
const float FOLIAGE_GAP_FILL = 0.95;//the shade a gap takes, of its leaves' own
const float FOLIAGE_GAP_LOW = 0.36;//the share of taps on nearer leaves: none below, full above HIGH
const float FOLIAGE_GAP_HIGH = 0.7;
const float FOLIAGE_GAP_NEAR = 4.0;//blocks behind the leaves: full up to here, none past FAR
const float FOLIAGE_GAP_FAR = 10.0;
const float FOLIAGE_TEXEL_PIXELS_MAX = 80.0;

//The factor on a leaf's or plant's lit colour: own its texel's linear luminance (below 0: unknown), now the light it gets and open the light
// of an open shade (luminances, white texel), direct its share of direct light, weight the strength's share by day and sky
float foliageLift(float own, float now, float open, float direct, float weight) {
    float shadow = 1.0 - clamp(direct, 0.0, 1.0);
    float texel = own < 0.0 ? 1.0 : clamp(sqrt(FOLIAGE_TEXEL/max(own, 0.005)), 1.0, FOLIAGE_TEXEL_MAX);
    float least = max(1.0, FOLIAGE_LEAST*open/max(now, 1e-4));
    return mix(1.0, texel, weight*shadow)*mix(1.0, least, weight);
}

//Tap i's offset in leaf texels, turned by turn (0..1): five at 1.1, five at 2.2, four at 3.4, in turn
vec2 foliageGapTap(int i, float turn) {
    float ring = i % 3 == 0 ? 1.1 : (i % 3 == 1 ? 2.2 : 3.4);
    float a = (float(i)*0.381966 + turn)*6.2831853;
    return vec2(cos(a), sin(a))*ring;
}

//How much of a gap is filled for share of its taps (each weighted by how near behind the leaf the surface lies)
float foliageGap(float share) {
    return smoothstep(FOLIAGE_GAP_LOW, FOLIAGE_GAP_HIGH, share);
}
