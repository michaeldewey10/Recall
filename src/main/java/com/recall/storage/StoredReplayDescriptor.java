package com.recall.storage;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class StoredReplayDescriptor
{
    private static final DateTimeFormatter LIST_FORMAT =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final String fileName;
    private final String label;
    private final Instant startedAt;
    private final Instant endedAt;
    private final int tickCount;

    public StoredReplayDescriptor(String fileName, String label, Instant startedAt, Instant endedAt, int tickCount)
    {
        this.fileName = fileName;
        this.label = label;
        this.startedAt = startedAt;
        this.endedAt = endedAt;
        this.tickCount = tickCount;
    }

    public String getFileName()
    {
        return fileName;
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

    public int getTickCount()
    {
        return tickCount;
    }

    @Override
    public String toString()
    {
        String ended = endedAt == null ? "unknown time" : LIST_FORMAT.format(endedAt);
        return ended + " | " + label + " | " + tickCount + " ticks";
    }
}
