package net.vulkanmod.config.gui;

import net.vulkanmod.config.gui.render.GuiRenderer;
import net.vulkanmod.config.gui.util.VTheme;
import net.vulkanmod.visuals.config.ColourPresets;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-15: each palette's selector backdrop, its contrast with the text and marks on it (WCAG 2), its rounded
 * corners, and where it is set; the palettes' names (Lighthouse, Ethereal, Insomnia, in English in both languages).
 */
class PaletteBackdropTest {
    private static double channel(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int rgb) {
        return 0.2126 * channel(rgb >> 16 & 0xFF) + 0.7152 * channel(rgb >> 8 & 0xFF) + 0.0722 * channel(rgb & 0xFF);
    }

    static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    /** fg (with its alpha) over the opaque bg. */
    private static int over(int fg, int bg) {
        return VTheme.mix(bg | 0xFF000000, fg | 0xFF000000, ((fg >>> 24) & 0xFF) / 255f);
    }

    @Test
    void everyPaletteHasABackdropAndTheTextReadsOnEveryPointOfIt() {
        assertEquals(ColourPresets.CUSTOM + 1, VTheme.PALETTE_BACKDROPS.length, "Lighthouse, Ethereal, Insomnia, Custom");
        for (int[] g : VTheme.PALETTE_BACKDROPS) {
            assertEquals(0xFF, g[0] >>> 24);
            assertEquals(0xFF, g[1] >>> 24);
            for (int i = 0; i <= 10; i++) {
                int bg = VTheme.mix(g[0], g[1], i / 10f);
                assertTrue(contrast(VTheme.FG, bg) >= 4.5, "the value text, AA: " + contrast(VTheme.FG, bg));
                int mark = over(VTheme.alpha(VTheme.FG, VTheme.BACKDROP_MARK_ALPHA), bg);
                assertTrue(contrast(mark, bg) >= 3.0, "the other places' marks, non-text 3:1: " + contrast(mark, bg));
            }
        }
        //The palettes tell apart at a glance: no two start alike
        for (int a = 0; a < VTheme.PALETTE_BACKDROPS.length; a++) {
            for (int b = a + 1; b < VTheme.PALETTE_BACKDROPS.length; b++) {
                assertNotEquals(VTheme.PALETTE_BACKDROPS[a][1], VTheme.PALETTE_BACKDROPS[b][1]);
            }
        }
    }

    @Test
    void theCornersAreRoundedSlightly() {
        assertTrue(VTheme.RADIUS_SM > 0 && VTheme.RADIUS_SM <= 4);
        assertTrue(GuiRenderer.cornerInset(0, VTheme.RADIUS_SM) > 0, "the outermost column is cut");
        assertEquals(0, GuiRenderer.cornerInset(VTheme.RADIUS_SM, VTheme.RADIUS_SM), "past the corner, full height");
        for (int dx = 1; dx < VTheme.RADIUS_SM; dx++) {
            assertTrue(GuiRenderer.cornerInset(dx, VTheme.RADIUS_SM) <= GuiRenderer.cornerInset(dx - 1, VTheme.RADIUS_SM));
        }
    }

    @Test
    void theColourPaletteSelectorTakesItAndTheNamesAreEnglishInBothLanguages() throws Exception {
        String page = Files.readString(Path.of("src/main/java/net/vulkanmod/visuals/config/VisualsSettingsPage.java"));
        assertTrue(page.contains("item.key().equals(VisualsOptionLayout.COLOUR_PRESET) && o instanceof CyclingOption<?> cycling"));
        String widget = Files.readString(Path.of("src/main/java/net/vulkanmod/config/gui/widget/CyclingOptionWidget.java"));
        assertTrue(widget.contains("GuiRenderer.roundedGradientH("), "a gradient, no border drawn");
        for (String lang : new String[]{"en_us", "ko_kr"}) {
            String s = Files.readString(Path.of("src/main/resources/assets/vulkanmod/lang/" + lang + ".json"));
            assertTrue(s.contains("\"vulkanmod.visuals.colour_preset.0\": \"Lighthouse\""), lang);
            assertTrue(s.contains("\"vulkanmod.visuals.colour_preset.1\": \"Ethereal\""), lang);
            assertTrue(s.contains("\"vulkanmod.visuals.colour_preset.2\": \"Insomnia\""), lang);
        }
    }
}
