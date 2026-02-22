package com.recall.analysis;

import com.recall.model.ReplayEventType;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class ReplayAnalysisSummary
{
    private final int totalTicks;
    private final int totalEvents;
    private final int totalActors;
    private final int totalNpcActors;
    private final int totalOtherPlayers;
    private final int stationaryTicks;
    private final int movingTicks;
    private final int damageTaken;
    private final int damageDealt;
    private final int maxHitTaken;
    private final int maxHitDealt;
    private final int combatEvents;
    private final int peakEventTick;
    private final int peakEventCount;
    private final Map<ReplayEventType, Integer> eventBreakdown;
    private final Map<String, Integer> incomingDamageByType;
    private final Map<String, Integer> outgoingDamageByType;
    private final Map<String, Integer> damageByTarget;

    public ReplayAnalysisSummary(
        int totalTicks,
        int totalEvents,
        int totalActors,
        int totalNpcActors,
        int totalOtherPlayers,
        int stationaryTicks,
        int movingTicks,
        int damageTaken,
        int damageDealt,
        int maxHitTaken,
        int maxHitDealt,
        int combatEvents,
        int peakEventTick,
        int peakEventCount,
        Map<ReplayEventType, Integer> eventBreakdown,
        Map<String, Integer> incomingDamageByType,
        Map<String, Integer> outgoingDamageByType,
        Map<String, Integer> damageByTarget
    )
    {
        this.totalTicks = totalTicks;
        this.totalEvents = totalEvents;
        this.totalActors = totalActors;
        this.totalNpcActors = totalNpcActors;
        this.totalOtherPlayers = totalOtherPlayers;
        this.stationaryTicks = stationaryTicks;
        this.movingTicks = movingTicks;
        this.damageTaken = damageTaken;
        this.damageDealt = damageDealt;
        this.maxHitTaken = maxHitTaken;
        this.maxHitDealt = maxHitDealt;
        this.combatEvents = combatEvents;
        this.peakEventTick = peakEventTick;
        this.peakEventCount = peakEventCount;
        this.eventBreakdown = Collections.unmodifiableMap(new EnumMap<>(eventBreakdown));
        this.incomingDamageByType = Collections.unmodifiableMap(new HashMap<>(incomingDamageByType));
        this.outgoingDamageByType = Collections.unmodifiableMap(new HashMap<>(outgoingDamageByType));
        this.damageByTarget = Collections.unmodifiableMap(new HashMap<>(damageByTarget));
    }

    public int getTotalTicks()
    {
        return totalTicks;
    }

    public int getTotalEvents()
    {
        return totalEvents;
    }

    public int getTotalActors()
    {
        return totalActors;
    }

    public int getTotalNpcActors()
    {
        return totalNpcActors;
    }

    public int getTotalOtherPlayers()
    {
        return totalOtherPlayers;
    }

    public int getStationaryTicks()
    {
        return stationaryTicks;
    }

    public int getMovingTicks()
    {
        return movingTicks;
    }

    public int getDamageTaken()
    {
        return damageTaken;
    }

    public int getDamageDealt()
    {
        return damageDealt;
    }

    public int getCombatEvents()
    {
        return combatEvents;
    }

    public int getMaxHitTaken()
    {
        return maxHitTaken;
    }

    public int getMaxHitDealt()
    {
        return maxHitDealt;
    }

    public int getPeakEventTick()
    {
        return peakEventTick;
    }

    public int getPeakEventCount()
    {
        return peakEventCount;
    }

    public Map<ReplayEventType, Integer> getEventBreakdown()
    {
        return eventBreakdown;
    }

    public Map<String, Integer> getIncomingDamageByType()
    {
        return incomingDamageByType;
    }

    public Map<String, Integer> getOutgoingDamageByType()
    {
        return outgoingDamageByType;
    }

    public Map<String, Integer> getDamageByTarget()
    {
        return damageByTarget;
    }

    public String toMultilineText()
    {
        StringBuilder out = new StringBuilder(256);
        out.append("Ticks: ").append(totalTicks).append('\n');
        out.append("Events: ").append(totalEvents).append('\n');
        out.append("Actors observed: ").append(totalActors).append('\n');
        out.append("NPC observations: ").append(totalNpcActors).append('\n');
        out.append("Other player observations: ").append(totalOtherPlayers).append('\n');
        out.append("Movement ticks: ").append(movingTicks).append('\n');
        out.append("Stationary ticks: ").append(stationaryTicks).append('\n');
        out.append("Combat events: ").append(combatEvents).append('\n');
        out.append("Damage taken: ").append(damageTaken).append('\n');
        out.append("Damage dealt: ").append(damageDealt).append('\n');
        out.append("Max hit taken: ").append(maxHitTaken).append('\n');
        out.append("Max hit dealt: ").append(maxHitDealt).append('\n');

        if (peakEventTick >= 0)
        {
            out.append("Most active tick: ").append(peakEventTick)
                .append(" (").append(peakEventCount).append(" events)").append('\n');
        }
        else
        {
            out.append("Most active tick: n/a").append('\n');
        }

        if (!eventBreakdown.isEmpty())
        {
            out.append("Event breakdown:");
            for (Map.Entry<ReplayEventType, Integer> entry : eventBreakdown.entrySet())
            {
                out.append('\n')
                    .append("- ")
                    .append(entry.getKey())
                    .append(": ")
                    .append(entry.getValue());
            }
        }
        else
        {
            out.append("Event breakdown: none");
        }

        out.append('\n').append("Incoming damage by type:");
        appendTopMap(out, incomingDamageByType);

        out.append('\n').append("Outgoing damage by type:");
        appendTopMap(out, outgoingDamageByType);

        out.append('\n').append("Top damaged targets:");
        appendTopMap(out, damageByTarget);

        return out.toString();
    }

    private static void appendTopMap(StringBuilder out, Map<String, Integer> map)
    {
        if (map == null || map.isEmpty())
        {
            out.append(" none");
            return;
        }

        List<Map.Entry<String, Integer>> top = map.entrySet().stream()
            .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
            .limit(8)
            .collect(Collectors.toList());

        for (Map.Entry<String, Integer> entry : top)
        {
            out.append('\n')
                .append("- ")
                .append(entry.getKey() == null || entry.getKey().trim().isEmpty() ? "Unknown" : entry.getKey())
                .append(": ")
                .append(entry.getValue());
        }
    }
}
