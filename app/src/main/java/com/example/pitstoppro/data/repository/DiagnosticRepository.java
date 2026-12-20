package com.example.pitstoppro.data.repository;

import android.os.Handler;
import android.os.Looper;

import com.example.pitstoppro.data.dao.DiagnosticSessionDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.DiagnosticSession;

import java.util.ArrayList;
import java.util.List;

/** Room-backed repository persisting AI Care Assistant diagnostic conversations per vehicle. */
public class DiagnosticRepository {
    private final DiagnosticSessionDao sessionDao;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public DiagnosticRepository(PitStopDatabase db) {
        this.sessionDao = db.diagnosticSessionDao();
    }

    public List<DiagnosticSession> getSessionsForVehicleSync(long vehicleId) {
        List<DiagnosticSession> list = new ArrayList<>();
        for (DiagnosticSessionEntity e : sessionDao.getSessionsForVehicleSync(vehicleId)) {
            list.add(EntityMapper.toDomain(e));
        }
        return list;
    }

    public DiagnosticSession saveSessionSync(long vehicleId, String question, String contextSnapshot,
                                             String response, String urgencyLabel,
                                             List<String> possibleCauses, String basicInspection,
                                             String safetyWarning, String providerName, String status) {
        DiagnosticSessionEntity e = new DiagnosticSessionEntity();
        e.vehicleId = vehicleId;
        e.question = question;
        e.vehicleContextSnapshot = contextSnapshot;
        e.response = response;
        e.urgencyLabel = urgencyLabel;
        e.possibleCauses = possibleCauses;
        e.basicInspection = basicInspection;
        e.safetyWarning = safetyWarning;
        e.providerName = providerName;
        e.status = status;
        e.createdAt = System.currentTimeMillis();
        e.sessionId = sessionDao.insertSession(e);
        return EntityMapper.toDomain(e);
    }

    public void getSessionsAsync(long vehicleId, ResultCallback<List<DiagnosticSession>> callback) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            List<DiagnosticSession> list = getSessionsForVehicleSync(vehicleId);
            if (callback != null) {
                mainHandler.post(() -> callback.onResult(list));
            }
        });
    }

    public void clearSessionsForVehicleAsync(long vehicleId, Runnable onDone) {
        PitStopDatabase.DB_EXECUTOR.execute(() -> {
            sessionDao.deleteForVehicle(vehicleId);
            if (onDone != null) {
                mainHandler.post(onDone);
            }
        });
    }
}
