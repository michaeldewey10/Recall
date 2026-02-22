package com.recall.model;

public class ReplayActorRefSnapshot
{
    private final String label;
    private final ActorKind actorKind;
    private final int actorId;
    private final int actorInstanceId;
    private final int worldX;
    private final int worldY;
    private final int plane;

    public ReplayActorRefSnapshot(String label, ActorKind actorKind, int actorId, int worldX, int worldY, int plane)
    {
        this(label, actorKind, actorId, -1, worldX, worldY, plane);
    }

    public ReplayActorRefSnapshot(
        String label,
        ActorKind actorKind,
        int actorId,
        int actorInstanceId,
        int worldX,
        int worldY,
        int plane
    )
    {
        this.label = label;
        this.actorKind = actorKind;
        this.actorId = actorId;
        this.actorInstanceId = actorInstanceId;
        this.worldX = worldX;
        this.worldY = worldY;
        this.plane = plane;
    }

    public String getLabel()
    {
        return label;
    }

    public ActorKind getActorKind()
    {
        return actorKind;
    }

    public int getActorId()
    {
        return actorId;
    }

    public int getActorInstanceId()
    {
        return actorInstanceId;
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
}
