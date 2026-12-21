package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.FuelController;
import com.example.pitstoppro.control.VehicleAssociationPolicy;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.FuelPriceInfo;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.service.NotificationHelper;
import com.example.pitstoppro.service.StationPromptActionReceiver;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * SCD Fuel Boundary Activity implementing Petrol Station Prompt handling, explicit Vehicle selection,
 * notified Pakistan fuel price lookup, and fuel submission via {@link FuelController}
 * (or mileage/history view via {@link FuelTabFragment} when {@link #EXTRA_FUEL_LIST_MODE} is set).
 */
public class FuelActivity extends AppCompatActivity {
    public static final String EXTRA_FUEL_LIST_MODE = "extra_fuel_list_mode";
    private static final String TAG_FUEL_FRAGMENT = "scd_fuel_fragment";

    private final FuelController controller = new FuelController();
    private final VehicleController vehicleController = new VehicleController();

    private boolean fuelListMode = false;
    private EditText etAmountPaid;
    private EditText etPricePerLitre;
    private TextView tvEstimatedLitres;
    private CheckBox cbFullTank;
    private EditText etOdometer;
    private TextView tvFuelOdometerHelper;
    private TextView tvFuelGrade;
    private EditText etPetrolStation;
    private EditText etDateTime;
    private View cardStationPrefill;
    private TextView tvPrefillDetail;
    private View cardVehicleWarning;
    private TextView tvVehicleWarning;
    private View tvFuelVehicleLabel;
    private View dropdownFuelVehicle;
    private TextView tvSelectedVehicle;
    private TextView tvSelectedVehicleMeta;
    private TextView tvFuelPriceRateMeta;
    private View btnRefreshFuelPrice;
    private View tvFuelPriceAttribution;

    private List<Vehicle> nonArchivedVehicles = Collections.emptyList();
    private Vehicle activeVehicle;
    private boolean fromStationPrompt = false;
    private String promptPlaceId = "";
    private String stationArg = "";
    private Long stationDbId = null;
    private Long linkedReceiptId = null;
    private String linkedReceiptPath = null;

    private boolean programmaticOdometerUpdate = false;
    private boolean userEditedOdometer = false;
    private boolean userEditedFuelGrade = false;
    private boolean programmaticPriceUpdate = false;
    private boolean userEditedPrice = false;
    private FuelPriceInfo latestPriceInfo = null;
    private int priceRequestSeq = 0;

    private final ActivityResultLauncher<Intent> scannerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    applyScannedReceipt(result.getData());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        controller.ensureInitialized(this);
        fuelListMode = getIntent().getBooleanExtra(EXTRA_FUEL_LIST_MODE, false)
                && !(this instanceof AddFuelRecordActivity);

        if (fuelListMode) {
            setContentView(R.layout.activity_boundary_host);
            UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));
            if (getSupportFragmentManager().findFragmentByTag(TAG_FUEL_FRAGMENT) == null) {
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.boundary_fragment_container, new FuelTabFragment(), TAG_FUEL_FRAGMENT)
                        .commitNowAllowingStateLoss();
            }
            return;
        }

        setContentView(R.layout.activity_add_fuel_record);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.addFuelRoot));

        cardStationPrefill = findViewById(R.id.cardStationPrefill);
        tvPrefillDetail = findViewById(R.id.tvPrefillStationDetail);
        cardVehicleWarning = findViewById(R.id.cardFuelVehicleWarning);
        tvVehicleWarning = findViewById(R.id.tvFuelVehicleWarning);
        tvFuelVehicleLabel = findViewById(R.id.tvFuelVehicleLabel);
        dropdownFuelVehicle = findViewById(R.id.dropdownFuelVehicle);
        tvSelectedVehicle = findViewById(R.id.tvSelectedFuelVehicle);
        tvSelectedVehicleMeta = findViewById(R.id.tvSelectedFuelVehicleMeta);
        etAmountPaid = findViewById(R.id.etAmountPaidPkr);
        etPricePerLitre = findViewById(R.id.etPricePerLitre);
        tvFuelPriceRateMeta = findViewById(R.id.tvFuelPriceRateMeta);
        btnRefreshFuelPrice = findViewById(R.id.btnRefreshFuelPrice);
        tvFuelPriceAttribution = findViewById(R.id.tvFuelPriceAttribution);
        tvEstimatedLitres = findViewById(R.id.tvEstimatedLitres);
        cbFullTank = findViewById(R.id.cbFullTank);
        etOdometer = findViewById(R.id.etFuelOdometer);
        tvFuelOdometerHelper = findViewById(R.id.tvFuelOdometerHelper);
        tvFuelGrade = findViewById(R.id.tvSelectedFuelGrade);
        etPetrolStation = findViewById(R.id.etPetrolStation);
        etDateTime = findViewById(R.id.etFuelDateTime);

        Intent launchIntent = getIntent();
        stationArg = launchIntent.getStringExtra(Constants.EXTRA_PREFILL_STATION);
        promptPlaceId = launchIntent.getStringExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID);
        long passedVehicleId = launchIntent.getLongExtra(StationPromptActionReceiver.EXTRA_VEHICLE_ID, -1L);
        long passedStationDbId = launchIntent.getLongExtra(StationPromptActionReceiver.EXTRA_STATION_DB_ID, -1L);
        String eventId = launchIntent.getStringExtra(StationPromptActionReceiver.EXTRA_STATION_EVENT_ID);
        fromStationPrompt = launchIntent.getBooleanExtra(Constants.EXTRA_FROM_STATION_PROMPT, false)
                || (promptPlaceId != null && !promptPlaceId.trim().isEmpty())
                || (stationArg != null && !stationArg.trim().isEmpty());

        if (passedStationDbId > 0) {
            stationDbId = passedStationDbId;
        }

        // Only hydrate missing context from PendingStationEvent when opening a station prompt
        // (never leak stale station context into a manual Add Fuel launch).
        FuelController.StationPromptContext promptCtx = controller.resolveStationPromptContext(
                stationArg, promptPlaceId, passedVehicleId, stationDbId, eventId, fromStationPrompt);
        stationArg = promptCtx.stationName;
        promptPlaceId = promptCtx.placeId;
        passedVehicleId = promptCtx.vehicleId;
        stationDbId = promptCtx.stationDbId;

        if (promptPlaceId != null && !promptPlaceId.trim().isEmpty()) {
            NotificationManagerCompat.from(this).cancel(NotificationHelper.STATION_PROMPT_NOTIFICATION_ID);
            controller.snoozeStationPrompt(promptPlaceId);
        }

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.US);
        etDateTime.setText(LocalDateTime.now().format(fmt));

        etOdometer.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!programmaticOdometerUpdate) {
                    userEditedOdometer = true;
                }
            }
        });

        final long effectivePassedVehicleId = passedVehicleId;
        vehicleController.loadFuelVehicleContextAsync(effectivePassedVehicleId, fromStationPrompt, ctx -> {
            if (isFinishing() || ctx == null) return;
            nonArchivedVehicles = ctx.nonArchivedVehicles;
            VehicleAssociationPolicy.VehicleSelectionMode mode =
                    VehicleAssociationPolicy.resolveSelectionMode(nonArchivedVehicles.size());

            if (mode == VehicleAssociationPolicy.VehicleSelectionMode.ZERO_VEHICLES) {
                Toast.makeText(this, "Please add a vehicle first", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }

            if (mode == VehicleAssociationPolicy.VehicleSelectionMode.SINGLE_VEHICLE) {
                VehicleAssociationPolicy.VehicleValidationStatus targetStatus =
                        (fromStationPrompt && effectivePassedVehicleId > 0 && ctx.explicitResolution != null)
                                ? ctx.explicitResolution.status
                                : VehicleAssociationPolicy.VehicleValidationStatus.VALID;
                if (VehicleAssociationPolicy.shouldBypassVehicleChooser(nonArchivedVehicles.size(), targetStatus)) {
                    // Sole non-archived vehicle: automatically bind without redundant dropdown or warning
                    if (tvFuelVehicleLabel != null) tvFuelVehicleLabel.setVisibility(View.GONE);
                    if (dropdownFuelVehicle != null) dropdownFuelVehicle.setVisibility(View.GONE);
                    applySelectedVehicle(nonArchivedVehicles.get(0), false);
                } else {
                    if (tvFuelVehicleLabel != null) tvFuelVehicleLabel.setVisibility(View.VISIBLE);
                    if (dropdownFuelVehicle != null) dropdownFuelVehicle.setVisibility(View.VISIBLE);
                    String warn = ctx.explicitResolution != null && !ctx.explicitResolution.warningMessage.isEmpty()
                            ? ctx.explicitResolution.warningMessage
                            : "Linked vehicle is unavailable. Please confirm your active vehicle.";
                    requireExplicitVehicleSelection(warn);
                }
                updateStationPrefillBanner();
                return;
            }

            // MULTIPLE_VEHICLES: keep explicit editable dropdown visible
            if (tvFuelVehicleLabel != null) tvFuelVehicleLabel.setVisibility(View.VISIBLE);
            if (dropdownFuelVehicle != null) dropdownFuelVehicle.setVisibility(View.VISIBLE);
            if (fromStationPrompt) {
                if (effectivePassedVehicleId > 0) {
                    if (ctx.explicitResolution != null && ctx.explicitResolution.isValid()) {
                        applySelectedVehicle(ctx.explicitResolution.vehicle, false);
                    } else {
                        String warn = ctx.explicitResolution != null && !ctx.explicitResolution.warningMessage.isEmpty()
                                ? ctx.explicitResolution.warningMessage
                                : "Linked vehicle is unavailable. Please select an active vehicle.";
                        requireExplicitVehicleSelection(warn);
                    }
                } else {
                    requireExplicitVehicleSelection("Which vehicle did you refuel? Choose a vehicle below before saving.");
                }
            } else {
                Vehicle fallback = ctx.activeGarageVehicle != null
                        ? ctx.activeGarageVehicle : nonArchivedVehicles.get(0);
                applySelectedVehicle(fallback, false);
            }
            updateStationPrefillBanner();
        });

        if (dropdownFuelVehicle != null) {
            dropdownFuelVehicle.setOnClickListener(v -> showVehicleSelectorDialog());
        }
        findViewById(R.id.btnCloseAddFuel).setOnClickListener(v -> finish());
        findViewById(R.id.btnScanReceiptFromFuel).setOnClickListener(v -> {
            Intent scanIntent = new Intent(this, ExpenseActivity.class);
            scanIntent.putExtra("extra_return_result", true);
            scannerLauncher.launch(scanIntent);
        });

        findViewById(R.id.cardFullTankCheck).setOnClickListener(v -> cbFullTank.toggle());

        findViewById(R.id.dropdownFuelGrade).setOnClickListener(v -> {
            String[] grades = {"Petrol (Super)", "Hi-Octane (97 RON)", "Diesel", "CNG", "LPG", "Electric", "Other"};
            new AlertDialog.Builder(this)
                    .setTitle("Select Fuel Type")
                    .setItems(grades, (d, which) -> {
                        userEditedFuelGrade = true;
                        tvFuelGrade.setText(grades[which]);
                        fetchFuelPriceForCurrentSelection(false, true, false);
                    })
                    .show();
        });

        if (btnRefreshFuelPrice != null) {
            btnRefreshFuelPrice.setOnClickListener(v ->
                    fetchFuelPriceForCurrentSelection(true, false, true));
        }
        if (tvFuelPriceAttribution != null) {
            tvFuelPriceAttribution.setOnClickListener(v -> {
                String attributionUrl = controller.getFuelPriceAttributionUrl();
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(attributionUrl)));
                } catch (ActivityNotFoundException ignored) {
                    Toast.makeText(this, "Source: " + attributionUrl,
                            Toast.LENGTH_SHORT).show();
                }
            });
        }

        etPricePerLitre.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!programmaticPriceUpdate) {
                    userEditedPrice = true;
                }
                recalculateLitres();
            }
        });
        etAmountPaid.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { recalculateLitres(); }
        });

        findViewById(R.id.btnSaveFuelExpense).setOnClickListener(v -> saveEntry());
        applyScannedReceipt(launchIntent);
        recalculateLitres();
    }

    /**
     * Returns the controller backing fuel validation, price lookup, and persistence.
     *
     * @return the {@link FuelController} instance
     */
    public FuelController getFuelController() {
        return controller;
    }

    /**
     * Launches {@link FuelActivity} pre-populated with petrol station prompt context.
     *
     * @param stationName       optional detected petrol station name
     * @param placeId           optional place identifier for prompt deduplication/snoozing
     * @param vehicleId         optional suggested vehicle ID (ignored when {@code <= 0})
     * @param targetStationDbId optional local station database ID (ignored when {@code <= 0})
     */
    public void showStationPrompt(String stationName, String placeId, long vehicleId, long targetStationDbId) {
        Intent intent = new Intent(this, FuelActivity.class);
        intent.putExtra(Constants.EXTRA_FROM_STATION_PROMPT, true);
        if (stationName != null && !stationName.trim().isEmpty()) {
            intent.putExtra(Constants.EXTRA_PREFILL_STATION, stationName.trim());
        }
        if (placeId != null && !placeId.trim().isEmpty()) {
            intent.putExtra(StationPromptActionReceiver.EXTRA_STATION_PLACE_ID, placeId.trim());
        }
        if (vehicleId > 0) {
            intent.putExtra(StationPromptActionReceiver.EXTRA_VEHICLE_ID, vehicleId);
        }
        if (targetStationDbId > 0) {
            intent.putExtra(StationPromptActionReceiver.EXTRA_STATION_DB_ID, targetStationDbId);
        }
        startActivity(intent);
    }

    /**
     * Validates and saves a fuel entry via {@link FuelController}, then refreshes mileage display
     * and invokes {@code onDone}.
     *
     * @param vehicleId     ID of the refuelled vehicle
     * @param amountPkr     total amount paid in PKR
     * @param pricePerLitre fuel rate in PKR per litre
     * @param odometerKm    odometer reading at refuelling in kilometres
     * @param isFullTank    {@code true} if the tank was filled to full
     * @param fuelGrade     fuel grade label
     * @param stationName   station name text
     * @param dateLabel     display date label
     * @param onDone        optional callback invoked after saving completes
     */
    public void submitFuel(long vehicleId, double amountPkr, double pricePerLitre,
                           double odometerKm, boolean isFullTank, String fuelGrade,
                           String stationName, String dateLabel, Runnable onDone) {
        controller.validateAndSaveFuelEntryAsync(
                vehicleId, amountPkr, pricePerLitre, odometerKm, isFullTank,
                fuelGrade, stationName, dateLabel, null, null,
                result -> {
                    displayMileage();
                    if (onDone != null) onDone.run();
                });
    }

    /** Rebinds the hosted {@link FuelTabFragment} if this activity is in fuel list mode and active. */
    public void displayMileage() {
        if (isFinishing() || isDestroyed()) return;
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_FUEL_FRAGMENT);
        if (f instanceof FuelTabFragment && f.isAdded()) {
            ((FuelTabFragment) f).bindData();
        }
    }

    private void requireExplicitVehicleSelection(String warningMessage) {
        activeVehicle = null;
        cardVehicleWarning.setVisibility(View.VISIBLE);
        tvVehicleWarning.setText(warningMessage);
        tvSelectedVehicle.setText("Choose Vehicle (Required)");
        tvSelectedVehicle.setTextColor(ContextCompat.getColor(this, R.color.accent_orange));
        tvSelectedVehicleMeta.setText("Tap here to select which vehicle you refuelled");
        tvFuelOdometerHelper.setText("Select a vehicle first");
        updateStationPrefillBanner();
    }

    private void showVehicleSelectorDialog() {
        if (nonArchivedVehicles == null || nonArchivedVehicles.isEmpty()) {
            Toast.makeText(this, "No active vehicles available", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[nonArchivedVehicles.size()];
        int checked = -1;
        for (int i = 0; i < nonArchivedVehicles.size(); i++) {
            Vehicle v = nonArchivedVehicles.get(i);
            String reg = v.getRegistrationNo().isEmpty() ? "" : " • " + v.getRegistrationNo();
            labels[i] = v.getDisplayNameWithYear() + reg + " (" + FormatUtils.formatKmInt(v.getCurrentOdometerKm()) + ")";
            if (activeVehicle != null && v.getVehicleId() == activeVehicle.getVehicleId()) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Vehicle")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    applySelectedVehicle(nonArchivedVehicles.get(which), true);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Selects the given vehicle as the target for the current fuel entry as a user-triggered choice.
     *
     * @param chosen the vehicle selected by the user
     */
    public void selectVehicleForFuelEntry(Vehicle chosen) {
        applySelectedVehicle(chosen, true);
    }

    /**
     * Returns the vehicle currently selected for this fuel entry, or {@code null} if none is chosen.
     *
     * @return the selected {@link Vehicle}, or {@code null}
     */
    public Vehicle getSelectedVehicle() {
        return activeVehicle;
    }

    private void applySelectedVehicle(Vehicle vehicle, boolean userTriggered) {
        if (vehicle == null) return;
        activeVehicle = vehicle;
        cardVehicleWarning.setVisibility(View.GONE);

        tvSelectedVehicle.setText(vehicle.getDisplayNameWithYear());
        tvSelectedVehicle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        String regPart = vehicle.getRegistrationNo().isEmpty() ? "" : vehicle.getRegistrationNo() + " • ";
        tvSelectedVehicleMeta.setText(regPart + "Odo: " + FormatUtils.formatKmInt(vehicle.getCurrentOdometerKm())
                + " • Tap to change");
        tvFuelOdometerHelper.setText("Current for " + vehicle.getDisplayName() + ": "
                + Math.round(vehicle.getCurrentOdometerKm()) + " km");

        if (!userEditedOdometer || etOdometer.getText().toString().trim().isEmpty()) {
            programmaticOdometerUpdate = true;
            etOdometer.setText(String.valueOf(Math.round(vehicle.getCurrentOdometerKm())));
            programmaticOdometerUpdate = false;
        } else if (userTriggered) {
            Toast.makeText(this,
                    "Switched to " + vehicle.getDisplayName() + " (kept your entered odometer; current: "
                            + Math.round(vehicle.getCurrentOdometerKm()) + " km)",
                    Toast.LENGTH_SHORT).show();
        }

        if (!userEditedFuelGrade && vehicle.getFuelType() != null && !vehicle.getFuelType().isEmpty()) {
            tvFuelGrade.setText(vehicle.getFuelType());
        }
        fetchFuelPriceForCurrentSelection(false, false, false);
        updateStationPrefillBanner();
    }

    /**
     * Fetches the latest notified fuel price for the currently selected grade and applies it to the
     * UI when the request is still the latest in flight.
     *
     * @param forceRefresh               {@code true} to bypass cached rate data
     * @param fromExplicitFuelTypeChange {@code true} when triggered by changing the fuel grade
     * @param fromManualRefreshButton    {@code true} when triggered by the refresh button
     */
    public void fetchFuelPriceForCurrentSelection(boolean forceRefresh,
                                                  boolean fromExplicitFuelTypeChange,
                                                  boolean fromManualRefreshButton) {
        String rawFuelType = tvFuelGrade != null ? tvFuelGrade.getText().toString() : "";
        if (!controller.isSupportedFuelType(rawFuelType)) {
            applyPriceInfoForUi(
                    FuelPriceInfo.unsupported(rawFuelType),
                    fromExplicitFuelTypeChange,
                    fromManualRefreshButton);
            return;
        }

        final int seq = ++priceRequestSeq;
        if (tvFuelPriceRateMeta != null && (forceRefresh || latestPriceInfo == null)) {
            tvFuelPriceRateMeta.setText("Fetching latest notified "
                    + controller.getFuelProductDisplayLabel(rawFuelType).toLowerCase(Locale.US) + " rate...");
        }
        controller.fetchLatestFuelPriceAsync(rawFuelType, forceRefresh, info -> {
            if (isFinishing() || isDestroyed() || seq != priceRequestSeq || info == null) {
                return;
            }
            applyPriceInfoForUi(info, fromExplicitFuelTypeChange, fromManualRefreshButton);
        });
    }

    /**
     * Applies fetched fuel price metadata to the UI and updates or prompts to overwrite the
     * price-per-litre field depending on whether the user manually edited the price.
     *
     * @param info                       the resolved {@link FuelPriceInfo} to display
     * @param fromExplicitFuelTypeChange {@code true} when triggered by changing the fuel grade
     * @param fromManualRefreshButton    {@code true} when triggered by the refresh button
     */
    @VisibleForTesting
    public void applyPriceInfoForUi(FuelPriceInfo info,
                                      boolean fromExplicitFuelTypeChange,
                                      boolean fromManualRefreshButton) {
        if (info == null) return;
        latestPriceInfo = info;
        updatePriceMetaText(info);

        if (!info.hasValidPrice()) {
            if (!userEditedPrice && !info.supported) {
                setPriceFieldProgrammatically("");
            }
            if (fromManualRefreshButton && info.supported) {
                Toast.makeText(this, "Latest notified price unavailable; please enter manually",
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }

        String formattedRate = String.format(Locale.US, "%.2f", info.pricePerLitrePkr);
        String currentPriceText = etPricePerLitre != null ? etPricePerLitre.getText().toString().trim() : "";
        if (!userEditedPrice || currentPriceText.isEmpty()) {
            setPriceFieldProgrammatically(formattedRate);
        } else if (fromExplicitFuelTypeChange || fromManualRefreshButton) {
            if (!formattedRate.equals(currentPriceText)) {
                promptOverwriteManualPrice(info, formattedRate);
            }
        }
    }

    private void setPriceFieldProgrammatically(String value) {
        if (etPricePerLitre == null) return;
        programmaticPriceUpdate = true;
        etPricePerLitre.setText(value);
        programmaticPriceUpdate = false;
        recalculateLitres();
    }

    private void promptOverwriteManualPrice(FuelPriceInfo info, String formattedRate) {
        String datePart = info.effectiveDateDisplay;
        String msg = "You entered a custom price. Replace it with the notified "
                + info.productDisplayLabel.toLowerCase(Locale.US)
                + " rate of PKR " + formattedRate + "/L"
                + (datePart.isEmpty() ? "?" : " (effective " + datePart + ")?");
        new AlertDialog.Builder(this)
                .setTitle("Update Price per Litre?")
                .setMessage(msg)
                .setNegativeButton("Keep Mine", null)
                .setPositiveButton("Use Latest Rate", (d, which) -> {
                    userEditedPrice = false;
                    setPriceFieldProgrammatically(formattedRate);
                })
                .show();
    }

    private void updatePriceMetaText(FuelPriceInfo info) {
        if (tvFuelPriceRateMeta == null) return;
        if (!info.supported) {
            tvFuelPriceRateMeta.setText("Automatic reference rate applies to Petrol & Diesel only — enter pump rate manually");
            tvFuelPriceRateMeta.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            return;
        }
        String labelLower = info.productDisplayLabel.toLowerCase(Locale.US);
        String dateStr = info.effectiveDateDisplay;
        String src = info.sourceName;

        if (!info.hasValidPrice()) {
            String reason = info.unsettled
                    ? "Latest " + labelLower + " price is marked unsettled — enter pump rate manually"
                    : "Unable to load notified " + labelLower + " rate — enter pump rate manually";
            tvFuelPriceRateMeta.setText(reason);
            tvFuelPriceRateMeta.setTextColor(ContextCompat.getColor(this, R.color.accent_orange));
            return;
        }

        if (info.staleCache) {
            String text = "Cached " + labelLower + " rate"
                    + (dateStr.isEmpty() ? "" : " · Effective " + dateStr)
                    + " (may be outdated)\nSource: " + src;
            tvFuelPriceRateMeta.setText(text);
            tvFuelPriceRateMeta.setTextColor(ContextCompat.getColor(this, R.color.accent_orange));
        } else {
            String text = "Latest notified " + labelLower + " rate"
                    + (dateStr.isEmpty() ? "" : " · Effective " + dateStr)
                    + "\nSource: " + src;
            tvFuelPriceRateMeta.setText(text);
            tvFuelPriceRateMeta.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        }
    }

    /**
     * Indicates whether the user has manually modified the price-per-litre input field.
     *
     * @return {@code true} if the price field holds a user-entered value
     */
    public boolean isUserEditedPrice() {
        return userEditedPrice;
    }

    /**
     * Returns the most recently applied {@link FuelPriceInfo}, or {@code null} if none has been set.
     *
     * @return the latest fuel price info
     */
    public FuelPriceInfo getLatestPriceInfo() {
        return latestPriceInfo;
    }

    private void updateStationPrefillBanner() {
        if (stationArg != null && !stationArg.trim().isEmpty()) {
            cardStationPrefill.setVisibility(View.VISIBLE);
            String vehLabel = activeVehicle != null ? activeVehicle.getDisplayName() : "Select Vehicle";
            tvPrefillDetail.setText(vehLabel + " • " + stationArg.trim());
            if (etPetrolStation.getText().toString().trim().isEmpty()) {
                etPetrolStation.setText(stationArg.trim());
            }
        } else {
            cardStationPrefill.setVisibility(View.GONE);
        }
    }

    private void applyScannedReceipt(Intent data) {
        if (data == null) return;
        String station = data.getStringExtra(Constants.EXTRA_SCAN_STATION);
        String amount = data.getStringExtra(Constants.EXTRA_SCAN_AMOUNT);
        String price = data.getStringExtra(Constants.EXTRA_SCAN_PRICE);
        String date = data.getStringExtra(Constants.EXTRA_SCAN_DATE);
        long rId = data.getLongExtra("extra_receipt_id", -1L);
        String rPath = data.getStringExtra("extra_receipt_path");

        if (rId > 0) linkedReceiptId = rId;
        if (rPath != null && !rPath.isEmpty()) linkedReceiptPath = rPath;
        if (station != null && !station.trim().isEmpty()) etPetrolStation.setText(station.trim());
        if (amount != null && !amount.trim().isEmpty()) etAmountPaid.setText(amount.trim());
        if (price != null && !price.trim().isEmpty()) {
            userEditedPrice = true;
            programmaticPriceUpdate = true;
            etPricePerLitre.setText(price.trim());
            programmaticPriceUpdate = false;
        }
        if (date != null && !date.trim().isEmpty()) etDateTime.setText(date.trim());
    }

    private void recalculateLitres() {
        double amount = parseDoubleSafe(etAmountPaid.getText().toString());
        double price = parseDoubleSafe(etPricePerLitre.getText().toString());
        double litres = controller.calculateLitres(amount, price);
        tvEstimatedLitres.setText(FormatUtils.formatDecimal2(litres));
    }

    private void saveEntry() {
        if (activeVehicle == null) {
            Toast.makeText(this, "Please select a vehicle first", Toast.LENGTH_SHORT).show();
            showVehicleSelectorDialog();
            return;
        }
        double amount = parseDoubleSafe(etAmountPaid.getText().toString());
        double price = parseDoubleSafe(etPricePerLitre.getText().toString());
        double odo = parseDoubleSafe(etOdometer.getText().toString());
        String station = etPetrolStation.getText().toString().trim();
        String dt = etDateTime.getText().toString().trim();

        if (amount <= 0 || price <= 0 || odo < 0) {
            Toast.makeText(this, "Enter valid amount, price/litre, and odometer", Toast.LENGTH_SHORT).show();
            return;
        }
        if (station.isEmpty()) station = "Petrol Station";
        String shortDate = dt.contains(",") ? dt.substring(0, dt.indexOf(",")) : dt;

        // Only link stationDbId when user kept the detected station name (or didn't blank/rename it completely)
        Long effectiveStationId = (stationDbId != null && stationArg != null
                && station.equalsIgnoreCase(stationArg.trim())) ? stationDbId : null;

        controller.validateAndSaveFuelEntryAsync(
                activeVehicle.getVehicleId(),
                amount,
                price,
                odo,
                cbFullTank.isChecked(),
                tvFuelGrade.getText().toString(),
                station,
                shortDate,
                effectiveStationId,
                linkedReceiptId,
                linkedReceiptPath,
                result -> {
                    if (isFinishing()) return;
                    if (result.errorMessage != null) {
                        Toast.makeText(this, result.errorMessage, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (result.record == null) {
                        Toast.makeText(this, "Invalid fuel record fields", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (fromStationPrompt) {
                        controller.completeStationPromptAfterSave(promptPlaceId);
                    }
                    Toast.makeText(this, "Saved 1 fuel record + 1 linked PKR expense for "
                            + activeVehicle.getDisplayName(), Toast.LENGTH_SHORT).show();
                    finish();
                });
    }

    private double parseDoubleSafe(String raw) {
        try {
            return Double.parseDouble(raw.trim().replace(",", ""));
        } catch (Exception ex) {
            return -1;
        }
    }
}
