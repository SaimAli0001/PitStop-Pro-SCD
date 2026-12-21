package com.example.pitstoppro.service;

import android.content.Context;
import android.net.Uri;

import com.example.pitstoppro.control.ReceiptTextParser;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.IOException;

/**
 * On-device ML Kit Latin Text Recognition processor for scanned fuel and workshop receipts.
 */
public final class ReceiptOcrProcessor {
    /** Callback delivering extracted receipt fields or an error message on completion. */
    public interface Callback {
        void onSuccess(ReceiptTextParser.ParsedReceipt parsed, String rawText);
        void onError(String message);
    }

    private ReceiptOcrProcessor() {}

    public static void processImageFile(Context context, String imagePath, Callback callback) {
        if (context == null || imagePath == null || imagePath.trim().isEmpty()) {
            if (callback != null) MainThreadHelper.post(() -> callback.onError("Invalid image path."));
            return;
        }
        File file = new File(imagePath);
        if (!file.exists()) {
            if (callback != null) MainThreadHelper.post(() -> callback.onError("Receipt file not found."));
            return;
        }

        try {
            InputImage image = InputImage.fromFilePath(context.getApplicationContext(), Uri.fromFile(file));
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(image)
                    .addOnSuccessListener(visionText -> {
                        String raw = visionText != null ? visionText.getText() : "";
                        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(raw);
                        if (callback != null) {
                            MainThreadHelper.post(() -> callback.onSuccess(parsed, raw));
                        }
                    })
                    .addOnFailureListener(ex -> {
                        String msg = ex.getMessage() != null ? ex.getMessage() : "OCR recognition failed.";
                        if (callback != null) {
                            MainThreadHelper.post(() -> callback.onError(msg));
                        }
                    });
        } catch (IOException ex) {
            if (callback != null) {
                MainThreadHelper.post(() -> callback.onError("Unable to read image for OCR."));
            }
        }
    }
}
