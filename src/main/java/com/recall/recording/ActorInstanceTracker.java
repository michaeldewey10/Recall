package com.recall.recording;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;

@Singleton
public class ActorInstanceTracker
{
    private static final int PLAYER_INSTANCE_PREFIX = 0x40000000;
    private static final int LOCAL_PLAYER_INSTANCE_ID = PLAYER_INSTANCE_PREFIX | 1;

    private final IdentityHashMap<Actor, Integer> actorInstanceByRef = new IdentityHashMap<>();
    private final Map<Integer, Integer> npcSpawnSequenceByIndex = new HashMap<>();
    private final Map<Integer, Integer> npcCurrentInstanceIdByIndex = new HashMap<>();
    private final Map<Integer, Integer> npcLastSeenTickByIndex = new HashMap<>();

    public synchronized void reset()
    {
        actorInstanceByRef.clear();
        npcSpawnSequenceByIndex.clear();
        npcCurrentInstanceIdByIndex.clear();
        npcLastSeenTickByIndex.clear();
    }

    public synchronized void sync(Client client, int tick)
    {
        if (client == null)
        {
            return;
        }

        Set<Integer> liveNpcIndices = new HashSet<>();

        NPC[] npcs = client.getNpcs();
        if (npcs != null)
        {
            for (NPC npc : npcs)
            {
                if (npc == null)
                {
                    continue;
                }

                int index = npc.getIndex();
                int instanceId = ensureNpcInstanceId(index, tick);
                npcLastSeenTickByIndex.put(index, tick);
                liveNpcIndices.add(index);
                actorInstanceByRef.put(npc, instanceId);
            }
        }

        actorInstanceByRef.entrySet().removeIf(entry ->
            entry.getKey() instanceof NPC && !liveNpcIndices.contains(((NPC) entry.getKey()).getIndex())
        );

        Player localPlayer = client.getLocalPlayer();
        if (localPlayer != null)
        {
            actorInstanceByRef.put(localPlayer, LOCAL_PLAYER_INSTANCE_ID);
        }

        Player[] players = client.getPlayers();
        if (players != null)
        {
            for (Player player : players)
            {
                if (player == null || player == localPlayer)
                {
                    continue;
                }
                actorInstanceByRef.put(player, playerInstanceId(player));
            }
        }
    }

    public synchronized int resolveActorInstanceId(Actor actor, int tick, Player localPlayer)
    {
        if (actor == null)
        {
            return -1;
        }

        Integer cached = actorInstanceByRef.get(actor);
        if (cached != null)
        {
            return cached;
        }

        if (actor instanceof NPC)
        {
            NPC npc = (NPC) actor;
            int index = npc.getIndex();
            int instanceId = ensureNpcInstanceId(index, tick);
            npcLastSeenTickByIndex.put(index, tick);
            actorInstanceByRef.put(actor, instanceId);
            return instanceId;
        }

        if (actor instanceof Player)
        {
            int instanceId = actor == localPlayer
                ? LOCAL_PLAYER_INSTANCE_ID
                : playerInstanceId((Player) actor);
            actorInstanceByRef.put(actor, instanceId);
            return instanceId;
        }

        return -1;
    }

    private int ensureNpcInstanceId(int npcIndex, int tick)
    {
        Integer lastSeenTick = npcLastSeenTickByIndex.get(npcIndex);
        Integer currentInstanceId = npcCurrentInstanceIdByIndex.get(npcIndex);

        if (lastSeenTick == null || currentInstanceId == null || (tick - lastSeenTick) > 1)
        {
            int nextSequence = npcSpawnSequenceByIndex.getOrDefault(npcIndex, 0) + 1;
            npcSpawnSequenceByIndex.put(npcIndex, nextSequence);
            currentInstanceId = encodeNpcInstanceId(npcIndex, nextSequence);
            npcCurrentInstanceIdByIndex.put(npcIndex, currentInstanceId);
        }

        return currentInstanceId;
    }

    private static int encodeNpcInstanceId(int npcIndex, int sequence)
    {
        return ((npcIndex & 0x7FFF) << 16) | (sequence & 0xFFFF);
    }

    private static int playerInstanceId(Player player)
    {
        String name = player.getName();
        if (name == null || name.trim().isEmpty())
        {
            return PLAYER_INSTANCE_PREFIX | (player.getId() & 0x3FFFFFFF);
        }

        int hash = name.trim().toLowerCase().hashCode();
        return PLAYER_INSTANCE_PREFIX | (hash & 0x3FFFFFFF);
    }
}
