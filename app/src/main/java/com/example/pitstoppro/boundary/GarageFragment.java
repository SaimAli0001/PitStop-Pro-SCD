package com.example.pitstoppro.boundary;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.VehicleGarageAdapter;
import com.example.pitstoppro.control.VehicleController;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.Constants;

import java.util.List;

/** Screen 03 - My Garage boundary fragment with clean empty state. */
public class GarageFragment extends Fragment {
    private final VehicleController controller = new VehicleController();
    private TextView tvVehicleCount;
    private View emptyStateContainer;
    private View listContainer;
    private RecyclerView rvGarage;
    private TextView btnArchivedEmpty;
    private TextView btnArchivedList;

    /**
     * Inflates the My Garage fragment layout.
     *
     * @param inflater           the inflater used to inflate views in the fragment
     * @param container          the optional parent view that the fragment UI will attach to
     * @param savedInstanceState previously saved state, if any
     * @return the inflated root view
     */
    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_garage, container, false);
    }

    /**
     * Binds garage views, navigation actions for notifications, settings, adding vehicles, and
     * viewing archived vehicles, then loads the vehicle list.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        tvVehicleCount = view.findViewById(R.id.tvGarageVehicleCount);
        emptyStateContainer = view.findViewById(R.id.garageEmptyStateContainer);
        listContainer = view.findViewById(R.id.garageListContainer);
        rvGarage = view.findViewById(R.id.rvGarageVehicles);
        rvGarage.setLayoutManager(new LinearLayoutManager(requireContext()));
        btnArchivedEmpty = view.findViewById(R.id.btnGarageViewArchivedEmpty);
        btnArchivedList = view.findViewById(R.id.btnGarageViewArchivedList);

        view.findViewById(R.id.btnGarageNotifications).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), NotificationPreviewActivity.class)));
        view.findViewById(R.id.btnGarageSettings).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        view.findViewById(R.id.btnAddVehicle).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), VehicleActivity.class)));
        view.findViewById(R.id.btnGarageAddFirstVehicle).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), VehicleActivity.class)));
        View.OnClickListener openArchived = v ->
                startActivity(new Intent(requireContext(), ArchivedVehiclesActivity.class));
        btnArchivedEmpty.setOnClickListener(openArchived);
        btnArchivedList.setOnClickListener(openArchived);

        bindData();
    }

    /** Reloads the garage vehicle list and archived count whenever the fragment resumes. */
    @Override
    public void onResume() {
        super.onResume();
        bindData();
    }

    /** Loads active and archived vehicle counts and binds {@link VehicleGarageAdapter} to the list. */
    public void bindData() {
        if (!isAdded() || rvGarage == null) return;
        controller.getGarageVehiclesAsync(bundle -> {
            if (!isAdded() || rvGarage == null || bundle == null) return;
            List<Vehicle> vehicles = bundle.vehicles;
            tvVehicleCount.setText(vehicles.size() + (vehicles.size() == 1 ? " Vehicle" : " Vehicles"));

            String archivedLabel = "View Archived Vehicles (" + bundle.archivedCount + ")";
            btnArchivedEmpty.setText(archivedLabel);
            btnArchivedList.setText(archivedLabel);
            btnArchivedEmpty.setVisibility(bundle.archivedCount > 0 ? View.VISIBLE : View.GONE);
            btnArchivedList.setVisibility(bundle.archivedCount > 0 ? View.VISIBLE : View.GONE);

            if (vehicles.isEmpty()) {
                emptyStateContainer.setVisibility(View.VISIBLE);
                listContainer.setVisibility(View.GONE);
                return;
            }

            emptyStateContainer.setVisibility(View.GONE);
            listContainer.setVisibility(View.VISIBLE);
            rvGarage.setAdapter(new VehicleGarageAdapter(vehicles, new VehicleGarageAdapter.OnVehicleActionListener() {
                @Override
                public void onSelectVehicle(Vehicle vehicle) {
                    controller.selectActiveVehicleAsync(vehicle.getVehicleId(), () -> {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(), vehicle.getDisplayName() + " selected", Toast.LENGTH_SHORT).show();
                        bindData();
                        if (getActivity() instanceof DashboardActivity) {
                            ((DashboardActivity) getActivity()).notifyVehicleListChanged();
                        }
                    });
                }

                @Override
                public void onOpenProfile(Vehicle vehicle) {
                    Intent i = new Intent(requireContext(), VehicleProfileActivity.class);
                    i.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.getVehicleId());
                    startActivity(i);
                }

                @Override
                public void onEditVehicle(Vehicle vehicle) {
                    Intent i = new Intent(requireContext(), VehicleActivity.class);
                    i.putExtra(Constants.EXTRA_EDIT_VEHICLE_ID, vehicle.getVehicleId());
                    startActivity(i);
                }

                @Override
                public void onDeleteVehicle(Vehicle vehicle) {
                    confirmDeleteVehicle(vehicle);
                }
            }));
        });
    }

    private void confirmDeleteVehicle(Vehicle vehicle) {
        if (!isAdded() || vehicle == null) return;
        new AlertDialog.Builder(requireContext())
                .setTitle("Delete Vehicle?")
                .setMessage("Are you sure you want to remove " + vehicle.getDisplayName()
                        + " from your Garage? It will be archived while preserving all trip, fuel, maintenance, and expense records. You can restore or permanently delete it inside Archived Vehicles.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete Vehicle", (dialog, which) ->
                        controller.removeVehicleFromGarageAsync(vehicle.getVehicleId(), removed -> {
                            if (!isAdded()) return;
                            if (Boolean.TRUE.equals(removed)) {
                                Toast.makeText(requireContext(),
                                        vehicle.getDisplayName() + " archived",
                                        Toast.LENGTH_SHORT).show();
                                bindData();
                                if (getActivity() instanceof DashboardActivity) {
                                    ((DashboardActivity) getActivity()).notifyVehicleListChanged();
                                }
                            }
                        }))
                .show();
    }
}
