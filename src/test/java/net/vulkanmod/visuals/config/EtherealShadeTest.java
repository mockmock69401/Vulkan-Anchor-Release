package net.vulkanmod.visuals.config;

import net.vulkanmod.visuals.render.CloudMath;
import net.vulkanmod.visuals.render.PostProcessSettings;
import net.vulkanmod.visuals.render.ShaderColours.Colour;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-20: Ethereal's shade is a brighter blue-violet, by its shade
 * light colour and the shade brightness, and its snow sparkles (SnowSparkleTest); the other palettes' are as they were, and a file saved on Ethereal before takes it.
 */
class EtherealShadeTest {
    private static final int OLD_SHADE = 0xE0E4FF;

    /** A file as revisions 27 to 32 saved it on the palette: its old shade, tone (to 31) and clouds (27 and 28), no shade brightness. */
    private static VisualsConfig before33(int revision) {
        VisualsConfig c = new VisualsConfig();
        ColourPresets.apply(c, ColourPresets.ANIME);
        c.setColour(Colour.SHADE_LIGHT, OLD_SHADE);
        if (revision < 32) {
            c.exposure = 110;
            c.toneStrength = 70;
        }
        if (revision < 29) c.cloudStyle = CloudMath.STYLE_REALISTIC;
        return c;
    }

    private static VisualsConfig read(Path dir, VisualsConfig c, int revision) throws Exception {
        Path f = dir.resolve("shade-" + revision + ".json");
        c.write(f);
        OldFile.age(f, revision);
        if (revision < 33) {
            String json = Files.readString(f), old = json.replaceAll("\\s*\"(shadeBrightness|snowSparkle|foliageLight)\": \\d+,", "");
            assertNotEquals(json, old, "the field a file before 33 does not have");
            Files.writeString(f, old);
        }
        return VisualsConfig.read(f);
    }

    @Test
    void onlyEtherealsShadeIsBrighter() {
        assertEquals(0xB4C0FF, ColourPresets.value(Colour.SHADE_LIGHT, ColourPresets.ANIME));
        assertEquals(210, ColourPresets.look("shade_brightness", ColourPresets.ANIME));
        assertEquals(100, ColourPresets.look("shade_brightness", ColourPresets.DEFAULT));
        assertEquals(100, ColourPresets.look("shade_brightness", ColourPresets.HORROR));
        assertEquals(100, new VisualsConfig().shadeBrightness);
        assertEquals(210, VisualsConfig.defaults().shadeBrightness);
    }

    @Test
    void aFileOnEtherealTakesTheNewShadeAndStaysOnIt(@TempDir Path dir) throws Exception {
        for (int revision = 27; revision <= 32; revision++) {
            VisualsConfig read = read(dir, before33(revision), revision);
            String what = "revision " + revision;
            assertEquals(ColourPresets.ANIME, read.colourPreset, what);
            assertEquals(0xB4C0FF, read.colour(Colour.SHADE_LIGHT), what);
            assertEquals(210, read.shadeBrightness, what);
            assertEquals(100, read.snowSparkle, what);
            assertEquals(100, read.foliageLight, what);
            assertEquals(ColourPresets.look("exposure", ColourPresets.ANIME), read.exposure, what);
            assertEquals(CloudMath.STYLE_ANIME, read.cloudStyle, what);
            assertEquals(VisualsConfig.currentRevision(), read.revision, what);
        }
    }

    @Test
    void aFileChangedByHandKeepsItsShade(@TempDir Path dir) throws Exception {
        VisualsConfig saturation = before33(32);
        saturation.saturation = 130;
        VisualsConfig water = before33(32);
        water.setColour(Colour.WATER, 0x123456);
        VisualsConfig clouds = before33(32);
        clouds.cloudStyle = CloudMath.STYLE_VANILLA;
        for (VisualsConfig own : new VisualsConfig[]{saturation, water, clouds}) {
            for (int preset : new int[]{ColourPresets.ANIME, ColourPresets.CUSTOM}) {
                own.colourPreset = preset;
                VisualsConfig read = read(dir, own, 32);
                assertEquals(ColourPresets.CUSTOM, read.colourPreset);
                assertEquals(OLD_SHADE, read.colour(Colour.SHADE_LIGHT));
                assertEquals(100, read.shadeBrightness);
                assertEquals(0, read.snowSparkle);
                assertEquals(0, read.foliageLight);
            }
        }
        //Picked by hand now, at the current revision
        VisualsConfig now = read(dir, before33(32), VisualsConfig.currentRevision());
        assertEquals(OLD_SHADE, now.colour(Colour.SHADE_LIGHT));
    }

    @Test
    void theOtherPalettesFilesKeepTheirs(@TempDir Path dir) throws Exception {
        for (int level : new int[]{ColourPresets.DEFAULT, ColourPresets.HORROR}) {
            VisualsConfig c = new VisualsConfig();
            ColourPresets.apply(c, level);
            VisualsConfig read = read(dir, c, 32);
            assertEquals(level, read.colourPreset);
            assertEquals(ColourPresets.value(Colour.SHADE_LIGHT, level), read.colour(Colour.SHADE_LIGHT));
            assertEquals(100, read.shadeBrightness);
        }
    }

    @Test
    void theRendererTakesItWithinTheScreensRange() {
        VisualsConfig c = new VisualsConfig();
        assertEquals(1, PostProcessSettings.from(c).shadeBrightness(), 0);
        c.shadeBrightness = 210;
        assertEquals(2.1f, PostProcessSettings.from(c).shadeBrightness(), 1e-6f);
        c.shadeBrightness = 100000;
        assertEquals(VisualsOptionLayout.SHADE_BRIGHTNESS_MAX / 100f, PostProcessSettings.from(c).shadeBrightness(), 1e-6f);
    }
}
