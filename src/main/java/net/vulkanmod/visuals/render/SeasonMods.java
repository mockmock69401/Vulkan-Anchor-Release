package net.vulkanmod.visuals.render;

import net.vulkanmod.visuals.VisualsLog;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * 2026-12-20: the current season of the season mod installed, for the sun's path (SunOrbit). Through reflection alone: no mod is needed to
 * build or to run, and one whose API differs from what is expected here is named in one warning and left alone (the path is then the
 * summer's). The mods, by the classes another mod may call:
 * <ul>
 * <li>Ecliptic Seasons: EclipticSeasonsApi.getInstance().getSolarTerm(level), the 24 solar terms from the beginning of spring. It also
 * lengthens the summer's days through Level.getTimeOfDay, which the path follows.</li>
 * <li>Serene Seasons: SeasonHelper.getSeasonState(level), the ticks passed of a year that begins with early spring.</li>
 * <li>Fabric Seasons: FabricSeasons.getCurrentSeason(level) and the time to the next one.</li>
 * </ul>
 * Serene Seasons also gives land its own season (terrain): its tropical biomes have no winter, and where snow falls it lies all year.
 * Their seasons are the player's own (a summer is hot), so in a southern country they are the southern ones (SunOrbit.declination).
 */
public final class SeasonMods {
    /** The share of a year, from the beginning of spring, at its height of summer: the middle of the second of four seasons. */
    public static final double MIDSUMMER = 0.375;

    /** One mod's season: the share of the year passed (0..1), NaN for none in this level. */
    interface Source {
        String name();

        double yearShare(Object level) throws ReflectiveOperationException;

        /** Whether some of its land has one season all year (terrain). */
        default boolean hasTerrain() {
            return false;
        }

        /** The season a biome (Holder) has all year: 1 summer, -1 winter, NaN the calendar's. cold: snow falls there instead of rain. */
        default float terrain(Object biome, boolean cold) throws ReflectiveOperationException {
            return Float.NaN;
        }
    }

    private static List<Source> sources;

    private SeasonMods() {
    }

    /** The share of the year passed, from the beginning of spring, 0..1; NaN without a season mod, or where it has no seasons. */
    static double yearShare(Object level) {
        if (sources == null) sources = find(SeasonMods.class.getClassLoader());
        while (!sources.isEmpty()) {
            Source s = sources.get(0);
            try {
                double share = s.yearShare(level);
                return Double.isFinite(share) ? share - Math.floor(share) : Double.NaN;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                sources.remove(0);
                Throwable cause = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e;
                VisualsLog.warn("The season of " + s.name() + " could not be read, the sun's path goes without it: " + cause);
            }
        }
        return Double.NaN;
    }

    /** Whether the mod asked gives some land its own season. */
    static boolean hasTerrain() {
        return sources != null && !sources.isEmpty() && sources.get(0).hasTerrain();
    }

    /** The season a biome has all year (Source.terrain); NaN once it cannot be read. */
    static float terrain(Object biome, boolean cold) {
        if (!hasTerrain()) return Float.NaN;
        try {
            return sources.get(0).terrain(biome, cold);
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException(e);//SeasonTerrain goes on by the calendar
        }
    }

    /** The mod asked, for the log. */
    static String name() {
        return sources == null || sources.isEmpty() ? "none" : sources.get(0).name();
    }

    /** The mods found, the first answers. Ecliptic Seasons first: it comes with a stand-in for Serene Seasons' API. */
    static List<Source> find(ClassLoader loader) {
        List<Source> found = new ArrayList<>();
        add(found, "Ecliptic Seasons", () -> new Ecliptic(loader));
        add(found, "Serene Seasons", () -> new Serene(loader));
        add(found, "Fabric Seasons", () -> new FabricSeasons(loader));
        return found;
    }

    private interface Opener {
        Source open() throws ReflectiveOperationException;
    }

    private static void add(List<Source> found, String name, Opener opener) {
        try {
            found.add(opener.open());
        } catch (ClassNotFoundException e) {
            //not installed
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            VisualsLog.warn(name + "' season cannot be read, the sun's path goes without it: " + e);
        }
    }

    /** A public method by its name and number of parameters: the level's class has another name on every loader. */
    private static Method method(Class<?> type, String name, int parameters) throws NoSuchMethodException {
        for (Method m : type.getMethods()) {
            if (m.getName().equals(name) && m.getParameterCount() == parameters && !m.isSynthetic()) return m;
        }
        throw new NoSuchMethodException(type.getName() + "." + name + "/" + parameters);
    }

    private static Method optional(Class<?> type, String name, int parameters) {
        try {
            return method(type, name, parameters);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static final class Serene implements Source {
        private final Method state, ticks, year, tropical;

        Serene(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> helper = Class.forName("sereneseasons.api.season.SeasonHelper", false, loader);
            this.state = method(helper, "getSeasonState", 1);
            this.tropical = optional(helper, "usesTropicalSeasons", 1);
            Class<?> type = Class.forName("sereneseasons.api.season.ISeasonState", false, loader);
            this.ticks = method(type, "getSeasonCycleTicks", 0);
            this.year = method(type, "getCycleDuration", 0);
        }

        @Override
        public String name() {
            return "Serene Seasons";
        }

        @Override
        public double yearShare(Object level) throws ReflectiveOperationException {
            Object s = this.state.invoke(null, level);
            if (s == null) return Double.NaN;
            double length = ((Number) this.year.invoke(s)).doubleValue();
            return length > 0 ? ((Number) this.ticks.invoke(s)).doubleValue() / length : Double.NaN;
        }

        @Override
        public boolean hasTerrain() {
            return true;
        }

        @Override
        public float terrain(Object biome, boolean cold) throws ReflectiveOperationException {
            if (this.tropical != null && Boolean.TRUE.equals(this.tropical.invoke(null, biome))) return 1;
            return cold ? -1 : Float.NaN;
        }
    }

    private static final class FabricSeasons implements Source {
        private final Method season, left;

        FabricSeasons(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> type = Class.forName("io.github.lucaargolo.seasons.FabricSeasons", false, loader);
            this.season = method(type, "getCurrentSeason", 1);
            this.left = optional(type, "getTimeToNextSeason", 1);
        }

        @Override
        public String name() {
            return "Fabric Seasons";
        }

        @Override
        public double yearShare(Object level) throws ReflectiveOperationException {
            if (!(this.season.invoke(null, level) instanceof Enum<?> s)) return Double.NaN;
            int index = switch (s.name()) {
                case "SPRING" -> 0;
                case "SUMMER" -> 1;
                case "FALL", "AUTUMN" -> 2;
                case "WINTER" -> 3;
                default -> -1;
            };
            return index < 0 ? Double.NaN : (index + this.passed(s, level)) / 4;
        }

        /** How far into the season, 0..1; its middle when the mod does not say (a locked season, one of the real calendar). */
        private double passed(Enum<?> s, Object level) throws ReflectiveOperationException {
            Method length = optional(s.getDeclaringClass(), "getSeasonLength", 0);
            if (this.left == null || length == null) return 0.5;
            double all = ((Number) length.invoke(s)).doubleValue();
            double p = 1 - ((Number) this.left.invoke(null, level)).doubleValue() / all;
            return all > 0 && p >= 0 && p <= 1 ? p : 0.5;
        }
    }

    private static final class Ecliptic implements Source {
        static final int TERMS = 24;
        private final Method instance, term, day, days;

        Ecliptic(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> type = Class.forName("com.teamtea.eclipticseasons.api.EclipticSeasonsApi", false, loader);
            this.instance = method(type, "getInstance", 0);
            this.term = method(type, "getSolarTerm", 1);
            this.day = optional(type, "getDayInTerm", 1);
            this.days = optional(type, "getLastingDaysOfEachTerm", 1);
        }

        @Override
        public String name() {
            return "Ecliptic Seasons";
        }

        @Override
        public double yearShare(Object level) throws ReflectiveOperationException {
            Object api = this.instance.invoke(null);
            if (api == null || !(this.term.invoke(api, level) instanceof Enum<?> t) || t.ordinal() >= TERMS) return Double.NaN;
            double passed = 0;
            if (this.day != null && this.days != null) {
                double all = ((Number) this.days.invoke(api, level)).doubleValue();
                if (all > 0) passed = Math.max(0, Math.min(1, ((Number) this.day.invoke(api, level)).doubleValue() / all));
            }
            return (t.ordinal() + passed) / TERMS;
        }
    }
}
