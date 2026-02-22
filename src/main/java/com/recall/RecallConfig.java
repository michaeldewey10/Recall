package com.recall;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

@ConfigGroup("recall")
public interface RecallConfig extends Config
{
    @ConfigSection(
        name = "Recording",
        description = "Controls for recording and retention",
        position = 0
    )
    String recordingSection = "recordingSection";

    @Range(min = 300, max = 54000)
    @ConfigItem(
        keyName = "maxStoredTicks",
        name = "Max stored ticks",
        description = "Upper bound for retained replay ticks in memory",
        section = recordingSection,
        position = 0
    )
    default int maxStoredTicks()
    {
        return 12000;
    }

    @Range(min = 10, max = 500)
    @ConfigItem(
        keyName = "maxEventsPerTick",
        name = "Max events per tick",
        description = "Hard cap on stored events each game tick",
        section = recordingSection,
        position = 1
    )
    default int maxEventsPerTick()
    {
        return 60;
    }

    @Range(min = 0, max = 200)
    @ConfigItem(
        keyName = "maxOtherPlayersPerTick",
        name = "Max other players per tick",
        description = "Limit captured non-local players per tick",
        section = recordingSection,
        position = 2
    )
    default int maxOtherPlayersPerTick()
    {
        return 20;
    }

    @Range(min = 25, max = 1000)
    @ConfigItem(
        keyName = "maxNpcsPerTick",
        name = "Max NPCs per tick",
        description = "Limit captured NPCs per tick",
        section = recordingSection,
        position = 3
    )
    default int maxNpcsPerTick()
    {
        return 300;
    }

    @ConfigItem(
        keyName = "captureOtherPlayers",
        name = "Capture other players",
        description = "Include other nearby players in snapshots",
        section = recordingSection,
        position = 4
    )
    default boolean captureOtherPlayers()
    {
        return false;
    }

    @ConfigItem(
        keyName = "captureVarbitChanges",
        name = "Capture varbit changes",
        description = "Can be high-frequency in some areas",
        section = recordingSection,
        position = 5
    )
    default boolean captureVarbitChanges()
    {
        return false;
    }

    @ConfigItem(
        keyName = "captureProjectileMoved",
        name = "Capture projectile moved",
        description = "Very high-frequency stream; off by default for stability",
        section = recordingSection,
        position = 6
    )
    default boolean captureProjectileMoved()
    {
        return false;
    }

    @Range(min = 20, max = 1000)
    @ConfigItem(
        keyName = "maxProjectilesPerTick",
        name = "Max projectiles per tick",
        description = "Limit captured projectiles in each tick snapshot",
        section = recordingSection,
        position = 7
    )
    default int maxProjectilesPerTick()
    {
        return 250;
    }

    @Range(min = 20, max = 1000)
    @ConfigItem(
        keyName = "maxGraphicsPerTick",
        name = "Max graphics per tick",
        description = "Limit captured graphics objects in each tick snapshot",
        section = recordingSection,
        position = 8
    )
    default int maxGraphicsPerTick()
    {
        return 250;
    }

    @Range(min = 20, max = 500)
    @ConfigItem(
        keyName = "maxCombatEventsPerTick",
        name = "Max combat events per tick",
        description = "Limit captured combat hit events in each tick snapshot",
        section = recordingSection,
        position = 9
    )
    default int maxCombatEventsPerTick()
    {
        return 160;
    }

}
