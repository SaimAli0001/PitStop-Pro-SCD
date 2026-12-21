package com.example.pitstoppro.data.repository;

import android.content.Context;

import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.mapper.EntityMapper;
import com.example.pitstoppro.entity.ReceiptData;
import com.example.pitstoppro.utils.ImageLoadUtils;

/**
 * Room-backed repository storing scanned receipt metadata and permanent receipt images.
 */
public class ReceiptRepository {
    private final Context appContext;
    private final ReceiptDao receiptDao;

    /**
     * Creates a receipt repository backed by the given Room database and application context.
     *
     * @param context application or activity context; its application context is retained
     * @param db Room database providing {@link ReceiptDao}
     */
    public ReceiptRepository(Context context, PitStopDatabase db) {
        this.appContext = context.getApplicationContext();
        this.receiptDao = db.receiptDao();
    }

    /**
     * Synchronously promotes a staged receipt image to permanent storage and inserts a
     * {@code "DRAFT"} receipt record with extracted OCR fields.
     *
     * @param vehicleId owning vehicle ID
     * @param stagedImagePath path to the staged receipt image in cache storage
     * @param extractedText raw OCR text extracted from the receipt
     * @param merchant parsed merchant or station name
     * @param amount parsed total amount text
     * @param pricePerLitre parsed unit price per litre text
     * @param litres parsed fuel volume text
     * @param dateText parsed receipt date text
     * @param confidence OCR confidence score
     * @return generated receipt row ID
     */
    public long saveDraftReceiptSync(long vehicleId, String stagedImagePath, String extractedText,
                                     String merchant, String amount, String pricePerLitre,
                                     String litres, String dateText, float confidence) {
        String permanentPath = ImageLoadUtils.promoteReceiptToPermanent(appContext, stagedImagePath);
        ReceiptDataEntity e = new ReceiptDataEntity();
        e.vehicleId = vehicleId;
        e.imagePath = permanentPath;
        e.extractedText = extractedText;
        e.merchantText = merchant;
        e.amountText = amount;
        e.pricePerLitreText = pricePerLitre;
        e.litresText = litres;
        e.dateText = dateText;
        e.confidence = confidence;
        e.reviewStatus = "DRAFT";
        e.createdAt = System.currentTimeMillis();
        return receiptDao.insertReceipt(e);
    }

    /**
     * Synchronously updates the user-reviewed OCR fields on an existing draft receipt; no-op if
     * the receipt ID does not exist.
     *
     * @param receiptId receipt row ID
     * @param merchant reviewed merchant or station name
     * @param amount reviewed total amount text
     * @param pricePerLitre reviewed price per litre text
     * @param litres reviewed fuel volume text
     * @param dateText reviewed date text
     */
    public void updateReviewedDraftSync(long receiptId, String merchant, String amount,
                                        String pricePerLitre, String litres, String dateText) {
        ReceiptDataEntity e = receiptDao.getByIdSync(receiptId);
        if (e == null) return;
        e.merchantText = merchant;
        e.amountText = amount;
        e.pricePerLitreText = pricePerLitre;
        e.litresText = litres;
        e.dateText = dateText;
        receiptDao.updateReceipt(e);
    }

    /**
     * Synchronously updates a receipt's review status to {@code "CONFIRMED"}.
     *
     * @param receiptId receipt row ID
     */
    public void markConfirmedSync(long receiptId) {
        receiptDao.updateStatus(receiptId, "CONFIRMED");
    }

    /**
     * Synchronously fetches a receipt record by ID and maps it to the domain model.
     *
     * @param receiptId receipt row ID
     * @return mapped {@link ReceiptData}, or {@code null} if not found
     */
    public ReceiptData getByIdSync(long receiptId) {
        return EntityMapper.toDomain(receiptDao.getByIdSync(receiptId));
    }
}
