package net.vulkanmod.compat;

import net.vulkanmod.visuals.config.VisualsConfig;

import java.util.concurrent.locks.LockSupport;

/**
 * 2026-12-21 (Prominence II's game tick; Experimental > Mod Compatibility):
 * ReactiveMusic's PlayerThread loops "while (!kill) { if (queued) load the song; if (player ready) play(); }" with no wait, so between
 * songs, and wherever no song is picked (Prominence II's tutorial), the thread spins a whole core: 97 % of its samples were the loop
 * itself (JFR, verify-runs prom-base1). That core is taken from the server and render threads.
 *
 * <p>With the switch on, PlayerIdleMixin asks here at the top of each pass: when the last pass did nothing that waited (under
 * BUSY_NANOS, a song plays for minutes inside play()), the thread sleeps PAUSE_NANOS before looking again. A queued song starts at most
 * that much later.</p>
 */
public final class ReactiveMusicIdle {
    static final long BUSY_NANOS = 1_000_000L, PAUSE_NANOS = 5_000_000L;

    private ReactiveMusicIdle() {
    }

    /** The switch (Experimental > Mod Compatibility). */
    public static boolean enabled() {
        VisualsConfig c = VisualsConfig.get();
        return c != null && c.compatReactiveMusicIdle;
    }

    /** At the top of a pass that started at now, the last at passStart (0: none yet): sleeps when idle; the new pass's start. */
    public static long pass(long passStart) {
        long now = System.nanoTime();
        if (enabled() && idle(passStart, now)) {
            LockSupport.parkNanos(PAUSE_NANOS);
            now = System.nanoTime();
        }
        return now;
    }

    /** Whether the pass from passStart to now did nothing that waited. */
    static boolean idle(long passStart, long now) {
        return passStart != 0 && now - passStart < BUSY_NANOS;
    }
}
