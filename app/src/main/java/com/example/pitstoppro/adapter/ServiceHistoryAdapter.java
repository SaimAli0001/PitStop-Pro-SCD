package com.example.pitstoppro.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.ServiceRecord;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;

/** RecyclerView adapter for Previous Service History cards (Screen 11). */
public class ServiceHistoryAdapter extends RecyclerView.Adapter<ServiceHistoryAdapter.ViewHolder> {

    private final List<ServiceRecord> records;

    /**
     * Creates an adapter for displaying previous service history records.
     *
     * @param records the list of service records to bind
     */
    public ServiceHistoryAdapter(List<ServiceRecord> records) {
        this.records = records;
    }

    /**
     * Inflates a new {@link ViewHolder} for a service history card.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link ViewHolder} holding the inflated layout
     */
    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_service_history, parent, false);
        return new ViewHolder(view);
    }

    /**
     * Binds workshop name, date/odometer/notes summary, and formatted PKR amount for the service
     * record at {@code position}.
     *
     * @param holder   the view holder to update
     * @param position the index of the record in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ServiceRecord sr = records.get(position);
        holder.tvWorkshop.setText(sr.getWorkshopName());
        holder.tvDetails.setText(sr.getDateLabel() + " • "
                + FormatUtils.formatKmInt(sr.getOdometerKm()) + " • " + sr.getNotes());
        holder.tvAmount.setText(FormatUtils.formatPkr(sr.getAmountPKR()));
    }

    /**
     * Returns the total number of service history records.
     *
     * @return the size of the records list
     */
    @Override
    public int getItemCount() {
        return records.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvWorkshop;
        final TextView tvDetails;
        final TextView tvAmount;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvWorkshop = itemView.findViewById(R.id.tvWorkshopName);
            tvDetails = itemView.findViewById(R.id.tvServiceDetails);
            tvAmount = itemView.findViewById(R.id.tvServiceAmount);
        }
    }
}
