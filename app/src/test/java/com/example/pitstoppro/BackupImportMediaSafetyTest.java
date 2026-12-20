package com.example.pitstoppro;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;

import com.example.pitstoppro.data.backup.BackupExportManager;
import com.example.pitstoppro.data.backup.BackupImportManager;
import com.example.pitstoppro.data.database.PitStopDatabase;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;
import com.example.pitstoppro.data.repository.RepositoryProvider;
import com.example.pitstoppro.data.repository.SettingsRepository;
import com.example.pitstoppro.data.repository.VehicleRepository;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.ImageLoadUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

/**
 * Focused regression tests verifying backup import media safety across pre-commit,
 * mid-transaction, post-commit, and successful restore boundaries.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class BackupImportMediaSafetyTest {
    private static final byte[] EXISTING_PHOTO_BYTES = new byte[]{1, 2, 3, 4, 5};
    private static final byte[] EXISTING_RECEIPT_BYTES = new byte[]{6, 7, 8, 9, 10};
    private static final byte[] INCOMING_PHOTO_BYTES = new byte[]{21, 22, 23, 24, 25};
    private static final byte[] INCOMING_RECEIPT_BYTES = new byte[]{31, 32, 33, 34, 35};

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private Application appContext;
    private PitStopDatabase db;
    private VehicleRepository vehicleRepo;
    private SettingsRepository settingsRepo;

    private String existingPhotoPath;
    private String existingReceiptPath;

    @Before
    public void setUp() throws Exception {
        appContext = ApplicationProvider.getApplicationContext();
        RepositoryProvider.init(appContext);
        RepositoryProvider provider = RepositoryProvider.get();
        db = provider.getDatabase();
        vehicleRepo = provider.getVehicles();
        settingsRepo = provider.getSettings();

        ImageLoadUtils.clearAllPermanentMedia(appContext);
        runOnDbThread(() -> {
            db.wipeAllUserData();
            settingsRepo.clearAll();
            return null;
        });

        // Seed live database with Toyota Corolla + permanent vehicle photo + permanent receipt image.
        File srcPhoto = tempFolder.newFile("seed_corolla.jpg");
        Files.write(srcPhoto.toPath(), EXISTING_PHOTO_BYTES);
        File srcReceipt = tempFolder.newFile("seed_receipt.jpg");
        Files.write(srcReceipt.toPath(), EXISTING_RECEIPT_BYTES);

        existingReceiptPath = ImageLoadUtils.promoteReceiptToPermanent(appContext, srcReceipt.getAbsolutePath());
        Vehicle corolla = runOnDbThread(() -> vehicleRepo.registerVehicleSync(
                "Toyota", "Corolla", 2021, "Petrol", "LIVE-101", "1800cc", "Sedan", 33_000.0, srcPhoto.getAbsolutePath()));
        existingPhotoPath = corolla.getPhotoPath();

        runOnDbThread(() -> {
            ReceiptDataEntity r = new ReceiptDataEntity();
            r.vehicleId = corolla.getVehicleId();
            r.imagePath = existingReceiptPath;
            r.merchantText = "PSO Live";
            r.reviewStatus = "CONFIRMED";
            r.createdAt = 1_700_000_000_000L;
            long receiptId = db.receiptDao().insertReceipt(r);

            ExpenseEntity e = new ExpenseEntity();
            e.vehicleId = corolla.getVehicleId();
            e.expenseType = ExpenseEntity.TYPE_GENERAL;
            e.category = "Other";
            e.amountPkr = BigDecimal.valueOf(1500);
            e.description = "Live Car Wash";
            e.dateLabel = "Today";
            e.incurredAt = 1_700_000_000_000L;
            e.receiptId = receiptId;
            e.receiptUri = existingReceiptPath;
            db.expenseDao().insertExpense(e);
            return null;
        });
    }

    @After
    public void tearDown() {
        ImageLoadUtils.clearAllPermanentMedia(appContext);
        RepositoryProvider.resetForTesting();
    }

    @Test
    public void importFailsBeforeDbCommit_invalidBackup_preservesExistingDbAndMedia() throws Exception {
        BackupImportManager.StagedBackup invalid = BackupImportManager.StagedBackup.invalid("Invalid test archive");

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupSync(appContext, invalid));
        assertFalse(res.success);

        assertExistingStateIntact();
        assertEquals(1, countFiles(ImageLoadUtils.getVehiclePhotosDir(appContext)));
        assertEquals(1, countFiles(ImageLoadUtils.getReceiptsDir(appContext)));
    }

    @Test
    public void importFailsAfterMediaExtractionBeforeDbCommit_cleansNewTempMediaAndPreservesExisting() throws Exception {
        BackupImportManager.StagedBackup staged = stageValidIncomingBackup();
        File stagingDir = staged.stagingDir;

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(
                        appContext,
                        staged,
                        () -> {
                            throw new RuntimeException("Simulated pre-commit failure");
                        },
                        null,
                        null));

        assertFalse(res.success);
        assertTrue(res.errorMessage.contains("previous data kept intact"));
        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(stagingDir.exists());

        assertExistingStateIntact();
        assertEquals(1, countFiles(ImageLoadUtils.getVehiclePhotosDir(appContext)));
        assertEquals(1, countFiles(ImageLoadUtils.getReceiptsDir(appContext)));
    }

    @Test
    public void importFailsInsideDbTransaction_rollsBackDbCleansNewMediaAndPreservesExisting() throws Exception {
        BackupImportManager.StagedBackup staged = stageValidIncomingBackup();
        File stagingDir = staged.stagingDir;

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(
                        appContext,
                        staged,
                        () -> {
                            throw new RuntimeException("Simulated mid-transaction crash");
                        }));

        assertFalse(res.success);
        assertTrue(res.errorMessage.contains("previous data kept intact"));
        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(stagingDir.exists());

        assertExistingStateIntact();
        assertEquals(1, countFiles(ImageLoadUtils.getVehiclePhotosDir(appContext)));
        assertEquals(1, countFiles(ImageLoadUtils.getReceiptsDir(appContext)));
    }

    @Test
    public void importFailsAfterDbCommit_preservesCommittedDbAndReferencedRestoredMedia() throws Exception {
        BackupImportManager.StagedBackup staged = stageValidIncomingBackup();
        File stagingDir = staged.stagingDir;

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(
                        appContext,
                        staged,
                        null,
                        null,
                        () -> {
                            throw new RuntimeException("Simulated post-commit failure");
                        }));

        assertFalse(res.success);
        assertFalse("Post-commit failure must NOT claim previous data was kept intact",
                res.errorMessage.toLowerCase().contains("previous data kept intact"));
        assertTrue(res.errorMessage.toLowerCase().contains("restored"));
        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(stagingDir.exists());

        // Committed DB holds incoming Swift + receipt + expense, and EVERY referenced media file MUST survive.
        runOnDbThread(() -> {
            List<VehicleEntity> vehicles = db.vehicleDao().getAllVehiclesIncludingArchivedSync();
            assertEquals(1, vehicles.size());
            VehicleEntity swift = vehicles.get(0);
            assertEquals("Swift", swift.model);
            File restoredPhoto = new File(swift.photoPath);
            assertTrue("Committed vehicle photo must NOT be deleted on post-commit failure", restoredPhoto.exists());
            assertArrayEquals(INCOMING_PHOTO_BYTES, Files.readAllBytes(restoredPhoto.toPath()));

            List<ReceiptDataEntity> receipts = db.receiptDao().getAllReceiptsSync();
            assertEquals(1, receipts.size());
            File restoredReceipt = new File(receipts.get(0).imagePath);
            assertTrue("Committed receipt image must NOT be deleted on post-commit failure", restoredReceipt.exists());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(restoredReceipt.toPath()));

            List<ExpenseEntity> expenses = db.expenseDao().getAllExpensesSync();
            assertEquals(1, expenses.size());
            File restoredExpenseReceipt = new File(expenses.get(0).receiptUri);
            assertTrue("Committed expense receipt must NOT be deleted on post-commit failure", restoredExpenseReceipt.exists());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(restoredExpenseReceipt.toPath()));
            return null;
        });
    }

    @Test
    public void successfulImport_commitsDbRetainsRestoredMediaAndDeletesObsoletePreviousMedia() throws Exception {
        BackupImportManager.StagedBackup staged = stageValidIncomingBackup();
        File stagingDir = staged.stagingDir;

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupSync(appContext, staged));

        assertTrue(res.success);
        assertEquals(2, res.restoredMediaCount);
        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(stagingDir.exists());

        assertFalse("Obsolete previous vehicle photo should be removed after commit", new File(existingPhotoPath).exists());
        assertFalse("Obsolete previous receipt should be removed after commit", new File(existingReceiptPath).exists());

        runOnDbThread(() -> {
            List<VehicleEntity> vehicles = db.vehicleDao().getAllVehiclesIncludingArchivedSync();
            assertEquals(1, vehicles.size());
            VehicleEntity swift = vehicles.get(0);
            assertEquals("Swift", swift.model);
            assertArrayEquals(INCOMING_PHOTO_BYTES, Files.readAllBytes(new File(swift.photoPath).toPath()));

            List<ReceiptDataEntity> receipts = db.receiptDao().getAllReceiptsSync();
            assertEquals(1, receipts.size());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(new File(receipts.get(0).imagePath).toPath()));

            List<ExpenseEntity> expenses = db.expenseDao().getAllExpensesSync();
            assertEquals(1, expenses.size());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(new File(expenses.get(0).receiptUri).toPath()));
            return null;
        });
        assertEquals(1, countFiles(ImageLoadUtils.getVehiclePhotosDir(appContext)));
        assertEquals(1, countFiles(ImageLoadUtils.getReceiptsDir(appContext)));
    }

    @Test
    public void sequentialImportAfterPostCommitFailure_isNotBlockedByLock() throws Exception {
        BackupImportManager.StagedBackup first = stageValidIncomingBackup();
        BackupImportManager.RestoreResult failed = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(
                        appContext,
                        first,
                        null,
                        null,
                        () -> {
                            throw new RuntimeException("Post-commit glitch");
                        }));
        assertFalse(failed.success);
        assertFalse(BackupImportManager.isRestoreInProgress());

        BackupImportManager.StagedBackup second = stageValidIncomingBackup();
        BackupImportManager.RestoreResult recovered = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupSync(appContext, second));
        assertTrue(recovered.success);
        assertEquals(2, recovered.restoredMediaCount);
        assertFalse(BackupImportManager.isRestoreInProgress());
    }

    @Test
    public void unknownCommittedReferenceState_preservesAllCandidateMediaFiles() throws Exception {
        assertNull(BackupImportManager.safeCollectCommittedMediaPaths(null));

        File candidateA = tempFolder.newFile("cand_a.jpg");
        File candidateB = tempFolder.newFile("cand_b.jpg");
        File protectedFile = tempFolder.newFile("cand_protected.jpg");
        Files.write(candidateA.toPath(), EXISTING_PHOTO_BYTES);
        Files.write(candidateB.toPath(), INCOMING_PHOTO_BYTES);
        Files.write(protectedFile.toPath(), INCOMING_RECEIPT_BYTES);
        List<File> candidates = Arrays.asList(candidateA, candidateB, protectedFile);

        // Null (unknown state) must NOT authorize deletion of any candidate file.
        BackupImportManager.deleteUnreferencedMediaFiles(candidates, null, null);
        assertTrue(candidateA.exists());
        assertArrayEquals(EXISTING_PHOTO_BYTES, Files.readAllBytes(candidateA.toPath()));
        assertTrue(candidateB.exists());
        assertArrayEquals(INCOMING_PHOTO_BYTES, Files.readAllBytes(candidateB.toPath()));
        assertTrue(protectedFile.exists());
        assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(protectedFile.toPath()));

        // Confirmed empty reference set deletes only candidates not in protectedPaths.
        Set<String> protectedPaths = new HashSet<>(Collections.singletonList(protectedFile.getCanonicalPath()));
        BackupImportManager.deleteUnreferencedMediaFiles(candidates, Collections.emptySet(), protectedPaths);
        assertFalse(candidateA.exists());
        assertFalse(candidateB.exists());
        assertTrue(protectedFile.exists());
        assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(protectedFile.toPath()));
    }

    @Test
    public void databaseLookupFailureDuringReferenceCollection_returnsNullAndPreservesMedia() throws Exception {
        File candidate = tempFolder.newFile("db_fail_candidate.jpg");
        Files.write(candidate.toPath(), EXISTING_RECEIPT_BYTES);

        // Calling on the main thread triggers Room's IllegalStateException guard,
        // deterministically exercising the lookup-failure path in safeCollectCommittedMediaPaths.
        Set<String> refs = BackupImportManager.safeCollectCommittedMediaPaths(db);
        assertNull("Failing database lookup must return null, not empty set", refs);

        BackupImportManager.deleteUnreferencedMediaFiles(Collections.singletonList(candidate), refs, null);
        assertTrue("Candidate file must survive when DB reference lookup fails", candidate.exists());
        assertArrayEquals(EXISTING_RECEIPT_BYTES, Files.readAllBytes(candidate.toPath()));
    }

    @Test
    public void importFailsInPostCommitCleanupOuterCatch_reportsCommittedAndPreservesMedia() throws Exception {
        BackupImportManager.StagedBackup staged = stageValidIncomingBackup();
        File stagingDir = staged.stagingDir;

        BackupImportManager.RestoreResult res = runOnDbThread(() ->
                BackupImportManager.restoreStagedBackupInternal(
                        appContext,
                        staged,
                        null,
                        null,
                        null,
                        () -> {
                            throw new RuntimeException("Simulated post-cleanup failure");
                        }));

        assertFalse(res.success);
        assertTrue("restoredRecordCount should reflect committed records", res.restoredRecordCount > 0);
        assertEquals(2, res.restoredMediaCount);
        assertTrue(res.errorMessage.toLowerCase().contains("committed"));
        assertTrue(res.errorMessage.contains("Simulated post-cleanup failure"));
        assertFalse("Post-commit outer catch must NOT claim previous data was kept intact",
                res.errorMessage.toLowerCase().contains("previous data kept intact"));
        assertFalse(BackupImportManager.isRestoreInProgress());
        assertFalse(stagingDir.exists());

        runOnDbThread(() -> {
            List<VehicleEntity> vehicles = db.vehicleDao().getAllVehiclesIncludingArchivedSync();
            assertEquals(1, vehicles.size());
            assertEquals("Swift", vehicles.get(0).model);
            File restoredPhoto = new File(vehicles.get(0).photoPath);
            assertTrue("Committed vehicle photo must survive outer post-commit catch", restoredPhoto.exists());
            assertArrayEquals(INCOMING_PHOTO_BYTES, Files.readAllBytes(restoredPhoto.toPath()));

            List<ReceiptDataEntity> receipts = db.receiptDao().getAllReceiptsSync();
            assertEquals(1, receipts.size());
            File restoredReceipt = new File(receipts.get(0).imagePath);
            assertTrue("Committed receipt image must survive outer post-commit catch", restoredReceipt.exists());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(restoredReceipt.toPath()));

            List<ExpenseEntity> expenses = db.expenseDao().getAllExpensesSync();
            assertEquals(1, expenses.size());
            File restoredExpenseReceipt = new File(expenses.get(0).receiptUri);
            assertTrue("Committed expense receipt must survive outer post-commit catch", restoredExpenseReceipt.exists());
            assertArrayEquals(INCOMING_RECEIPT_BYTES, Files.readAllBytes(restoredExpenseReceipt.toPath()));
            return null;
        });
    }

    private BackupImportManager.StagedBackup stageValidIncomingBackup() throws Exception {
        File bakPhoto = tempFolder.newFile("bak_swift_" + System.nanoTime() + ".jpg");
        Files.write(bakPhoto.toPath(), INCOMING_PHOTO_BYTES);
        File bakReceipt = tempFolder.newFile("bak_receipt_" + System.nanoTime() + ".jpg");
        Files.write(bakReceipt.toPath(), INCOMING_RECEIPT_BYTES);

        BackupExportManager.BackupPayload payload = new BackupExportManager.BackupPayload();
        payload.schemaVersion = BackupExportManager.BACKUP_SCHEMA_VERSION;
        payload.appVersion = "1.0";
        payload.exportedAtUtc = "2026-12-20T00:00:00Z";
        payload.exportScope = "FULL";

        VehicleEntity swift = new VehicleEntity();
        swift.vehicleId = 88L;
        swift.make = "Suzuki";
        swift.model = "Swift";
        swift.modelYear = 2023;
        swift.fuelType = "Petrol";
        swift.photoPath = bakPhoto.getAbsolutePath();
        swift.active = true;
        payload.vehicles.add(swift);

        ReceiptDataEntity receipt = new ReceiptDataEntity();
        receipt.receiptId = 77L;
        receipt.vehicleId = 88L;
        receipt.imagePath = bakReceipt.getAbsolutePath();
        receipt.merchantText = "Shell Backup";
        receipt.reviewStatus = "CONFIRMED";
        receipt.createdAt = 1_710_000_000_000L;
        payload.receiptData.add(receipt);

        ExpenseEntity expense = new ExpenseEntity();
        expense.expenseId = 66L;
        expense.vehicleId = 88L;
        expense.expenseType = ExpenseEntity.TYPE_GENERAL;
        expense.category = "Other";
        expense.amountPkr = BigDecimal.valueOf(2400);
        expense.description = "Backup Car Wash";
        expense.dateLabel = "Today";
        expense.incurredAt = 1_710_000_000_000L;
        expense.receiptId = 77L;
        expense.receiptUri = bakReceipt.getAbsolutePath();
        payload.expenses.add(expense);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        BackupExportManager.ExportResult exp = BackupExportManager.writePayloadToZipStream(payload, baos);
        assertTrue(exp.success);

        BackupImportManager.StagedBackup staged = runOnDbThread(() ->
                BackupImportManager.inspectAndStageZipFromStreamSync(
                        appContext, new ByteArrayInputStream(baos.toByteArray())));
        assertTrue(staged.valid);
        assertNotNull(staged.stagingDir);
        return staged;
    }

    private void assertExistingStateIntact() throws Exception {
        runOnDbThread(() -> {
            List<VehicleEntity> vehicles = db.vehicleDao().getAllVehiclesIncludingArchivedSync();
            assertEquals(1, vehicles.size());
            assertEquals("Corolla", vehicles.get(0).model);

            List<ReceiptDataEntity> receipts = db.receiptDao().getAllReceiptsSync();
            assertEquals(1, receipts.size());
            assertEquals("PSO Live", receipts.get(0).merchantText);

            List<ExpenseEntity> expenses = db.expenseDao().getAllExpensesSync();
            assertEquals(1, expenses.size());
            assertEquals("Live Car Wash", expenses.get(0).description);
            return null;
        });

        File curPhoto = new File(existingPhotoPath);
        assertTrue("Existing vehicle photo must remain intact", curPhoto.exists());
        assertArrayEquals(EXISTING_PHOTO_BYTES, Files.readAllBytes(curPhoto.toPath()));

        File curReceipt = new File(existingReceiptPath);
        assertTrue("Existing receipt image must remain intact", curReceipt.exists());
        assertArrayEquals(EXISTING_RECEIPT_BYTES, Files.readAllBytes(curReceipt.toPath()));
    }

    private static int countFiles(File dir) {
        if (dir == null || !dir.exists()) return 0;
        File[] files = dir.listFiles();
        return files == null ? 0 : files.length;
    }

    private <T> T runOnDbThread(Callable<T> task) throws Exception {
        return PitStopDatabase.DB_EXECUTOR.submit(task).get(10, TimeUnit.SECONDS);
    }
}
