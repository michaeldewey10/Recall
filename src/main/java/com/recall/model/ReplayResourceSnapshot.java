package com.recall.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReplayResourceSnapshot
{
    private final int hpCurrent;
    private final int hpBase;
    private final int prayerCurrent;
    private final int prayerBase;
    private final int runEnergy;
    private final int attackCurrent;
    private final int attackBase;
    private final int strengthCurrent;
    private final int strengthBase;
    private final int defenceCurrent;
    private final int defenceBase;
    private final int rangedCurrent;
    private final int rangedBase;
    private final int magicCurrent;
    private final int magicBase;
    private final int specialAttackEnergy;
    private final int poisonValue;
    private final int weight;
    private final List<String> activePrayers;

    public ReplayResourceSnapshot(int hpCurrent, int hpBase, int prayerCurrent, int prayerBase, int runEnergy)
    {
        this(
            hpCurrent,
            hpBase,
            prayerCurrent,
            prayerBase,
            runEnergy,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            Collections.emptyList()
        );
    }

    public ReplayResourceSnapshot(
        int hpCurrent,
        int hpBase,
        int prayerCurrent,
        int prayerBase,
        int runEnergy,
        int attackCurrent,
        int attackBase,
        int strengthCurrent,
        int strengthBase,
        int defenceCurrent,
        int defenceBase,
        int rangedCurrent,
        int rangedBase,
        int magicCurrent,
        int magicBase,
        int specialAttackEnergy,
        int poisonValue,
        int weight,
        List<String> activePrayers
    )
    {
        this.hpCurrent = hpCurrent;
        this.hpBase = hpBase;
        this.prayerCurrent = prayerCurrent;
        this.prayerBase = prayerBase;
        this.runEnergy = runEnergy;
        this.attackCurrent = attackCurrent;
        this.attackBase = attackBase;
        this.strengthCurrent = strengthCurrent;
        this.strengthBase = strengthBase;
        this.defenceCurrent = defenceCurrent;
        this.defenceBase = defenceBase;
        this.rangedCurrent = rangedCurrent;
        this.rangedBase = rangedBase;
        this.magicCurrent = magicCurrent;
        this.magicBase = magicBase;
        this.specialAttackEnergy = specialAttackEnergy;
        this.poisonValue = poisonValue;
        this.weight = weight;
        this.activePrayers = Collections.unmodifiableList(
            activePrayers == null ? new ArrayList<>() : new ArrayList<>(activePrayers)
        );
    }

    public int getHpCurrent()
    {
        return hpCurrent;
    }

    public int getHpBase()
    {
        return hpBase;
    }

    public int getPrayerCurrent()
    {
        return prayerCurrent;
    }

    public int getPrayerBase()
    {
        return prayerBase;
    }

    public int getRunEnergy()
    {
        return runEnergy;
    }

    public int getAttackCurrent()
    {
        return attackCurrent;
    }

    public int getAttackBase()
    {
        return attackBase;
    }

    public int getStrengthCurrent()
    {
        return strengthCurrent;
    }

    public int getStrengthBase()
    {
        return strengthBase;
    }

    public int getDefenceCurrent()
    {
        return defenceCurrent;
    }

    public int getDefenceBase()
    {
        return defenceBase;
    }

    public int getRangedCurrent()
    {
        return rangedCurrent;
    }

    public int getRangedBase()
    {
        return rangedBase;
    }

    public int getMagicCurrent()
    {
        return magicCurrent;
    }

    public int getMagicBase()
    {
        return magicBase;
    }

    public int getSpecialAttackEnergy()
    {
        return specialAttackEnergy;
    }

    public int getPoisonValue()
    {
        return poisonValue;
    }

    public int getWeight()
    {
        return weight;
    }

    public List<String> getActivePrayers()
    {
        return activePrayers;
    }
}
