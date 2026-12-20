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

    public ReceiptRepository(Context context, PitStopDatabase db) {
        this.appContext = context.getApplicationContext();
        this.receiptDao = db.receiptDao();
    }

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

    public void markConfirmedSync(long receiptId) {
        receiptDao.updateStatus(receiptId, "CONFIRMED");
    }

    public ReceiptData getByIdSync(long receiptId) {
        return EntityMapper.toDomain(receiptDao.getByIdSync(receiptId));
    }
}
