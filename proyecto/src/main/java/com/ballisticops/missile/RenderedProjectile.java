package com.ballisticops.missile;

/** Lets the client renderer draw any projectile from the missile block models. */
public interface RenderedProjectile {
    /** MissileSegmentBlock KIND value (1..9). */
    int renderKind();

    int renderSegments();

    /** First SEG index to draw (after stage separation the lower segments are gone). */
    default int renderSegStart() {
        return 0;
    }

    float renderScale();
}
