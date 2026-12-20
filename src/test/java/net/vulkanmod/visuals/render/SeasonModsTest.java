package net.vulkanmod.visuals.render;

import com.teamtea.eclipticseasons.api.EclipticSeasonsApi;
import io.github.lucaargolo.seasons.FabricSeasons;
import org.junit.jupiter.api.Test;
import sereneseasons.api.season.SeasonHelper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-20: the season mods' seasons through reflection, against stand-ins of their APIs (src/test: sereneseasons, io.github..., com.teamtea...). */
class SeasonModsTest {
    private static final Object LEVEL = new Object();

    private static SeasonMods.Source source(String name) {
        return SeasonMods.find(SeasonModsTest.class.getClassLoader()).stream().filter(s -> s.name().equals(name)).findFirst().orElseThrow();
    }

    private static float declination(double share) {
        return SunOrbit.declination(37.6f, SeasonTerrain.calendar(share));
    }

    @Test
    void sereneSeasonsYearBeginsWithEarlySpring() throws Exception {
        SeasonMods.Source s = source("Serene Seasons");
        int sub = SeasonHelper.year / 12;
        SeasonHelper.ticks = 4 * sub + sub / 2;//the middle of mid summer
        assertEquals(SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
        SeasonHelper.ticks = 10 * sub + sub / 2;//of mid winter
        assertEquals(-SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
        SeasonHelper.ticks = sub + sub / 2;//of mid spring
        assertEquals(0, declination(s.yearShare(LEVEL)), 1e-3f);
        assertTrue(Double.isNaN(s.yearShare(null)), "no state, no season");
    }

    /** Its tropical biomes are in summer all year, the land snow falls on in winter (tropical first, as Sunlit's scripts have it). */
    @Test
    void sereneSeasonsLandHasItsOwnSeason() throws Exception {
        SeasonMods.Source s = source("Serene Seasons");
        assertTrue(s.hasTerrain());
        assertEquals(1, s.terrain("tropical", false));
        assertEquals(1, s.terrain("tropical", true));
        assertEquals(-1, s.terrain("taiga", true));
        assertTrue(Float.isNaN(s.terrain("plains", false)), "the calendar's");
        assertTrue(!source("Fabric Seasons").hasTerrain());
    }

    @Test
    void fabricSeasonsMoveThroughTheSeason() throws Exception {
        SeasonMods.Source s = source("Fabric Seasons");
        FabricSeasons.season = FabricSeasons.Season.SUMMER;
        FabricSeasons.left = 500;
        assertEquals(SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
        FabricSeasons.left = 1000;
        double start = s.yearShare(LEVEL);
        assertEquals(0.25, start, 1e-9);
        FabricSeasons.season = FabricSeasons.Season.WINTER;
        FabricSeasons.left = Long.MAX_VALUE;//a locked season
        assertEquals(-SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
    }

    @Test
    void eclipticSeasonsGoByTheSolarTerm() throws Exception {
        SeasonMods.Source s = source("Ecliptic Seasons");
        EclipticSeasonsApi.Holder.day = 0;
        EclipticSeasonsApi.Holder.term = EclipticSeasonsApi.SolarTerm.T9;//the summer solstice
        assertEquals(SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
        EclipticSeasonsApi.Holder.term = EclipticSeasonsApi.SolarTerm.T3;//the spring equinox
        assertEquals(0, declination(s.yearShare(LEVEL)), 1e-3f);
        EclipticSeasonsApi.Holder.term = EclipticSeasonsApi.SolarTerm.T21;//the winter solstice
        assertEquals(-SunOrbit.TILT, declination(s.yearShare(LEVEL)), 1e-3f);
        EclipticSeasonsApi.Holder.term = EclipticSeasonsApi.SolarTerm.NONE;
        assertTrue(Double.isNaN(s.yearShare(LEVEL)), "a dimension without seasons");
    }

    @Test
    void withoutASeasonModNothingIsFound() {
        ClassLoader none = new ClassLoader(null) {
        };
        assertEquals(List.of(), SeasonMods.find(none));
    }

    /** A mod whose API throws is dropped, the next one answers; the last one gone, there is no season, and never an exception. */
    @Test
    void aBrokenModIsLeftAlone() {
        SeasonHelper.broken = true;
        try {
            assertThrows(java.lang.reflect.InvocationTargetException.class, () -> source("Serene Seasons").yearShare(LEVEL));
            EclipticSeasonsApi.Holder.term = null;
            double share = SeasonMods.yearShare(LEVEL);
            assertTrue(Double.isNaN(share) || share >= 0 && share < 1);
        } finally {
            SeasonHelper.broken = false;
            EclipticSeasonsApi.Holder.term = EclipticSeasonsApi.SolarTerm.T9;
        }
    }
}
