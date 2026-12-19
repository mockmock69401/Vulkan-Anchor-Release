package net.vulkanmod.visuals.fsr;

import net.vulkanmod.visuals.Bytecode;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-19: a frame that draws no world moves to the display-size image before its GUI (Xaero's World Map under FSR upscaling). */
class FsrGuiMoveTest {
    private static List<String> calls(String owner, String method) throws Exception {
        List<String> out = new ArrayList<>();
        for (MethodNode m : Bytecode.read(owner).methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode insn : m.instructions) if (insn instanceof MethodInsnNode c) out.add(c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name);
        }
        return out;
    }

    @Test
    void theGuiHookMovesAFrameStillInTheRenderSizeTarget() throws Exception {
        assertEquals(List.of("FsrUpscale.beforeGui"), calls("net/vulkanmod/mixin/visuals/GameRendererFrameGenMixin", "visuals$beforeGui"));
        List<String> move = calls("net/vulkanmod/visuals/fsr/FsrUpscale", "beforeGui");
        assertTrue(move.contains("FsrUpscale.active") && move.contains("MainPass.worldOffscreen"), move.toString());
        assertTrue(move.indexOf("MainPass.worldOffscreen") < move.indexOf("MainPass.resolveRenderScaleForGui"), move.toString());
    }

    /** The hook's point, render's first depth clear, comes after the world and before the HUD, the overlay, the screen and the toasts after it. */
    @Test
    void theFirstClearOfRenderIsBetweenTheWorldAndTheGui() throws Exception {
        List<String> render = calls("net/minecraft/client/renderer/GameRenderer", "render");
        int clear = render.indexOf("RenderSystem.clear");
        assertTrue(clear > render.indexOf("GameRenderer.renderLevel") && render.contains("GameRenderer.renderLevel"), render.toString());
        for (String gui : new String[]{"Gui.render", "Overlay.render", "ToastComponent.render"}) {
            assertTrue(render.indexOf(gui) > clear, gui + " " + render);
        }
    }
}
