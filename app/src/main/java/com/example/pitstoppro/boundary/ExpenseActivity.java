package com.example.pitstoppro.boundary;

import android.Manifest;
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

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.ExpenseController;
import com.example.pitstoppro.control.ReceiptTextParser;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.service.ReceiptOcrProcessor;
import com.example.pitstoppro.utils.Constants;
import com.example.pitstoppro.utils.ImageLoadUtils;
import com.example.pitstoppro.utils.UiInsetsHelper;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

/**
 * SCD Expense Boundary Activity implementing On-Device ML Kit Receipt Capture, OCR Draft Review,
 * and Fuel/Expense Confirmation via {@link ExpenseController} (or expense analytics list via
 * {@link ExpensesTabFragment} when {@link #EXTRA_EXPENSE_LIST_MODE} is set).
 */
public class ExpenseActivity extends AppCompatActivity {
    public static final String EXTRA_EXPENSE_LIST_MODE = "extra_expense_list_mode";
    private static final String TAG_EXPENSE_FRAGMENT = "scd_expense_fragment";
    private static final String KEY_RECEIPT_PATH = "key_receipt_path";
    private static final String KEY_RECEIPT_ID = "key_receipt_id";
    private static final String KEY_PENDING_CAMERA = "key_pending_receipt_camera";
    private static final String KEY_IN_REVIEW = "key_in_review";

    private final ExpenseController expenseController = new ExpenseController();
    private boolean expenseListMode = false;

    private TextView tabCapture;
    private TextView tabReview;
    private View layoutCapture;
    private View layoutReview;
    private View layoutCaptureEmpty;
    private ImageView ivCapturePreview;
    private View layoutReviewEmpty;
    private View layoutReviewImage;
    private ImageView ivReviewPhoto;
    private ImageView ivFlash;

    private TextView tvScanConfidence;
    private TextView tvScanRawOcr;
    private EditText etScanMerchant;
    private EditText etScanAmount;
    private EditText etScanPricePerLitre;
    private EditText etScanLitres;
    private EditText etScanDate;

    private String capturedReceiptPath = null;
    private long currentReceiptId = -1L;
    private String pendingCameraFilePath = null;
    private boolean inReviewMode = false;
    private boolean flashEnabled = false;
    private boolean returnResultToCaller = false;

    private final ActivityResultLauncher<String> galleryLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri == null) return;
                String copied = ImageLoadUtils.copyUriToSessionCache(this, uri, "rcpt_gal");
                if (copied != null) {
                    capturedReceiptPath = copied;
                    currentReceiptId = -1L;
                    showReviewState();
                    runOcrAndSaveDraft(copied);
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
                        capturedReceiptPath = pendingCameraFilePath;
                        currentReceiptId = -1L;
                        showReviewState();
                        runOcrAndSaveDraft(capturedReceiptPath);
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
                    launchCamera();
                } else {
                    Toast.makeText(this, "Camera permission is required to capture a receipt", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        expenseListMode = getIntent().getBooleanExtra(EXTRA_EXPENSE_LIST_MODE, false)
                && !(this instanceof ReceiptScannerActivity);
        if (expenseListMode) {
            setContentView(R.layout.activity_boundary_host);
            UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));
            if (getSupportFragmentManager().findFragmentByTag(TAG_EXPENSE_FRAGMENT) == null) {
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.boundary_fragment_container, new ExpensesTabFragment(), TAG_EXPENSE_FRAGMENT)
                        .commitNowAllowingStateLoss();
            }
            return;
        }

        setContentView(R.layout.activity_receipt_scanner);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.scannerRoot));

        returnResultToCaller = getIntent().getBooleanExtra("extra_return_result", false);

        tabCapture = findViewById(R.id.tabScannerCapture);
        tabReview = findViewById(R.id.tabScannerReview);
        layoutCapture = findViewById(R.id.layoutScannerCapture);
        layoutReview = findViewById(R.id.layoutScannerReview);
        layoutCaptureEmpty = findViewById(R.id.layoutScannerCaptureEmpty);
        ivCapturePreview = findViewById(R.id.ivReceiptCapturePreview);
        layoutReviewEmpty = findViewById(R.id.layoutScannerReviewEmpty);
        layoutReviewImage = findViewById(R.id.layoutScannerReviewImage);
        ivReviewPhoto = findViewById(R.id.ivReceiptReviewPhoto);
        ivFlash = findViewById(R.id.ivScannerFlash);

        tvScanConfidence = findViewById(R.id.tvScanConfidence);
        tvScanRawOcr = findViewById(R.id.tvScanRawOcr);
        etScanMerchant = findViewById(R.id.etScanMerchant);
        etScanAmount = findViewById(R.id.etScanAmount);
        etScanPricePerLitre = findViewById(R.id.etScanPricePerLitre);
        etScanLitres = findViewById(R.id.etScanLitres);
        etScanDate = findViewById(R.id.etScanDate);

        if (savedInstanceState != null) {
            capturedReceiptPath = savedInstanceState.getString(KEY_RECEIPT_PATH, null);
            currentReceiptId = savedInstanceState.getLong(KEY_RECEIPT_ID, -1L);
            pendingCameraFilePath = savedInstanceState.getString(KEY_PENDING_CAMERA, null);
            inReviewMode = savedInstanceState.getBoolean(KEY_IN_REVIEW, false);
        }

        findViewById(R.id.btnCloseScanner).setOnClickListener(v -> finish());
        tabCapture.setOnClickListener(v -> showCaptureState());
        tabReview.setOnClickListener(v -> showReviewState());
        findViewById(R.id.btnGoToCapture).setOnClickListener(v -> showCaptureState());

        findViewById(R.id.btnScannerCapture).setOnClickListener(v -> startCameraFlow());
        findViewById(R.id.btnScannerGallery).setOnClickListener(v -> galleryLauncher.launch("image/*"));
        findViewById(R.id.btnScannerFlash).setOnClickListener(v -> {
            flashEnabled = !flashEnabled;
            ivFlash.setImageResource(flashEnabled ? R.drawable.ic_flash_on : R.drawable.ic_flash_off);
            Toast.makeText(this, "Camera flash is managed by your device camera app", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnScannerRetake).setOnClickListener(v -> {
            capturedReceiptPath = null;
            currentReceiptId = -1L;
            clearReviewFields();
            showCaptureState();
        });
        findViewById(R.id.btnConfirmFuel).setOnClickListener(v -> confirmForFuel());
        findViewById(R.id.btnConfirmExpense).setOnClickListener(v -> confirmForExpense());

        if (inReviewMode) showReviewState();
        else showCaptureState();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (!expenseListMode) {
            outState.putString(KEY_RECEIPT_PATH, capturedReceiptPath);
            outState.putLong(KEY_RECEIPT_ID, currentReceiptId);
            outState.putString(KEY_PENDING_CAMERA, pendingCameraFilePath);
            outState.putBoolean(KEY_IN_REVIEW, inReviewMode);
        }
    }

    /**
     * Returns the controller handling receipt draft persistence and expense operations.
     *
     * @return the {@link ExpenseController} instance
     */
    public ExpenseController getExpenseController() {
        return expenseController;
    }

    /**
     * Starts receipt capture directly when in scanner mode, or launches a new scanner instance of
     * {@link ExpenseActivity} when currently in expense list mode.
     */
    public void captureReceipt() {
        if (expenseListMode) {
            startActivity(new Intent(this, ExpenseActivity.class));
            return;
        }
        startCameraFlow();
    }

    /**
     * Persists a general expense via {@link ExpenseController}, refreshes the expense list if
     * hosted, and invokes {@code onDone} on completion.
     *
     * @param vehicleId   ID of the vehicle owning the expense
     * @param category    expense category label
     * @param description expense description text
     * @param amountPkr   expense amount in PKR
     * @param dateLabel   display date label
     * @param receiptId   optional linked receipt ID
     * @param receiptUri  optional linked receipt image path or URI
     * @param onDone      optional callback invoked after saving
     */
    public void confirmExpense(long vehicleId, String category, String description,
                               double amountPkr, String dateLabel, Long receiptId,
                               String receiptUri, Runnable onDone) {
        expenseController.addGeneralExpenseAsync(
                vehicleId, category, description, amountPkr, dateLabel, receiptId, receiptUri,
                () -> {
                    displayExpenses();
                    if (onDone != null) onDone.run();
                });
    }

    /** Rebinds the hosted {@link ExpensesTabFragment} if this activity is in list mode and active. */
    public void displayExpenses() {
        if (isFinishing() || isDestroyed()) return;
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_EXPENSE_FRAGMENT);
        if (f instanceof ExpensesTabFragment && f.isAdded()) {
            ((ExpensesTabFragment) f).bindData();
        }
    }

    private void clearReviewFields() {
        etScanMerchant.setText("");
        etScanAmount.setText("");
        etScanPricePerLitre.setText("");
        etScanLitres.setText("");
        etScanDate.setText("");
        tvScanRawOcr.setText("OCR Text: —");
        tvScanConfidence.setText("Capture or choose a receipt image to extract fields.");
    }

    private void runOcrAndSaveDraft(String imagePath) {
        tvScanConfidence.setText("Running on-device ML Kit text recognition...");
        ReceiptOcrProcessor.processImageFile(this, imagePath, new ReceiptOcrProcessor.Callback() {
            @Override
            public void onSuccess(ReceiptTextParser.ParsedReceipt parsed, String rawText) {
                if (isFinishing()) return;
                etScanMerchant.setText(parsed.merchantName);
                etScanAmount.setText(parsed.totalAmountPkr);
                etScanPricePerLitre.setText(parsed.pricePerLitrePkr);
                etScanLitres.setText(parsed.litres);
                etScanDate.setText(parsed.detectedDateText);

                String snippet = rawText == null ? "" : rawText.replace('\n', ' ').trim();
                tvScanRawOcr.setText(snippet.isEmpty() ? "OCR Text: (no text detected)" : "OCR Text: " + snippet);

                int pct = Math.round(parsed.confidenceScore * 100f);
                if (parsed.matchedFieldCount == 0) {
                    tvScanConfidence.setText("No fields auto-detected — please review and enter values manually.");
                } else {
                    tvScanConfidence.setText(String.format(Locale.US,
                            "On-device OCR: %d%% (%d/5 fields) — Review & edit before confirming.",
                            pct, parsed.matchedFieldCount));
                }

                saveDraftInRoom(imagePath, rawText, parsed);
            }

            @Override
            public void onError(String message) {
                if (isFinishing()) return;
                tvScanConfidence.setText("OCR unavailable (" + message + ") — enter fields manually.");
                saveDraftInRoom(imagePath, "", new ReceiptTextParser.ParsedReceipt("", "", "", "", "", 0f, 0));
            }
        });
    }

    private void saveDraftInRoom(String imagePath, String rawText, ReceiptTextParser.ParsedReceipt parsed) {
        expenseController.saveDraftReceiptAsync(
                imagePath, rawText, parsed.merchantName, parsed.totalAmountPkr,
                parsed.pricePerLitrePkr, parsed.litres, parsed.detectedDateText, parsed.confidenceScore,
                saved -> {
                    if (isFinishing() || saved == null) return;
                    currentReceiptId = saved.getReceiptId();
                    if (saved.getImageUri() != null) {
                        capturedReceiptPath = saved.getImageUri();
                    }
                });
    }

    private void persistReviewedEditsThen(Runnable next) {
        String merchant = etScanMerchant.getText().toString().trim();
        String amount = etScanAmount.getText().toString().trim();
        String price = etScanPricePerLitre.getText().toString().trim();
        String litres = etScanLitres.getText().toString().trim();
        String date = etScanDate.getText().toString().trim();

        if (currentReceiptId <= 0) {
            next.run();
            return;
        }
        expenseController.updateReviewedReceiptDraftAsync(
                currentReceiptId, merchant, amount, price, litres, date,
                () -> {
                    if (!isFinishing()) next.run();
                });
    }

    private void confirmForFuel() {
        persistReviewedEditsThen(() -> {
            String merchant = etScanMerchant.getText().toString().trim();
            String amount = etScanAmount.getText().toString().trim();
            String price = etScanPricePerLitre.getText().toString().trim();
            String date = etScanDate.getText().toString().trim();

            if (returnResultToCaller) {
                Intent result = new Intent();
                result.putExtra(Constants.EXTRA_SCAN_STATION, merchant);
                result.putExtra(Constants.EXTRA_SCAN_AMOUNT, amount);
                result.putExtra(Constants.EXTRA_SCAN_PRICE, price);
                result.putExtra(Constants.EXTRA_SCAN_DATE, date);
                if (currentReceiptId > 0) result.putExtra("extra_receipt_id", currentReceiptId);
                if (capturedReceiptPath != null) result.putExtra("extra_receipt_path", capturedReceiptPath);
                setResult(RESULT_OK, result);
                finish();
                return;
            }

            Intent fuelIntent = new Intent(this, FuelActivity.class);
            fuelIntent.putExtra(Constants.EXTRA_SCAN_STATION, merchant);
            fuelIntent.putExtra(Constants.EXTRA_SCAN_AMOUNT, amount);
            fuelIntent.putExtra(Constants.EXTRA_SCAN_PRICE, price);
            fuelIntent.putExtra(Constants.EXTRA_SCAN_DATE, date);
            if (currentReceiptId > 0) fuelIntent.putExtra("extra_receipt_id", currentReceiptId);
            if (capturedReceiptPath != null) fuelIntent.putExtra("extra_receipt_path", capturedReceiptPath);
            startActivity(fuelIntent);
            finish();
        });
    }

    private void confirmForExpense() {
        persistReviewedEditsThen(() -> new VehicleController().getActiveVehicleAsync(v -> {
            if (isFinishing()) return;
            if (v == null) {
                Toast.makeText(this, "Please add a vehicle first", Toast.LENGTH_SHORT).show();
                return;
            }
            String desc = etScanMerchant.getText().toString().trim();
            String amount = etScanAmount.getText().toString().trim();
            Long receiptArg = currentReceiptId > 0 ? currentReceiptId : null;
            AddExpenseDialogHelper.showPrefilled(
                    this, v, "Other", desc, amount, receiptArg, capturedReceiptPath, this::finish
            );
        }));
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
            launchCamera();
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void launchCamera() {
        try {
            File file = ImageLoadUtils.createTempCameraFile(this, "rcpt_cam");
            pendingCameraFilePath = file.getAbsolutePath();
            Uri uri = ImageLoadUtils.getUriForFile(this, file);
            cameraLauncher.launch(uri);
        } catch (IOException | IllegalArgumentException ex) {
            pendingCameraFilePath = null;
            Toast.makeText(this, "Unable to launch camera", Toast.LENGTH_SHORT).show();
        }
    }

    private void showCaptureState() {
        inReviewMode = false;
        layoutCapture.setVisibility(View.VISIBLE);
        layoutReview.setVisibility(View.GONE);
        tabCapture.setBackgroundResource(R.drawable.bg_btn_lime);
        tabCapture.setTextColor(ContextCompat.getColor(this, R.color.accent_lime_text_on));
        tabReview.setBackground(null);
        tabReview.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));

        boolean hasImage = ImageLoadUtils.loadPhotoIntoImageView(ivCapturePreview, capturedReceiptPath);
        ivCapturePreview.setVisibility(hasImage ? View.VISIBLE : View.GONE);
        layoutCaptureEmpty.setVisibility(hasImage ? View.GONE : View.VISIBLE);
    }

    private void showReviewState() {
        inReviewMode = true;
        layoutCapture.setVisibility(View.GONE);
        layoutReview.setVisibility(View.VISIBLE);
        tabReview.setBackgroundResource(R.drawable.bg_btn_lime);
        tabReview.setTextColor(ContextCompat.getColor(this, R.color.accent_lime_text_on));
        tabCapture.setBackground(null);
        tabCapture.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));

        boolean hasImage = ImageLoadUtils.loadPhotoIntoImageView(ivReviewPhoto, capturedReceiptPath);
        if (hasImage) {
            layoutReviewEmpty.setVisibility(View.GONE);
            layoutReviewImage.setVisibility(View.VISIBLE);
        } else {
            capturedReceiptPath = null;
            layoutReviewEmpty.setVisibility(View.VISIBLE);
            layoutReviewImage.setVisibility(View.GONE);
        }
    }
}
