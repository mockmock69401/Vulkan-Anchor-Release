package sereneseasons.api.season;

/** A stand-in for Serene Seasons' API (SeasonModsTest). */
public class SeasonHelper {
    public static int ticks, year = 2_304_000;
    public static boolean broken;

    public static ISeasonState getSeasonState(Object level) {
        if (broken) throw new IllegalStateException("broken");
        return level == null ? null : new State();
    }

    public static boolean usesTropicalSeasons(Object biome) {
        return "tropical".equals(biome);
    }

    private static final class State implements ISeasonState {
        @Override
        public int getCycleDuration() {
            return year;
        }

        @Override
        public int getSeasonCycleTicks() {
            return ticks;
        }
    }
}
