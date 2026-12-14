package net.vulkanmod.vulkan.shader.parser;

import net.vulkanmod.visuals.vk.shader.ShadercTestUtil;
import net.vulkanmod.vulkan.shader.layout.AlignedStruct;
import net.vulkanmod.vulkan.shader.layout.Uniform;
import org.junit.jupiter.api.Test;
import org.lwjgl.util.shaderc.Shaderc;

import static org.junit.jupiter.api.Assertions.*;

/** What Reforged 0.3.5 converts on 1.21.1 and this 1.20.1 build now does too: qualified varyings, integer vector uniforms, mat3. */
class ConverterBackportTest {
    private static final String VERTEX = """
            #version 150
            in vec3 Position;
            in vec2 UV0;
            uniform mat4 ModelViewMat;
            uniform mat4 ProjMat;
            uniform ivec2 LightUV;
            out vec2 texCoord0;
            flat out int power;
            flat out vec2 corner;
            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
                texCoord0 = UV0 + vec2(LightUV) / 256.0;
                power = LightUV.x;
                corner = UV0;
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            in vec2 texCoord0;
            flat in int power;
            flat in vec2 corner;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(texCoord0 + corner, float(power), 1.0);
            }
            """;

    @Test
    void qualifiedVaryingsAndIntegerUniformsCompile() {
        GlslConverter converter = new GlslConverter();
        converter.process(VERTEX, FRAGMENT);
        String vertex = converter.getVshConverted(), fragment = converter.getFshConverted();
        assertTrue(vertex.matches("(?s).*layout\\(location = \\d+\\) flat out int power;.*"), vertex);
        assertTrue(fragment.matches("(?s).*layout\\(location = \\d+\\) flat in int power;.*"), fragment);
        assertTrue(vertex.contains("ivec2 LightUV;"), vertex);
        String error = ShadercTestUtil.compile("v.vsh", vertex, Shaderc.shaderc_glsl_vertex_shader, true);
        assertNull(error, error + "\n" + vertex);
        error = ShadercTestUtil.compile("f.fsh", fragment, Shaderc.shaderc_glsl_fragment_shader, true);
        assertNull(error, error + "\n" + fragment);
    }

    /** 2026-10-30 (audit): the fragment's own flat counts, and an integer input is flat even when the vertex output was not. */
    @Test
    void theFragmentsFlatIsKept() {
        String vertex = VERTEX.replace("flat out int power;", "out int power;");
        GlslConverter converter = new GlslConverter();
        converter.process(vertex, FRAGMENT.replace("flat in int power;", "in int power;"));
        String fragment = converter.getFshConverted();
        assertTrue(fragment.matches("(?s).*layout\\(location = \\d+\\) flat in int power;.*"), fragment);
        String error = ShadercTestUtil.compile("f.fsh", fragment, Shaderc.shaderc_glsl_fragment_shader, true);
        assertNull(error, error + "\n" + fragment);
        converter = new GlslConverter();
        converter.process(VERTEX.replace("flat out vec2 corner;", "out vec2 corner;"), FRAGMENT);
        assertTrue(converter.getFshConverted().matches("(?s).*layout\\(location = \\d+\\) flat in vec2 corner;.*"), converter.getFshConverted());
    }

    /** Mods' 1.20.1 shaders call fog_distance(ModelViewMat, Position, FogShape); VulkanMod's fog.glsl is found before the game's. */
    @Test
    void fogIncludeHasBothForms() throws Exception {
        String fog = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/vulkanmod/shaders/include/fog.glsl"));
        String shader = "#version 450\nlayout(location = 0) in vec3 Position;\nlayout(location = 0) out float d;\n"
                + "layout(binding = 0) uniform U { mat4 ModelViewMat; int FogShape; };\n" + fog
                + "\nvoid main() { d = fog_distance(ModelViewMat, Position, FogShape) + fog_distance(Position, FogShape);"
                + " gl_Position = vec4(Position, 1.0); }\n";
        String error = ShadercTestUtil.compile("fog.vsh", shader, Shaderc.shaderc_glsl_vertex_shader, true);
        assertNull(error, error);
    }

    @Test
    void aMat3TakesThreeFullColumns() {
        AlignedStruct.Builder builder = new AlignedStruct.Builder();
        builder.addUniformInfo("mat3", "Normal");
        builder.addUniformInfo("float", "After");
        var uniforms = builder.buildUBO(0, 0).getUniforms();
        Uniform after = uniforms.get(1);
        //Mat3.update writes its third column at 32 bytes (words 8 to 10): the next uniform starts at word 12
        assertEquals(12, after.getOffset());
    }

    @Test
    void integerVectorsFromProgramJson() {
        AlignedStruct.Builder builder = new AlignedStruct.Builder();
        builder.addUniformInfo("float", "Before", 1);
        builder.addUniformInfo("int", "OverlayUV", 2);
        builder.addUniformInfo("float", "After", 1);
        var uniforms = builder.buildUBO(0, 0).getUniforms();
        assertEquals(2, uniforms.get(1).getOffset(), "an ivec2 aligns to 2 words");
        assertEquals(2, uniforms.get(1).getSize());
        assertEquals(4, uniforms.get(2).getOffset());
    }

    /**
     * 2026-12-12 (Blur in Prominence II: its post shader names a variable "sample", reserved in GLSL 450, and failed to compile, so the
     * menus lost their blur and shade): such names are renamed in both stages; a uniform's name is kept.
     */
    @Test
    void namesReservedSinceGlsl150AreRenamed() {
        String vertex = """
                #version 150
                in vec4 Position;
                uniform mat4 ProjMat;
                out vec2 texCoord;
                out float patch;
                void main() {
                    gl_Position = ProjMat * vec4(Position.xy, 0.0, 1.0);
                    texCoord = Position.xy;
                    patch = 1.0;
                }
                """;
        String fragment = """
                #version 150
                uniform sampler2D DiffuseSampler;
                uniform float Radius;
                in vec2 texCoord;
                in float patch;
                out vec4 fragColor;
                void main() {
                    vec4 blurred = vec4(0.0);
                    for (float r = -Radius; r <= Radius; r += 1.0) {
                        vec4 sample = texture(DiffuseSampler, texCoord + vec2(r));
                        blurred = blurred + sample;
                    }
                    fragColor = vec4(blurred.rgb * patch, 1.0);
                }
                """;
        GlslConverter converter = new GlslConverter();
        converter.process(vertex, fragment);
        String v = converter.getVshConverted(), f = converter.getFshConverted();
        assertTrue(f.contains("vec4 va_sample = texture("), f);
        assertTrue(v.contains("va_patch") && f.contains("va_patch"), v + f);
        String error = ShadercTestUtil.compile("v.vsh", v, Shaderc.shaderc_glsl_vertex_shader, true);
        assertNull(error, error + "\n" + v);
        error = ShadercTestUtil.compile("f.fsh", f, Shaderc.shaderc_glsl_fragment_shader, true);
        assertNull(error, error + "\n" + f);
        //A uniform named so keeps its name (the game sets it by name)
        String[] kept = GlslConverter.renameReserved("uniform float buffer;\nvoid main() { float x = buffer; }", "void main() {}");
        assertTrue(kept[0].contains("uniform float buffer;") && kept[0].contains("= buffer;"), kept[0]);
        //Longer names that contain the word are not touched
        assertEquals("float samples = 1.0;", GlslConverter.renameReserved("float samples = 1.0;", "")[0]);
    }

    /**
     * 2026-12-12 (Essential in Prominence II: its pause-menu buttons, icons and player preview drew nothing): UniversalCraft turns legacy
     * GLSL into version 150 with the output "uc_FragColor"; the fragment's output keeps the name it declares (it was always fragColor).
     */
    @Test
    void theFragmentOutputKeepsItsName() {
        String vertex = """
                #version 150
                out vec4 uc_FrontColor;
                in vec3 uc_Position;
                in vec4 uc_Color;
                uniform mat4 ModelViewMat;
                uniform mat4 ProjMat;

                out vec2 f_Position;

                void main() {
                    f_Position = vec4(uc_Position, 1.0).xy;
                    gl_Position = ProjMat * ModelViewMat * vec4(uc_Position, 1.0);
                    uc_FrontColor = uc_Color;
                }
                """;
        String fragment = """
                #version 150
                out vec4 uc_FragColor;
                in vec4 uc_FrontColor;
                uniform float u_Radius;

                in vec2 f_Position;

                //out vec4 fragColor;

                void main() {
                    float a = 1.0 - smoothstep(0.0, 1.0, length(f_Position) - u_Radius);
                    uc_FragColor = uc_FrontColor * vec4(1.0, 1.0, 1.0, a);
                }
                """;
        GlslConverter converter = new GlslConverter();
        converter.process(vertex, fragment);
        String f = converter.getFshConverted();
        assertTrue(f.contains("layout(location = 0) out vec4 uc_FragColor;"), f);
        String error = ShadercTestUtil.compile("f.fsh", f, Shaderc.shaderc_glsl_fragment_shader, true);
        assertNull(error, error + "\n" + f);
        //Vanilla's name as before
        converter = new GlslConverter();
        converter.process(VERTEX, FRAGMENT);
        assertTrue(converter.getFshConverted().contains("layout(location = 0) out vec4 fragColor;"));
    }
}
