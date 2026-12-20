package net.vulkanmod.visuals.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.vulkanmod.visuals.VisualsLog;
import net.vulkanmod.visuals.config.VisualsConfig;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2026-12-20: the path the sun and the moon take over the sky, for a latitude and the sun's declination (degrees,
 * north positive). Vanilla's sun goes round in the world's x-y plane, through straight up; a real one goes round the celestial pole, as
 * far from it as the declination says: in Korea in summer it rises north of east, passes 76 degrees high in the south and sets north of
 * west. South of the equator the pole is the southern one and the sun passes in the north.
 * <p>
 * THE GAME'S DAY STAYS: monsters, beds and the sky's darkening go by vanilla's time, so the sun is on the horizon exactly where vanilla's
 * is (time of day 0.25 and 0.75) and highest at noon. A real summer day is longer than twelve hours (14.5 of 24 in Korea); here the sun
 * covers its longer arc in the game's day instead, its hour angle a + excess x sin(a) for vanilla's angle a (never turning back within
 * MAX_LATITUDE). A mod that lengthens the day through Level.getTimeOfDay (Ecliptic Seasons) lengthens this one with it.
 * <p>
 * THE MOON stays opposite the sun, as vanilla draws it and as a full moon is: in summer it rises south of east and stays low. Everything that
 * takes the moon as minus the sun holds.
 * <p>
 * THE LATITUDE is the game language's (LanguageLatitude), the declination the season mod's season (SeasonMods) and the land's around the
 * player (SeasonTerrain), or the summer solstice's of that hemisphere. When they change (a border crossed, another language, the season set
 * by a command, the setting switched) the path moves over in some seconds (OrbitSlide); a level just opened has its own at once. With the setting (sun_path) or the effects off, while a shader pack runs (it has a path of its own, sunPathRotation), and
 * in dimensions whose sky is not the overworld's, the path is VANILLA. update sets current() before each frame; everything that asks for
 * the sun (SunMath, the sky vanilla draws, the shadow maps, the discs' and the stars' frame) asks it.
 */
public record SunOrbit(float latitude, float declination, double sinLat, double cosLat, double sinDec, double cosDec, double excess) {
    /** The earth's axial tilt: the sun's declination at the summer solstice. */
    public static final float TILT = 23.44f;
    /**
     * The latitudes kept (degrees): past about 66 the sun never sets in summer and never rises in winter, which the game's day cannot show.
     * At 60 its lowest is 6.6 degrees, where the night's sky is still whole (AtmosphereUniforms.SUN_FADE_LOW).
     */
    public static final float MAX_LATITUDE = 60;
    /** Vanilla's path: straight up at noon, from due east to due west. */
    public static final SunOrbit VANILLA = of(0, 0);
    /** How often the season mod is asked. */
    private static final long SEASON_NANOS = 1_000_000_000L;

    /** And while a level settles: its season and the land around the player arrive in the first seconds. */
    private static final long SEASON_SETTLING_NANOS = 250_000_000L;
    /** For this long after a level opens the path is there at once (counted in frames of at most MAX_FRAME_SECONDS: a long load is none). */
    private static final float SETTLE_SECONDS = 5, MAX_FRAME_SECONDS = 0.1f;
    /** A change of the target worth a line in the log (degrees): the season moves it a little all the time. */
    private static final float LOG_STEP = 2;

    private static volatile SunOrbit current = VANILLA;
    private static final OrbitSlide SLIDE = new OrbitSlide();
    private static ClientLevel followed;
    private static long lastNanos, seasonAsked;
    private static float settle, summer = 1, loggedLatitude = Float.NaN, loggedDeclination = Float.NaN;

    /** The path at a latitude for a declination (degrees, north positive); values that are not finite are 0. */
    public static SunOrbit of(float latitude, float declination) {
        float lat = Float.isFinite(latitude) ? Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, latitude)) : 0;
        float dec = Float.isFinite(declination) ? Math.max(-TILT, Math.min(TILT, declination)) : 0;
        double l = Math.toRadians(lat), d = Math.toRadians(dec);
        //The hour angle at sunset is acos(-tan(lat) tan(dec)); past a quarter turn by this
        double excess = Math.asin(Math.tan(l) * Math.tan(d));
        return new SunOrbit(lat, dec, Math.sin(l), Math.cos(l), Math.sin(d), Math.cos(d), excess);
    }

    /** The declination in a place's season (summer 1 at midsummer, -1 at midwinter): its summer is the sun on its side of the equator. */
    static float declination(float latitude, float summer) {
        return (latitude < 0 ? -TILT : TILT) * summer;
    }

    /** This frame's path. */
    public static SunOrbit current() {
        return current;
    }

    public boolean vanilla() {
        return this.latitude == 0 && this.declination == 0;
    }

    /** The sun's hour angle (radians, 0 at noon, growing toward the west) at a time of day. */
    public double hourAngle(float timeOfDay) {
        double a = timeOfDay * 2 * Math.PI;
        return a + this.excess * Math.sin(a);
    }

    /** Toward the sun (world, unit: x east, y up, z south); the moon is opposite. */
    public Vector3f direction(float timeOfDay) {
        double a = timeOfDay * 2 * Math.PI;
        if (this.vanilla()) return new Vector3f((float) -Math.sin(a), (float) Math.cos(a), 0);
        double h = this.hourAngle(timeOfDay), up = this.cosDec * Math.cos(h);
        return new Vector3f((float) (-this.cosDec * Math.sin(h)), (float) (up * this.cosLat + this.sinDec * this.sinLat),
                (float) (up * this.sinLat - this.sinDec * this.cosLat));
    }

    /** The axis the sky turns about (world, unit): the celestial south pole, world z (south) on vanilla's path. */
    public Vector3f axis() {
        return new Vector3f(0, (float) -this.sinLat, (float) this.cosLat);
    }

    /**
     * renderSky's turn of the sun, the moon and the stars in place of vanilla's XP(timeOfDay x 360), after its YP(-90): local y goes to the
     * sun, x to the axis' side of it, so the quads' edges lie along the path as vanilla's do.
     */
    public Quaternionf skyTurn(float timeOfDay) {
        float quarter = (float) (Math.PI / 2);
        return new Quaternionf().rotationY(quarter).rotateX((float) Math.toRadians(this.latitude)).rotateY(-quarter)
                .rotateX((float) this.hourAngle(timeOfDay)).rotateZ((float) Math.toRadians(this.declination));
    }

    /** The stars' pose from the sun's (skyTurn's): they turn with it about the axis, but keep their place as the declination changes. */
    public Matrix4f starPose(Matrix4f sunPose) {
        return this.vanilla() ? sunPose : new Matrix4f(sunPose).rotateZ((float) -Math.toRadians(this.declination));
    }

    /** renderSky's turn of the sunrise fan (radians; vanilla's is 0 in the evening, west, and a half turn in the morning): to the sun's side. */
    public float fanTurn(float timeOfDay) {
        Vector3f sun = this.direction(timeOfDay);
        return (float) Math.atan2(-sun.z, -sun.x);
    }

    /** The start of the game loop's tick (MinecraftMixin), before anything of the frame asks for the sun. */
    public static void update() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(Math.max((now - lastNanos) / 1e9f, 0), MAX_FRAME_SECONDS);
        lastNanos = now;
        ClientLevel level = mc == null ? null : mc.level;
        VisualsConfig c = VisualsConfig.get();
        //Fabric: a mod may draw the dimension's sky itself (DimensionRenderingRegistry), its sun where vanilla's is
        if (level == null || c == null || !c.enabled || net.vulkanmod.visuals.shaderpack.PackRuntime.active() || net.vulkanmod.loader.ClientLoader.levelDrawsOwnSky()
                || !BuiltinDimensionTypes.OVERWORLD_EFFECTS.equals(level.dimensionType().effectsLocation())) {
            followed = null;
            current = VANILLA;
            return;
        }
        if (level != followed) {
            followed = level;
            settle = SETTLE_SECONDS;
            seasonAsked = Long.MIN_VALUE;
        }
        if (seasonAsked == Long.MIN_VALUE || now - seasonAsked >= (settle > 0 ? SEASON_SETTLING_NANOS : SEASON_NANOS)) {
            seasonAsked = now;
            summer = SeasonTerrain.summer(level, mc.getCameraEntity());
        }
        float latitude = c.sunPath ? kept(LanguageLatitude.of(mc.getLanguageManager().getSelected())) : 0;
        float declination = c.sunPath ? declination(latitude, summer) : 0;
        if (!(Math.abs(latitude - loggedLatitude) <= LOG_STEP && Math.abs(declination - loggedDeclination) <= LOG_STEP)) {
            loggedLatitude = latitude;
            loggedDeclination = declination;
            VisualsLog.info("Visuals sun path: " + (settle > 0 ? "" : "moving to ") + (c.sunPath ? "latitude " + latitude + ", declination "
                    + declination + ", noon height " + noonHeight(latitude, declination) + ", season " + SeasonMods.name() + " (summer " + summer + ")"
                    : "vanilla's"));
        }
        if (settle > 0) {
            settle -= dt;
            SLIDE.set(latitude, declination);
        } else {
            SLIDE.move(latitude, declination, dt);
        }
        SunOrbit was = current;
        if (was.latitude != SLIDE.latitude() || was.declination != SLIDE.declination()) current = of(SLIDE.latitude(), SLIDE.declination());
    }

    private static float kept(float latitude) {
        return Math.max(-MAX_LATITUDE, Math.min(MAX_LATITUDE, latitude));
    }

    private static float noonHeight(float latitude, float declination) {
        return 90 - Math.abs(latitude - declination);
    }

    /** The sun's height at noon in degrees. */
    public float noonHeight() {
        return noonHeight(this.latitude, this.declination);
    }

    /** For tests: the path SunMath and the rest take. */
    static void set(SunOrbit orbit) {
        current = orbit;
    }
}
