package com.example.pitstoppro.boundary;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.MaintenanceListAdapter;
import com.example.pitstoppro.control.MaintenanceController;
import com.example.pitstoppro.entity.MaintenanceItem;
import com.example.pitstoppro.entity.MaintenanceStatus;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;

import java.util.ArrayList;
import java.util.List;

/** Screen 10 - Records: Maintenance Tab fragment backed by MaintenanceController &amp; Room. */
public class MaintenanceTabFragment extends Fragment {
    private final MaintenanceController controller = new MaintenanceController();
    private View emptyStateCard;
    private View btnAddMaintEmpty;
    private View btnAddMaintList;
    private RecyclerView rvMaintenance;
    private Vehicle currentActiveVehicle;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_records_maintenance, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        emptyStateCard = view.findViewById(R.id.maintEmptyStateCard);
        btnAddMaintEmpty = view.findViewById(R.id.btnAddMaintEmpty);
        btnAddMaintList = view.findViewById(R.id.btnAddMaintList);
        rvMaintenance = view.findViewById(R.id.rvMaintenanceItems);
        rvMaintenance.setLayoutManager(new LinearLayoutManager(requireContext()));

        View.OnClickListener openAdd = v -> {
            if (currentActiveVehicle == null) {
                Toast.makeText(requireContext(), "Please add a vehicle first", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(requireContext(), VehicleActivity.class));
                return;
            }
            AddMaintenanceDialogHelper.show(requireContext(), currentActiveVehicle, this::bindData);
        };
        btnAddMaintEmpty.setOnClickListener(openAdd);
        btnAddMaintList.setOnClickListener(openAdd);

        bindData();
    }

    @Override
    public void onResume() {
        super.onResume();
        bindData();
    }

    public void bindData() {
        if (!isAdded() || rvMaintenance == null) return;
        controller.getMaintenanceTabBundleAsync(bundle -> {
            if (!isAdded() || rvMaintenance == null || bundle == null) return;
            Vehicle v = bundle.activeVehicle;
            currentActiveVehicle = v;
            List<MaintenanceItem> all = bundle.items;
            if (v == null || all.isEmpty()) {
                emptyStateCard.setVisibility(View.VISIBLE);
                btnAddMaintList.setVisibility(View.GONE);
                rvMaintenance.setVisibility(View.GONE);
                return;
            }

            emptyStateCard.setVisibility(View.GONE);
            btnAddMaintList.setVisibility(View.VISIBLE);
            rvMaintenance.setVisibility(View.VISIBLE);

            List<MaintenanceItem> overdue = new ArrayList<>();
            List<MaintenanceItem> dueSoon = new ArrayList<>();
            List<MaintenanceItem> upcoming = new ArrayList<>();

            for (MaintenanceItem m : all) {
                if (m.getStatus() == MaintenanceStatus.OVERDUE) overdue.add(m);
                else if (m.getStatus() == MaintenanceStatus.DUE_SOON) dueSoon.add(m);
                else upcoming.add(m);
            }

            List<MaintenanceListAdapter.Row> rows = new ArrayList<>();
            if (!overdue.isEmpty()) {
                rows.add(MaintenanceListAdapter.Row.header("Overdue (" + overdue.size() + ")", MaintenanceStatus.OVERDUE));
                for (MaintenanceItem m : overdue) rows.add(MaintenanceListAdapter.Row.card(m));
            }
            if (!dueSoon.isEmpty()) {
                rows.add(MaintenanceListAdapter.Row.header("Due Soon (" + dueSoon.size() + ")", MaintenanceStatus.DUE_SOON));
                for (MaintenanceItem m : dueSoon) rows.add(MaintenanceListAdapter.Row.card(m));
            }
            if (!upcoming.isEmpty()) {
                rows.add(MaintenanceListAdapter.Row.header("Upcoming (" + upcoming.size() + ")", MaintenanceStatus.ON_TRACK));
                for (MaintenanceItem m : upcoming) rows.add(MaintenanceListAdapter.Row.card(m));
            }

            rvMaintenance.setAdapter(new MaintenanceListAdapter(rows, v.getCurrentOdometerKm(), item -> {
                Intent i = new Intent(requireContext(), MaintenanceActivity.class);
                i.putExtra(Constants.EXTRA_MAINTENANCE_ITEM_ID, item.getItemId());
                startActivity(i);
            }));
        });
    }
}
