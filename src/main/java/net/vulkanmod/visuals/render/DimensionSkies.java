package net.vulkanmod.visuals.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.vulkanmod.visuals.config.ColourPresets;
import net.vulkanmod.visuals.config.VisualsConfig;
import net.vulkanmod.visuals.render.ShaderColours.Colour;
import net.vulkanmod.visuals.vk.VkFrames;

import java.util.Map;

/**
 * 2026-11-25: a few modded dimensions
 * take a sky of their own, whatever colour palette the player chose. Each such dimension's look is a palette (ColourPresets) with some of
 * its colours changed; while the player is in it the renderer reads a copy of the settings with that look applied (current), and the
 * saved settings are not touched.
 * <ul>
 * <li>Arachne's nest (Epic Fight: Arachne): Horror's palette, its sepia
 * sky, sun glow, fog, clouds and light turned purple.</li>
 * <li>Rockwind Ruins (Epic Fight: Leonidas): Horror's palette as it is (its noon is a
 * sepia-amber).</li>
 * <li>The Lethean Sea (Mimic): Horror's palette turned a dark blood red.</li>
 * <li>The Sanctum of the Wraithon (Wraithon) and the Sanctum of the Battle 1 (pbf1): Horror's palette
 * turned near black with a faint dark red.</li>
 * </ul>
 * Every one of them has a fixed noon (their dimension types' fixed_time 6000), so the day's colours are the ones that show.
 */
public final class DimensionSkies {
    /**
     * A dimension's look: the palette (a ColourPresets level) it starts from, the colours it changes and (2026-12-12) the settings it
     * changes (null: none), all on the renderer's copy only (the saved settings and a shader pack never see them).
     */
    public record Look(int palette, Map<Colour, Integer> colours, java.util.function.Consumer<VisualsConfig> settings, boolean ownFog,
                       float ambient) {
        public Look(int palette, Map<Colour, Integer> colours) {
            this(palette, colours, null, false, 0);
        }

        public Look(int palette, Map<Colour, Integer> colours, java.util.function.Consumer<VisualsConfig> settings) {
            this(palette, colours, settings, false, 0);
        }

        public Look(int palette, Map<Colour, Integer> colours, java.util.function.Consumer<VisualsConfig> settings, boolean ownFog) {
            this(palette, colours, settings, ownFog, 0);
        }
    }

    /**
     * 2026-12-13: the lightmap's brightness at a light level in the
     * camera's dimension, its ambient light raised to the look's (Look.ambient; vanilla's LightTexture.getBrightness lerps from the
     * dimension type's ambient, the Nether's 0.1, Mine Cells' 0). Only the client's lightmap reads it (LightTextureVisualsMixin), and only
     * while the visuals post-process runs; mob spawning and the server's light keep the dimension's own.
     */
    public static float lightmapBrightness(net.minecraft.world.level.dimension.DimensionType type, int level, float vanilla) {
        try {
            ClientLevel l = Minecraft.getInstance().level;
            Look look = l == null ? null : look(l.dimension().location().toString());
            if (look == null || !(look.ambient() > type.ambientLight())) return vanilla;
            if (!PostProcessSettings.from(current()).enabled()) return vanilla;
            float f = level / 15.0F;
            float g = f / (4.0F - 3.0F * f);
            return look.ambient() + (1 - look.ambient()) * g;
        } catch (RuntimeException e) {
            return vanilla;
        }
    }

    static final Look PURPLE = new Look(ColourPresets.HORROR, Map.of(Colour.DAY_SKY, 0x8E6AA8, Colour.SUN_GLOW, 0xD49CFF, Colour.FOG, 0x8A7EA2,
            Colour.CLOUDS, 0xA898B4, Colour.SUNLIGHT, 0xD8A8FF, Colour.SHADE_LIGHT, 0x8C7AA6));
    static final Look YELLOW = new Look(ColourPresets.HORROR, Map.of());
    static final Look DARK_RED = new Look(ColourPresets.HORROR, Map.of(Colour.DAY_SKY, 0x7A2620, Colour.SUN_GLOW, 0xE0503A, Colour.FOG, 0x6A3430,
            Colour.CLOUDS, 0x8E5A52, Colour.SUNLIGHT, 0xFF7A5A, Colour.SHADE_LIGHT, 0x8A5048));
    static final Look BLACK = new Look(ColourPresets.HORROR, Map.of(Colour.DAY_SKY, 0x2A1010, Colour.SUN_GLOW, 0x7A2A20, Colour.FOG, 0x2A1A1A,
            Colour.CLOUDS, 0x4A3634, Colour.SUNLIGHT, 0xC07060, Colour.SHADE_LIGHT, 0x5A4040));

    /**
     * 2026-12-12, Mine Cells' Black Bridge: the Default palette's look under a bright blue
     * night and blue haze, a golden moon at the largest size and its strongest light, and the low pink glow of the picture's water
     * (the sunset colour, which lights the horizon after dusk: the dimension's fixed time is 13500).
     */
    /** 2026-12-13: the ambient light (Look.ambient) of the Dead Cells looks: the walls in shadow show, as the pictures' do. */
    static final float AMBIENT_DEAD_CELLS = 0.25f;

    static final Look DEAD_CELLS_BRIDGE = new Look(ColourPresets.DEFAULT, Map.of(Colour.NIGHT_SKY, 0x3F6CC8, Colour.FOG, 0x7E9EDA,
            Colour.CLOUDS, 0x8CA4D2, Colour.MOON, 0xFFB840, Colour.STARS, 0xC8DAFF, Colour.SUNSET, 0xE890B0, Colour.SHADE_LIGHT, 0x9AB2E2,
            Colour.WATER, 0xB87898), c -> {
        //the walls stand in layers of blue haze, brighter than an overworld night (the dimension has no sky light)
        c.moonSize = CelestialUniforms.MOON_SIZE_MAX;
        c.moonlight = PostProcessSettings.STRENGTH_MAX;
        //2026-12-13: 140 and 90 left the floor in the walls' moon shadow near black
        c.exposure = 190;
        c.fogStrength = 110;
        c.distanceHaze = 160;
        //a bright sky with few stars (the picture's sky is a blue wash)
        c.starCount = 40;
        c.starBrightness = 60;
        //the picture's colours are vivid: a deep blue and a gold moon
        c.saturation = 125;
    }, false, AMBIENT_DEAD_CELLS);

    /**
     * 2026-12-12, Mine Cells' Prison: its effects ("minecells:foggy") ask for vanilla's thick fog everywhere, which the
     * post-process took for a fog covering everything (as blindness or lava) and so drew nothing of its own; ownFog draws it as the
     * atmosphere's haze instead. A teal sky over a blue-violet haze below, a pale yellow light (the fixed morning, 650), purple-blue shade.
     */
    static final Look DEAD_CELLS_PRISON = new Look(ColourPresets.DEFAULT, Map.of(Colour.DAY_SKY, 0x5EC4B4, Colour.SUNRISE, 0xD8EDB8,
            Colour.SUN_GLOW, 0xF4F0C6, Colour.FOG, 0x6670C4, Colour.CLOUDS, 0xA6DCCF, Colour.SUNLIGHT, 0xEAF2D4, Colour.SHADE_LIGHT, 0x8C88D6,
            Colour.CAVE, 0xB8B4F0), c -> {
        c.fogStrength = 130;
        c.distanceHaze = 180;
        c.saturation = 118;
        //2026-12-13: the picture's quarters are bright
        c.exposure = 150;
    }, true, AMBIENT_DEAD_CELLS);

    /**
     * 2026-12-12, Mine Cells' Ramparts: the
     * dimension's fixed sunset (12000) in a golden haze: a yellow-orange sky, sun glow and fog, warm light and warm shade.
     */
    static final Look DEAD_CELLS_RAMPARTS = new Look(ColourPresets.DEFAULT, Map.of(Colour.DAY_SKY, 0xF2B45C, Colour.SUNSET, 0xFFB648,
            Colour.SUN_GLOW, 0xFFE08C, Colour.FOG, 0xF4BA62, Colour.CLOUDS, 0xFFD69E, Colour.SUNLIGHT, 0xFFC56C, Colour.SHADE_LIGHT, 0xD08A5C),
            c -> {
                c.distanceHaze = 160;
                c.fogStrength = 80;
                c.saturation = 118;
            });

    /** The looks by dimension id. */
    static final Map<String, Look> LOOKS = Map.of(
            "epicfight_arachne:arachne_nest", PURPLE,
            "epicfight_leonidas:rockwind_ruins", YELLOW,
            "mimic:the_lethean_sea", DARK_RED,
            "wraithon:sanctum_of_the_wraithon", BLACK,
            "pbf1:sanctum_of_the_battle1", BLACK,
            "minecells:black_bridge", DEAD_CELLS_BRIDGE,
            "minecells:prison", DEAD_CELLS_PRISON,
            "minecells:ramparts", DEAD_CELLS_RAMPARTS);

    /**
     * The dimensions without sky light that draw the overworld's sky all the same. Cataclysm's Eternal Frosthold: the overworld's effects at a fixed midnight under a ceiling, so it shows the overworld's night.
     * 2026-12-12, Mine Cells' Black Bridge: effects "minecraft:empty", which vanilla does not
     * know and answers with the overworld's, at a fixed night (13500) without sky light.
     */
    static final java.util.Set<String> SKY_WITHOUT_SKY_LIGHT = java.util.Set.of("cataclysm_dimension:cataclysm_eternal_frosthold",
            "minecells:black_bridge");

    private static VisualsConfig base;
    private static Look baseLook;
    private static long baseSerial = Long.MIN_VALUE;
    private static VisualsConfig shown;

    private DimensionSkies() {
    }

    /** The look of the dimension with this id, or null for one that keeps the player's palette. */
    public static Look look(String dimension) {
        return dimension == null ? null : LOOKS.get(dimension);
    }

    /**
     * Whether the overworld's sky (the atmosphere, the sun and moon, the far clouds) is drawn in a dimension with this id: one with sky
     * light, unless its effects are the End's (Cataclysm's Bastion Lost has sky light and the End's effects:; it showed the overworld's blue sky), or one in SKY_WITHOUT_SKY_LIGHT.
     */
    public static boolean skyLit(String dimension, boolean hasSkyLight, boolean endEffects) {
        return (hasSkyLight && !endEffects) || (dimension != null && SKY_WITHOUT_SKY_LIGHT.contains(dimension));
    }

    /** skyLit for level (none for null; a failure, a modded level, reads its own sky light). */
    public static boolean skyLit(ClientLevel level) {
        if (level == null) return false;
        try {
            return skyLit(level.dimension().location().toString(), level.dimensionType().hasSkyLight(),
                    level.effects().skyType() == net.minecraft.client.renderer.DimensionSpecialEffects.SkyType.END);
        } catch (RuntimeException e) {
            return level.dimensionType().hasSkyLight();
        }
    }

    /**
     * 2026-12-12: fog as it is, or with its end past the render distance when the camera's dimension draws its thick fog as haze
     * (Look.ownFog) and nothing else fogs the view (no fluid around the camera, no blindness or darkness).
     * 2026-12-13: the End with its own sky drawn (DimensionUniforms.endSkyDrawn) too.
     * BetterEnd's biomes have a fog density of their own (Foggy Mushroomland 3, Umbrella Jungle 2.3, Amber Land 2), which BCLib turns
     * into a fog end short of the render distance; the post-process took that for a fog covering everything and drew none of its sky,
     * so BetterEnd's (its nebulae and its biome's fog) showed in those biomes. The End sky and its haze take the biome's colour instead
     * (EndBiomeTint).
     */
    public static net.vulkanmod.visuals.render.FogParameters sceneFog(net.vulkanmod.visuals.render.FogParameters fog) {
        try {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            Look look = level == null ? null : look(level.dimension().location().toString());
            if ((look == null || !look.ownFog()) && !DimensionUniforms.endSkyDrawn(level)) return fog;
            if (mc.gameRenderer.getMainCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) return fog;
            if (mc.player != null && (mc.player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
                    || mc.player.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return fog;
            return new net.vulkanmod.visuals.render.FogParameters(fog.red(), fog.green(), fog.blue(), fog.alpha(), fog.environmentalStart(),
                    Float.MAX_VALUE, fog.renderStart(), fog.renderEnd());
        } catch (RuntimeException e) {
            return fog;
        }
    }

    /** A copy of config with look's palette and colours (config itself when look is null). */
    public static VisualsConfig apply(VisualsConfig config, Look look) {
        if (look == null || config == null) return config;
        VisualsConfig c = config.copy();
        ColourPresets.apply(c, look.palette());
        for (Map.Entry<Colour, Integer> e : look.colours().entrySet()) c.setColour(e.getKey(), e.getValue());
        if (look.settings() != null) look.settings().accept(c);
        return c;
    }

    /**
     * The settings the renderer draws this frame with: the saved ones, or in a dimension with a look of its own a copy with it applied
     * (made again each frame, so a setting changed meanwhile shows). A failure (a modded level) gives the saved ones.
     */
    public static VisualsConfig current() {
        VisualsConfig c = VisualsConfig.get();
        Look look;
        try {
            ClientLevel level = Minecraft.getInstance().level;
            look = level == null ? null : look(level.dimension().location().toString());
        } catch (RuntimeException e) {
            look = null;
        }
        if (look == null || c == null) return c;
        long serial = VkFrames.serial();
        if (shown == null || c != base || look != baseLook || serial != baseSerial) {
            shown = apply(c, look);
            base = c;
            baseLook = look;
            baseSerial = serial;
        }
        return shown;
    }
}
