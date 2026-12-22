package com.example.pitstoppro.service;

import android.content.Context;
import android.graphics.Rect;
import android.net.Uri;

import com.example.pitstoppro.control.ReceiptTextParser;
import com.example.pitstoppro.utils.MainThreadHelper;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * On-device ML Kit Latin Text Recognition processor for scanned fuel and workshop receipts.
 */
public final class ReceiptOcrProcessor {
    /** Callback delivering extracted receipt fields or an error message on completion. */
    public interface Callback {
        /**
         * Invoked on the main thread when ML Kit finishes recognizing receipt text.
         *
         * @param parsed structured receipt fields parsed from {@code rawText}
         * @param rawText full recognized OCR text
         */
        void onSuccess(ReceiptTextParser.ParsedReceipt parsed, String rawText);

        /**
         * Invoked on the main thread if validation, image loading, or OCR recognition fails.
         *
         * @param message human-readable error description
         */
        void onError(String message);
    }

    private ReceiptOcrProcessor() {}

    /**
     * Runs on-device ML Kit Latin text recognition on a local image file, parses the result with
     * {@link ReceiptTextParser}, and dispatches success or error callbacks on the main thread.
     *
     * @param context Android context used to load the image URI
     * @param imagePath absolute file path of the receipt image
     * @param callback optional callback receiving parsed receipt data or an error message
     */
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
                        String raw = extractAlignedText(visionText);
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

    private static String extractAlignedText(Text visionText) {
        if (visionText == null) {
            return "";
        }
        List<ReceiptTextParser.PositionedLine> positionedLines = new ArrayList<>();
        for (Text.TextBlock block : visionText.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect box = line.getBoundingBox();
                String lineText = line.getText();
                if (box != null && lineText != null && !lineText.trim().isEmpty()) {
                    positionedLines.add(new ReceiptTextParser.PositionedLine(
                            lineText, box.left, box.top, box.right, box.bottom));
                }
            }
        }
        String reconstructed = ReceiptTextParser.reconstructVisualLines(positionedLines);
        return reconstructed.isEmpty() ? visionText.getText() : reconstructed;
    }
}
