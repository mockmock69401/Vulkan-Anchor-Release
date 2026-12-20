package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.render.ShaderColours.Colour;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

/** 2026-11-25 (NightfallCraft's custom dimensions): DimensionSkies. */
class DimensionSkiesTest {
    @Test
    void theUsersDimensionsHaveTheirLooks() {
        assertSame(DimensionSkies.PURPLE, DimensionSkies.look("epicfight_arachne:arachne_nest"));
        assertSame(DimensionSkies.YELLOW, DimensionSkies.look("epicfight_leonidas:rockwind_ruins"));
        assertSame(DimensionSkies.DARK_RED, DimensionSkies.look("mimic:the_lethean_sea"));
        assertSame(DimensionSkies.BLACK, DimensionSkies.look("wraithon:sanctum_of_the_wraithon"));
        assertSame(DimensionSkies.BLACK, DimensionSkies.look("pbf1:sanctum_of_the_battle1"));
        assertNull(DimensionSkies.look("minecraft:overworld"));
        assertNull(DimensionSkies.look(null));
        //: every look starts from Horror
        for (DimensionSkies.Look l : java.util.List.of(DimensionSkies.PURPLE, DimensionSkies.YELLOW, DimensionSkies.DARK_RED, DimensionSkies.BLACK))
            assertEquals(ColourPresets.HORROR, l.palette());
        //2026-12-12: Mine Cells' dimensions in Dead Cells' looks (from the Default palette)
        assertSame(DimensionSkies.DEAD_CELLS_PRISON, DimensionSkies.look("minecells:prison"));
        assertSame(DimensionSkies.DEAD_CELLS_RAMPARTS, DimensionSkies.look("minecells:ramparts"));
        assertTrue(DimensionSkies.DEAD_CELLS_PRISON.ownFog(), "the Prison's thick fog is drawn as haze");
        assertFalse(DimensionSkies.DEAD_CELLS_RAMPARTS.ownFog());
        assertFalse(DimensionSkies.PURPLE.ownFog());
    }

    /** Whatever palette the player chose, the dimension shows the same; the saved settings are not touched. */
    @Test
    void theSameWhateverThePalette() {
        for (int level : new int[]{ColourPresets.DEFAULT, ColourPresets.ANIME, ColourPresets.HORROR}) {
            VisualsConfig saved = new VisualsConfig();
            ColourPresets.apply(saved, level);
            int[] before = saved.colours();
            VisualsConfig shown = DimensionSkies.apply(saved, DimensionSkies.PURPLE);
            assertNotSame(saved, shown);
            assertArrayEquals(before, saved.colours());
            assertEquals(level, saved.colourPreset);
            assertEquals(ColourPresets.HORROR, shown.colourPreset);
            assertEquals(0x8E6AA8, shown.colour(Colour.DAY_SKY));
            assertEquals(ColourPresets.value(Colour.NIGHT_SKY, ColourPresets.HORROR), shown.colour(Colour.NIGHT_SKY));
        }
        VisualsConfig saved = new VisualsConfig();
        assertSame(saved, DimensionSkies.apply(saved, null));
    }

    /** The sky colours grade as named: purple (blue over green), dark red (red well over the rest), near black. */
    @Test
    void theColoursAreTheOnesNamed() {
        int purple = DimensionSkies.PURPLE.colours().get(Colour.DAY_SKY);
        assertTrue(((purple >> 16) & 0xFF) > ((purple >> 8) & 0xFF) && (purple & 0xFF) > ((purple >> 8) & 0xFF) + 40);
        int red = DimensionSkies.DARK_RED.colours().get(Colour.DAY_SKY);
        assertTrue(((red >> 16) & 0xFF) > 2 * ((red >> 8) & 0xFF) && ((red >> 16) & 0xFF) < 0xA0);
        int black = DimensionSkies.BLACK.colours().get(Colour.DAY_SKY);
        assertTrue(((black >> 16) & 0xFF) < 0x40 && ((black >> 16) & 0xFF) > ((black >> 8) & 0xFF));
        assertTrue(DimensionSkies.YELLOW.colours().isEmpty());
    }

    /**: the overworld's sky is drawn where there is sky light and not the End's effects, or where listed. */
    @Test
    void whereTheOverworldsSkyIsDrawn() {
        assertTrue(DimensionSkies.skyLit("minecraft:overworld", true, false));
        assertFalse(DimensionSkies.skyLit("minecraft:the_nether", false, false));
        assertFalse(DimensionSkies.skyLit("minecraft:the_end", false, true));
        assertFalse(DimensionSkies.skyLit("cataclysm_dimension:cataclysm_bastion_lost", true, true));
        assertTrue(DimensionSkies.skyLit("cataclysm_dimension:cataclysm_eternal_frosthold", false, false));
        //2026-12-12: Mine Cells' Black Bridge (the overworld's effects at night, no sky light); its Prison keeps its fog (no sky)
        assertTrue(DimensionSkies.skyLit("minecells:black_bridge", false, false));
        assertTrue(DimensionSkies.skyLit("epicfight_arachne:arachne_nest", true, false));
    }

    /** 2026-12-12: Mine Cells' Black Bridge in Dead Cells' Black Bridge's look: its colours and settings on the copy only. */
    @Test
    void theBlackBridgeTakesDeadCellsLook() {
        assertSame(DimensionSkies.DEAD_CELLS_BRIDGE, DimensionSkies.look("minecells:black_bridge"));
        VisualsConfig saved = new VisualsConfig();
        saved.moonSize = 80;
        saved.moonlight = 20;
        VisualsConfig shown = DimensionSkies.apply(saved, DimensionSkies.DEAD_CELLS_BRIDGE);
        assertEquals(CelestialUniforms.MOON_SIZE_MAX, shown.moonSize);
        assertEquals(0.112f, WaterMath.MOON_ROUND_RADIUS * shown.moonSize / 100, 0.002f, "as big as before the moon's default shrank");
        assertEquals(100, shown.moonlight);
        assertEquals(0xFFB840, shown.colour(Colour.MOON) & 0xFFFFFF);
        assertEquals(0x3F6CC8, shown.colour(Colour.NIGHT_SKY) & 0xFFFFFF);
        assertEquals(80, saved.moonSize, "the saved settings are not touched");
        assertEquals(20, saved.moonlight);
        assertNull(DimensionSkies.PURPLE.settings(), "the other looks change colours only");
    }

    @Test
    void aCopyHasEverySetting() throws IllegalAccessException {
        VisualsConfig c = new VisualsConfig();
        c.bloomStrength = 77;
        c.colourDaySky = 0x123456;
        c.enabled = !c.enabled;
        VisualsConfig copy = c.copy();
        for (Field f : VisualsConfig.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            assertEquals(f.get(c), f.get(copy), f.getName());
        }
    }
}
