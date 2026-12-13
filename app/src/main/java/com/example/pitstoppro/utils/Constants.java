package com.example.pitstoppro.utils;

/** Shared intent extras, tab identifiers, and UI constants. */
public final class Constants {
    private Constants() {}

    public static final String EXTRA_TARGET_TAB = "extra_target_tab";
    public static final String EXTRA_RECORDS_SUBTAB = "extra_records_subtab";
    public static final String EXTRA_VEHICLE_ID = "extra_vehicle_id";
    public static final String EXTRA_EDIT_VEHICLE_ID = "extra_edit_vehicle_id";
    public static final String EXTRA_TRIP_ID = "extra_trip_id";
    public static final String EXTRA_MAINTENANCE_ITEM_ID = "extra_maintenance_item_id";
    public static final String EXTRA_PREFILL_STATION = "extra_prefill_station";
    public static final String EXTRA_FROM_STATION_PROMPT = "extra_from_station_prompt";
    public static final String EXTRA_STATION_EVENT_ID = "extra_station_event_id";
    public static final String EXTRA_STATION_DB_ID = "extra_station_db_id";
    public static final String EXTRA_STATION_TRIP_ID = "extra_station_trip_id";
    public static final String EXTRA_STATION_EVENT_TS = "extra_station_event_ts";

    public static final String EXTRA_SCAN_STATION = "extra_scan_station";
    public static final String EXTRA_SCAN_AMOUNT = "extra_scan_amount";
    public static final String EXTRA_SCAN_PRICE = "extra_scan_price";
    public static final String EXTRA_SCAN_LITRES = "extra_scan_litres";
    public static final String EXTRA_SCAN_DATE = "extra_scan_date";

    public static final int TAB_HOME = 0;
    public static final int TAB_GARAGE = 1;
    public static final int TAB_TRIPS = 2;
    public static final int TAB_RECORDS = 3;
    public static final int TAB_AI = 4;

    public static final int RECORDS_SUBTAB_FUEL = 0;
    public static final int RECORDS_SUBTAB_MAINTENANCE = 1;
    public static final int RECORDS_SUBTAB_EXPENSES = 2;
}
