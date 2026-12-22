package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.entity.Vehicle;

/** Reusable modal dialog for adding general/repair/maintenance expenses. */
public final class AddExpenseDialogHelper {
    private AddExpenseDialogHelper() {}

    /**
     * Shows the Add Expense dialog with the {@code "Other"} category selected and empty inputs.
     *
     * @param context the hosting context used to inflate and display the dialog
     * @param vehicle the vehicle to associate the new expense with (no-op if {@code null})
     * @param onSaved optional callback invoked on the UI thread after the expense is saved
     */
    public static void show(Context context, Vehicle vehicle, Runnable onSaved) {
        showPrefilled(context, vehicle, "Other", "", "", null, null, onSaved);
    }

    /**
     * Shows the Add Expense dialog pre-populated with an optional category hint, description,
     * amount, and linked receipt metadata.
     *
     * @param context       the hosting context used to inflate and display the dialog
     * @param vehicle       the vehicle to associate the new expense with (no-op if {@code null})
     * @param categoryHint  initial category chip ({@code "Other"}, {@code "Repairs"}, or
     *                      {@code "Maintenance"}; defaults to {@code "Other"} when blank)
     * @param prefillDesc   optional initial description text
     * @param prefillAmount optional initial PKR amount text
     * @param receiptId     optional ID of a draft receipt record to link
     * @param receiptPath   optional local image path of the linked receipt
     * @param onSaved       optional callback invoked after the expense is saved
     */
    public static void showPrefilled(Context context, Vehicle vehicle, String categoryHint,
                                     String prefillDesc, String prefillAmount,
                                     Long receiptId, String receiptPath, Runnable onSaved) {
        if (vehicle == null) return;
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_add_expense, null);
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setView(view)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        TextView chipOther = view.findViewById(R.id.chipExpCatOther);
        TextView chipRepairs = view.findViewById(R.id.chipExpCatRepairs);
        TextView chipMaint = view.findViewById(R.id.chipExpCatMaint);
        EditText etDesc = view.findViewById(R.id.etExpDescription);
        EditText etAmount = view.findViewById(R.id.etExpAmount);

        if (prefillDesc != null && !prefillDesc.trim().isEmpty()) {
            etDesc.setText(prefillDesc.trim());
        }
        if (prefillAmount != null && !prefillAmount.trim().isEmpty()) {
            etAmount.setText(prefillAmount.trim());
        }

        final String[] selectedCategory = {categoryHint != null && !categoryHint.isEmpty() ? categoryHint : "Other"};
        styleChip(context, chipOther, "Other".equals(selectedCategory[0]));
        styleChip(context, chipRepairs, "Repairs".equals(selectedCategory[0]));
        styleChip(context, chipMaint, "Maintenance".equals(selectedCategory[0]));

        View.OnClickListener catClick = v -> {
            if (v == chipOther) selectedCategory[0] = "Other";
            else if (v == chipRepairs) selectedCategory[0] = "Repairs";
            else selectedCategory[0] = "Maintenance";
            styleChip(context, chipOther, "Other".equals(selectedCategory[0]));
            styleChip(context, chipRepairs, "Repairs".equals(selectedCategory[0]));
            styleChip(context, chipMaint, "Maintenance".equals(selectedCategory[0]));
        };
        chipOther.setOnClickListener(catClick);
        chipRepairs.setOnClickListener(catClick);
        chipMaint.setOnClickListener(catClick);

        view.findViewById(R.id.btnExpCancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnExpScan).setOnClickListener(v -> {
            dialog.dismiss();
            context.startActivity(new Intent(context, ExpenseActivity.class));
        });
        view.findViewById(R.id.btnExpSave).setOnClickListener(v -> {
            String desc = etDesc.getText().toString().trim();
            String amtStr = etAmount.getText().toString().trim();
            if (desc.isEmpty() || amtStr.isEmpty()) {
                Toast.makeText(context, "Enter description and PKR amount", Toast.LENGTH_SHORT).show();
                return;
            }
            double amt;
            try {
                amt = Double.parseDouble(amtStr);
            } catch (NumberFormatException ex) {
                Toast.makeText(context, "Invalid PKR amount", Toast.LENGTH_SHORT).show();
                return;
            }
            if (amt <= 0) {
                Toast.makeText(context, "Amount must be greater than zero", Toast.LENGTH_SHORT).show();
                return;
            }
            new ExpenseController().addGeneralExpenseAsync(
                    vehicle.getVehicleId(), selectedCategory[0], desc, amt, "Today",
                    receiptId, receiptPath, () -> {
                        Toast.makeText(context, "Expense saved", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        if (onSaved != null) onSaved.run();
                    });
        });

        dialog.show();
    }

    private static void styleChip(Context context, TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_btn_lime : R.drawable.bg_btn_dark);
        tv.setTextColor(ContextCompat.getColor(context,
                active ? R.color.accent_lime_text_on : R.color.text_secondary));
    }
}
