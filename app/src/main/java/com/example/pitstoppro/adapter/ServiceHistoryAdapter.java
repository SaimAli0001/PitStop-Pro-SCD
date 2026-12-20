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

    public ServiceHistoryAdapter(List<ServiceRecord> records) {
        this.records = records;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_service_history, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ServiceRecord sr = records.get(position);
        holder.tvWorkshop.setText(sr.getWorkshopName());
        holder.tvDetails.setText(sr.getDateLabel() + " • "
                + FormatUtils.formatKmInt(sr.getOdometerKm()) + " • " + sr.getNotes());
        holder.tvAmount.setText(FormatUtils.formatPkr(sr.getAmountPKR()));
    }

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
