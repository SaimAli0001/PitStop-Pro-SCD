package com.example.pitstoppro.entity;

/** Extracted OCR receipt candidate fields awaiting explicit user review. */
public class ReceiptData {
    private long receiptId;
    private String imageUri;
    private String extractedText;
    private String merchantText;
    private String amountText;
    private String pricePerLitreText;
    private String litresText;
    private String dateText;
    private float confidence;

    public ReceiptData(long receiptId, String imageUri, String extractedText,
                       String merchantText, String amountText, String pricePerLitreText,
                       String litresText, String dateText, float confidence) {
        this.receiptId = receiptId;
        this.imageUri = imageUri;
        this.extractedText = extractedText;
        this.merchantText = merchantText;
        this.amountText = amountText;
        this.pricePerLitreText = pricePerLitreText;
        this.litresText = litresText;
        this.dateText = dateText;
        this.confidence = confidence;
    }

    /** Returns {@code true} when minimum OCR-extracted fields needed for user review are present. */
    public boolean hasRequiredFields() {
        return amountText != null && !amountText.trim().isEmpty()
                && merchantText != null && !merchantText.trim().isEmpty();
    }

    /** Converts extracted OCR fields into an unconfirmed {@link ExpenseDraft} for review before saving. */
    public ExpenseDraft toExpenseDraft() {
        return new ExpenseDraft(merchantText, amountText, pricePerLitreText, litresText, dateText);
    }

    public long getReceiptId() { return receiptId; }
    public String getImageUri() { return imageUri; }
    public String getExtractedText() { return extractedText; }
    public String getMerchantText() { return merchantText; }
    public String getAmountText() { return amountText; }
    public String getPricePerLitreText() { return pricePerLitreText; }
    public String getLitresText() { return litresText; }
    public String getDateText() { return dateText; }
    public float getConfidence() { return confidence; }

    /** Supporting draft structure produced after user reviews extracted receipt fields. */
    public static class ExpenseDraft {
        public final String merchant;
        public final String amount;
        public final String pricePerLitre;
        public final String litres;
        public final String date;

        public ExpenseDraft(String merchant, String amount, String pricePerLitre,
                            String litres, String date) {
            this.merchant = merchant;
            this.amount = amount;
            this.pricePerLitre = pricePerLitre;
            this.litres = litres;
            this.date = date;
        }
    }
}
