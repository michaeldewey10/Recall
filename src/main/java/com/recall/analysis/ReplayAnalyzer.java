package com.recall.analysis;

import com.recall.model.ActorKind;
import com.recall.model.ReplayActorSnapshot;
import com.recall.model.ReplayCombatEvent;
import com.recall.model.ReplayEvent;
import com.recall.model.ReplayEventType;
import com.recall.model.ReplaySession;
import com.recall.model.ReplayTickSnapshot;
import java.util.HashMap;
import java.util.EnumMap;
import java.util.Map;
import javax.inject.Singleton;

@Singleton
public class ReplayAnalyzer
{
    public ReplayAnalysisSummary analyze(ReplaySession session)
    {
        if (session == null || session.size() == 0)
        {
            return new ReplayAnalysisSummary(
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
                -1,
                0,
                new EnumMap<>(ReplayEventType.class),
                new HashMap<>(),
                new HashMap<>(),
                new HashMap<>()
            );
        }

        int totalActors = 0;
        int totalNpcActors = 0;
        int totalOtherPlayers = 0;
        int totalEvents = 0;
        int movingTicks = 0;
        int stationaryTicks = 0;
        int damageTaken = 0;
        int damageDealt = 0;
        int maxHitTaken = 0;
        int maxHitDealt = 0;
        int combatEvents = 0;
        int peakEventTick = -1;
        int peakEventCount = 0;

        Integer previousLocalX = null;
        Integer previousLocalY = null;
        int previousLocalPlane = Integer.MIN_VALUE;

        Map<ReplayEventType, Integer> eventBreakdown = new EnumMap<>(ReplayEventType.class);
        Map<String, Integer> incomingDamageByType = new HashMap<>();
        Map<String, Integer> outgoingDamageByType = new HashMap<>();
        Map<String, Integer> damageByTarget = new HashMap<>();
        for (ReplayTickSnapshot tick : session.getTicks())
        {
            int eventCount = tick.getEvents().size();
            totalEvents += eventCount;
            if (eventCount > peakEventCount)
            {
                peakEventCount = eventCount;
                peakEventTick = tick.getTick();
            }

            for (ReplayEvent event : tick.getEvents())
            {
                eventBreakdown.merge(event.getType(), 1, Integer::sum);
            }

            for (ReplayCombatEvent combatEvent : tick.getCombatEvents())
            {
                combatEvents++;
                if (combatEvent.getAmount() > 0)
                {
                    if (combatEvent.isDamageToLocal())
                    {
                        damageTaken += combatEvent.getAmount();
                        maxHitTaken = Math.max(maxHitTaken, combatEvent.getAmount());
                        incomingDamageByType.merge(combatEvent.getHitsplatCategory(), combatEvent.getAmount(), Integer::sum);
                    }
                    if (combatEvent.isDamageByLocal())
                    {
                        damageDealt += combatEvent.getAmount();
                        maxHitDealt = Math.max(maxHitDealt, combatEvent.getAmount());
                        outgoingDamageByType.merge(combatEvent.getHitsplatCategory(), combatEvent.getAmount(), Integer::sum);
                        damageByTarget.merge(combatEvent.getTargetLabel(), combatEvent.getAmount(), Integer::sum);
                    }
                }
            }

            ReplayActorSnapshot local = null;
            for (ReplayActorSnapshot actor : tick.getActors())
            {
                totalActors++;
                if (actor.getActorKind() == ActorKind.NPC)
                {
                    totalNpcActors++;
                }
                else if (actor.getActorKind() == ActorKind.PLAYER)
                {
                    totalOtherPlayers++;
                }
                else if (actor.getActorKind() == ActorKind.LOCAL_PLAYER)
                {
                    local = actor;
                }
            }

            if (local == null)
            {
                continue;
            }

            if (previousLocalX == null)
            {
                stationaryTicks++;
            }
            else if (previousLocalX != local.getWorldX()
                || previousLocalY != local.getWorldY()
                || previousLocalPlane != local.getPlane())
            {
                movingTicks++;
            }
            else
            {
                stationaryTicks++;
            }

            previousLocalX = local.getWorldX();
            previousLocalY = local.getWorldY();
            previousLocalPlane = local.getPlane();
        }

        return new ReplayAnalysisSummary(
            session.size(),
            totalEvents,
            totalActors,
            totalNpcActors,
            totalOtherPlayers,
            stationaryTicks,
            movingTicks,
            damageTaken,
            damageDealt,
            maxHitTaken,
            maxHitDealt,
            combatEvents,
            peakEventTick,
            peakEventCount,
            eventBreakdown,
            incomingDamageByType,
            outgoingDamageByType,
            damageByTarget
        );
    }
}
