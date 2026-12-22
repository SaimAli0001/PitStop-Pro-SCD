package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.boundary.view.PitStopRouteMapView;
import com.example.pitstoppro.entity.LocationSample;
import com.example.pitstoppro.entity.Trip;
import com.example.pitstoppro.utils.FormatUtils;
import com.example.pitstoppro.utils.TripSourceFormatter;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** RecyclerView adapter for Trip History cards (Screen 06) with real lite-mode map preview and Delete action. */
public class TripHistoryAdapter extends RecyclerView.Adapter<TripHistoryAdapter.ViewHolder> {

    /** Listener invoked when the user opens or requests deletion of a trip card. */
    public interface OnTripClickListener {
        /**
         * Called when a trip history card is tapped.
         *
         * @param trip the selected trip
         */
        void onTripClick(Trip trip);

        /**
         * Called when the user selects Delete Trip from the card overflow menu.
         *
         * @param trip the trip to delete
         */
        default void onDeleteTripClick(Trip trip) {}
    }

    private final List<Trip> trips;
    private final Map<Long, List<LocationSample>> samplesByTripId;
    private final OnTripClickListener listener;
    private final Set<PitStopRouteMapView> createdMapViews = new HashSet<>();

    /**
     * Creates a trip history adapter without preloaded route map samples.
     *
     * @param trips    the list of trips to display
     * @param listener callback listener for trip open and delete actions
     */
    public TripHistoryAdapter(List<Trip> trips, OnTripClickListener listener) {
        this(trips, Collections.emptyMap(), listener);
    }

    /**
     * Creates a trip history adapter with optional per-trip GPS route samples for map previews.
     *
     * @param trips           the list of trips to display
     * @param samplesByTripId map from trip ID to ordered route {@link LocationSample} points
     * @param listener        callback listener for trip open and delete actions
     */
    public TripHistoryAdapter(List<Trip> trips,
                              Map<Long, List<LocationSample>> samplesByTripId,
                              OnTripClickListener listener) {
        this.trips = trips;
        this.samplesByTripId = samplesByTripId != null ? samplesByTripId : Collections.emptyMap();
        this.listener = listener;
    }

    /**
     * Inflates a new {@link ViewHolder} and initializes its embedded lite-mode map preview when
     * present in the item layout.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link ViewHolder} holding the inflated layout
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_trip_history, parent, false);
        ViewHolder holder = new ViewHolder(view);
        if (holder.mapPreview != null) {
            holder.mapPreview.onCreate(null);
            holder.mapPreview.onStart();
            holder.mapPreview.onResume();
            createdMapViews.add(holder.mapPreview);
        }
        return holder;
    }

    /**
     * Binds trip metadata, optional route preview polyline, card click listener, and delete menu
     * for the trip at {@code position}.
     *
     * @param holder   the view holder to update
     * @param position the index of the trip in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Trip trip = trips.get(position);
        Context ctx = holder.itemView.getContext();

        holder.tvDateTime.setText(trip.getDateLabel() + " • " + trip.getTimeRangeLabel());
        holder.tvDateTime.setTextColor(ContextCompat.getColor(ctx,
                position == 0 ? R.color.accent_lime : R.color.text_secondary));
        holder.tvDistance.setText(FormatUtils.formatKmOneDecimal(trip.getDistanceKm()));
        holder.tvRoute.setText(trip.getRouteLabel());
        holder.tvDurationSource.setText("Duration: " + trip.getDurationLabel() + " • "
                + TripSourceFormatter.format(trip.getSourceLabel()));

        if (holder.mapPreview != null) {
            List<LocationSample> samples = samplesByTripId.get(trip.getTripId());
            if (samples != null && samples.size() >= 2) {
                holder.mapPreview.setVisibility(View.VISIBLE);
                holder.mapPreview.setRoutePoints(samples);
            } else {
                holder.mapPreview.setVisibility(View.GONE);
            }
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onTripClick(trip);
        });

        holder.btnMenu.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(ctx, holder.btnMenu);
            popup.getMenu().add(0, 1, 0, "Delete Trip");
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1 && listener != null) {
                    listener.onDeleteTripClick(trip);
                    return true;
                }
                return false;
            });
            popup.show();
        });
    }

    /** Pauses, stops, and destroys all tracked map preview views created by this adapter. */
    public void destroyMapViews() {
        for (PitStopRouteMapView mv : createdMapViews) {
            mv.onPause();
            mv.onStop();
            mv.onDestroy();
        }
        createdMapViews.clear();
    }

    /**
     * Returns the total number of trips in the adapter.
     *
     * @return the size of the trips list
     */
    @Override
    public int getItemCount() {
        return trips.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvDateTime;
        final TextView tvDistance;
        final TextView tvRoute;
        final TextView tvDurationSource;
        final ImageView btnMenu;
        final PitStopRouteMapView mapPreview;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvDateTime = itemView.findViewById(R.id.tvTripDateTime);
            tvDistance = itemView.findViewById(R.id.tvTripDistance);
            tvRoute = itemView.findViewById(R.id.tvTripRoute);
            tvDurationSource = itemView.findViewById(R.id.tvTripDurationSource);
            btnMenu = itemView.findViewById(R.id.btnTripCardMenu);
            mapPreview = itemView.findViewById(R.id.tripHistoryMapPreview);
        }
    }
}
