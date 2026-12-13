package com.example.pitstoppro;

import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.data.MockDataProvider;
import com.example.pitstoppro.entity.FuelRecord;
import com.example.pitstoppro.entity.Vehicle;

import org.junit.Before;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Tests vehicle archival/removal from My Garage and historical record preservation. */
public class VehicleDeletionTest {
    private MockDataProvider data;
    private VehicleController vehicleController;
    private FuelController fuelController;
    private ExpenseController expenseController;

    @Before
    public void setUp() {
        data = MockDataProvider.getInstance();
        data.resetAllData();
        vehicleController = new VehicleController();
        fuelController = new FuelController();
        expenseController = new ExpenseController();
    }

    @Test
    public void deleteSelectedVehicle_promotesRemainingAndPreservesHistory() {
        Vehicle first = vehicleController.registerVehicle(
                "Honda", "Civic RS", 2023, "Petrol",
                "LEA-101", "1500cc", "Sedan", 45000, null);
        Vehicle second = vehicleController.registerVehicle(
                "Toyota", "Corolla Altis", 2022, "Petrol",
                "LEA-202", "1800cc", "Sedan", 30000, null);

        // Second is now active; attach fuel & expense history to it before deleting it
        FuelRecord fuel = fuelController.saveFuelEntry(
                second.getVehicleId(), 6000.0, 250.0, 48000.0, true,
                "Petrol (Super)", "PSO", "05 Dec");
        assertNotNull(fuel);
        expenseController.addGeneralExpense(
                second.getVehicleId(), "Other", "Toll tax", 500.0, "05 Dec");

        assertEquals(2, vehicleController.getGarageVehicles().size());
        assertEquals(second.getVehicleId(), vehicleController.getActiveVehicle().getVehicleId());

        // Delete currently selected vehicle (second)
        boolean deleted = vehicleController.removeVehicleFromGarage(second.getVehicleId());
        assertTrue(deleted);

        // Verify removed from active Garage and lookup, remaining vehicle selected
        List<Vehicle> activeGarage = vehicleController.getGarageVehicles();
        assertEquals(1, activeGarage.size());
        assertEquals(first.getVehicleId(), activeGarage.get(0).getVehicleId());
        assertEquals(first.getVehicleId(), vehicleController.getActiveVehicle().getVehicleId());
        assertNull(vehicleController.getVehicleById(second.getVehicleId()));

        // Verify vehicle is archived (not silently stripped of its historical records)
        assertEquals(1, vehicleController.getArchivedVehicles().size());
        assertEquals(1, data.getFuelRecordsForVehicle(second.getVehicleId()).size());
        assertEquals(2, data.getExpensesForVehicle(second.getVehicleId()).size());

        // Delete final vehicle -> returns cleanly to empty state
        assertTrue(vehicleController.removeVehicleFromGarage(first.getVehicleId()));
        assertTrue(vehicleController.getGarageVehicles().isEmpty());
        assertNull(vehicleController.getActiveVehicle());
        assertEquals(2, vehicleController.getArchivedVehicles().size());
    }

    @Test
    public void deleteNonSelectedVehicle_keepsSelectedActiveAndNonExistentFailsCleanly() {
        Vehicle v1 = vehicleController.registerVehicle(
                "Kia", "Sportage", 2024, "Petrol", "ABC-10", "2000cc", "SUV", 12000, null);
        Vehicle v2 = vehicleController.registerVehicle(
                "Hyundai", "Elantra", 2023, "Hybrid", "XYZ-20", "1600cc", "Sedan", 8000, null);

        assertEquals(v2.getVehicleId(), vehicleController.getActiveVehicle().getVehicleId());

        assertTrue(vehicleController.removeVehicleFromGarage(v1.getVehicleId()));
        assertEquals(1, vehicleController.getGarageVehicles().size());
        assertEquals(v2.getVehicleId(), vehicleController.getActiveVehicle().getVehicleId());
        assertFalse(vehicleController.removeVehicleFromGarage(v1.getVehicleId()));
    }
}
