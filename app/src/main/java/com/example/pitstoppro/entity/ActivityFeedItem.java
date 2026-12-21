package com.example.pitstoppro.entity;

/** Unified recent activity entry for Dashboard and Vehicle Profile feeds. */
public class ActivityFeedItem {
    /** Category distinguishing trip, fuel, and service items in the Home recent activity feed. */
    public enum Type { TRIP, FUEL, SERVICE }

    private final Type type;
    private final String title;
    private final String subtitle;
    private final String trailingAmount;
    private final long targetId;

    public ActivityFeedItem(Type type, String title, String subtitle, String trailingAmount, long targetId) {
        this.type = type;
        this.title = title;
        this.subtitle = subtitle;
        this.trailingAmount = trailingAmount;
        this.targetId = targetId;
    }

    public Type getType() { return type; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getTrailingAmount() { return trailingAmount; }
    public long getTargetId() { return targetId; }
}
