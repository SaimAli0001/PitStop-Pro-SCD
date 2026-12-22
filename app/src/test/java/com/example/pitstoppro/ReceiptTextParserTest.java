package com.example.pitstoppro;

import com.example.pitstoppro.control.ReceiptTextParser;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

    @Test
    public void parseMultiBlockPsoReceipt_extractsSeparatedPerLitrePriceAndAllFiveFields() {
        String multiBlock = "PSO FILLING STATION\n"
                + "Date:\n"
                + "Pump:\n"
                + "Receipt #: DEMO-90421\n"
                + "DEMO BRANCH, ISLAMABAD\n"
                + "Product:\n"
                + "Rate:\n"
                + "TOTAL :\n"
                + "21/12/2026 18:30\n"
                + "Quantity: 10.00 L\n"
                + "Payment:\n"
                + "03 Nozzle: 01\n"
                + "PETROL SUPER\n"
                + "PKR 301.00 / L\n"
                + "PKR 3,010.00\n"
                + "CASH\n";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(multiBlock);
        assertEquals("PSO FILLING STATION", parsed.merchantName);
        assertEquals("3010", parsed.totalAmountPkr);
        assertEquals("301", parsed.pricePerLitrePkr);
        assertEquals("10.00", parsed.litres);
        assertEquals("21/12/2026", parsed.detectedDateText);
        assertEquals(5, parsed.matchedFieldCount);
        assertEquals(1.0f, parsed.confidenceScore, 0.01f);
    }

    @Test
    public void parseStandaloneRateLabelFollowedByNextLinePrice_extractsPrice() {
        String receipt = "PSO FILLING STATION\n"
                + "Date: 21/12/2026\n"
                + "Quantity: 10.00 L\n"
                + "Rate:\n"
                + "\n"
                + "PKR 289.50\n"
                + "TOTAL: PKR 2,895.00\n";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(receipt);
        assertEquals("289.50", parsed.pricePerLitrePkr);
        assertEquals("2895", parsed.totalAmountPkr);
        assertEquals("10.00", parsed.litres);
        assertEquals(5, parsed.matchedFieldCount);
    }

    @Test
    public void reconstructVisualLines_alignsTwoColumnOcrBlocksBeforeParsing() {
        List<ReceiptTextParser.PositionedLine> twoColumn = Arrays.asList(
                new ReceiptTextParser.PositionedLine("PSO FILLING STATION", 120, 60, 720, 102),
                // Left column block (emitted first by ML Kit)
                new ReceiptTextParser.PositionedLine("Date:", 80, 220, 200, 256),
                new ReceiptTextParser.PositionedLine("Quantity:", 80, 420, 260, 456),
                new ReceiptTextParser.PositionedLine("Rate:", 80, 480, 200, 516),
                new ReceiptTextParser.PositionedLine("TOTAL:", 80, 560, 230, 602),
                // Right column block (emitted separately below left column in raw block order)
                new ReceiptTextParser.PositionedLine("21/12/2026 18:30", 360, 222, 680, 258),
                new ReceiptTextParser.PositionedLine("10.00 L", 360, 421, 510, 457),
                new ReceiptTextParser.PositionedLine("PKR 295.50", 360, 482, 580, 518),
                new ReceiptTextParser.PositionedLine("PKR 2,955.00", 360, 562, 680, 604)
        );

        String aligned = ReceiptTextParser.reconstructVisualLines(twoColumn);
        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(aligned);
        assertEquals("PSO FILLING STATION", parsed.merchantName);
        assertEquals("21/12/2026", parsed.detectedDateText);
        assertEquals("10.00", parsed.litres);
        assertEquals("295.50", parsed.pricePerLitrePkr);
        assertEquals("2955", parsed.totalAmountPkr);
        assertEquals(5, parsed.matchedFieldCount);
        assertEquals("", ReceiptTextParser.reconstructVisualLines(Collections.emptyList()));
    }

    @Test
    public void parseReceiptWithoutRateOrPerLitreSuffix_doesNotGuessPriceFromUnrelatedNumbers() {
        String noPriceReceipt = "PSO FILLING STATION\n"
                + "Date: 21/12/2026\n"
                + "Pump: 03\n"
                + "Quantity: 10.00 L\n"
                + "Discount: 150\n"
                + "TOTAL: PKR 3,010.00\n";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(noPriceReceipt);
        assertEquals("", parsed.pricePerLitrePkr);
        assertEquals("3010", parsed.totalAmountPkr);
        assertEquals("10.00", parsed.litres);
        assertEquals(4, parsed.matchedFieldCount);
    }

    @Test
    public void parseStandaloneRateLabelWithNonAdjacentValue_doesNotMisassociateUnrelatedNumber() {
        String separated = "PSO FILLING STATION\n"
                + "Date: 21/12/2026\n"
                + "Rate:\n"
                + "TOTAL:\n"
                + "PKR 3,010.00\n"
                + "Loyalty Points: 250\n";

        ReceiptTextParser.ParsedReceipt parsed = ReceiptTextParser.parse(separated);
        assertEquals("", parsed.pricePerLitrePkr);
    }
}
