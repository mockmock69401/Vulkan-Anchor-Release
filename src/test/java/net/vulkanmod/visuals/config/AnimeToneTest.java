package net.vulkanmod.visuals.config;

import net.vulkanmod.visuals.render.PostMath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-19: the Anime palette's exposure and tone curve no longer draw sunlit sand as flat white, and the bloom lays less of the bright sky
 * over the dark places by day.
 */
class AnimeToneTest {
    private static Path saved(Path dir, String name, VisualsConfig c, int revision) throws Exception {
        Path f = dir.resolve(name);
        c.write(f);
        Files.writeString(f, Files.readString(f).replaceAll("\"revision\": \\d+", "\"revision\": " + revision));
        return f;
    }

    private static VisualsConfig animeBefore32() {
        VisualsConfig c = new VisualsConfig();
        ColourPresets.apply(c, ColourPresets.ANIME);
        c.exposure = 110;
        c.toneStrength = 70;
        return c;
    }

    @Test
    void aFileOnAnimeTakesTheNewToneAndStaysOnIt(@TempDir Path dir) throws Exception {
        for (int revision : new int[]{29, 30, 31}) {
            VisualsConfig read = VisualsConfig.read(saved(dir, "anime" + revision + ".json", animeBefore32(), revision));
            assertEquals(ColourPresets.look("exposure", ColourPresets.ANIME), read.exposure, "revision " + revision);
            assertEquals(ColourPresets.look("tone_strength", ColourPresets.ANIME), read.toneStrength, "revision " + revision);
            assertEquals(ColourPresets.ANIME, read.colourPreset, "revision " + revision);
        }
    }

    @Test
    void thePlayersOwnToneStays(@TempDir Path dir) throws Exception {
        VisualsConfig own = animeBefore32();
        own.exposure = 125;
        VisualsConfig read = VisualsConfig.read(saved(dir, "own.json", own, 31));
        assertEquals(125, read.exposure);
        assertEquals(70, read.toneStrength);
        //Picked by hand now, at the current revision
        VisualsConfig now = VisualsConfig.read(saved(dir, "now.json", animeBefore32(), VisualsConfig.currentRevision()));
        assertEquals(110, now.exposure);
    }

    @Test
    void theBloomIsFullAtNightAndLessByDay() {
        assertEquals(1, PostMath.bloomDay(-1), 0);
        assertEquals(1, PostMath.bloomDay(PostMath.BLOOM_SUN_LOW), 0);
        assertEquals(PostMath.BLOOM_DAY, PostMath.bloomDay(1), 1e-6f);
        for (float h = -1; h < 1; h += 0.05f) assertTrue(PostMath.bloomDay(h + 0.05f) <= PostMath.bloomDay(h) + 1e-6f);
    }
}
