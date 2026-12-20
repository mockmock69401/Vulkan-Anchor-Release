package sereneseasons.api.season;

/** A stand-in with the two methods of Serene Seasons' API that SeasonMods reads (SeasonModsTest). */
public interface ISeasonState {
    int getCycleDuration();

    int getSeasonCycleTicks();
}
