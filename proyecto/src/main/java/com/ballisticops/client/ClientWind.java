package com.ballisticops.client;

/** Last wind received from the server (blocks per tick). */
public final class ClientWind {
    public static float x = 0.01f;
    public static float z = 0.0f;

    private ClientWind() {
    }

    public static void set(float wx, float wz) {
        x = wx;
        z = wz;
    }
}
