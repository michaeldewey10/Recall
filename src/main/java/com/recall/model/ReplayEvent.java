package com.recall.model;

public class ReplayEvent
{
    private final int tick;
    private final ReplayEventType type;
    private final String subject;
    private final String details;

    public ReplayEvent(int tick, ReplayEventType type, String subject, String details)
    {
        this.tick = tick;
        this.type = type;
        this.subject = subject;
        this.details = details;
    }

    public int getTick()
    {
        return tick;
    }

    public ReplayEventType getType()
    {
        return type;
    }

    public String getSubject()
    {
        return subject;
    }

    public String getDetails()
    {
        return details;
    }
}
