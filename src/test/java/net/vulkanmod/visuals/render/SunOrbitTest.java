package net.vulkanmod.visuals.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 2026-12-20: the sun's and the moon's path by latitude and season (SunOrbit, LanguageLatitude) and what follows it. */
class SunOrbitTest {
    /** The path of a place in its summer (NaN) or at a share of its year (SeasonMods). */
    private static SunOrbit at(float latitude, double yearShare) {
        return SunOrbit.of(latitude, SunOrbit.declination(latitude, Double.isNaN(yearShare) ? 1 : SeasonTerrain.calendar(yearShare)));
    }

    private static final SunOrbit KOREA = at(37.6f, Double.NaN), KOREA_WINTER = at(37.6f, 0.875), SYDNEY = at(-33.9f, Double.NaN),
            FINLAND = at(60.2f, Double.NaN), QUITO = at(-0.2f, Double.NaN);
    private static final SunOrbit[] ALL = {SunOrbit.VANILLA, KOREA, KOREA_WINTER, SYDNEY, FINLAND, at(60, 0.875), QUITO, at(-60, 0.2)};

    @AfterEach
    void vanilla() {
        SunOrbit.set(SunOrbit.VANILLA);
    }

    private static float degrees(double sine) {
        return (float) Math.toDegrees(Math.asin(sine));
    }

    @Test
    void vanillasPathIsAsItWas() {
        for (float t = 0; t < 1; t += 0.013f) {
            double a = t * 2 * Math.PI;
            assertEquals(new Vector3f((float) -Math.sin(a), (float) Math.cos(a), 0), SunMath.sunDirection(t));
        }
        assertEquals(new Vector3f(0, 0, 1), new Vector3f(SunOrbit.VANILLA.axis()).add(0, 0, 0));
    }

    /** Seoul at the summer solstice: up north of east, 75.8 degrees high in the south, down north of west; in winter low and south of both. */
    @Test
    void koreasSunPassesInTheSouth() {
        Vector3f noon = KOREA.direction(0), rise = KOREA.direction(0.75f), set = KOREA.direction(0.25f);
        assertEquals(75.84f, degrees(noon.y), 0.05f);
        assertEquals(75.84f, KOREA.noonHeight(), 0.05f);
        assertTrue(noon.z > 0 && Math.abs(noon.x) < 1e-5f, "the south");
        assertEquals(0, rise.y, 1e-5f);
        assertTrue(rise.x > 0 && rise.z < 0, "north of east");
        assertEquals(30.1f, degrees(-rise.z), 0.3f);
        assertTrue(set.x < 0 && set.z < 0, "north of west");
        assertEquals(28.96f, degrees(KOREA_WINTER.direction(0).y), 0.05f);
        assertTrue(KOREA_WINTER.direction(0.75f).z > 0, "south of east in winter");
    }

    @Test
    void southOfTheEquatorItPassesInTheNorth() {
        Vector3f noon = SYDNEY.direction(0);
        assertTrue(noon.z < 0, "the north");
        assertEquals(90 - (33.9f - SunOrbit.TILT), degrees(noon.y), 0.05f);
        assertTrue(SYDNEY.direction(0.75f).x > 0 && SYDNEY.direction(0.75f).z > 0, "up in the east, south of it in its summer");
        assertTrue(at(-33.9f, 0.875).direction(0).y < noon.y, "lower in its winter");
    }

    /** On every path the sun is up exactly while vanilla's is, highest at noon, never turns back, and its direction stays a unit's. */
    @Test
    void theGamesDayStays() {
        for (SunOrbit o : ALL) {
            double last = Double.NEGATIVE_INFINITY;
            float noon = o.direction(0).y;
            for (int i = -500; i <= 500; i++) {
                float t = i / 1000f;
                Vector3f d = o.direction(t);
                assertEquals(1, d.length(), 1e-5f);
                assertTrue(d.y <= noon + 1e-5f);
                float vanilla = SunMath.vanillaHeight(t);
                if (Math.abs(vanilla) > 1e-3f) assertEquals(vanilla > 0, d.y > 0, o + " at " + t);
                assertTrue(o.hourAngle(t) > last, o + " turns back at " + t);
                last = o.hourAngle(t);
            }
            assertEquals(0, o.direction(0.1f).distance(o.direction(1.1f)), 1e-4f);
        }
    }

    /** renderSky's turn: local y to the sun, the moon's -y opposite, the quad's x edge along the axis' side; the stars keep their places. */
    @Test
    void vanillasSkyIsTurnedOntoThePath() {
        for (SunOrbit o : ALL) {
            SunOrbit.set(o);
            Vector3f star = null;
            for (float t = 0; t < 1; t += 0.07f) {
                Matrix4f pose = new Matrix4f().rotateY((float) Math.toRadians(-90)).rotate(o.skyTurn(t));
                Vector3f sun = o.direction(t);
                assertEquals(0, pose.transformDirection(new Vector3f(0, 1, 0)).distance(sun), 1e-5f);
                //The quad's x edge is the disc plane's first axis (WaterMath.discPlane), its z edge the path
                Vector3f edge = pose.transformDirection(new Vector3f(1, 0, 0)), off = new Vector3f(sun).add(new Vector3f(edge).mul(0.1f)).normalize();
                assertArrayEquals(new float[]{0.1f, 0}, WaterMath.discPlane(new float[]{off.x, off.y, off.z}, new float[]{sun.x, sun.y, sun.z}), 1e-4f);
                //A star's place: the same in the stars' frame the composite draws in, all day
                Vector3f seen = o.starPose(pose).transformDirection(new Vector3f(0.36f, 0.48f, 0.8f));
                Vector3f axis = o.axis();
                float[] in = AnimeStarMath.skyDir(new float[]{seen.x, seen.y, seen.z}, new float[]{sun.x, sun.y, sun.z}, new float[]{axis.x, axis.y, axis.z});
                if (star == null) star = new Vector3f(in);
                assertEquals(0, star.distance(new Vector3f(in)), 1e-4f);
            }
        }
        //Vanilla's own turn on vanilla's path
        Vector3f v = new Vector3f(0.1f, 0.7f, 0.2f);
        assertEquals(0, SunOrbit.VANILLA.skyTurn(0.3f).transform(new Vector3f(v)).distance(new org.joml.Quaternionf().rotationX((float) Math.toRadians(108)).transform(new Vector3f(v))), 1e-5f);
    }

    /** The sunrise fan stands on the sun's side: XP(90) then ZP(fanTurn) takes vanilla's evening side (west) there. */
    @Test
    void theSunriseFanIsOnTheSunsSide() {
        for (SunOrbit o : ALL) {
            for (float t : new float[]{0.24f, 0.26f, 0.74f, 0.76f}) {
                Vector3f sun = o.direction(t), side = new Vector3f(sun.x, 0, sun.z).normalize();
                Matrix4f pose = new Matrix4f().rotateX((float) Math.toRadians(90)).rotateZ(o.fanTurn(t));
                assertEquals(0, pose.transformDirection(new Vector3f(-1, 0, 0)).distance(side), 1e-4f);
            }
        }
    }

    /** At night the moon is the light, opposite the sun, and the shadow maps' steps give it at the day's own time. */
    @Test
    void theMoonIsOppositeAndLightsTheMaps() {
        SunOrbit.set(KOREA);
        Vector3f moon = MoonShadowMath.lightDirection(0.5f);
        assertEquals(0, moon.distance(KOREA.direction(0.5f).negate()), 1e-6f);
        assertEquals(90 - 37.6f - SunOrbit.TILT, degrees(moon.y), 0.05f);
        assertTrue(moon.z > 0, "a summer's full moon low in the south");
        for (float t : new float[]{0.1f, 0.24f, 0.4f, 0.6f, 0.76f}) {
            ShadowFrame f = ShadowFrame.of(1, true, true, t, 0, 1, 0, 64, 0, 0, 0.75f);
            assertEquals(t, f.timeOfDay());
            Vector3f light = f.near().view().transformDirection(MoonShadowMath.lightDirection(t));
            assertEquals(0, light.distance(new Vector3f(0, 0, 1)), 1e-5f);
            assertEquals(0, EndStarLight.toward(f.timeOfDay()).distance(MoonShadowMath.lightDirection(t)), 0);
        }
    }

    /** As the sun turns, a point slides along the maps' x alone (ShadowMath.CLOSE_WIDTH: the wide side), as on vanilla's path. */
    @Test
    void theShadowMapsSlideAcrossTheirWideSide() {
        for (SunOrbit o : ALL) {
            SunOrbit.set(o);
            Vector3f point = new Vector3f(20, 4, -13);
            for (float t = 0.02f; t < 0.2f; t += 0.03f) {
                Vector3f a = ShadowMath.lightView(o.direction(t)).transformDirection(new Vector3f(point));
                Vector3f b = ShadowMath.lightView(o.direction(t + 0.0005f)).transformDirection(new Vector3f(point));
                assertTrue(Math.abs(b.y - a.y) < 0.02f + (float) Math.abs(o.sinDec()) * 0.2f, o + " " + a + " " + b);
                assertTrue(Math.abs(b.x - a.x) > 0 || Math.abs(b.y - a.y) < 1e-5f);
            }
        }
    }

    /** The composite's and the reflection's slot: the axis' y in the moon tint's w, 0 on vanilla's path. */
    @Test
    void theShadersGetTheAxis() {
        AtmosphereFrame frame = AtmosphereFrame.of(7, new Matrix4f(), new Matrix4f(), new Matrix4f(), 100, 63, new FogParameters(0, 200, 0, 1, 0.7f, 0.8f, 1, 1),
                200, false, 0.1f, 0, 0, null);
        PostProcessSettings s = PostProcessSettings.from(new net.vulkanmod.visuals.config.VisualsConfig());
        assertEquals(0, AtmosphereUniforms.block(s, frame, true)[AtmosphereUniforms.SKY_AXIS], 0);
        SunOrbit.set(KOREA);
        float[] b = AtmosphereUniforms.block(s, frame, true);
        assertEquals(-Math.sin(Math.toRadians(37.6)), b[AtmosphereUniforms.SKY_AXIS], 1e-5f);
        assertEquals(KOREA.direction(0.1f).z, b[2], 1e-5f);
    }

    @Test
    void everyLanguageHasALatitude() {
        for (Map.Entry<String, Float> e : LanguageLatitude.table().entrySet()) {
            assertTrue(Math.abs(e.getValue()) < 70, e.toString());
            assertEquals(e.getValue(), LanguageLatitude.of(e.getKey()));
        }
        assertEquals(37.6f, LanguageLatitude.of("ko_kr"));
        assertEquals(37.6f, LanguageLatitude.of("KO-KR"));
        assertTrue(LanguageLatitude.of("en_au") < 0 && LanguageLatitude.of("es_ar") < 0 && LanguageLatitude.of("pt_br") < 0 && LanguageLatitude.of("en_nz") < 0);
        assertEquals(LanguageLatitude.of("es_es"), LanguageLatitude.of("es_pe"), "an unlisted country: the language's home");
        assertEquals(LanguageLatitude.of("sv_se"), LanguageLatitude.of("sv_fi"));
        assertEquals(LanguageLatitude.DEFAULT, LanguageLatitude.of("xx_yy"));
        assertEquals(LanguageLatitude.DEFAULT, LanguageLatitude.of(""));
        assertEquals(LanguageLatitude.DEFAULT, LanguageLatitude.of(null));
    }

    @Test
    void badNumbersGiveAPath() {
        assertEquals(SunOrbit.VANILLA, SunOrbit.of(Float.NaN, Float.POSITIVE_INFINITY));
        assertEquals(60, SunOrbit.of(89, 0).latitude());
        assertEquals(SunOrbit.TILT, SunOrbit.of(10, 80).declination());
    }

    /** A new season or latitude: the path moves there softly, the same at any frame rate, never past it, and then rests. */
    @Test
    void thePathMovesOverSlowly() {
        for (float dt : new float[]{1 / 30f, 1 / 144f}) {
            OrbitSlide s = new OrbitSlide();
            s.set(37.6f, 23.44f);
            float last = 23.44f, fastest = 0;
            int frames = Math.round(OrbitSlide.SETTLED_IN / dt);
            for (int i = 0; i < frames; i++) {
                s.move(37.6f, -23.44f, dt);
                float step = (last - s.declination()) / dt;
                assertTrue(step >= -1e-3f, "never back");
                if (i == 0) assertTrue(step < 0.4f, "a soft start: " + step);
                fastest = Math.max(fastest, step);
                last = s.declination();
            }
            assertEquals(37.6f, s.latitude(), 1e-4f);
            assertTrue(fastest > 5 && fastest < 6.5f, "degrees a second: " + fastest);
            assertEquals(-23.44f + 46.88f * 0.02f, s.declination(), 0.2f);
            assertTrue(s.declination() > -23.44f, "not past it");
            for (int i = 0; i < 40 / dt; i++) s.move(37.6f, -23.44f, dt);
            assertEquals(-23.44f, s.declination(), 0, "arrived");
        }
    }

    /** The day's own turn within a step leaves a map as it is; the path moving over has it drawn again, the far one later. */
    @Test
    void theShadowMapsFollowThePathAsItMoves() {
        SunOrbit.set(KOREA);
        Vector3f light = KOREA.direction(0.1f);
        ShadowMath.Cascade drawn = ShadowMath.cascade(light, 0, 64, 0, ShadowMath.NEAR_RADIUS);
        assertTrue(!ShadowMath.turned(drawn, KOREA.direction(0.1f), ShadowMath.NEAR_MAX_TURN));
        Vector3f near = SunOrbit.of(37.6f, 23.44f - 0.05f).direction(0.1f), past = SunOrbit.of(37.6f, 23.44f - 0.2f).direction(0.1f), far = SunOrbit.of(37.6f, 22.4f).direction(0.1f);
        assertTrue(!ShadowMath.turned(drawn, near, ShadowMath.NEAR_MAX_TURN));
        assertTrue(ShadowMath.turned(drawn, past, ShadowMath.NEAR_MAX_TURN));
        assertTrue(!ShadowMath.turned(drawn, past, ShadowMath.FAR_MAX_TURN));
        assertTrue(ShadowMath.turned(drawn, far, ShadowMath.FAR_MAX_TURN));
    }

    /** The land around the viewer: the nearer the more, none past the reach, the calendar's where nothing is loaded. */
    @Test
    void theLandsSeasonIsAMean() {
        assertEquals(1, SeasonTerrain.weight(0, 0));
        assertEquals(0, SeasonTerrain.weight(SeasonTerrain.REACH, 0));
        assertTrue(SeasonTerrain.weight(32, 0) > SeasonTerrain.weight(64, 0));
        SeasonTerrain.Mean m = new SeasonTerrain.Mean();
        assertEquals(0.3f, m.of(0.3f));
        m.add(1, 3);
        m.add(-1, 1);
        assertEquals(0.5f, m.of(0.3f), 1e-6f);
        assertEquals(1, SeasonTerrain.calendar(SeasonMods.MIDSUMMER), 1e-6f);
        assertEquals(-1, SeasonTerrain.calendar(0.875), 1e-6f);
    }
}
