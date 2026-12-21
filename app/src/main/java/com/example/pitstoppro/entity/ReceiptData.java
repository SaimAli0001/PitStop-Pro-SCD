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

    /**
     * Creates an OCR receipt candidate awaiting user review.
     *
     * @param receiptId receipt identifier
     * @param imageUri local URI or path of the scanned receipt image
     * @param extractedText full raw OCR text
     * @param merchantText extracted merchant/station candidate text
     * @param amountText extracted total amount candidate text
     * @param pricePerLitreText extracted unit price candidate text
     * @param litresText extracted fuel volume candidate text
     * @param dateText extracted date candidate text
     * @param confidence overall OCR confidence score
     */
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

    /** Returns the receipt identifier. */
    public long getReceiptId() { return receiptId; }
    /** Returns the receipt image URI or path. */
    public String getImageUri() { return imageUri; }
    /** Returns the full raw OCR text. */
    public String getExtractedText() { return extractedText; }
    /** Returns the extracted merchant name candidate. */
    public String getMerchantText() { return merchantText; }
    /** Returns the extracted total amount candidate. */
    public String getAmountText() { return amountText; }
    /** Returns the extracted price-per-litre candidate. */
    public String getPricePerLitreText() { return pricePerLitreText; }
    /** Returns the extracted litres candidate. */
    public String getLitresText() { return litresText; }
    /** Returns the extracted date text candidate. */
    public String getDateText() { return dateText; }
    /** Returns the OCR confidence score. */
    public float getConfidence() { return confidence; }

    /** Supporting draft structure produced after user reviews extracted receipt fields. */
    public static class ExpenseDraft {
        public final String merchant;
        public final String amount;
        public final String pricePerLitre;
        public final String litres;
        public final String date;

        /**
         * Creates an expense draft populated from reviewed OCR candidate fields.
         *
         * @param merchant merchant or station name text
         * @param amount total amount text
         * @param pricePerLitre unit price text
         * @param litres fuel volume text
         * @param date date text
         */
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
