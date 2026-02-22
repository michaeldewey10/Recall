package com.recall.model;

public class ReplayActorSnapshot
{
    private final ActorKind actorKind;
    private final String label;
    private final int actorId;
    private final int actorInstanceId;
    private final int worldX;
    private final int worldY;
    private final int plane;
    private final int orientation;
    private final int animation;
    private final int healthRatio;
    private final int healthScale;
    private final int combatLevel;
    private final int poseAnimation;
    private final int animationFrame;
    private final String interactingLabel;
    private final ActorKind interactingKind;
    private final int interactingId;
    private final int interactingInstanceId;

    public ReplayActorSnapshot(
        ActorKind actorKind,
        String label,
        int actorId,
        int worldX,
        int worldY,
        int plane,
        int orientation,
        int animation,
        int healthRatio,
        int healthScale
    )
    {
        this(
            actorKind,
            label,
            actorId,
            -1,
            worldX,
            worldY,
            plane,
            orientation,
            animation,
            healthRatio,
            healthScale,
            -1,
            -1,
            -1,
            null,
            null,
            -1,
            -1
        );
    }

    public ReplayActorSnapshot(
        ActorKind actorKind,
        String label,
        int actorId,
        int worldX,
        int worldY,
        int plane,
        int orientation,
        int animation,
        int healthRatio,
        int healthScale,
        int combatLevel,
        int poseAnimation,
        int animationFrame,
        String interactingLabel,
        ActorKind interactingKind,
        int interactingId
    )
    {
        this(
            actorKind,
            label,
            actorId,
            -1,
            worldX,
            worldY,
            plane,
            orientation,
            animation,
            healthRatio,
            healthScale,
            combatLevel,
            poseAnimation,
            animationFrame,
            interactingLabel,
            interactingKind,
            interactingId,
            -1
        );
    }

    public ReplayActorSnapshot(
        ActorKind actorKind,
        String label,
        int actorId,
        int actorInstanceId,
        int worldX,
        int worldY,
        int plane,
        int orientation,
        int animation,
        int healthRatio,
        int healthScale,
        int combatLevel,
        int poseAnimation,
        int animationFrame,
        String interactingLabel,
        ActorKind interactingKind,
        int interactingId,
        int interactingInstanceId
    )
    {
        this.actorKind = actorKind;
        this.label = label;
        this.actorId = actorId;
        this.actorInstanceId = actorInstanceId;
        this.worldX = worldX;
        this.worldY = worldY;
        this.plane = plane;
        this.orientation = orientation;
        this.animation = animation;
        this.healthRatio = healthRatio;
        this.healthScale = healthScale;
        this.combatLevel = combatLevel;
        this.poseAnimation = poseAnimation;
        this.animationFrame = animationFrame;
        this.interactingLabel = interactingLabel;
        this.interactingKind = interactingKind;
        this.interactingId = interactingId;
        this.interactingInstanceId = interactingInstanceId;
    }

    public ActorKind getActorKind()
    {
        return actorKind;
    }

    public String getLabel()
    {
        return label;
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

    public int getOrientation()
    {
        return orientation;
    }

    public int getAnimation()
    {
        return animation;
    }

    public int getHealthRatio()
    {
        return healthRatio;
    }

    public int getHealthScale()
    {
        return healthScale;
    }

    public int getCombatLevel()
    {
        return combatLevel;
    }

    public int getPoseAnimation()
    {
        return poseAnimation;
    }

    public int getAnimationFrame()
    {
        return animationFrame;
    }

    public String getInteractingLabel()
    {
        return interactingLabel;
    }

    public ActorKind getInteractingKind()
    {
        return interactingKind;
    }

    public int getInteractingId()
    {
        return interactingId;
    }

    public int getInteractingInstanceId()
    {
        return interactingInstanceId;
    }
}
