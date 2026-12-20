package io.github.lucaargolo.seasons;

/** A stand-in for Fabric Seasons (SeasonModsTest). */
public class FabricSeasons {
    public enum Season {
        SPRING, SUMMER, FALL, WINTER;

        public int getSeasonLength() {
            return 1000;
        }
    }

    public static Season season = Season.SUMMER;
    public static long left = 500;

    public static Season getCurrentSeason(Object world) {
        return season;
    }

    public static Season getCurrentSeason() {
        return season;
    }

    public static long getTimeToNextSeason(Object world) {
        return left;
    }
}
