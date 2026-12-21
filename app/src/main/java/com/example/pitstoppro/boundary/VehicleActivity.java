package com.example.pitstoppro.boundary;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.MainActivity;
import com.example.pitstoppro.R;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SCD Vehicle Boundary Activity implementing Vehicle Setup, Add Vehicle, and Edit Vehicle flows
 * via {@link VehicleController} (and optional Garage list mode when {@link #EXTRA_GARAGE_LIST_MODE} is set).
 */
public class VehicleActivity extends AppCompatActivity {
    public static final String EXTRA_GARAGE_LIST_MODE = "extra_garage_list_mode";
    private static final String TAG_GARAGE_FRAGMENT = "scd_vehicle_fragment";
    private static final String KEY_BODY_STYLE = "key_body_style";
    private static final String KEY_PHOTO_PATH = "key_photo_path";
    private static final String KEY_FUEL_TYPE = "key_fuel_type";
    private static final String KEY_PENDING_CAMERA_PATH = "key_pending_camera_path";

    private static final List<String> SUV_TYPES = Arrays.asList(
            "SUV", "Compact SUV", "Mid-size SUV", "Full-size SUV");

    private final VehicleController controller = new VehicleController();

    private ImageView ivPhoto;
    private View layoutPhotoPlaceholder;
    private TextView tvUploadPhotoLabel;
    private TextView btnRemovePhoto;
    private TextView chipSedan;
    private TextView chipHatchback;
    private TextView chipSuv;
    private View btnExpandBodyTypes;
    private ImageView ivExpandBodyChevron;
    private View layoutSuvSubtypes;
    private View layoutMoreBodyTypes;
    private TextView tvSelectedBodyTypeSummary;

    private final Map<String, TextView> suvSubChips = new HashMap<>();
    private final Map<String, TextView> moreBodyChips = new HashMap<>();

    private EditText etManufacturer;
    private EditText etModel;
    private EditText etModelYear;
    private TextView tvFuelType;
    private EditText etRegistration;
    private EditText etEngine;
    private EditText etOdometer;

    private String selectedBodyStyle = "Sedan";
    private String selectedPhotoPath = null;
    private String selectedFuelType = "";
    private String pendingCameraFilePath = null;
    private boolean moreBodyExpanded = false;
    private long editVehicleId = -1L;
    private boolean garageListMode = false;

    private final ActivityResultLauncher<String> galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri == null) return;
                String copiedPath = ImageLoadUtils.copyUriToSessionCache(this, uri, "veh_gal");
                if (copiedPath != null) {
                    selectedPhotoPath = copiedPath;
                    updatePhotoPreview();
                } else {
                    Toast.makeText(this, "Could not load selected image", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<Uri> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            success -> {
                if (Boolean.TRUE.equals(success) && pendingCameraFilePath != null) {
                    File f = new File(pendingCameraFilePath);
                    if (f.exists() && f.length() > 0) {
                        selectedPhotoPath = pendingCameraFilePath;
                        updatePhotoPreview();
                    } else {
                        ImageLoadUtils.deleteQuietly(f);
                    }
                } else if (pendingCameraFilePath != null) {
                    ImageLoadUtils.deleteQuietly(new File(pendingCameraFilePath));
                }
                pendingCameraFilePath = null;
            });

    private final ActivityResultLauncher<String> cameraPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    launchNativeCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required to take a photo", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        garageListMode = getIntent().getBooleanExtra(EXTRA_GARAGE_LIST_MODE, false)
                && !(this instanceof VehicleSetupActivity);
        if (garageListMode) {
            setContentView(R.layout.activity_boundary_host);
            UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));
            if (getSupportFragmentManager().findFragmentByTag(TAG_GARAGE_FRAGMENT) == null) {
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.boundary_fragment_container, new GarageFragment(), TAG_GARAGE_FRAGMENT)
                        .commitNowAllowingStateLoss();
            }
            return;
        }

        setContentView(R.layout.activity_vehicle_setup);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.setupRoot));

        ivPhoto = findViewById(R.id.ivSetupVehiclePhoto);
        layoutPhotoPlaceholder = findViewById(R.id.layoutSetupPhotoPlaceholder);
        tvUploadPhotoLabel = findViewById(R.id.tvUploadPhotoLabel);
        btnRemovePhoto = findViewById(R.id.btnRemovePhoto);

        chipSedan = findViewById(R.id.chipSedan);
        chipHatchback = findViewById(R.id.chipHatchback);
        chipSuv = findViewById(R.id.chipSuv);
        btnExpandBodyTypes = findViewById(R.id.btnExpandBodyTypes);
        ivExpandBodyChevron = findViewById(R.id.ivExpandBodyChevron);
        layoutSuvSubtypes = findViewById(R.id.layoutSuvSubtypes);
        layoutMoreBodyTypes = findViewById(R.id.layoutMoreBodyTypes);
        tvSelectedBodyTypeSummary = findViewById(R.id.tvSelectedBodyTypeSummary);

        etManufacturer = findViewById(R.id.etManufacturer);
        etModel = findViewById(R.id.etModel);
        etModelYear = findViewById(R.id.etModelYear);
        tvFuelType = findViewById(R.id.tvSetupFuelType);
        etRegistration = findViewById(R.id.etRegistration);
        etEngine = findViewById(R.id.etEngine);
        etOdometer = findViewById(R.id.etOdometer);

        bindBodyTypeChips();

        ImageView ivBack = findViewById(R.id.ivBackSetup);
        TextView tvHeading = findViewById(R.id.tvSetupHeading);
        TextView tvContinue = findViewById(R.id.tvContinueLabel);

        ivBack.setVisibility(View.VISIBLE);
        ivBack.setOnClickListener(v -> finish());

        editVehicleId = getIntent().getLongExtra(Constants.EXTRA_EDIT_VEHICLE_ID, -1L);
        if (editVehicleId > 0) {
            tvHeading.setText("Edit Vehicle Details");
            tvContinue.setText("Save Changes");
            if (savedInstanceState == null) {
                controller.getVehicleForEditAsync(editVehicleId, v -> {
                    if (v != null && !isFinishing()) {
                        prefillForEdit(v);
                        updateFuelDisplay();
                        updatePhotoPreview();
                        updateBodyTypeSelectionUi();
                    }
                });
            }
        } else {
            tvHeading.setText("Add Your Vehicle");
            tvContinue.setText("Save Vehicle");
        }

        if (savedInstanceState != null) {
            selectedBodyStyle = savedInstanceState.getString(KEY_BODY_STYLE, selectedBodyStyle);
            selectedPhotoPath = savedInstanceState.getString(KEY_PHOTO_PATH, selectedPhotoPath);
            selectedFuelType = savedInstanceState.getString(KEY_FUEL_TYPE, selectedFuelType);
            pendingCameraFilePath = savedInstanceState.getString(KEY_PENDING_CAMERA_PATH, null);
        }

        findViewById(R.id.btnUploadPhoto).setOnClickListener(v -> showPhotoSourceDialog());
        btnRemovePhoto.setOnClickListener(v -> {
            selectedPhotoPath = null;
            updatePhotoPreview();
        });

        findViewById(R.id.dropdownFuelType).setOnClickListener(v -> {
            String[] fuels = {"Petrol", "Diesel", "Hybrid", "CNG", "Electric"};
            new AlertDialog.Builder(this)
                    .setTitle("Select Fuel Type")
                    .setItems(fuels, (d, which) -> {
                        selectedFuelType = fuels[which];
                        updateFuelDisplay();
                    })
                    .show();
        });

        findViewById(R.id.btnContinueSetup).setOnClickListener(v -> handleSubmit());

        updateBodyTypeSelectionUi();
        updateFuelDisplay();
        updatePhotoPreview();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!garageListMode) {
            outState.putString(KEY_BODY_STYLE, selectedBodyStyle);
            outState.putString(KEY_PHOTO_PATH, selectedPhotoPath);
            outState.putString(KEY_FUEL_TYPE, selectedFuelType);
            outState.putString(KEY_PENDING_CAMERA_PATH, pendingCameraFilePath);
        }
    }

    /**
     * Returns the controller handling vehicle validation, creation, updates, and selection.
     *
     * @return the {@link VehicleController} instance
     */
    public VehicleController getVehicleController() {
        return controller;
    }

    /** Launches {@link VehicleActivity} in add-vehicle form mode. */
    public void showVehicleForm() {
        startActivity(new Intent(this, VehicleActivity.class));
    }

    /**
     * Launches {@link VehicleActivity} in edit mode when {@code targetEditVehicleId} is positive,
     * or add mode otherwise.
     *
     * @param targetEditVehicleId ID of the vehicle to edit, or a non-positive value to add a new one
     */
    public void showVehicleForm(long targetEditVehicleId) {
        Intent intent = new Intent(this, VehicleActivity.class);
        if (targetEditVehicleId > 0) {
            intent.putExtra(Constants.EXTRA_EDIT_VEHICLE_ID, targetEditVehicleId);
        }
        startActivity(intent);
    }

    /**
     * Registers a new vehicle asynchronously, refreshes any hosted garage fragment, and invokes
     * {@code onDone}.
     *
     * @param make       vehicle manufacturer
     * @param model      vehicle model name
     * @param year       model year
     * @param fuelType   primary fuel type
     * @param regNo      registration plate number
     * @param engine     engine capacity descriptor
     * @param bodyStyle  selected body style label
     * @param odometerKm initial odometer reading in kilometres
     * @param photoPath  optional local vehicle photo path
     * @param onDone     optional callback invoked after registration completes
     */
    public void submitVehicle(String make, String model, int year, String fuelType,
                              String regNo, String engine, String bodyStyle,
                              double odometerKm, String photoPath, Runnable onDone) {
        controller.registerVehicleAsync(
                make, model, year, fuelType, regNo, engine, bodyStyle, odometerKm, photoPath,
                v -> {
                    refreshGarageIfHosted();
                    if (onDone != null) onDone.run();
                });
    }

    /**
     * Updates an existing vehicle asynchronously, refreshes any hosted garage fragment, and invokes
     * {@code onDone}.
     *
     * @param vehicleId ID of the vehicle to update
     * @param make      vehicle manufacturer
     * @param model     vehicle model name
     * @param year      model year
     * @param fuelType  primary fuel type
     * @param regNo     registration plate number
     * @param engine    engine capacity descriptor
     * @param bodyStyle selected body style label
     * @param odoKm     updated odometer reading in kilometres
     * @param photoPath optional local vehicle photo path
     * @param onDone    optional callback invoked after the update completes
     */
    public void updateVehicle(long vehicleId, String make, String model, int year,
                              String fuelType, String regNo, String engine,
                              String bodyStyle, double odoKm, String photoPath, Runnable onDone) {
        controller.updateVehicleAsync(
                vehicleId, make, model, year, fuelType, regNo, engine, bodyStyle, odoKm, photoPath,
                ok -> {
                    refreshGarageIfHosted();
                    if (onDone != null) onDone.run();
                });
    }

    /**
     * Marks the specified vehicle as active asynchronously and refreshes any hosted garage fragment.
     *
     * @param vehicleId ID of the vehicle to select as active
     */
    public void selectVehicle(long vehicleId) {
        controller.selectActiveVehicleAsync(vehicleId, this::refreshGarageIfHosted);
    }

    private void refreshGarageIfHosted() {
        if (isFinishing() || isDestroyed()) return;
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_GARAGE_FRAGMENT);
        if (f instanceof GarageFragment && f.isAdded()) {
            ((GarageFragment) f).bindData();
        }
    }

    private void bindBodyTypeChips() {
        chipSedan.setOnClickListener(v -> selectBodyStyle("Sedan"));
        chipHatchback.setOnClickListener(v -> selectBodyStyle("Hatchback"));
        chipSuv.setOnClickListener(v -> selectBodyStyle("SUV"));

        btnExpandBodyTypes.setOnClickListener(v -> {
            moreBodyExpanded = !moreBodyExpanded;
            layoutMoreBodyTypes.setVisibility(moreBodyExpanded ? View.VISIBLE : View.GONE);
            ivExpandBodyChevron.setRotation(moreBodyExpanded ? 180f : 0f);
        });

        suvSubChips.put("SUV", findViewById(R.id.chipSuvStandard));
        suvSubChips.put("Compact SUV", findViewById(R.id.chipCompactSuvSub));
        suvSubChips.put("Mid-size SUV", findViewById(R.id.chipMidSuvSub));
        suvSubChips.put("Full-size SUV", findViewById(R.id.chipFullSuvSub));
        for (Map.Entry<String, TextView> entry : suvSubChips.entrySet()) {
            entry.getValue().setOnClickListener(v -> selectBodyStyle(entry.getKey()));
        }

        moreBodyChips.put("Compact SUV", findViewById(R.id.chipMoreCompactSuv));
        moreBodyChips.put("Mid-size SUV", findViewById(R.id.chipMoreMidSuv));
        moreBodyChips.put("Full-size SUV", findViewById(R.id.chipMoreFullSuv));
        moreBodyChips.put("Crossover", findViewById(R.id.chipMoreCrossover));
        moreBodyChips.put("Coupe", findViewById(R.id.chipMoreCoupe));
        moreBodyChips.put("Wagon / Estate", findViewById(R.id.chipMoreWagon));
        moreBodyChips.put("MPV / Minivan", findViewById(R.id.chipMoreMpv));
        moreBodyChips.put("Pickup Truck", findViewById(R.id.chipMorePickup));
        for (Map.Entry<String, TextView> entry : moreBodyChips.entrySet()) {
            entry.getValue().setOnClickListener(v -> selectBodyStyle(entry.getKey()));
        }
    }

    private void selectBodyStyle(String style) {
        selectedBodyStyle = style;
        updateBodyTypeSelectionUi();
    }

    private void updateBodyTypeSelectionUi() {
        boolean isSedan = "Sedan".equals(selectedBodyStyle);
        boolean isHatch = "Hatchback".equals(selectedBodyStyle);
        boolean isAnySuv = SUV_TYPES.contains(selectedBodyStyle);

        stylePrimaryChip(chipSedan, isSedan);
        stylePrimaryChip(chipHatchback, isHatch);
        stylePrimaryChip(chipSuv, isAnySuv);

        layoutSuvSubtypes.setVisibility(isAnySuv ? View.VISIBLE : View.GONE);
        for (Map.Entry<String, TextView> entry : suvSubChips.entrySet()) {
            boolean active = entry.getKey().equals(selectedBodyStyle);
            entry.getValue().setBackgroundResource(active ? R.drawable.bg_pill_lime_tint : R.drawable.bg_pill_dark);
            entry.getValue().setTextColor(ContextCompat.getColor(this,
                    active ? R.color.accent_lime : R.color.text_secondary));
        }

        for (Map.Entry<String, TextView> entry : moreBodyChips.entrySet()) {
            boolean active = entry.getKey().equals(selectedBodyStyle);
            entry.getValue().setBackgroundResource(active ? R.drawable.bg_btn_lime : R.drawable.bg_btn_dark);
            entry.getValue().setTextColor(ContextCompat.getColor(this,
                    active ? R.color.accent_lime_text_on : R.color.text_secondary));
        }

        tvSelectedBodyTypeSummary.setText("Selected body type: " + selectedBodyStyle);
    }

    private void stylePrimaryChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_btn_lime : R.drawable.bg_btn_dark);
        tv.setTextColor(ContextCompat.getColor(this,
                active ? R.color.accent_lime_text_on : R.color.text_secondary));
    }

    private void showPhotoSourceDialog() {
        String[] options = {"Choose from Gallery", "Take Photo", "Cancel"};
        new AlertDialog.Builder(this)
                .setTitle("Vehicle Photo")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        galleryLauncher.launch("image/*");
                    } else if (which == 1) {
                        startCameraFlow();
                    } else {
                        dialog.dismiss();
                    }
                })
                .show();
    }

    private void startCameraFlow() {
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            Toast.makeText(this, "No camera hardware available on this device", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent probe = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        if (probe.resolveActivity(getPackageManager()) == null) {
            Toast.makeText(this, "No camera app available on this device", Toast.LENGTH_SHORT).show();
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            launchNativeCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchNativeCamera() {
        try {
            File photoFile = ImageLoadUtils.createTempCameraFile(this, "veh_cam");
            pendingCameraFilePath = photoFile.getAbsolutePath();
            Uri outputUri = ImageLoadUtils.getUriForFile(this, photoFile);
            cameraLauncher.launch(outputUri);
        } catch (IOException | IllegalArgumentException ex) {
            pendingCameraFilePath = null;
            Toast.makeText(this, "Unable to open camera", Toast.LENGTH_SHORT).show();
        }
    }

    private void updatePhotoPreview() {
        boolean loaded = ImageLoadUtils.loadPhotoIntoImageView(ivPhoto, selectedPhotoPath);
        if (loaded) {
            ivPhoto.setVisibility(View.VISIBLE);
            layoutPhotoPlaceholder.setVisibility(View.GONE);
            tvUploadPhotoLabel.setText("Replace");
            btnRemovePhoto.setVisibility(View.VISIBLE);
        } else {
            selectedPhotoPath = null;
            ivPhoto.setImageDrawable(null);
            ivPhoto.setVisibility(View.GONE);
            layoutPhotoPlaceholder.setVisibility(View.VISIBLE);
            tvUploadPhotoLabel.setText(R.string.action_upload);
            btnRemovePhoto.setVisibility(View.GONE);
        }
    }

    private void updateFuelDisplay() {
        if (selectedFuelType == null || selectedFuelType.isEmpty()) {
            tvFuelType.setText("Select fuel type");
            tvFuelType.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        } else {
            tvFuelType.setText(selectedFuelType);
            tvFuelType.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        }
    }

    private void prefillForEdit(Vehicle v) {
        if (v == null) return;
        etManufacturer.setText(v.getMake());
        etModel.setText(v.getModel());
        etModelYear.setText(String.valueOf(v.getModelYear()));
        selectedFuelType = v.getFuelType();
        etRegistration.setText(v.getRegistrationNo());
        etEngine.setText(v.getEngineCapacity());
        etOdometer.setText(String.valueOf(Math.round(v.getCurrentOdometerKm())));
        selectedBodyStyle = v.getBodyStyle();
        selectedPhotoPath = v.getPhotoPath();
    }

    private void handleSubmit() {
        String make = etManufacturer.getText().toString().trim();
        String model = etModel.getText().toString().trim();
        String yearStr = etModelYear.getText().toString().trim();
        String odoStr = etOdometer.getText().toString().trim();

        String error = controller.validateVehicleInput(make, model, yearStr, selectedFuelType, odoStr);
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            return;
        }

        int year = Integer.parseInt(yearStr);
        double odo = Double.parseDouble(odoStr);
        String regNo = etRegistration.getText().toString().trim();
        String engine = etEngine.getText().toString().trim();

        if (editVehicleId > 0) {
            controller.updateVehicleAsync(
                    editVehicleId, make, model, year, selectedFuelType,
                    regNo, engine, selectedBodyStyle, odo, selectedPhotoPath,
                    ok -> finish());
            return;
        }

        controller.registerVehicleAsync(
                make, model, year, selectedFuelType,
                regNo, engine, selectedBodyStyle, odo, selectedPhotoPath,
                created -> {
                    Intent intent = new Intent(this, MainActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    intent.putExtra(Constants.EXTRA_TARGET_TAB, Constants.TAB_HOME);
                    startActivity(intent);
                    finish();
                });
    }
}
