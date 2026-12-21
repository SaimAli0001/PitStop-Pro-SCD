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

    public void setResponse(String text) {
        this.response = text;
        this.status = "COMPLETED";
    }

    /** Marks this diagnostic session as failed when the AI backend request cannot complete. */
    public void markFailed() {
        this.status = "OFFLINE";
    }

    public long getSessionId() { return sessionId; }
    public long getVehicleId() { return vehicleId; }
    public String getQuestion() { return question; }
    public String getVehicleContext() { return vehicleContext; }
    public String getResponse() { return response; }
    public String getUrgencyLabel() { return urgencyLabel; }
    public List<String> getPossibleCauses() { return possibleCauses; }
    public String getBasicInspection() { return basicInspection; }
    public String getSafetyWarning() { return safetyWarning; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getStatus() { return status; }
}
