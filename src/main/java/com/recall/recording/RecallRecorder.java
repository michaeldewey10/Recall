package com.recall.recording;

import com.recall.RecallConfig;
import com.recall.model.ActorKind;
import com.recall.model.ReplayActorSnapshot;
import com.recall.model.ReplayActorRefSnapshot;
import com.recall.model.ReplayCombatEvent;
import com.recall.model.ReplayEvent;
import com.recall.model.ReplayEventType;
import com.recall.model.ReplayGraphicsSnapshot;
import com.recall.model.ReplayProjectileSnapshot;
import com.recall.model.ReplayResourceSnapshot;
import com.recall.model.ReplaySession;
import com.recall.model.ReplayItemSnapshot;
import com.recall.model.ReplayTickSnapshot;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Prayer;
import net.runelite.api.Skill;
import net.runelite.api.VarPlayer;
import net.runelite.api.coords.WorldPoint;

@Singleton
public class RecallRecorder
{
    private static final int MAX_PENDING_EVENTS = 20000;

    private final Client client;
    private final RecallConfig config;
    private final ActorInstanceTracker actorInstanceTracker;

    private final List<ReplayTickSnapshot> snapshots = new ArrayList<>();
    private final List<ReplayEvent> pendingEvents = new ArrayList<>();
    private final List<ReplayProjectileSnapshot> pendingProjectileSamples = new ArrayList<>();
    private final List<ReplayGraphicsSnapshot> pendingGraphicsSamples = new ArrayList<>();
    private final List<ReplayCombatEvent> pendingCombatEvents = new ArrayList<>();

    private boolean recording;
    private Instant startedAt;

    private int eventTick = Integer.MIN_VALUE;
    private int eventsInTick;

    @Inject
    public RecallRecorder(Client client, RecallConfig config, ActorInstanceTracker actorInstanceTracker)
    {
        this.client = client;
        this.config = config;
        this.actorInstanceTracker = actorInstanceTracker;
    }

    public synchronized void startRecording()
    {
        snapshots.clear();
        pendingEvents.clear();
        pendingProjectileSamples.clear();
        pendingGraphicsSamples.clear();
        pendingCombatEvents.clear();
        actorInstanceTracker.reset();
        startedAt = Instant.now();
        eventTick = Integer.MIN_VALUE;
        eventsInTick = 0;
        recording = true;
    }

    public synchronized ReplaySession stopRecording()
    {
        if (!recording)
        {
            return null;
        }

        recording = false;
        if (snapshots.isEmpty())
        {
            return null;
        }

        Instant endedAt = Instant.now();
        return new ReplaySession("Session " + endedAt, startedAt, endedAt, snapshots);
    }

    public synchronized boolean isRecording()
    {
        return recording;
    }

    public synchronized int getCapturedTickCount()
    {
        return snapshots.size();
    }

    public synchronized ReplayTickSnapshot getLatestSnapshot()
    {
        return snapshots.isEmpty() ? null : snapshots.get(snapshots.size() - 1);
    }

    public synchronized void addEvent(ReplayEventType type, String subject, String details)
    {
        if (!recording)
        {
            return;
        }

        int tick = client.getTickCount();
        if (tick != eventTick)
        {
            eventTick = tick;
            eventsInTick = 0;
        }

        if (eventsInTick >= config.maxEventsPerTick())
        {
            return;
        }

        if (pendingEvents.size() >= MAX_PENDING_EVENTS)
        {
            pendingEvents.remove(0);
        }

        pendingEvents.add(new ReplayEvent(tick, type, subject, details));
        eventsInTick++;
    }

    public synchronized void addProjectileSample(int id, WorldPoint worldPoint, int z, int startCycle, int endCycle)
    {
        if (!recording || worldPoint == null)
        {
            return;
        }

        if (pendingProjectileSamples.size() >= MAX_PENDING_EVENTS)
        {
            pendingProjectileSamples.remove(0);
        }

        pendingProjectileSamples.add(new ReplayProjectileSnapshot(
            id,
            worldPoint.getX(),
            worldPoint.getY(),
            worldPoint.getPlane(),
            z,
            startCycle,
            endCycle
        ));
    }

    public synchronized void addGraphicsSample(int id, WorldPoint worldPoint, int z, int startCycle)
    {
        if (!recording || worldPoint == null)
        {
            return;
        }

        if (pendingGraphicsSamples.size() >= MAX_PENDING_EVENTS)
        {
            pendingGraphicsSamples.remove(0);
        }

        pendingGraphicsSamples.add(new ReplayGraphicsSnapshot(
            id,
            worldPoint.getX(),
            worldPoint.getY(),
            worldPoint.getPlane(),
            z,
            startCycle
        ));
    }

    public synchronized void addCombatEvent(ReplayCombatEvent combatEvent)
    {
        if (!recording || combatEvent == null)
        {
            return;
        }

        if (pendingCombatEvents.size() >= MAX_PENDING_EVENTS)
        {
            pendingCombatEvents.remove(0);
        }
        pendingCombatEvents.add(combatEvent);
    }

    public synchronized void captureTick()
    {
        if (!recording)
        {
            return;
        }

        int tick = client.getTickCount();
        int plane = client.getPlane();
        Player localPlayer = client.getLocalPlayer();
        actorInstanceTracker.sync(client, tick);

        List<ReplayActorSnapshot> actors = new ArrayList<>();
        String localLabel = "You";
        if (localPlayer != null && localPlayer.getName() != null && !localPlayer.getName().trim().isEmpty())
        {
            localLabel = localPlayer.getName().trim();
        }
        addActor(actors, localPlayer, ActorKind.LOCAL_PLAYER, localLabel, -1, localPlayer, tick);

        if (config.captureOtherPlayers())
        {
            int playerCount = 0;
            for (Player player : client.getPlayers())
            {
                if (player == null || player == localPlayer)
                {
                    continue;
                }

                if (playerCount >= config.maxOtherPlayersPerTick())
                {
                    break;
                }

                addActor(
                    actors,
                    player,
                    ActorKind.PLAYER,
                    player.getName() == null ? "Player" : player.getName(),
                    player.getId(),
                    localPlayer,
                    tick
                );
                playerCount++;
            }
        }

        int npcCount = 0;
        for (NPC npc : client.getNpcs())
        {
            if (npc == null)
            {
                continue;
            }

            if (npcCount >= config.maxNpcsPerTick())
            {
                break;
            }

            addActor(
                actors,
                npc,
                ActorKind.NPC,
                npc.getName() == null ? "NPC " + npc.getId() : npc.getName(),
                npc.getId(),
                localPlayer,
                tick
            );
            npcCount++;
        }

        List<ReplayEvent> eventsForTick = new ArrayList<>();
        Iterator<ReplayEvent> eventIterator = pendingEvents.iterator();
        while (eventIterator.hasNext())
        {
            ReplayEvent replayEvent = eventIterator.next();
            if (replayEvent.getTick() <= tick)
            {
                if (eventsForTick.size() < config.maxEventsPerTick())
                {
                    eventsForTick.add(replayEvent);
                }
                eventIterator.remove();
            }
        }

        List<ReplayProjectileSnapshot> projectilesForTick = new ArrayList<>();
        Iterator<ReplayProjectileSnapshot> projectileIterator = pendingProjectileSamples.iterator();
        while (projectileIterator.hasNext() && projectilesForTick.size() < config.maxProjectilesPerTick())
        {
            projectilesForTick.add(projectileIterator.next());
            projectileIterator.remove();
        }

        List<ReplayGraphicsSnapshot> graphicsForTick = new ArrayList<>();
        Iterator<ReplayGraphicsSnapshot> graphicsIterator = pendingGraphicsSamples.iterator();
        while (graphicsIterator.hasNext() && graphicsForTick.size() < config.maxGraphicsPerTick())
        {
            graphicsForTick.add(graphicsIterator.next());
            graphicsIterator.remove();
        }

        List<ReplayCombatEvent> combatForTick = new ArrayList<>();
        Iterator<ReplayCombatEvent> combatIterator = pendingCombatEvents.iterator();
        while (combatIterator.hasNext())
        {
            ReplayCombatEvent combatEvent = combatIterator.next();
            if (combatEvent.getTick() <= tick)
            {
                if (combatForTick.size() < config.maxCombatEventsPerTick())
                {
                    combatForTick.add(combatEvent);
                }
                combatIterator.remove();
            }
        }

        List<String> activePrayers = new ArrayList<>();
        for (Prayer prayer : Prayer.values())
        {
            if (client.isPrayerActive(prayer))
            {
                activePrayers.add(prayer.name());
            }
        }

        ReplayResourceSnapshot resources = new ReplayResourceSnapshot(
            client.getBoostedSkillLevel(Skill.HITPOINTS),
            client.getRealSkillLevel(Skill.HITPOINTS),
            client.getBoostedSkillLevel(Skill.PRAYER),
            client.getRealSkillLevel(Skill.PRAYER),
            client.getEnergy(),
            client.getBoostedSkillLevel(Skill.ATTACK),
            client.getRealSkillLevel(Skill.ATTACK),
            client.getBoostedSkillLevel(Skill.STRENGTH),
            client.getRealSkillLevel(Skill.STRENGTH),
            client.getBoostedSkillLevel(Skill.DEFENCE),
            client.getRealSkillLevel(Skill.DEFENCE),
            client.getBoostedSkillLevel(Skill.RANGED),
            client.getRealSkillLevel(Skill.RANGED),
            client.getBoostedSkillLevel(Skill.MAGIC),
            client.getRealSkillLevel(Skill.MAGIC),
            client.getVarpValue(VarPlayer.SPECIAL_ATTACK_PERCENT),
            client.getVarpValue(VarPlayer.POISON),
            client.getWeight(),
            activePrayers
        );

        List<ReplayItemSnapshot> equipment = new ArrayList<>();
        ItemContainer equipmentContainer = client.getItemContainer(InventoryID.EQUIPMENT);
        if (equipmentContainer != null && equipmentContainer.getItems() != null)
        {
            Item[] items = equipmentContainer.getItems();
            for (int slot = 0; slot < items.length; slot++)
            {
                Item item = items[slot];
                if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
                {
                    continue;
                }
                equipment.add(new ReplayItemSnapshot(slot, item.getId(), item.getQuantity()));
            }
        }

        List<ReplayItemSnapshot> inventory = new ArrayList<>();
        ItemContainer inventoryContainer = client.getItemContainer(InventoryID.INVENTORY);
        if (inventoryContainer != null && inventoryContainer.getItems() != null)
        {
            Item[] items = inventoryContainer.getItems();
            for (int slot = 0; slot < items.length; slot++)
            {
                Item item = items[slot];
                if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
                {
                    continue;
                }
                inventory.add(new ReplayItemSnapshot(slot, item.getId(), item.getQuantity()));
            }
        }

        ReplayActorRefSnapshot localTarget = toActorRef(
            localPlayer == null ? null : localPlayer.getInteracting(),
            localPlayer,
            tick
        );

        List<Integer> mapRegions = new ArrayList<>();
        int[] mapRegionArray = client.getMapRegions();
        if (mapRegionArray != null)
        {
            for (int mapRegion : mapRegionArray)
            {
                mapRegions.add(mapRegion);
            }
        }

        if (snapshots.size() >= config.maxStoredTicks())
        {
            snapshots.remove(0);
        }

        snapshots.add(new ReplayTickSnapshot(
            tick,
            plane,
            actors,
            eventsForTick,
            projectilesForTick,
            graphicsForTick,
            combatForTick,
            resources,
            equipment,
            inventory,
            localTarget,
            client.getBaseX(),
            client.getBaseY(),
            client.getGameCycle(),
            client.isInInstancedRegion(),
            mapRegions
        ));
    }

    private void addActor(
        List<ReplayActorSnapshot> out,
        Actor actor,
        ActorKind actorKind,
        String label,
        int actorId,
        Player localPlayer,
        int tick
    )
    {
        if (actor == null)
        {
            return;
        }

        WorldPoint worldPoint = actor.getWorldLocation();
        if (worldPoint == null)
        {
            return;
        }

        Actor interacting = actor.getInteracting();
        int actorInstanceId = actorInstanceTracker.resolveActorInstanceId(actor, tick, localPlayer);
        out.add(new ReplayActorSnapshot(
            actorKind,
            label,
            actorId,
            actorInstanceId,
            worldPoint.getX(),
            worldPoint.getY(),
            worldPoint.getPlane(),
            actor.getCurrentOrientation(),
            actor.getAnimation(),
            actor.getHealthRatio(),
            actor.getHealthScale(),
            actor.getCombatLevel(),
            actor.getPoseAnimation(),
            actor.getAnimationFrame(),
            safeActorLabel(interacting, localPlayer),
            actorKindFor(interacting, localPlayer),
            actorIdFor(interacting),
            actorInstanceIdFor(interacting, tick, localPlayer)
        ));
    }

    private ReplayActorRefSnapshot toActorRef(Actor actor, Player localPlayer, int tick)
    {
        if (actor == null)
        {
            return null;
        }

        WorldPoint worldPoint = actor.getWorldLocation();
        if (worldPoint == null)
        {
            return null;
        }

        return new ReplayActorRefSnapshot(
            safeActorLabel(actor, localPlayer),
            actorKindFor(actor, localPlayer),
            actorIdFor(actor),
            actorInstanceIdFor(actor, tick, localPlayer),
            worldPoint.getX(),
            worldPoint.getY(),
            worldPoint.getPlane()
        );
    }

    private int actorInstanceIdFor(Actor actor, int tick, Player localPlayer)
    {
        return actorInstanceTracker.resolveActorInstanceId(actor, tick, localPlayer);
    }

    private static String safeActorLabel(Actor actor, Player localPlayer)
    {
        if (actor == null)
        {
            return null;
        }
        if (actor instanceof Player)
        {
            if (actor == localPlayer)
            {
                return "You";
            }

            String name = actor.getName();
            return name == null || name.trim().isEmpty() ? "Player" : name.trim();
        }
        if (actor instanceof NPC)
        {
            NPC npc = (NPC) actor;
            String name = npc.getName();
            return name == null || name.trim().isEmpty() ? "NPC " + npc.getId() : name.trim();
        }

        String name = actor.getName();
        return name == null || name.trim().isEmpty() ? actor.getClass().getSimpleName() : name.trim();
    }

    private static ActorKind actorKindFor(Actor actor, Player localPlayer)
    {
        if (actor == null)
        {
            return null;
        }
        if (actor instanceof Player)
        {
            return actor == localPlayer ? ActorKind.LOCAL_PLAYER : ActorKind.PLAYER;
        }
        if (actor instanceof NPC)
        {
            return ActorKind.NPC;
        }
        return null;
    }

    private static int actorIdFor(Actor actor)
    {
        if (actor instanceof NPC)
        {
            return ((NPC) actor).getId();
        }
        if (actor instanceof Player)
        {
            return ((Player) actor).getId();
        }
        return -1;
    }

}
