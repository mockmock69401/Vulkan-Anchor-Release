package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.render.ShaderColours.Colour;
import net.vulkanmod.visuals.vk.shader.ShaderFiles;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 2026-12-15: soul
 * fire's light in its own colour (soul.glsl and its mirror SoulMath, SoulLights' sources and slots, the composite's use, the Soul Light
 * colour in the palettes and in an older settings file), and the cave tint leaving a torch its colour near it (palettelight.glsl).
 */
class SoulLightTest {
    private static final String SOUL = ShaderFiles.read("post/soul.glsl").replace(String.valueOf((char) 13), "");
    private static final String COPY = ShaderFiles.read("post/scene_copy.comp").replace(String.valueOf((char) 13), "");
    private static final String PALETTE_LIGHT = ShaderFiles.read("post/palettelight.glsl").replace(String.valueOf((char) 13), "");

    private static float glslConst(String src, String name) {
        Matcher m = Pattern.compile("const float " + name + " = ([0-9.]+);").matcher(src);
        assertTrue(m.find(), name);
        return Float.parseFloat(m.group(1));
    }

    @Test
    void theMirrorMatchesTheShader() {
        assertEquals(glslConst(SOUL, "SOUL_SHARE_SPAN"), SoulMath.SOUL_SHARE_SPAN);
        assertEquals(glslConst(SOUL, "SOUL_EDGE"), SoulMath.SOUL_EDGE);
        assertEquals(glslConst(SOUL, "SOUL_LEVEL_LIFT"), SoulMath.SOUL_LEVEL_LIFT);
        assertTrue(SOUL.contains("float expected = level - soulDistance(pos, lo);"));
        assertTrue(SOUL.contains("vec3 d = max(max(lo - pos, pos - (lo + 1.0)), vec3(0.0));"));
    }

    @Test
    void theSoulSourcesLightIsTheirsWhereNoBrighterLightIsNearer() {
        float[] source = {0, 0, 0};
        //Three blocks from a level 10 soul torch, vanilla's block light there is 7: all of it the soul torch's
        assertEquals(1f, SoulMath.soulShare(new float[]{3.5f, 0.5f, 0}, 7, source, 10), 1e-6f);
        //A torch nearer gives that spot 12: none of it
        assertEquals(0f, SoulMath.soulShare(new float[]{3.5f, 0.5f, 0}, 12, source, 10), 1e-6f);
        //Within the share span it fades
        float mid = SoulMath.soulShare(new float[]{3.5f, 0.5f, 0}, 8, source, 10);
        assertTrue(mid > 0 && mid < 1, "level 8 where the soul torch gives 7");
        //Beyond its reach, and on unlit ground, nothing
        assertEquals(0f, SoulMath.soulShare(new float[]{12.5f, 0.5f, 0}, 1, source, 10), 1e-6f);
        assertEquals(0f, SoulMath.soulShare(new float[]{1.5f, 0.5f, 0}, 0, source, 10), 1e-6f);
        //On its own block's faces, the full level
        assertEquals(0f, SoulMath.soulDistance(new float[]{0.5f, 1f, 0.5f}, source), 1e-6f);
    }

    @Test
    void soulSourcesAreSoulFireAndModdedSoulLightsByName() {
        assertTrue(SoulLights.namesSoul("soul_lantern"));
        assertTrue(SoulLights.namesSoul("blue_soul_candle"));
        assertTrue(SoulLights.namesSoul("lights/soul"));
        assertFalse(SoulLights.namesSoul("soulless_lamp"));
        assertFalse(SoulLights.namesSoul("torch"));
    }

    @Test
    void theNearestSourcesAreKept() {
        List<SoulLights.Source> many = new ArrayList<>();
        for (int i = 0; i < SoulLights.MAX_SOURCES + 5; i++) many.add(new SoulLights.Source(30 - i, 0, 0, 10));
        List<SoulLights.Source> kept = SoulLights.nearest(many, 0, 0, 0);
        assertEquals(SoulLights.MAX_SOURCES, kept.size());
        assertEquals(30 - (SoulLights.MAX_SOURCES + 4), kept.get(0).x(), "nearest first");
        assertTrue(kept.stream().allMatch(s -> s.x() <= 30 - 5), "the five farthest left out");
    }

    @Test
    void theCompositeColoursTheSoulShareOfTheBlockLight() {
        assertTrue(COPY.contains("#import <vulkanmod:visuals/post/soul.glsl>"));
        assertTrue(COPY.contains("layout(location = " + SoulLights.SOUL_COLOUR + ") uniform vec4 soulColour;"));
        for (int i = 0; i < SoulLights.MAX_SOURCES; i++) {
            assertTrue(COPY.contains("layout(location = " + (SoulLights.SOUL_FIRST + i) + ") uniform vec4 soulSource" + i + ";"), "source " + i);
        }
        assertTrue(COPY.indexOf("warm = mix(warm, soulColour.rgb") > COPY.indexOf("vec3 warm = blockLightColour.rgb;"));
        assertTrue(COPY.indexOf("warm = mix(warm, soulColour.rgb") < COPY.indexOf("blockShare *= blockLightFactor("));
        //Lifted toward a torch's level before the palette's reach, so a soul torch lights about as far as a torch
        int lift = COPY.indexOf("blockT = min(15.0, blockT + SOUL_LEVEL_LIFT*soulLight);");
        assertTrue(lift > 0 && lift < COPY.indexOf("blockT = lightReachLevel(blockT, caveLight.w);"));
    }

    @Test
    void aHeldSoulLightLightsInTheSoulColour() {
        assertTrue(SOUL.contains("return clamp((held + SOUL_SHARE_SPAN - block)/SOUL_SHARE_SPAN, 0.0, 1.0)*clamp(held/SOUL_EDGE, 0.0, 1.0);"));
        //At night with no block light, a held soul torch's light is all its own; near a brighter placed torch, none of it
        assertEquals(1f, SoulMath.soulHeldShare(8, 0), 1e-6f);
        assertEquals(0f, SoulMath.soulHeldShare(8, 12), 1e-6f);
        assertEquals(0f, SoulMath.soulHeldShare(0, 0), 1e-6f);
        //Fades in at the light's edge
        assertEquals(0.5f, SoulMath.soulHeldShare(1, 0), 1e-6f);
        //The composite takes it where the held light's level is worked out (w 2: HeldLightSystem's soul flag), before the lift
        int held = COPY.indexOf("soulLight = max(soulLight, soulHeldShare(heldLevel, block));");
        assertTrue(held > COPY.indexOf("float heldLevel = heldLevelAt(") && held < COPY.indexOf("blockT = min(15.0, blockT + SOUL_LEVEL_LIFT*soulLight);"));
        assertTrue(COPY.contains("if (heldOrigin.w > 1.5 && soulColour.w > 0.5) {"));
    }

    @Test
    void thePalettesSetTheSoulLight() {
        assertEquals(Colour.SOUL_LIGHT.defaultRgb(), ColourPresets.value(Colour.SOUL_LIGHT, ColourPresets.DEFAULT));
        //Horror: the pale teal of the reference's fluorescent tubes (hue about 186 degrees, a fifth saturation)
        int horror = ColourPresets.value(Colour.SOUL_LIGHT, ColourPresets.HORROR);
        float[] hsb = java.awt.Color.RGBtoHSB(horror >> 16 & 0xFF, horror >> 8 & 0xFF, horror & 0xFF, null);
        assertEquals(186, hsb[0] * 360, 6);
        assertEquals(0.22f, hsb[1], 0.05f);
        assertNotEquals(Colour.SOUL_LIGHT.defaultRgb(), ColourPresets.value(Colour.SOUL_LIGHT, ColourPresets.ANIME));
    }

    /** A file saved before the soul light colour stays on its palette (it takes the palette's), and a Custom file keeps the default. */
    @Test
    void aFileWithoutTheSoulLightStaysOnItsPalette(@TempDir Path dir) throws Exception {
        for (int level : new int[]{ColourPresets.DEFAULT, ColourPresets.ANIME, ColourPresets.HORROR}) {
            VisualsConfig c = new VisualsConfig();
            ColourPresets.apply(c, level);
            c.colourPreset = level;
            Path f = dir.resolve("p" + level + ".json");
            c.write(f);
            Files.writeString(f, Files.readString(f).replaceAll("\\s*\"colourSoulLight\":\\s*\\d+,?", ""));
            VisualsConfig read = VisualsConfig.read(f);
            assertEquals(level, read.colourPreset, "palette " + level);
            assertEquals(ColourPresets.value(Colour.SOUL_LIGHT, level), read.colour(Colour.SOUL_LIGHT));
        }
        VisualsConfig custom = new VisualsConfig();
        ColourPresets.apply(custom, ColourPresets.HORROR);
        custom.setColour(Colour.FOG, 0x123456);
        custom.colourPreset = ColourPresets.CUSTOM;
        Path f = dir.resolve("custom.json");
        custom.write(f);
        Files.writeString(f, Files.readString(f).replaceAll("\\s*\"colourSoulLight\":\\s*\\d+,?", ""));
        assertEquals(Colour.SOUL_LIGHT.defaultRgb(), VisualsConfig.read(f).colour(Colour.SOUL_LIGHT));
    }

    @Test
    void aTorchKeepsItsColourNearItInTheCaveLight() {
        assertEquals(3f, glslConst(PALETTE_LIGHT, "CAVE_CORE_FROM"));
        assertEquals(0.9f, glslConst(PALETTE_LIGHT, "CAVE_CORE_KEEP"));
    }
}
