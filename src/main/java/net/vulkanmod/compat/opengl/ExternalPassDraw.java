package net.vulkanmod.compat.opengl;

import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.vulkanmod.gl.GlBuffer;
import net.vulkanmod.interfaces.ShaderMixed;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import java.nio.ByteOrder;

/**
 * 2026-12-13: UniversalCraft's
 * render passes (URenderPassImpl, Essential's overlay layers and effects) draw with raw glDrawArrays and glDrawElements from their own GL
 * buffers, after binding a vanilla ShaderInstance through RenderSystem, setting its ProjMat and ModelViewMat and applying it; the GL
 * emulation drops raw draws (GlDrawContract), so every layer they drew stayed empty. A raw draw called from such a pass (fromRenderPass: no
 * mixin reaches UniversalCraft, which Essential's loader adds after the mixin configs are read) is replayed here as a BufferUploader draw:
 * the vertices read from the bound array buffer (gathered through the element buffer for an indexed draw) in the shader's vertex format,
 * with the matrices the pass set (the shader's apply put the RenderSystem's in their place: ShaderMixed.vulkanmod$callerMatrix), into the
 * framebuffer bound (the pass's texture). Other raw draws are dropped as before. Render thread.
 */
public final class ExternalPassDraw {
    static final String PASS_CLASS = "gg.essential.universal.render.URenderPassImpl";
    private static final StackWalker WALKER = StackWalker.getInstance();
    private static VertexFormat format;

    private ExternalPassDraw() {
    }

    /** Whether the raw draw now running was called from UniversalCraft's render pass. */
    public static boolean fromRenderPass() {
        return WALKER.walk(frames -> frames.limit(16).anyMatch(f -> f.getClassName().startsWith(PASS_CLASS)));
    }

    /** The VertexFormat.Mode a GL mode draws as without indices, or null (the vanilla LINES modes need their own vertex layout). */
    static VertexFormat.Mode mode(int glMode) {
        return switch (glMode) {
            case GL11.GL_TRIANGLES -> VertexFormat.Mode.TRIANGLES;
            case GL11.GL_TRIANGLE_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case GL11.GL_TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLE_FAN;
            default -> null;
        };
    }

    /** The bytes of one index of type (GL_UNSIGNED_BYTE, _SHORT, _INT), or 0. */
    static int indexBytes(int type) {
        return switch (type) {
            case GL11.GL_UNSIGNED_BYTE -> 1;
            case GL11.GL_UNSIGNED_SHORT -> 2;
            case GL11.GL_UNSIGNED_INT -> 4;
            default -> 0;
        };
    }

    /**
     * The vertices of count indices of type from indices at byte offset, each copied from vertices (stride bytes each); null when an index
     * or the range falls outside the buffers.
     */
    static ByteBuffer gather(ByteBuffer vertices, int stride, ByteBuffer indices, int type, long offset, int count) {
        int size = indexBytes(type);
        if (size == 0 || offset < 0 || offset + (long) count * size > indices.limit()) return null;
        int vertexCount = vertices.limit() / stride;
        ByteBuffer out = MemoryUtil.memAlloc(count * stride);
        for (int i = 0; i < count; i++) {
            int at = (int) offset + i * size;
            long index = switch (size) {
                case 1 -> indices.get(at) & 0xFFL;
                case 2 -> indices.order(ByteOrder.nativeOrder()).getShort(at) & 0xFFFFL;
                default -> indices.order(ByteOrder.nativeOrder()).getInt(at) & 0xFFFFFFFFL;
            };
            if (index >= vertexCount) {
                MemoryUtil.memFree(out);
                return null;
            }
            MemoryUtil.memCopy(MemoryUtil.memAddress(vertices) + index * stride, MemoryUtil.memAddress(out) + (long) i * stride, stride);
        }
        return out;
    }

    /** glDrawArrays inside a pass: true when it was drawn (or nothing was to be drawn). */
    public static boolean drawArrays(int glMode, int first, int count) {
        if (count <= 0) return true;
        GlBuffer array = GlBuffer.getArrayBufferBound();
        VertexFormat.Mode mode = mode(glMode);
        if (array == null || mode == null || first < 0 || !shaderFormat()) return false;
        int stride = format.getVertexSize();
        ByteBuffer vertices = array.copyData();
        if ((long) (first + count) * stride > vertices.limit()) return false;
        ByteBuffer out = MemoryUtil.memAlloc(count * stride);
        try {
            MemoryUtil.memCopy(MemoryUtil.memAddress(vertices) + (long) first * stride, MemoryUtil.memAddress(out), (long) count * stride);
            return draw(glMode, mode, out, count);
        } finally {
            MemoryUtil.memFree(out);
        }
    }

    /** glDrawElements inside a pass: the indexed vertices gathered into a plain draw. */
    public static boolean drawElements(int glMode, int count, int type, long offset) {
        if (count <= 0) return true;
        GlBuffer array = GlBuffer.getArrayBufferBound(), elements = GlBuffer.getElementArrayBufferBound();
        VertexFormat.Mode mode = mode(glMode);
        if (array == null || elements == null || mode == null || !shaderFormat()) return false;
        ByteBuffer out = gather(array.copyData(), format.getVertexSize(), elements.copyData(), type, offset, count);
        if (out == null) return false;
        try {
            return draw(glMode, mode, out, count);
        } finally {
            MemoryUtil.memFree(out);
        }
    }

    /** The vertex format of the shader RenderSystem holds (the one the pass bound), into format; false without one. */
    private static boolean shaderFormat() {
        ShaderInstance shader = RenderSystem.getShader();
        format = shader == null ? null : shader.getVertexFormat();
        return format != null && format.getVertexSize() > 0;
    }

    private static boolean draw(int glMode, VertexFormat.Mode mode, ByteBuffer vertices, int count) {
        if (Renderer.skipRendering) return true;
        ShaderInstance shader = RenderSystem.getShader();
        if (shader == null) return false;
        GraphicsPipeline pipeline = ((ShaderMixed) shader).getPipeline(format);
        if (pipeline == null) return false;
        float[] projection = callerValue(shader, "ProjMat", true), modelView = callerValue(shader, "ModelViewMat", false);
        float[] color = callerValue(shader, "ColorModulator", null);
        //the pass's matrices and colour, where the program reads them: the shader's uniforms (a shader compiled from its own GLSL) and
        // the renderer's (a vanilla one, which reads the RenderSystem's), restored after the draw
        if (shader.PROJECTION_MATRIX != null && projection != null) shader.PROJECTION_MATRIX.set(projection);
        if (shader.MODEL_VIEW_MATRIX != null && modelView != null) shader.MODEL_VIEW_MATRIX.set(modelView);
        if (projection != null) VRenderSystem.applyProjectionMatrix(new Matrix4f().set(projection));
        if (modelView != null) VRenderSystem.applyModelViewMatrix(new Matrix4f().set(modelView));
        VRenderSystem.calculateMVP();
        if (color != null) VRenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        try {
            Renderer renderer = Renderer.getInstance();
            VRenderSystem.setPrimitiveTopologyGL(glMode);
            renderer.bindGraphicsPipeline(pipeline);
            VTextureSelector.bindShaderTextures(pipeline);
            ((ShaderMixed) shader).vulkanmod$bindNamedSamplers(pipeline);
            renderer.uploadAndBindUBOs(pipeline);
            Renderer.getDrawer().draw(vertices, mode, format, count);
        } finally {
            VRenderSystem.applyProjectionMatrix(RenderSystem.getProjectionMatrix());
            VRenderSystem.applyModelViewMatrix(RenderSystem.getModelViewMatrix());
            VRenderSystem.calculateMVP();
            float[] rs = RenderSystem.getShaderColor();
            VRenderSystem.setShaderColor(rs[0], rs[1], rs[2], rs[3]);
        }
        return true;
    }

    /**
     * The value the pass set on the shader's uniform {@code name} before applying it: for a matrix of a shader compiled from its own GLSL
     * (projection true or false) the one kept before apply replaced it (ShaderMixed.vulkanmod$callerMatrix), otherwise the uniform's
     * own (apply leaves a vanilla shader's uniforms as set). Null if the shader has no such uniform.
     */
    private static float[] callerValue(ShaderInstance shader, String name, Boolean projection) {
        if (projection != null) {
            float[] kept = ((ShaderMixed) shader).vulkanmod$callerMatrix(projection);
            if (kept != null) return kept.length == 16 ? kept : null;
        }
        Uniform uniform = shader.getUniform(name);
        if (uniform == null || uniform.getFloatBuffer() == null) return null;
        FloatBuffer b = uniform.getFloatBuffer();
        float[] out = new float[b.limit()];
        for (int i = 0; i < out.length; i++) out[i] = b.get(i);
        return out.length == (projection == null ? 4 : 16) ? out : null;
    }
}
