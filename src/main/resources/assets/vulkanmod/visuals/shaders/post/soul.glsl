//2026-12-15: soul fire's light in its own colour. SoulLights
// (Java) finds the soul light sources near the camera (soul torches, lanterns, fire and campfires, and modded blocks named soul that
// give light); the composite takes the block light that is theirs into the soul light colour (ShaderColours.SOUL_LIGHT) and lifts its
// level toward a torch's, as portal.glsl colours the nether portals' light. No uniforms or bindings: any shader can import it. SoulMath.java mirrors every
// const and function here: change both together (SoulLightTest compares them).
//
// THE MODEL. Vanilla's block light already spreads a source's light (its level at the source, one less per block along the axes,
// blocked by walls); it only lacks the colour. A pixel's block light is a soul source's where its level is no more than that source's
// would be there: the source's level minus the taxicab distance (blocks) from its block. Where another light is brighter (a torch near)
// the share falls to 0 over SOUL_SHARE_SPAN levels, and it fades in over SOUL_EDGE levels at the light's edge.

const float SOUL_SHARE_SPAN = 2.0;
const float SOUL_EDGE = 2.0;
//Levels the soul light's share is lifted by (soul fire's level 10 against a torch's 14 read almost black with Horror's short reach;
// the reference's cold tubes light as much as its warm lamp)
const float SOUL_LEVEL_LIFT = 4.0;

//The taxicab distance (blocks) from pos to the block whose low corner is lo (0 inside)
float soulDistance(vec3 pos, vec3 lo) {
    vec3 d = max(max(lo - pos, pos - (lo + 1.0)), vec3(0.0));
    return d.x + d.y + d.z;
}

//The share (0..1) of the block light at level block that is the soul source's at lo with light level level, at pos
float soulShare(vec3 pos, float block, vec3 lo, float level) {
    float expected = level - soulDistance(pos, lo);
    if (!(expected > 0.0) || !(block > 0.0)) {
        return 0.0;
    }
    return clamp((expected + SOUL_SHARE_SPAN - block)/SOUL_SHARE_SPAN, 0.0, 1.0)*clamp(expected/SOUL_EDGE, 0.0, 1.0);
}

//2026-12-16: the share (0..1) of the block light at level block (vanilla's, before
// the held light) that is a held soul light's, whose level here is held; as a soul source's, with the held level as its expected level
float soulHeldShare(float held, float block) {
    if (!(held > 0.0)) {
        return 0.0;
    }
    return clamp((held + SOUL_SHARE_SPAN - block)/SOUL_SHARE_SPAN, 0.0, 1.0)*clamp(held/SOUL_EDGE, 0.0, 1.0);
}
