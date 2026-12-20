package com.example.pitstoppro;

import com.example.pitstoppro.control.ReceiptTextParser;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Unit tests for Milestone 6 on-device receipt OCR heuristic parser. */
public class ReceiptTextParserTest {

    @Test
    public void parseFuelReceipt_extractsStationAmountRateLitresAndDate() {
        String sample = "PAKISTAN STATE OIL (PSO)\n"
                + "F-7 Markaz Islamabad\n"
                + "Date: 05/12/2026\n"
                + "Product: Premier Euro 5\n"
                + "Rate: Rs 265.00\n"
                + "Qty: 18.87 Litres\n"
                + "Grand Total: PKR 5,000.00\n"
                + "Thank you";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(sample);
        assertTrue(parsed.merchantName.contains("PSO") || parsed.merchantName.contains("PAKISTAN STATE OIL"));
        assertEquals("5000", parsed.totalAmountPkr);
        assertEquals("265", parsed.pricePerLitrePkr);
        assertEquals("18.87", parsed.litres);
        assertEquals("05/12/2026", parsed.detectedDateText);
        assertEquals(5, parsed.matchedFieldCount);
        assertEquals(1.0f, parsed.confidenceScore, 0.01f);
    }

    @Test
    public void parseWorkshopReceipt_extractsMerchantAmountWithoutFabricatingFuelFields() {
        String workshop = "Honda Classic Motors\n"
                + "Date: 2026-11-18\n"
                + "Periodic Oil Change & Filter\n"
                + "Net Amount: Rs. 8,500\n";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(workshop);
        assertTrue(parsed.merchantName.contains("Honda"));
        assertEquals("8500", parsed.totalAmountPkr);
        assertEquals("", parsed.pricePerLitrePkr);
        assertEquals("", parsed.litres);
        assertEquals("2026-11-18", parsed.detectedDateText);
        assertTrue(parsed.confidenceScore > 0.4f && parsed.confidenceScore < 0.8f);
    }

    @Test
    public void parseBlankOrNoisyReceipt_returnsZeroConfidence() {
        ReceiptTextParser.ParsedReceipt empty = ReceiptTextParser.parse("   \n ");
        assertEquals("", empty.merchantName);
        assertEquals("", empty.totalAmountPkr);
        assertEquals(0, empty.matchedFieldCount);
        assertEquals(0.0f, empty.confidenceScore, 0.001f);
    }
}
