package net.vulkanmod.visuals.render;

/**
 * 2026-12-20: the sun's path moves over to a new one, the sun, its
 * shadows and the sky's light with it; it never jumps and never fades between two suns. The latitude and the declination (degrees) each
 * follow theirs as a critically damped spring does: they start and end softly and never overshoot, and a target that moves on the way is
 * simply followed. All but a fiftieth of the way takes SETTLED_IN seconds. SunOrbit keeps one; the shadow maps are drawn again as the sun
 * leaves them (ShadowMath.NEAR_MAX_TURN).
 */
final class OrbitSlide {
    /** The spring's time (seconds): (1 + 2t/TIME) exp(-2t/TIME) of the way is left after t. */
    static final float TIME = 6;
    static final float SETTLED_IN = 17.5f;
    /** Nearer than this (degrees), and slower than this a second, it has arrived. */
    static final float REST = 0.002f;

    private float latitude, declination, latitudeSpeed, declinationSpeed;

    float latitude() {
        return this.latitude;
    }

    float declination() {
        return this.declination;
    }

    /** There at once, at rest. */
    void set(float toLatitude, float toDeclination) {
        this.latitude = toLatitude;
        this.declination = toDeclination;
        this.latitudeSpeed = 0;
        this.declinationSpeed = 0;
    }

    /** A frame of dt seconds toward the target (the spring's exact solution, so the frame rate changes nothing). */
    void move(float toLatitude, float toDeclination, float dt) {
        if (!(dt > 0)) return;
        float omega = 2 / TIME, decay = (float) Math.exp(-omega * dt);
        float a = this.latitude - toLatitude, b = this.declination - toDeclination;
        float ka = (this.latitudeSpeed + omega * a) * dt, kb = (this.declinationSpeed + omega * b) * dt;
        this.latitudeSpeed = (this.latitudeSpeed - omega * ka) * decay;
        this.declinationSpeed = (this.declinationSpeed - omega * kb) * decay;
        a = (a + ka) * decay;
        b = (b + kb) * decay;
        if (Math.abs(a) < REST && Math.abs(b) < REST && Math.abs(this.latitudeSpeed) < REST && Math.abs(this.declinationSpeed) < REST) {
            this.set(toLatitude, toDeclination);
            return;
        }
        this.latitude = toLatitude + a;
        this.declination = toDeclination + b;
    }
}
