package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.entity.Vehicle;

import java.util.Locale;

/** Modal helper for user-configured maintenance items (km + optional calendar intervals). */
public final class AddMaintenanceDialogHelper {
    private AddMaintenanceDialogHelper() {}

    /**
     * Displays a modal dialog for creating a new maintenance schedule item with preset chips and
     * odometer/calendar interval validation.
     *
     * @param context the hosting context used to inflate and display the dialog
     * @param vehicle the vehicle to attach the maintenance schedule to (no-op if {@code null})
     * @param onSaved optional callback invoked after the schedule item is persisted
     */
    public static void show(Context context, Vehicle vehicle, Runnable onSaved) {
        if (context == null || vehicle == null) return;
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_add_maintenance, null);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(view)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        EditText etName = view.findViewById(R.id.etMaintComponentName);
        EditText etIntervalKm = view.findViewById(R.id.etMaintIntervalKm);
        EditText etEarlyKm = view.findViewById(R.id.etMaintEarlyAlertKm);
        EditText etLastOdo = view.findViewById(R.id.etMaintLastServiceOdo);
        EditText etIntervalDays = view.findViewById(R.id.etMaintIntervalDays);
        EditText etEarlyDays = view.findViewById(R.id.etMaintEarlyAlertDays);

        etLastOdo.setText(String.format(Locale.US, "%.0f", Math.max(0.0, vehicle.getCurrentOdometerKm())));

        view.findViewById(R.id.chipPresetEngineOil).setOnClickListener(v -> {
            etName.setText("Engine Oil");
            etIntervalKm.setText("5000");
            etEarlyKm.setText("500");
            etIntervalDays.setText("180");
            etEarlyDays.setText("7");
        });
        view.findViewById(R.id.chipPresetAirFilter).setOnClickListener(v -> {
            etName.setText("Air Filter");
            etIntervalKm.setText("10000");
            etEarlyKm.setText("1000");
            etIntervalDays.setText("365");
            etEarlyDays.setText("14");
        });
        view.findViewById(R.id.chipPresetBrakePads).setOnClickListener(v -> {
            etName.setText("Brake Pads");
            etIntervalKm.setText("30000");
            etEarlyKm.setText("2000");
            etIntervalDays.setText("");
            etEarlyDays.setText("7");
        });

        view.findViewById(R.id.btnMaintCancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnMaintSave).setOnClickListener(v -> {
            String name = etName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(context, "Enter component name", Toast.LENGTH_SHORT).show();
                return;
            }
            double intervalKm = parseDoubleOrZero(etIntervalKm.getText().toString());
            double earlyKm = parseDoubleOrZero(etEarlyKm.getText().toString());
            Integer intervalDays = parsePositiveIntOrNull(etIntervalDays.getText().toString());
            Integer earlyDays = parsePositiveIntOrNull(etEarlyDays.getText().toString());
            if (earlyDays == null) earlyDays = 7;

            if (intervalKm <= 0 && intervalDays == null) {
                Toast.makeText(context, "Enter an interval in km or days", Toast.LENGTH_SHORT).show();
                return;
            }
            if (intervalKm > 0 && earlyKm > intervalKm) {
                Toast.makeText(context, "Early alert km cannot exceed interval km", Toast.LENGTH_SHORT).show();
                return;
            }
            double lastOdo;
            try {
                String raw = etLastOdo.getText().toString().trim();
                lastOdo = raw.isEmpty() ? vehicle.getCurrentOdometerKm() : Double.parseDouble(raw);
            } catch (NumberFormatException ex) {
                Toast.makeText(context, "Invalid last service odometer", Toast.LENGTH_SHORT).show();
                return;
            }
            if (lastOdo < 0) {
                Toast.makeText(context, "Odometer cannot be negative", Toast.LENGTH_SHORT).show();
                return;
            }

            new MaintenanceController().createItemAsync(
                    vehicle.getVehicleId(),
                    name,
                    intervalKm,
                    earlyKm,
                    lastOdo,
                    intervalDays,
                    earlyDays,
                    created -> {
                        Toast.makeText(context, "Maintenance schedule saved", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        if (onSaved != null) onSaved.run();
                    }
            );
        });

        dialog.show();
    }

    private static double parseDoubleOrZero(String text) {
        if (text == null || text.trim().isEmpty()) return 0.0;
        try {
            return Math.max(0.0, Double.parseDouble(text.trim()));
        } catch (NumberFormatException ex) {
            return 0.0;
        }
    }

    private static Integer parsePositiveIntOrNull(String text) {
        if (text == null || text.trim().isEmpty()) return null;
        try {
            int v = Integer.parseInt(text.trim());
            return v > 0 ? v : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
