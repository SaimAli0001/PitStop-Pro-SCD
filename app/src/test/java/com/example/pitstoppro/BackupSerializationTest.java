package com.example.pitstoppro;

import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.entity.MaintenanceStatus;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Unit tests for Milestone 4 manual local ZIP backup payload serialization & validation. */
public class BackupSerializationTest {
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void backupPayload_roundTripsEntitiesIncludingBigDecimalAndEnum() {
        BackupExportManager.BackupPayload payload = new BackupExportManager.BackupPayload();
        payload.schemaVersion = BackupExportManager.BACKUP_SCHEMA_VERSION;
        payload.appVersion = "1.0";
        payload.exportedAtUtc = "2026-12-05T15:00:00Z";
        payload.exportScope = "FULL";
        payload.settings.put("currencyUnit", "PKR");

        VehicleEntity veh = new VehicleEntity();
        veh.vehicleId = 7L;
        veh.make = "Honda";
        veh.model = "Civic RS";
        veh.modelYear = 2024;
        veh.archived = true;
        payload.vehicles.add(veh);

        ExpenseEntity exp = new ExpenseEntity();
        exp.expenseId = 10L;
        exp.vehicleId = 7L;
        exp.category = "Fuel";
        exp.amountPkr = new BigDecimal("6000.00");
        payload.expenses.add(exp);

        FuelRecordEntity fuel = new FuelRecordEntity();
        fuel.expenseId = 10L;
        fuel.vehicleId = 7L;
        fuel.litres = 20.0;
        fuel.pricePerLitre = new BigDecimal("300.00");
        fuel.cycleEconomyKmL = 12.5;
        payload.fuelRecords.add(fuel);

        MaintenanceItemEntity maint = new MaintenanceItemEntity();
        maint.itemId = 3L;
        maint.vehicleId = 7L;
        maint.componentName = "Engine Oil";
        maint.status = MaintenanceStatus.DUE_SOON;
        payload.maintenanceItems.add(maint);

        String json = BackupExportManager.serializePayload(payload);
        assertTrue(BackupExportManager.validateBackupJson(json));

        BackupExportManager.BackupPayload restored = BackupExportManager.parseBackupJson(json);
        assertNotNull(restored);
        assertEquals(1, restored.schemaVersion);
        assertEquals(1, restored.vehicles.size());
        assertTrue(restored.vehicles.get(0).archived);
        assertEquals(new BigDecimal("6000.00"), restored.expenses.get(0).amountPkr);
        assertEquals(12.5, restored.fuelRecords.get(0).cycleEconomyKmL, 0.01);
        assertEquals(MaintenanceStatus.DUE_SOON, restored.maintenanceItems.get(0).status);
    }

    @Test
    public void validateBackupJson_rejectsMalformedOrMissingSchema() {
        assertFalse(BackupExportManager.validateBackupJson(null));
        assertFalse(BackupExportManager.validateBackupJson(""));
        assertFalse(BackupExportManager.validateBackupJson("{not valid json"));
        assertFalse(BackupExportManager.validateBackupJson("{\"schemaVersion\":0,\"exportedAtUtc\":\"2026-01-01T00:00:00Z\"}"));
        assertFalse(BackupExportManager.validateBackupJson("{\"schemaVersion\":1,\"exportedAtUtc\":\"\"}"));
    }

    @Test
    public void writePayloadToZipStream_packagesValidBackupJsonAndMediaFiles() throws Exception {
        File photoFile = tempFolder.newFile("veh_civic.jpg");
        Files.write(photoFile.toPath(), new byte[]{1, 2, 3, 4});
        File receiptFile = tempFolder.newFile("rcpt_pso.jpg");
        Files.write(receiptFile.toPath(), new byte[]{9, 8, 7});

        BackupExportManager.BackupPayload payload = new BackupExportManager.BackupPayload();
        payload.schemaVersion = 1;
        payload.appVersion = "1.0";
        payload.exportedAtUtc = "2026-12-06T01:00:00Z";
        payload.exportScope = "FULL";

        VehicleEntity v = new VehicleEntity();
        v.vehicleId = 1L;
        v.make = "Honda";
        v.model = "Civic RS";
        v.photoPath = photoFile.getAbsolutePath();
        payload.vehicles.add(v);

        ReceiptDataEntity r = new ReceiptDataEntity();
        r.receiptId = 2L;
        r.vehicleId = 1L;
        r.imagePath = receiptFile.getAbsolutePath();
        payload.receiptData.add(r);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        BackupExportManager.ExportResult res = BackupExportManager.writePayloadToZipStream(payload, baos);
        assertTrue(res.success);
        assertEquals(2, res.recordCount);
        assertEquals(2, res.mediaCount);

        Map<String, byte[]> zipEntries = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(baos.toByteArray()))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                ByteArrayOutputStream itemOut = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = zis.read(buf)) != -1) {
                    itemOut.write(buf, 0, n);
                }
                zipEntries.put(entry.getName(), itemOut.toByteArray());
                zis.closeEntry();
            }
        }

        assertTrue(zipEntries.containsKey("backup.json"));
        String backupJson = new String(zipEntries.get("backup.json"), StandardCharsets.UTF_8);
        assertTrue(BackupExportManager.validateBackupJson(backupJson));
        assertTrue(zipEntries.containsKey("vehicle_photos/veh_civic.jpg"));
        assertTrue(zipEntries.containsKey("receipts/rcpt_pso.jpg"));
        assertEquals(4, zipEntries.get("vehicle_photos/veh_civic.jpg").length);
        assertEquals(3, zipEntries.get("receipts/rcpt_pso.jpg").length);
    }
}
