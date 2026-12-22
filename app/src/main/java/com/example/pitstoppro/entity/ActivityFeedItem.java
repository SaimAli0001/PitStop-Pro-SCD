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

    /**
     * Creates an activity feed entry for dashboard or vehicle profile display.
     *
     * @param type entry category ({@link Type#TRIP}, {@link Type#FUEL}, or {@link Type#SERVICE})
     * @param title primary display title
     * @param subtitle secondary metadata line
     * @param trailingAmount formatted trailing amount text, or empty string when omitted
     * @param targetId identifier of the underlying trip, fuel, or service record
     */
    public ActivityFeedItem(Type type, String title, String subtitle, String trailingAmount, long targetId) {
        this.type = type;
        this.title = title;
        this.subtitle = subtitle;
        this.trailingAmount = trailingAmount;
        this.targetId = targetId;
    }

    /** Returns the activity entry category. */
    public Type getType() { return type; }
    /** Returns the primary display title. */
    public String getTitle() { return title; }
    /** Returns the secondary metadata subtitle. */
    public String getSubtitle() { return subtitle; }
    /** Returns the formatted trailing amount label. */
    public String getTrailingAmount() { return trailingAmount; }
    /** Returns the identifier of the linked domain record. */
    public long getTargetId() { return targetId; }
}
