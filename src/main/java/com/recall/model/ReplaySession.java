package com.recall.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ReplaySession
{
    private final String label;
    private final Instant startedAt;
    private final Instant endedAt;
    private final List<ReplayTickSnapshot> ticks;

    public ReplaySession(String label, Instant startedAt, Instant endedAt, List<ReplayTickSnapshot> ticks)
    {
        this.label = label;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.ticks = Collections.unmodifiableList(new ArrayList<>(ticks));
    }

    public String getLabel()
    {
        return label;
    }

    public Instant getStartedAt()
    {
        return startedAt;
    }

    public Instant getEndedAt()
    {
        return endedAt;
    }

    public List<ReplayTickSnapshot> getTicks()
    {
        return ticks;
    }

    public int size()
    {
        return ticks.size();
    }

    public ReplayTickSnapshot getTickAt(int index)
    {
        if (index < 0 || index >= ticks.size())
        {
            return null;
        }

        return ticks.get(index);
    }
}
