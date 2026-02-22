package com.recall.model;

public class ReplayCombatEvent
{
    private final int tick;
    private final String sourceLabel;
    private final ActorKind sourceKind;
    private final int sourceId;
    private final int sourceInstanceId;
    private final String targetLabel;
    private final ActorKind targetKind;
    private final int targetId;
    private final int targetInstanceId;
    private final int amount;
    private final int hitsplatType;
    private final String hitsplatCategory;
    private final boolean mine;
    private final boolean others;
    private final boolean damageToLocal;
    private final boolean damageByLocal;
    private final int disappearsOnCycle;
    private final String sourceInference;

    public ReplayCombatEvent(
        int tick,
        String sourceLabel,
        ActorKind sourceKind,
        int sourceId,
        String targetLabel,
        ActorKind targetKind,
        int targetId,
        int amount,
        int hitsplatType,
        String hitsplatCategory,
        boolean mine,
        boolean others,
        boolean damageToLocal,
        boolean damageByLocal,
        int disappearsOnCycle,
        String sourceInference
    )
    {
        this(
            tick,
            sourceLabel,
            sourceKind,
            sourceId,
            -1,
            targetLabel,
            targetKind,
            targetId,
            -1,
            amount,
            hitsplatType,
            hitsplatCategory,
            mine,
            others,
            damageToLocal,
            damageByLocal,
            disappearsOnCycle,
            sourceInference
        );
    }

    public ReplayCombatEvent(
        int tick,
        String sourceLabel,
        ActorKind sourceKind,
        int sourceId,
        int sourceInstanceId,
        String targetLabel,
        ActorKind targetKind,
        int targetId,
        int targetInstanceId,
        int amount,
        int hitsplatType,
        String hitsplatCategory,
        boolean mine,
        boolean others,
        boolean damageToLocal,
        boolean damageByLocal,
        int disappearsOnCycle,
        String sourceInference
    )
    {
        this.tick = tick;
        this.sourceLabel = sourceLabel;
        this.sourceKind = sourceKind;
        this.sourceId = sourceId;
        this.sourceInstanceId = sourceInstanceId;
        this.targetLabel = targetLabel;
        this.targetKind = targetKind;
        this.targetId = targetId;
        this.targetInstanceId = targetInstanceId;
        this.amount = amount;
        this.hitsplatType = hitsplatType;
        this.hitsplatCategory = hitsplatCategory;
        this.mine = mine;
        this.others = others;
        this.damageToLocal = damageToLocal;
        this.damageByLocal = damageByLocal;
        this.disappearsOnCycle = disappearsOnCycle;
        this.sourceInference = sourceInference;
    }

    public int getTick()
    {
        return tick;
    }

    public String getSourceLabel()
    {
        return sourceLabel;
    }

    public ActorKind getSourceKind()
    {
        return sourceKind;
    }

    public int getSourceId()
    {
        return sourceId;
    }

    public int getSourceInstanceId()
    {
        return sourceInstanceId;
    }

    public String getTargetLabel()
    {
        return targetLabel;
    }

    public ActorKind getTargetKind()
    {
        return targetKind;
    }

    public int getTargetId()
    {
        return targetId;
    }

    public int getTargetInstanceId()
    {
        return targetInstanceId;
    }

    public int getAmount()
    {
        return amount;
    }

    public int getHitsplatType()
    {
        return hitsplatType;
    }

    public String getHitsplatCategory()
    {
        return hitsplatCategory;
    }

    public boolean isMine()
    {
        return mine;
    }

    public boolean isOthers()
    {
        return others;
    }

    public boolean isDamageToLocal()
    {
        return damageToLocal;
    }

    public boolean isDamageByLocal()
    {
        return damageByLocal;
    }

    public int getDisappearsOnCycle()
    {
        return disappearsOnCycle;
    }

    public String getSourceInference()
    {
        return sourceInference;
    }
}
