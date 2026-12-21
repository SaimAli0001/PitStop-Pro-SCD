package com.example.pitstoppro.entity;

import java.time.LocalDateTime;
import java.util.List;

/** AI Care Assistant diagnostic question-and-guidance session. */
public class DiagnosticSession {
    private long sessionId;
    private long vehicleId;
    private String question;
    private String vehicleContext;
    private String response;
    private String urgencyLabel;
    private List<String> possibleCauses;
    private String basicInspection;
    private String safetyWarning;
    private LocalDateTime createdAt;
    private String status;

    /**
     * Creates a diagnostic session holding the user prompt, sanitized context, and AI guidance.
     *
     * @param sessionId unique session identifier
     * @param vehicleId identifier of the associated vehicle
     * @param question user-entered symptom or maintenance question
     * @param vehicleContext serialized vehicle context sent with the prompt
     * @param response formatted assistant response text
     * @param urgencyLabel urgency classification label
     * @param possibleCauses list of likely causes returned by the assistant
     * @param basicInspection suggested basic inspection steps
     * @param safetyWarning safety caution message, if any
     * @param createdAt timestamp when the session was created
     * @param status session state label (for example {@code "COMPLETED"} or {@code "OFFLINE"})
     */
    public DiagnosticSession(long sessionId, long vehicleId, String question, String vehicleContext,
                             String response, String urgencyLabel, List<String> possibleCauses,
                             String basicInspection, String safetyWarning,
                             LocalDateTime createdAt, String status) {
        this.sessionId = sessionId;
        this.vehicleId = vehicleId;
        this.question = question;
        this.vehicleContext = vehicleContext;
        this.response = response;
        this.urgencyLabel = urgencyLabel;
        this.possibleCauses = possibleCauses;
        this.basicInspection = basicInspection;
        this.safetyWarning = safetyWarning;
        this.createdAt = createdAt;
        this.status = status;
    }

    /**
     * Stores the assistant response text and marks the session status as {@code "COMPLETED"}.
     *
     * @param text formatted diagnostic response
     */
    public void setResponse(String text) {
        this.response = text;
        this.status = "COMPLETED";
    }

    /** Marks this diagnostic session as failed when the AI backend request cannot complete. */
    public void markFailed() {
        this.status = "OFFLINE";
    }

    /** Returns the session identifier. */
    public long getSessionId() { return sessionId; }
    /** Returns the associated vehicle identifier. */
    public long getVehicleId() { return vehicleId; }
    /** Returns the user's diagnostic question. */
    public String getQuestion() { return question; }
    /** Returns the vehicle context summary attached to the question. */
    public String getVehicleContext() { return vehicleContext; }
    /** Returns the assistant's diagnostic response text. */
    public String getResponse() { return response; }
    /** Returns the urgency classification label. */
    public String getUrgencyLabel() { return urgencyLabel; }
    /** Returns the list of possible causes. */
    public List<String> getPossibleCauses() { return possibleCauses; }
    /** Returns the suggested basic inspection guidance. */
    public String getBasicInspection() { return basicInspection; }
    /** Returns the safety warning text, if present. */
    public String getSafetyWarning() { return safetyWarning; }
    /** Returns the session creation timestamp. */
    public LocalDateTime getCreatedAt() { return createdAt; }
    /** Returns the current session status label. */
    public String getStatus() { return status; }
}
