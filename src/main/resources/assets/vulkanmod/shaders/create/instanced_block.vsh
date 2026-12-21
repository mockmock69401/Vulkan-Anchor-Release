#version 450

#include "light.glsl"
#include "fog.glsl"

//CreateInstancing: a Ponder template mesh (binding 0, per vertex, its 36-byte layout: vanilla's entity format) drawn once per
// instance (binding 1). The outputs are rendertype_solid.vsh's for the vertices ShadeSeparatingSuperByteBuffer.renderInto would
// have written: the same transform, diffuse shade, light and 8-bit colour.
layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 Shaded;   //the overlay's place: x 1 where the vertex takes the diffuse shade of its normal
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 6) in vec4 Model0;
layout(location = 7) in vec4 Model1;
layout(location = 8) in vec4 Model2;
layout(location = 9) in vec4 Model3;
layout(location = 10) in vec4 Normal0;   //xyz the normal matrix's columns, w the first light direction
layout(location = 11) in vec4 Normal1;
layout(location = 12) in vec4 Normal2;
layout(location = 13) in vec4 Tint;
layout(location = 14) in vec4 Light1;    //xyz the second light direction, w 1 with the diffuse shade
layout(location = 15) in ivec2 InstanceLight;   //x the packed light; y bit 0 when it is set (maxLight with the vertex's), bit 1 Ponder's invertFakeDiffuseNormal

layout(binding = 0) uniform UniformBufferObject {
   mat4 MVP;
};

layout(binding = 3) uniform sampler2D Sampler2;

layout(location = 0) out float vertexDistance;
layout(location = 1) out vec4 vertexColor;
layout(location = 2) out vec2 texCoord0;
layout(location = 3) out vec2 sceneLightLevels;
layout(location = 4) out vec4 albedoTint;

//ShadeSeparatingSuperByteBuffer.calculateDiffuse
float diffuse(vec3 n, vec3 l0, vec3 l1) {
    precise float a = max(0.0, dot(l0, n));
    precise float b = max(0.0, dot(l1, n));
    precise float s = (a + b) * 0.6;
    precise float d = s + 0.4;
    return min(1.0, d);
}

void main() {
    precise vec4 pos = mat4(Model0, Model1, Model2, Model3) * vec4(Position, 1.0);
    gl_Position = MVP * vec4(pos.xyz, 1.0);

    precise vec4 c = Color * Tint;
    if (Light1.w > 0.5) {
        vec3 l0 = vec3(Normal0.w, Normal1.w, Normal2.w);
        precise vec3 n = Shaded.x != 0 ? mat3(Normal0.xyz, Normal1.xyz, Normal2.xyz) * Normal : vec3(0.0, (InstanceLight.y & 2) != 0 ? -1.0 : 1.0, 0.0);
        c.rgb *= diffuse(n, l0, Light1.xyz);
    }
    //BufferBuilder's (int)(f * 255) & 0xFF
    c = vec4(ivec4(c * 255.0) & 0xFF) / 255.0;

    ivec2 uv2 = UV2;
    if ((InstanceLight.y & 1) != 0) {
        //SuperByteBuffer.maxLight: block and sky light each the larger, through LightTexture.pack
        int blk = max(UV2.x >> 4, (InstanceLight.x & 0xFFFF) >> 4);
        int sky = max(UV2.y >> 4, (InstanceLight.x >> 20) & 0xFFFF);
        uv2 = ivec2(blk << 4, sky << 4);
    }

    vertexDistance = fog_distance(pos.xyz, 0);
    vertexColor = c * minecraft_sample_lightmap(Sampler2, uv2);
    albedoTint = c;
    sceneLightLevels = vec2(uv2.y, uv2.x) / 16.0;
    texCoord0 = UV0;
}
