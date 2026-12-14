package net.vulkanmod.vulkan.shader.parser;

import net.vulkanmod.visuals.vk.shader.ShadercTestUtil;
import org.junit.jupiter.api.Test;
import org.lwjgl.util.shaderc.Shaderc;

import static org.junit.jupiter.api.Assertions.*;

/** Mods' 1.20-style shaders the converter takes (ported from the Fabric 1.20.1 build, 2026-12-12). */
class ConverterReservedNamesTest {
    private static final String VERTEX = """
            #version 150
            in vec3 Position;
            uniform mat4 ModelViewMat;
            uniform mat4 ProjMat;
            out vec2 texCoord0;
            void main() {
                gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
                texCoord0 = Position.xy;
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            in vec2 texCoord0;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(texCoord0, 0.0, 1.0);
            }
            """;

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
        //1.21.1: a shader of version 400 or later may use them as qualifiers, and is left as it is
        assertEquals("#version 400\nsample in vec2 uv;", GlslConverter.renameReserved("#version 400\nsample in vec2 uv;", null, "")[0]);
    }

    /**
     * 2026-12-12 (Essential in Prominence II: its pause-menu buttons, icons and player preview drew nothing): UniversalCraft turns legacy
     * GLSL into version 150 with the output "uc_FragColor"; the Fabric build named every output fragColor without renaming its uses.
     * 1.21.1's converter declares the output as fragColor and renames its uses with it, so the shader compiles and writes it.
     */
    @Test
    void aNamedFragmentOutputIsWritten() {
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
        assertTrue(f.contains("layout(location = 0) out vec4 fragColor;") && !f.contains("uc_FragColor"), f);
        String error = ShadercTestUtil.compile("f.fsh", f, Shaderc.shaderc_glsl_fragment_shader, true);
        assertNull(error, error + "\n" + f);
        //Vanilla's name as before
        converter = new GlslConverter();
        converter.process(VERTEX, FRAGMENT);
        assertTrue(converter.getFshConverted().contains("out vec4 fragColor;"), converter.getFshConverted());
    }
}
