package com.example.pitstoppro.boundary.view;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.os.Bundle;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.AutoDriveDiagnostics;
import com.example.pitstoppro.control.RouteMapGeometry;
import com.example.pitstoppro.entity.LocationSample;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.OnMapReadyCallback;
import org.maplibre.android.maps.Style;
import org.maplibre.android.maps.UiSettings;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reusable MapLibre Native + OpenFreeMap geographic route view (API-key-free).
 * Renders genuine roads, streets, buildings, and labels with GeoJSON GPS polylines,
 * start/end circle markers, route camera fitting, OSM attribution, and retryable error handling.
 */
public class PitStopRouteMapView extends FrameLayout implements OnMapReadyCallback {
    public static final String STYLE_URL_LIBERTY = "https://tiles.openfreemap.org/styles/liberty";
    public static final String STYLE_URL_DARK = "https://tiles.openfreemap.org/styles/dark";

    private static final String SRC_ROUTE = "pitstop-route-source";
    private static final String SRC_START = "pitstop-start-source";
    private static final String SRC_END = "pitstop-end-source";
    private static final String LYR_ROUTE_CASING = "pitstop-route-casing";
    private static final String LYR_ROUTE = "pitstop-route-line";
    private static final String LYR_START = "pitstop-start-marker";
    private static final String LYR_END = "pitstop-end-marker";

    private boolean liteMode = false;
    private boolean liveTrackingMode = false;
    private String styleUrl = STYLE_URL_LIBERTY;

    private boolean mapInitialized = false;
    private boolean mapStarted = false;
    private boolean mapResumed = false;
    private boolean styleLoaded = false;
    private boolean styleFailed = false;
    private boolean initialLiveBoundsApplied = false;
    private boolean userMovedCamera = false;
    private boolean gpsLossMode = false;

    @Nullable private MapView mapView;
    @Nullable private MapLibreMap mapLibreMap;
    @Nullable private Style activeStyle;

    private LinearLayout statusOverlay;
    private TextView tvOverlayTitle;
    private TextView tvOverlayBody;
    private TextView btnRetryMap;
    private TextView tvStatusPill;
    private TextView tvAttributionBadge;

    private RouteMapGeometry currentGeometry = RouteMapGeometry.fromSamples(null);

    /**
     * Constructs a route map view programmatically.
     *
     * @param context the hosting context
     */
    public PitStopRouteMapView(@NonNull Context context) {
        super(context);
        init(context, null);
    }

    /**
     * Constructs a route map view from XML attributes.
     *
     * @param context the hosting context
     * @param attrs   attribute set from XML inflation
     */
    public PitStopRouteMapView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context, attrs);
    }

    /**
     * Constructs a route map view from XML attributes and a default style attribute.
     *
     * @param context      the hosting context
     * @param attrs        attribute set from XML inflation
     * @param defStyleAttr default style attribute in the current theme
     */
    public PitStopRouteMapView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context, attrs);
    }

    private void init(@NonNull Context context, @Nullable AttributeSet attrs) {
        if (attrs != null) {
            TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.PitStopRouteMapView);
            liteMode = a.getBoolean(R.styleable.PitStopRouteMapView_liteMode, false);
            liveTrackingMode = a.getBoolean(R.styleable.PitStopRouteMapView_liveTrackingMode, false);
            a.recycle();
        }
        setBackgroundColor(ContextCompat.getColor(context, R.color.map_bg));

        try {
            MapLibre.getInstance(context.getApplicationContext());
            mapView = new MapView(context);
            addView(mapView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            mapView.addOnDidFailLoadingMapListener(err -> post(() -> {
                styleFailed = true;
                styleLoaded = false;
                AutoDriveDiagnostics.logW(AutoDriveDiagnostics.TAG_TRACKING,
                        "MapLibre load failure: " + (err != null ? err : "unknown"));
                renderOverlayState();
            }));
        } catch (Throwable ex) {
            styleFailed = true;
            AutoDriveDiagnostics.logE(AutoDriveDiagnostics.TAG_TRACKING,
                    "MapLibre init error: " + ex.getMessage());
        }

        buildOverlays(context);
        renderOverlayState();
    }

    private void buildOverlays(Context context) {
        float d = getResources().getDisplayMetrics().density;

        statusOverlay = new LinearLayout(context);
        statusOverlay.setOrientation(LinearLayout.VERTICAL);
        statusOverlay.setGravity(Gravity.CENTER);
        statusOverlay.setPadding(Math.round(16 * d), Math.round(12 * d), Math.round(16 * d), Math.round(12 * d));
        statusOverlay.setBackgroundColor(0xD80F1722);

        tvOverlayTitle = new TextView(context);
        tvOverlayTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        tvOverlayTitle.setTextSize(liteMode ? 12f : 14f);
        tvOverlayTitle.setTypeface(tvOverlayTitle.getTypeface(), android.graphics.Typeface.BOLD);
        tvOverlayTitle.setGravity(Gravity.CENTER);

        tvOverlayBody = new TextView(context);
        tvOverlayBody.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        tvOverlayBody.setTextSize(liteMode ? 11f : 12f);
        tvOverlayBody.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = Math.round(4 * d);
        tvOverlayBody.setLayoutParams(bodyLp);

        btnRetryMap = new TextView(context);
        btnRetryMap.setText("Retry Map");
        btnRetryMap.setTextColor(ContextCompat.getColor(context, R.color.accent_lime_text_on));
        btnRetryMap.setBackgroundResource(R.drawable.bg_btn_lime);
        btnRetryMap.setPadding(Math.round(16 * d), Math.round(7 * d), Math.round(16 * d), Math.round(7 * d));
        btnRetryMap.setTextSize(12f);
        btnRetryMap.setTypeface(btnRetryMap.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        btnLp.topMargin = Math.round(10 * d);
        btnRetryMap.setLayoutParams(btnLp);
        btnRetryMap.setVisibility(View.GONE);
        btnRetryMap.setOnClickListener(v -> retryLoadStyle());

        statusOverlay.addView(tvOverlayTitle);
        statusOverlay.addView(tvOverlayBody);
        statusOverlay.addView(btnRetryMap);
        addView(statusOverlay, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        tvStatusPill = new TextView(context);
        tvStatusPill.setTextColor(0xFFF4A51C);
        tvStatusPill.setBackgroundResource(R.drawable.bg_pill_dark_translucent);
        tvStatusPill.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
        tvStatusPill.setTextSize(11f);
        tvStatusPill.setVisibility(View.GONE);
        LayoutParams pillLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        pillLp.gravity = Gravity.TOP | Gravity.END;
        pillLp.topMargin = Math.round(10 * d);
        pillLp.rightMargin = Math.round(10 * d);
        addView(tvStatusPill, pillLp);

        tvAttributionBadge = new TextView(context);
        tvAttributionBadge.setText("© OpenStreetMap contributors • OpenFreeMap");
        tvAttributionBadge.setTextColor(0xFFD5E1ED);
        tvAttributionBadge.setBackgroundColor(0x990D141C);
        tvAttributionBadge.setPadding(Math.round(6 * d), Math.round(2 * d), Math.round(6 * d), Math.round(2 * d));
        tvAttributionBadge.setTextSize(liteMode ? 8.5f : 9.5f);
        LayoutParams attrLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        attrLp.gravity = Gravity.BOTTOM | Gravity.START;
        attrLp.leftMargin = Math.round(6 * d);
        attrLp.bottomMargin = Math.round(4 * d);
        addView(tvAttributionBadge, attrLp);
    }

    /**
     * Updates the MapLibre style URL and reloads the map style if the map is already ready.
     *
     * @param url the new style URL (ignored when null or blank)
     */
    public void setStyleUrl(String url) {
        if (url != null && !url.trim().isEmpty()) {
            this.styleUrl = url.trim();
            if (mapLibreMap != null) {
                loadMapStyle();
            }
        }
    }

    /**
     * Initializes the underlying {@link MapView} once and registers this view as the ready callback.
     *
     * @param savedInstanceState previously saved state bundle, if any
     */
    public void onCreate(@Nullable Bundle savedInstanceState) {
        if (mapView != null && !mapInitialized) {
            try {
                mapView.onCreate(savedInstanceState);
                mapView.getMapAsync(this);
                mapInitialized = true;
            } catch (Throwable ex) {
                styleFailed = true;
                renderOverlayState();
            }
        }
    }

    /** Forwards the {@code onStart} lifecycle event to the underlying {@link MapView} when initialized. */
    public void onStart() {
        if (mapView != null && mapInitialized && !mapStarted) {
            mapView.onStart();
            mapStarted = true;
        }
    }

    /** Forwards the {@code onResume} lifecycle event to the underlying {@link MapView} when initialized. */
    public void onResume() {
        if (mapView != null && mapInitialized && !mapResumed) {
            mapView.onResume();
            mapResumed = true;
        }
    }

    /** Forwards the {@code onPause} lifecycle event to the underlying {@link MapView} when resumed. */
    public void onPause() {
        if (mapView != null && mapResumed) {
            mapView.onPause();
            mapResumed = false;
        }
    }

    /** Forwards the {@code onStop} lifecycle event to the underlying {@link MapView} when started. */
    public void onStop() {
        if (mapView != null && mapStarted) {
            mapView.onStop();
            mapStarted = false;
        }
    }

    /**
     * Saves the underlying {@link MapView} instance state when initialized.
     *
     * @param outState bundle into which saved state should be written
     */
    public void onSaveInstanceState(@NonNull Bundle outState) {
        if (mapView != null && mapInitialized) {
            mapView.onSaveInstanceState(outState);
        }
    }

    /** Releases style/map references and destroys the underlying {@link MapView} if initialized. */
    public void onDestroy() {
        activeStyle = null;
        mapLibreMap = null;
        if (mapView != null && mapInitialized) {
            mapView.onDestroy();
            mapInitialized = false;
        }
    }

    /** Forwards low-memory notifications to the underlying {@link MapView} when initialized. */
    public void onLowMemory() {
        if (mapView != null && mapInitialized) {
            mapView.onLowMemory();
        }
    }

    /**
     * Configures map UI gestures, optional live-tracking camera gesture detection, and triggers
     * loading the configured MapLibre style.
     *
     * @param map the initialized {@link MapLibreMap} instance
     */
    @Override
    public void onMapReady(@NonNull MapLibreMap map) {
        this.mapLibreMap = map;
        UiSettings ui = map.getUiSettings();
        ui.setAttributionEnabled(true);
        ui.setLogoEnabled(false);
        ui.setCompassEnabled(!liteMode);
        if (liteMode) {
            ui.setAllGesturesEnabled(false);
        } else {
            ui.setZoomGesturesEnabled(true);
            ui.setScrollGesturesEnabled(true);
            ui.setRotateGesturesEnabled(false);
            ui.setTiltGesturesEnabled(false);
        }

        if (liveTrackingMode && !liteMode) {
            map.addOnCameraMoveStartedListener(reason -> {
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    userMovedCamera = true;
                }
            });
        }
        loadMapStyle();
    }

    private void retryLoadStyle() {
        styleFailed = false;
        renderOverlayState();
        loadMapStyle();
    }

    private void loadMapStyle() {
        if (mapLibreMap == null) return;
        styleLoaded = false;
        mapLibreMap.setStyle(new Style.Builder().fromUri(styleUrl), style -> {
            activeStyle = style;
            styleLoaded = true;
            styleFailed = false;
            ensureRouteLayers(style);
            renderRouteAndCamera();
            renderOverlayState();
        });
    }

    private void ensureRouteLayers(@NonNull Style style) {
        if (style.getSource(SRC_ROUTE) == null) {
            style.addSource(new GeoJsonSource(SRC_ROUTE));
        }
        if (style.getSource(SRC_START) == null) {
            style.addSource(new GeoJsonSource(SRC_START));
        }
        if (style.getSource(SRC_END) == null) {
            style.addSource(new GeoJsonSource(SRC_END));
        }

        if (style.getLayer(LYR_ROUTE_CASING) == null) {
            LineLayer casing = new LineLayer(LYR_ROUTE_CASING, SRC_ROUTE).withProperties(
                    PropertyFactory.lineColor(Color.parseColor("#0B1622")),
                    PropertyFactory.lineWidth(liteMode ? 5.5f : 7.0f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            );
            style.addLayer(casing);
        }
        if (style.getLayer(LYR_ROUTE) == null) {
            LineLayer route = new LineLayer(LYR_ROUTE, SRC_ROUTE).withProperties(
                    PropertyFactory.lineColor(ContextCompat.getColor(getContext(), R.color.accent_blue)),
                    PropertyFactory.lineWidth(liteMode ? 3.2f : 4.2f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
            );
            style.addLayerAbove(route, LYR_ROUTE_CASING);
        }
        if (style.getLayer(LYR_START) == null) {
            CircleLayer startCircle = new CircleLayer(LYR_START, SRC_START).withProperties(
                    PropertyFactory.circleRadius(liteMode ? 4.5f : 6.5f),
                    PropertyFactory.circleColor(ContextCompat.getColor(getContext(), R.color.accent_blue)),
                    PropertyFactory.circleStrokeColor(Color.WHITE),
                    PropertyFactory.circleStrokeWidth(2.0f)
            );
            style.addLayerAbove(startCircle, LYR_ROUTE);
        }
        if (style.getLayer(LYR_END) == null) {
            CircleLayer endCircle = new CircleLayer(LYR_END, SRC_END).withProperties(
                    PropertyFactory.circleRadius(liteMode ? 5.0f : 7.5f),
                    PropertyFactory.circleColor(ContextCompat.getColor(getContext(), R.color.accent_lime)),
                    PropertyFactory.circleStrokeColor(Color.parseColor("#0B1622")),
                    PropertyFactory.circleStrokeWidth(2.2f)
            );
            style.addLayerAbove(endCircle, LYR_START);
        }
    }

    /**
     * Replaces the rendered GPS route geometry, updates GeoJSON layers and camera bounds, and
     * refreshes the overlay state.
     *
     * @param points ordered GPS location samples to plot (or {@code null} to clear the route)
     */
    public void setRoutePoints(@Nullable List<LocationSample> points) {
        RouteMapGeometry prev = currentGeometry;
        currentGeometry = RouteMapGeometry.fromSamples(points);
        if (prev.isEmpty() && !currentGeometry.isEmpty()) {
            initialLiveBoundsApplied = false;
        }
        renderRouteAndCamera();
        renderOverlayState();
    }

    /**
     * Toggles the weak-GPS warning pill and muted route polyline color.
     *
     * @param gpsLossMode {@code true} to indicate degraded GPS signal accuracy
     */
    public void setGpsLossMode(boolean gpsLossMode) {
        this.gpsLossMode = gpsLossMode;
        if (tvStatusPill != null) {
            tvStatusPill.setText("Weak GPS accuracy");
            tvStatusPill.setVisibility(gpsLossMode ? View.VISIBLE : View.GONE);
        }
        if (activeStyle != null && styleLoaded) {
            LineLayer routeLayer = activeStyle.getLayerAs(LYR_ROUTE);
            if (routeLayer != null) {
                int color = gpsLossMode ? Color.parseColor("#9AA8B6")
                        : ContextCompat.getColor(getContext(), R.color.accent_blue);
                routeLayer.setProperties(PropertyFactory.lineColor(color));
            }
        }
    }

    /** Re-enables automatic live-tracking camera following and recenters on the latest route point. */
    public void resetLiveCameraLock() {
        userMovedCamera = false;
        initialLiveBoundsApplied = false;
        renderRouteAndCamera();
    }

    private void renderRouteAndCamera() {
        if (mapLibreMap == null || activeStyle == null || !styleLoaded) {
            return;
        }
        ensureRouteLayers(activeStyle);
        GeoJsonSource routeSrc = activeStyle.getSourceAs(SRC_ROUTE);
        GeoJsonSource startSrc = activeStyle.getSourceAs(SRC_START);
        GeoJsonSource endSrc = activeStyle.getSourceAs(SRC_END);
        if (routeSrc == null || startSrc == null || endSrc == null) {
            return;
        }

        if (currentGeometry.isEmpty()) {
            FeatureCollection empty = FeatureCollection.fromFeatures(new Feature[0]);
            routeSrc.setGeoJson(empty);
            startSrc.setGeoJson(empty);
            endSrc.setGeoJson(empty);
            return;
        }

        List<RouteMapGeometry.GeoPoint> pts = currentGeometry.getPoints();
        List<Point> geoPts = new ArrayList<>(pts.size());
        for (RouteMapGeometry.GeoPoint gp : pts) {
            geoPts.add(Point.fromLngLat(gp.longitude, gp.latitude));
        }

        if (currentGeometry.hasRoute()) {
            routeSrc.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(geoPts)));
            startSrc.setGeoJson(Feature.fromGeometry(geoPts.get(0)));
            endSrc.setGeoJson(Feature.fromGeometry(geoPts.get(geoPts.size() - 1)));
        } else {
            routeSrc.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            startSrc.setGeoJson(Feature.fromGeometry(geoPts.get(0)));
            endSrc.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
        }

        LineLayer routeLayer = activeStyle.getLayerAs(LYR_ROUTE);
        if (routeLayer != null) {
            int color = gpsLossMode ? Color.parseColor("#9AA8B6")
                    : ContextCompat.getColor(getContext(), R.color.accent_blue);
            routeLayer.setProperties(PropertyFactory.lineColor(color));
        }

        updateCamera();
    }

    private void updateCamera() {
        if (mapLibreMap == null || currentGeometry.isEmpty()) return;

        if (liveTrackingMode) {
            if (userMovedCamera) return;
            RouteMapGeometry.GeoPoint latest = currentGeometry.getEndPoint();
            if (latest == null) return;
            LatLng target = new LatLng(latest.latitude, latest.longitude);
            if (!initialLiveBoundsApplied) {
                mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngZoom(target, 15.5));
                initialLiveBoundsApplied = true;
            } else {
                mapLibreMap.animateCamera(CameraUpdateFactory.newLatLng(target));
            }
            return;
        }

        if (!currentGeometry.hasDistinctBounds()) {
            RouteMapGeometry.GeoPoint single = currentGeometry.getStartPoint();
            if (single != null) {
                mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                        new LatLng(single.latitude, single.longitude), 15.5));
            }
            return;
        }

        LatLngBounds bounds = new LatLngBounds.Builder()
                .include(new LatLng(currentGeometry.getMinLat(), currentGeometry.getMinLng()))
                .include(new LatLng(currentGeometry.getMaxLat(), currentGeometry.getMaxLng()))
                .build();
        float d = getResources().getDisplayMetrics().density;
        int padPx = Math.round((liteMode ? 24 : 44) * d);
        mapLibreMap.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, padPx));
    }

    private void renderOverlayState() {
        if (styleFailed) {
            statusOverlay.setVisibility(View.VISIBLE);
            tvOverlayTitle.setText("Map Tiles Unavailable");
            tvOverlayBody.setText(String.format(Locale.US,
                    "Unable to load OpenFreeMap tiles. Check network connectivity.%s",
                    currentGeometry.getPointCount() > 0
                            ? " (" + currentGeometry.getPointCount() + " saved GPS samples preserved)"
                            : ""));
            btnRetryMap.setVisibility(liteMode ? View.GONE : View.VISIBLE);
            return;
        }

        if (currentGeometry.isEmpty()) {
            statusOverlay.setVisibility(View.VISIBLE);
            btnRetryMap.setVisibility(View.GONE);
            tvOverlayTitle.setText(liveTrackingMode ? "Live OpenStreetMap Ready" : "No GPS Route Points Recorded");
            tvOverlayBody.setText(liveTrackingMode
                    ? "Your actual route and surrounding streets appear here once movement starts."
                    : "Manual entries without GPS breadcrumbs do not fabricate synthetic map routes.");
            return;
        }

        btnRetryMap.setVisibility(View.GONE);
        statusOverlay.setVisibility(View.GONE);
    }
}
