package com.recall.ui;

import java.awt.image.BufferedImage;
import java.time.Instant;

public class SceneMapSnapshot
{
    private final BufferedImage mapImage;
    private final int baseX;
    private final int baseY;
    private final int plane;
    private final int tick;
    private final Instant capturedAt;
    private final boolean valid;

    private SceneMapSnapshot(
        BufferedImage mapImage,
        int baseX,
        int baseY,
        int plane,
        int tick,
        Instant capturedAt,
        boolean valid
    )
    {
        this.mapImage = mapImage;
        this.baseX = baseX;
        this.baseY = baseY;
        this.plane = plane;
        this.tick = tick;
        this.capturedAt = capturedAt;
        this.valid = valid;
    }

    public static SceneMapSnapshot valid(
        BufferedImage mapImage,
        int baseX,
        int baseY,
        int plane,
        int tick
    )
    {
        return new SceneMapSnapshot(mapImage, baseX, baseY, plane, tick, Instant.now(), true);
    }

    public static SceneMapSnapshot invalid(int tick, int plane)
    {
        return new SceneMapSnapshot(null, 0, 0, plane, tick, Instant.now(), false);
    }

    public BufferedImage getMapImage()
    {
        return mapImage;
    }

    public int getBaseX()
    {
        return baseX;
    }

    public int getBaseY()
    {
        return baseY;
    }

    public int getPlane()
    {
        return plane;
    }

    public int getTick()
    {
        return tick;
    }

    public Instant getCapturedAt()
    {
        return capturedAt;
    }

    public boolean isValid()
    {
        return valid;
    }
}
