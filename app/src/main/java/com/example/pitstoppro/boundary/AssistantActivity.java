package com.example.pitstoppro.boundary;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.example.pitstoppro.R;
import com.example.pitstoppro.control.AIAdvisorController;
import com.example.pitstoppro.utils.UiInsetsHelper;

/**
 * SCD AI Assistant Boundary Activity mediating AI vehicle-care questions and advice rendering
 * via {@link AIAdvisorController}, hosting {@link AssistantFragment}.
 */
public class AssistantActivity extends AppCompatActivity {
    private static final String TAG_FRAGMENT = "scd_assistant_fragment";
    private final AIAdvisorController aiController = new AIAdvisorController();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_boundary_host);
        UiInsetsHelper.setupEdgeToEdge(this, findViewById(R.id.boundary_host_root));

        if (getSupportFragmentManager().findFragmentByTag(TAG_FRAGMENT) == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.boundary_fragment_container, new AssistantFragment(), TAG_FRAGMENT)
                    .commitNowAllowingStateLoss();
        }
    }

    /**
     * Returns the controller mediating AI diagnostic queries for this activity.
     *
     * @return the {@link AIAdvisorController} instance
     */
    public AIAdvisorController getAiAdvisorController() {
        return aiController;
    }

    /**
     * Submits a diagnostic question through {@link AIAdvisorController}, refreshes the hosted
     * advice view, and invokes {@code onDone} when complete.
     *
     * @param question the user's vehicle symptom or question
     * @param onDone   optional callback executed after advice is refreshed
     */
    public void sendQuestion(String question, Runnable onDone) {
        aiController.sendDiagnosticQuestionAsync(question, result -> {
            displayAdvice();
            if (onDone != null) onDone.run();
        });
    }

    /** Rebinds the hosted {@link AssistantFragment} to display the latest saved advice if active. */
    public void displayAdvice() {
        if (isFinishing() || isDestroyed()) return;
        Fragment f = getSupportFragmentManager().findFragmentByTag(TAG_FRAGMENT);
        if (f instanceof AssistantFragment && f.isAdded()) {
            ((AssistantFragment) f).bindVehicleContext();
        }
    }
}
