package com.example.pitstoppro.boundary;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.adapter.AssistantChatAdapter;
import com.example.pitstoppro.control.AIAdvisorController;
import com.example.pitstoppro.entity.DiagnosticSession;
import com.example.pitstoppro.entity.Vehicle;
import com.example.pitstoppro.utils.FormatUtils;

import java.util.List;
import java.util.Locale;

/** Screen 13 - AI Care Assistant fragment integrating FastAPI backend and Room diagnostic history. */
public class AssistantFragment extends Fragment {
    private final AIAdvisorController controller = new AIAdvisorController();

    private TextView tvContext;
    private TextView tvStatusPill;
    private TextView tvEmptyMessage;
    private View layoutEmptyState;
    private RecyclerView rvChat;
    private ProgressBar progressLoading;
    private EditText etMessage;
    private View btnSend;
    private boolean isSending = false;

    /**
     * Inflates the AI Care Assistant fragment layout.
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
        return inflater.inflate(R.layout.fragment_assistant, container, false);
    }

    /**
     * Initializes UI controls, prompt suggestion chips, IME send handling, vehicle context, and
     * backend health status.
     *
     * @param view               the root view returned by {@link #onCreateView}
     * @param savedInstanceState previously saved state, if any
     */
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvContext = view.findViewById(R.id.tvAiVehicleContext);
        tvStatusPill = view.findViewById(R.id.tvAiConnectionStatus);
        tvEmptyMessage = view.findViewById(R.id.tvAiEmptyMessage);
        layoutEmptyState = view.findViewById(R.id.layoutAiEmptyState);
        rvChat = view.findViewById(R.id.rvAiChat);
        rvChat.setLayoutManager(new LinearLayoutManager(requireContext()));
        progressLoading = view.findViewById(R.id.progressAiLoading);
        etMessage = view.findViewById(R.id.etAiMessage);
        btnSend = view.findViewById(R.id.btnAiSend);

        btnSend.setOnClickListener(v -> sendCurrentPrompt());
        etMessage.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrentPrompt();
                return true;
            }
            return false;
        });

        view.findViewById(R.id.chipAiPrompt1).setOnClickListener(v ->
                sendPrompt("My engine idles roughly when stopped at a signal. What should I check?"));
        view.findViewById(R.id.chipAiPrompt2).setOnClickListener(v ->
                sendPrompt("My fuel economy has dropped recently. What could cause this?"));
        view.findViewById(R.id.chipAiPrompt3).setOnClickListener(v ->
                sendPrompt("My brakes squeak at low speed. Is it safe to drive?"));

        bindVehicleContext();
        refreshBackendHealth();
    }

    /** Refreshes the active vehicle context and backend health badge whenever the fragment resumes. */
    @Override
    public void onResume() {
        super.onResume();
        bindVehicleContext();
        refreshBackendHealth();
    }

    private void refreshBackendHealth() {
        controller.checkHealthAsync(health -> {
            if (!isAdded() || tvStatusPill == null || health == null) return;
            if (health.reachable && health.configured) {
                String pName = health.provider == null || health.provider.isEmpty()
                        ? "AI" : health.provider.substring(0, 1).toUpperCase(Locale.US) + health.provider.substring(1);
                tvStatusPill.setText(pName + " Ready");
                tvStatusPill.setBackgroundResource(R.drawable.bg_pill_green);
                tvStatusPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
            } else if (health.reachable) {
                tvStatusPill.setText("API Key Needed");
                tvStatusPill.setBackgroundResource(R.drawable.bg_pill_dark);
                tvStatusPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_orange));
            } else {
                tvStatusPill.setText("Offline");
                tvStatusPill.setBackgroundResource(R.drawable.bg_pill_dark);
                tvStatusPill.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            }
        });
    }

    /** Loads the active vehicle context and persisted diagnostic sessions into the chat list. */
    public void bindVehicleContext() {
        if (!isAdded() || tvContext == null) return;
        controller.getAssistantContextAsync(bundle -> {
            if (!isAdded() || tvContext == null || bundle == null) return;
            Vehicle v = bundle.activeVehicle;
            if (v == null) {
                tvContext.setText("No vehicle selected");
                etMessage.setHint("Add a vehicle first to ask AI Care...");
                tvEmptyMessage.setText("Register a vehicle in My Garage to unlock personalized AI Care Assistant diagnostics.");
            } else {
                tvContext.setText("Context: " + v.getDisplayNameWithYear() + " • "
                        + FormatUtils.formatKmInt(v.getCurrentOdometerKm()));
                etMessage.setHint("Ask about your " + v.getModel() + "...");
                tvEmptyMessage.setText(controller.getNotConnectedMessage());
            }

            List<DiagnosticSession> sessions = bundle.sessions;
            if (sessions == null || sessions.isEmpty()) {
                layoutEmptyState.setVisibility(View.VISIBLE);
                rvChat.setVisibility(View.GONE);
            } else {
                layoutEmptyState.setVisibility(View.GONE);
                rvChat.setVisibility(View.VISIBLE);
                rvChat.setAdapter(new AssistantChatAdapter(sessions));
                rvChat.scrollToPosition(sessions.size() - 1);
            }
        });
    }

    private void sendCurrentPrompt() {
        sendPrompt(etMessage.getText().toString());
    }

    private void sendPrompt(String promptText) {
        if (isSending) return;
        String trimmed = promptText == null ? "" : promptText.trim();
        if (trimmed.isEmpty()) {
            Toast.makeText(requireContext(), "Enter a symptom or question first", Toast.LENGTH_SHORT).show();
            return;
        }
        isSending = true;
        progressLoading.setVisibility(View.VISIBLE);
        btnSend.setEnabled(false);
        etMessage.setText("");

        controller.sendDiagnosticQuestionAsync(trimmed, result -> {
            if (!isAdded()) return;
            isSending = false;
            progressLoading.setVisibility(View.GONE);
            btnSend.setEnabled(true);

            if (result != null && "NO_VEHICLE".equals(result.status)) {
                Toast.makeText(requireContext(), result.errorDetail, Toast.LENGTH_LONG).show();
                return;
            }
            if (result != null && result.errorDetail != null && "OFFLINE".equals(result.status)) {
                Toast.makeText(requireContext(), "Backend offline — saved local status notice", Toast.LENGTH_SHORT).show();
            }
            bindVehicleContext();
            refreshBackendHealth();
        });
    }
}
