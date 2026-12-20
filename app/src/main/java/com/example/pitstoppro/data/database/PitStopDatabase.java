package com.example.pitstoppro.data.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.pitstoppro.utils.PitStopLogger;

import com.example.pitstoppro.data.dao.DiagnosticSessionDao;
import com.example.pitstoppro.data.dao.ExpenseDao;
import com.example.pitstoppro.data.dao.FuelDao;
import com.example.pitstoppro.data.dao.MaintenanceDao;
import com.example.pitstoppro.data.dao.PetrolStationDao;
import com.example.pitstoppro.data.dao.ReceiptDao;
import com.example.pitstoppro.data.dao.TripDao;
import com.example.pitstoppro.data.dao.VehicleDao;
import com.example.pitstoppro.data.local.entity.DiagnosticSessionEntity;
import com.example.pitstoppro.data.local.entity.ExpenseEntity;
import com.example.pitstoppro.data.local.entity.FuelRecordEntity;
import com.example.pitstoppro.data.local.entity.LocationSampleEntity;
import com.example.pitstoppro.data.local.entity.MaintenanceItemEntity;
import com.example.pitstoppro.data.local.entity.OdometerAdjustmentEntity;
import com.example.pitstoppro.data.local.entity.PetrolStationEntity;
import com.example.pitstoppro.data.local.entity.ReceiptDataEntity;
import com.example.pitstoppro.data.local.entity.ReminderEntity;
import com.example.pitstoppro.data.local.entity.ServiceRecordEntity;
import com.example.pitstoppro.data.local.entity.TripEntity;
import com.example.pitstoppro.data.local.entity.VehicleEntity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Authoritative Room SQLite database for PitStop Pro (v1, schema exported).
 * Main-thread queries and destructive migrations are strictly forbidden.
 */
@Database(
        entities = {
                VehicleEntity.class,
                OdometerAdjustmentEntity.class,
                TripEntity.class,
                LocationSampleEntity.class,
                PetrolStationEntity.class,
                ExpenseEntity.class,
                FuelRecordEntity.class,
                MaintenanceItemEntity.class,
                ServiceRecordEntity.class,
                ReminderEntity.class,
                ReceiptDataEntity.class,
                DiagnosticSessionEntity.class
        },
        version = 1,
        exportSchema = true
)
@TypeConverters({PitStopTypeConverters.class})
public abstract class PitStopDatabase extends RoomDatabase {
    private static final String DATABASE_NAME = "pitstop_pro.db";
    private static volatile PitStopDatabase instance;

    /** Single-threaded write/read executor preserving SQLite transaction ordering off the UI thread. */
    public static final ExecutorService DB_EXECUTOR = Executors.newSingleThreadExecutor();

    public abstract VehicleDao vehicleDao();
    public abstract FuelDao fuelDao();
    public abstract ExpenseDao expenseDao();
    public abstract MaintenanceDao maintenanceDao();
    public abstract TripDao tripDao();
    public abstract PetrolStationDao petrolStationDao();
    public abstract ReceiptDao receiptDao();
    public abstract DiagnosticSessionDao diagnosticSessionDao();

    public static PitStopDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (PitStopDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    PitStopDatabase.class,
                                    DATABASE_NAME)
                            .addCallback(new Callback() {
                                @Override
                                public void onOpen(@NonNull SupportSQLiteDatabase db) {
                                    super.onOpen(db);
                                    db.setForeignKeyConstraintsEnabled(true);
                                }
                            })
                            .build();
                }
            }
        }
        return instance;
    }

    /** Convenience helper allowing clear-data without calling main-thread destructive migrations. */
    public void wipeAllUserData() {
        clearAllTables();
    }

    /** Closes and clears the singleton handle between isolated Robolectric tests. */
    public static void resetInstanceForTesting() {
        synchronized (PitStopDatabase.class) {
            if (instance != null) {
                try {
                    if (instance.isOpen()) {
                        instance.close();
                    }
                } catch (Throwable ex) {
                    PitStopLogger.warn("PitStopDb", "Failed to close Room instance cleanly during test reset", ex);
                }
                instance = null;
            }
        }
    }
}
