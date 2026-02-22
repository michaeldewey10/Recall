package com.recall.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReplayTickSnapshot
{
    private final int tick;
    private final int plane;
    private final int baseX;
    private final int baseY;
    private final int gameCycle;
    private final boolean instancedRegion;
    private final List<Integer> mapRegions;
    private final List<ReplayActorSnapshot> actors;
    private final List<ReplayEvent> events;
    private final List<ReplayProjectileSnapshot> projectiles;
    private final List<ReplayGraphicsSnapshot> graphics;
    private final List<ReplayCombatEvent> combatEvents;
    private final ReplayResourceSnapshot resources;
    private final List<ReplayItemSnapshot> equipment;
    private final List<ReplayItemSnapshot> inventory;
    private final ReplayActorRefSnapshot localTarget;

    public ReplayTickSnapshot(int tick, int plane, List<ReplayActorSnapshot> actors, List<ReplayEvent> events)
    {
        this(
            tick,
            plane,
            actors,
            events,
            Collections.emptyList(),
            Collections.emptyList(),
            Collections.emptyList(),
            null,
            Collections.emptyList(),
            Collections.emptyList(),
            null,
            0,
            0,
            0,
            false,
            Collections.emptyList()
        );
    }

    public ReplayTickSnapshot(
        int tick,
        int plane,
        List<ReplayActorSnapshot> actors,
        List<ReplayEvent> events,
        List<ReplayProjectileSnapshot> projectiles,
        List<ReplayGraphicsSnapshot> graphics,
        List<ReplayCombatEvent> combatEvents,
        ReplayResourceSnapshot resources,
        List<ReplayItemSnapshot> equipment
    )
    {
        this(
            tick,
            plane,
            actors,
            events,
            projectiles,
            graphics,
            combatEvents,
            resources,
            equipment,
            Collections.emptyList(),
            null,
            0,
            0,
            0,
            false,
            Collections.emptyList()
        );
    }

    public ReplayTickSnapshot(
        int tick,
        int plane,
        List<ReplayActorSnapshot> actors,
        List<ReplayEvent> events,
        List<ReplayProjectileSnapshot> projectiles,
        List<ReplayGraphicsSnapshot> graphics,
        List<ReplayCombatEvent> combatEvents,
        ReplayResourceSnapshot resources,
        List<ReplayItemSnapshot> equipment,
        List<ReplayItemSnapshot> inventory,
        ReplayActorRefSnapshot localTarget,
        int baseX,
        int baseY,
        int gameCycle,
        boolean instancedRegion,
        List<Integer> mapRegions
    )
    {
        this.tick = tick;
        this.plane = plane;
        this.baseX = baseX;
        this.baseY = baseY;
        this.gameCycle = gameCycle;
        this.instancedRegion = instancedRegion;
        this.mapRegions = Collections.unmodifiableList(
            mapRegions == null ? new ArrayList<>() : new ArrayList<>(mapRegions)
        );
        this.actors = Collections.unmodifiableList(new ArrayList<>(actors));
        this.events = Collections.unmodifiableList(new ArrayList<>(events));
        this.projectiles = Collections.unmodifiableList(new ArrayList<>(projectiles));
        this.graphics = Collections.unmodifiableList(new ArrayList<>(graphics));
        this.combatEvents = Collections.unmodifiableList(new ArrayList<>(combatEvents));
        this.resources = resources;
        this.equipment = Collections.unmodifiableList(new ArrayList<>(equipment));
        this.inventory = Collections.unmodifiableList(new ArrayList<>(inventory));
        this.localTarget = localTarget;
    }

    public int getTick()
    {
        return tick;
    }

    public int getPlane()
    {
        return plane;
    }

    public int getBaseX()
    {
        return baseX;
    }

    public int getBaseY()
    {
        return baseY;
    }

    public int getGameCycle()
    {
        return gameCycle;
    }

    public boolean isInstancedRegion()
    {
        return instancedRegion;
    }

    public List<Integer> getMapRegions()
    {
        return mapRegions;
    }

    public List<ReplayActorSnapshot> getActors()
    {
        return actors;
    }

    public List<ReplayEvent> getEvents()
    {
        return events;
    }

    public List<ReplayProjectileSnapshot> getProjectiles()
    {
        return projectiles;
    }

    public List<ReplayGraphicsSnapshot> getGraphics()
    {
        return graphics;
    }

    public List<ReplayCombatEvent> getCombatEvents()
    {
        return combatEvents;
    }

    public ReplayResourceSnapshot getResources()
    {
        return resources;
    }

    public List<ReplayItemSnapshot> getEquipment()
    {
        return equipment;
    }

    public List<ReplayItemSnapshot> getInventory()
    {
        return inventory;
    }

    public ReplayActorRefSnapshot getLocalTarget()
    {
        return localTarget;
    }
}
