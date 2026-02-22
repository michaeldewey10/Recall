package com.recall.model;

public class ReplayProjectileSnapshot
{
    private final int id;
    private final int worldX;
    private final int worldY;
    private final int plane;
    private final int z;
    private final int startCycle;
    private final int endCycle;

    public ReplayProjectileSnapshot(int id, int worldX, int worldY, int plane, int z, int startCycle, int endCycle)
    {
        this.id = id;
        this.worldX = worldX;
        this.worldY = worldY;
        this.plane = plane;
        this.z = z;
        this.startCycle = startCycle;
        this.endCycle = endCycle;
    }

    public int getId()
    {
        return id;
    }

    public int getWorldX()
    {
        return worldX;
    }

    public int getWorldY()
    {
        return worldY;
    }

    public int getPlane()
    {
        return plane;
    }

    public int getZ()
    {
        return z;
    }

    public int getStartCycle()
    {
        return startCycle;
    }

    public int getEndCycle()
    {
        return endCycle;
    }
}
