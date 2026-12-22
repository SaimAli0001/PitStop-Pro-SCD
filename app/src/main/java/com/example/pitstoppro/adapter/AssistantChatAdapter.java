package com.example.pitstoppro.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.pitstoppro.R;
import com.example.pitstoppro.entity.DiagnosticSession;

import java.util.List;

/** RecyclerView adapter rendering persisted AI Care Assistant questions and structured safety guidance. */
public class AssistantChatAdapter extends RecyclerView.Adapter<AssistantChatAdapter.VH> {
    private final List<DiagnosticSession> sessions;

    /**
     * Creates an adapter backed by persisted diagnostic chat sessions.
     *
     * @param sessions the list of diagnostic sessions to display
     */
    public AssistantChatAdapter(List<DiagnosticSession> sessions) {
        this.sessions = sessions;
    }

    /**
     * Inflates a new {@link VH} for a diagnostic session entry.
     *
     * @param parent   the parent ViewGroup into which the new view will be added
     * @param viewType the view type of the new view
     * @return a new {@link VH} wrapping the inflated layout
     */
    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_diagnostic_session, parent, false);
        return new VH(v);
    }

    /**
     * Binds the question, response, urgency badge color, optional safety warning, possible causes,
     * and basic inspection guidance for the session at {@code position}.
     *
     * @param h        the view holder to populate
     * @param position the index of the session in the backing list
     */
    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        DiagnosticSession s = sessions.get(position);
        Context ctx = h.itemView.getContext();

        h.tvQuestion.setText(s.getQuestion() != null ? s.getQuestion() : "");
        h.tvResponse.setText(s.getResponse() != null ? s.getResponse() : "");

        String urgency = s.getUrgencyLabel() != null && !s.getUrgencyLabel().isEmpty()
                ? s.getUrgencyLabel()
                : (s.getStatus() != null ? s.getStatus() : "Info");
        h.tvUrgency.setText(urgency);

        if ("Critical".equalsIgnoreCase(urgency) || "High".equalsIgnoreCase(urgency)) {
            h.tvUrgency.setTextColor(ContextCompat.getColor(ctx, R.color.accent_red));
        } else if ("Moderate".equalsIgnoreCase(urgency)) {
            h.tvUrgency.setTextColor(ContextCompat.getColor(ctx, R.color.accent_orange));
        } else if ("Low".equalsIgnoreCase(urgency)) {
            h.tvUrgency.setTextColor(ContextCompat.getColor(ctx, R.color.accent_green));
        } else {
            h.tvUrgency.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        }

        String warning = s.getSafetyWarning();
        if (warning != null && !warning.trim().isEmpty()) {
            h.layoutWarning.setVisibility(View.VISIBLE);
            h.tvWarning.setText(warning.trim());
        } else {
            h.layoutWarning.setVisibility(View.GONE);
        }

        List<String> causes = s.getPossibleCauses();
        if (causes != null && !causes.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String c : causes) {
                if (c != null && !c.trim().isEmpty()) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append("• ").append(c.trim());
                }
            }
            if (sb.length() > 0) {
                h.tvCausesHeader.setVisibility(View.VISIBLE);
                h.tvCausesBody.setVisibility(View.VISIBLE);
                h.tvCausesBody.setText(sb.toString());
            } else {
                h.tvCausesHeader.setVisibility(View.GONE);
                h.tvCausesBody.setVisibility(View.GONE);
            }
        } else {
            h.tvCausesHeader.setVisibility(View.GONE);
            h.tvCausesBody.setVisibility(View.GONE);
        }

        String inspection = s.getBasicInspection();
        if (inspection != null && !inspection.trim().isEmpty()) {
            h.tvInspectionHeader.setVisibility(View.VISIBLE);
            h.tvInspectionBody.setVisibility(View.VISIBLE);
            h.tvInspectionBody.setText(inspection.trim());
        } else {
            h.tvInspectionHeader.setVisibility(View.GONE);
            h.tvInspectionBody.setVisibility(View.GONE);
        }
    }

    /**
     * Returns the number of diagnostic sessions in the adapter.
     *
     * @return the size of the sessions list
     */
    @Override
    public int getItemCount() {
        return sessions.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvQuestion;
        final TextView tvUrgency;
        final View layoutWarning;
        final TextView tvWarning;
        final TextView tvResponse;
        final View tvCausesHeader;
        final TextView tvCausesBody;
        final View tvInspectionHeader;
        final TextView tvInspectionBody;

        VH(@NonNull View v) {
            super(v);
            tvQuestion = v.findViewById(R.id.tvChatUserQuestion);
            tvUrgency = v.findViewById(R.id.tvChatUrgencyBadge);
            layoutWarning = v.findViewById(R.id.layoutChatSafetyWarning);
            tvWarning = v.findViewById(R.id.tvChatSafetyWarning);
            tvResponse = v.findViewById(R.id.tvChatResponse);
            tvCausesHeader = v.findViewById(R.id.tvChatCausesHeader);
            tvCausesBody = v.findViewById(R.id.tvChatCausesBody);
            tvInspectionHeader = v.findViewById(R.id.tvChatInspectionHeader);
            tvInspectionBody = v.findViewById(R.id.tvChatInspectionBody);
        }
    }
}
