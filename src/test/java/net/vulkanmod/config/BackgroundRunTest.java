package net.vulkanmod.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-12-13: test runs (-Dvulkanmod.dev.background=true) leave the focus and the mouse to the user. */
class BackgroundRunTest {
    @Test
    void aBackgroundRunTakesNeitherFocusNorMouse() throws Exception {
        assertEquals("vulkanmod.dev.background", BackgroundRun.PROPERTY);
        assertFalse(BackgroundRun.enabled(), "off unless the harness sets it");
        String window = Files.readString(Path.of("src/main/java/net/vulkanmod/mixin/window/WindowMixin.java"));
        assertTrue(window.contains("GLFW.glfwWindowHint(GLFW_FOCUS_ON_SHOW, GLFW_FALSE);"));
        assertTrue(window.contains("GLFW.glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);"));
        String mouse = Files.readString(Path.of("src/main/java/net/vulkanmod/mixin/window/MouseHandlerBackgroundM.java"));
        assertTrue(mouse.contains("@Inject(method = \"grabMouse\", at = @At(\"HEAD\"), cancellable = true)"));
        assertTrue(Files.readString(Path.of("src/main/resources/vulkanmod.mixins.json")).contains("\"window.MouseHandlerBackgroundM\""));
    }
}
