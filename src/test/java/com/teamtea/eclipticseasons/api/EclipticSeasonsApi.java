package com.teamtea.eclipticseasons.api;

/** A stand-in for Ecliptic Seasons' API: its 24 solar terms and the one that is none (SeasonModsTest). */
public interface EclipticSeasonsApi {
    enum SolarTerm {
        T0, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, T20, T21, T22, T23, NONE
    }

    class Holder {
        public static SolarTerm term = SolarTerm.T9;
        public static int day;
    }

    static EclipticSeasonsApi getInstance() {
        return new EclipticSeasonsApi() {
        };
    }

    default SolarTerm getSolarTerm(Object level) {
        return Holder.term;
    }

    default int getDayInTerm(Object level) {
        return Holder.day;
    }

    default int getLastingDaysOfEachTerm(Object level) {
        return 7;
    }
}
