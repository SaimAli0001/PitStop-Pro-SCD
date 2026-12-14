package com.example.pitstoppro;

import com.example.pitstoppro.control.TrackingStateMachine;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests covering continuous background monitoring state transitions, power profiles,
 * process recreation recovery, Force Stop / Task Manager stop compliance, and stationary handling.
 */
public class ContinuousMonitoringStateMachineTest {

    @Test
    public void enableMonitoring_persistsAcrossBackgroundingLockAndRecentsSwipe() {
        TrackingStateMachine sm = new TrackingStateMachine();
        assertEquals(TrackingStateMachine.MonitoringState.DISABLED, sm.getState());
        assertFalse(sm.shouldServiceRemainAlive());

        assertEquals(TrackingStateMachine.MonitoringState.IDLE_MONITORING, sm.enableMonitoring());
        assertTrue(sm.isMonitoringEnabled());
        assertTrue(sm.shouldServiceRemainAlive());
        assertEquals(TrackingStateMachine.GpsPowerProfile.LOW_POWER_IDLE, sm.getPowerProfile());

        // Station watch prevents idle downgrade while evaluating fuel stop
        sm.onProbableVehicleMovement();
        sm.onVehicleStopped();
        assertEquals(TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY, sm.getState());
        assertTrue(sm.shouldAllowIdleDowngrade());

        sm.onStationApproached();
        assertEquals(TrackingStateMachine.MonitoringState.STATION_WATCH, sm.getState());
        assertFalse(sm.shouldAllowIdleDowngrade());
        assertEquals(TrackingStateMachine.GpsPowerProfile.HIGH_ACCURACY_ACTIVE, sm.getPowerProfile());
    }

    @Test
    public void stationaryVehicleAfterTrip_keepsServiceAliveAndResumesOnNextDeparture() {
        TrackingStateMachine sm = new TrackingStateMachine();
        sm.enableMonitoring();
        sm.onProbableVehicleMovement();
        assertEquals(TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE, sm.getState());
        sm.onCandidatePromotedToProvisional();
        assertEquals(TrackingStateMachine.MonitoringState.PROVISIONAL_TRIP, sm.getState());
        sm.onCandidateConfirmed();
        assertEquals(TrackingStateMachine.MonitoringState.CONFIRMED_TRIP, sm.getState());

        // Vehicle stops normally -> enters VEHICLE_STATIONARY (service stays alive!)
        sm.onVehicleStopped();
        assertEquals(TrackingStateMachine.MonitoringState.VEHICLE_STATIONARY, sm.getState());
        assertTrue(sm.shouldServiceRemainAlive());
        assertEquals(TrackingStateMachine.GpsPowerProfile.STATIONARY_WATCH, sm.getPowerProfile());

        // Prolonged stop steps down to low-power IDLE_MONITORING without stopping service
        sm.onStationaryIdleCooldownElapsed();
        assertEquals(TrackingStateMachine.MonitoringState.IDLE_MONITORING, sm.getState());
        assertTrue(sm.shouldServiceRemainAlive());
        assertEquals(TrackingStateMachine.GpsPowerProfile.LOW_POWER_IDLE, sm.getPowerProfile());

        // User drives again -> resumes candidate tracking seamlessly
        sm.onProbableVehicleMovement();
        assertEquals(TrackingStateMachine.MonitoringState.VEHICLE_CANDIDATE, sm.getState());
        assertEquals(TrackingStateMachine.GpsPowerProfile.HIGH_ACCURACY_ACTIVE, sm.getPowerProfile());
    }

    @Test
    public void processRecreationRecovery_andUserDisableCompliance() {
        TrackingStateMachine sm = new TrackingStateMachine();

        // System process kill + START_STICKY recreation recovers active candidate safely without duplication
        assertEquals(TrackingStateMachine.MonitoringState.PROVISIONAL_TRIP,
                sm.restoreState(true, TrackingStateMachine.MonitoringState.PROVISIONAL_TRIP, true, false));

        // System recreation recovers confirmed active trip safely
        assertEquals(TrackingStateMachine.MonitoringState.CONFIRMED_TRIP,
                sm.restoreState(true, TrackingStateMachine.MonitoringState.CONFIRMED_TRIP, false, true));

        // Explicit user disable / Stop Monitoring / Task Manager Stop respected & not bypassed
        sm.disableMonitoring();
        assertEquals(TrackingStateMachine.MonitoringState.DISABLED, sm.getState());
        assertFalse(sm.shouldServiceRemainAlive());
        assertEquals(TrackingStateMachine.GpsPowerProfile.NONE, sm.getPowerProfile());
        assertEquals(TrackingStateMachine.MonitoringState.DISABLED,
                sm.restoreState(false, TrackingStateMachine.MonitoringState.IDLE_MONITORING, false, false));
    }
}
