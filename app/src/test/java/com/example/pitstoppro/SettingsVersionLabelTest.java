package com.example.pitstoppro;

import android.app.Application;
import android.widget.TextView;

import com.example.pitstoppro.boundary.SettingsActivity;
import com.example.pitstoppro.data.repository.RepositoryProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

/** Regression tests ensuring Settings and About version labels derive dynamically from BuildConfig.VERSION_NAME. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class SettingsVersionLabelTest {

    @Before
    public void setUp() {
        RepositoryProvider.init(RuntimeEnvironment.getApplication());
    }

    @After
    public void tearDown() {
        RepositoryProvider.resetForTesting();
    }

    @Test
    public void formatVersionedLabel_adaptsToBuildVersionNamesAndBlankFallback() {
        Application app = RuntimeEnvironment.getApplication();
        String subFmt = app.getString(R.string.value_about_sub_format);
        String subFallback = app.getString(R.string.value_about_sub_fallback);
        String titleFmt = app.getString(R.string.title_about_app_format);
        String titleFallback = app.getString(R.string.app_name);

        assertEquals("v1.0 • Local SQLite Storage",
                SettingsActivity.formatVersionedLabel(subFmt, subFallback, "1.0"));
        assertEquals("v1.0.0 • Local SQLite Storage",
                SettingsActivity.formatVersionedLabel(subFmt, subFallback, "1.0.0"));
        assertEquals("Local SQLite Storage",
                SettingsActivity.formatVersionedLabel(subFmt, subFallback, "  "));
        assertEquals("PitStop Pro v1.0",
                SettingsActivity.formatVersionedLabel(titleFmt, titleFallback, "1.0"));
        assertEquals("PitStop Pro v1.0.0",
                SettingsActivity.formatVersionedLabel(titleFmt, titleFallback, "1.0.0"));
        assertEquals("PitStop Pro",
                SettingsActivity.formatVersionedLabel(titleFmt, titleFallback, null));
    }

    @Test
    public void settingsActivity_displaysBuildConfigVersionNameWithoutHardcodedVersionLiteral() {
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        SettingsActivity activity = controller.get();
        TextView aboutSub = activity.findViewById(R.id.tvSettingsAboutSub);

        assertEquals("1.0.0", BuildConfig.VERSION_NAME);
        String expected = "v" + BuildConfig.VERSION_NAME + " • Local SQLite Storage";
        assertEquals(expected, aboutSub.getText().toString());
        assertFalse(activity.getString(R.string.value_about_sub_format).contains("1.0"));
        assertFalse(activity.getString(R.string.title_about_app_format).contains("1.0"));
        controller.pause().stop().destroy();
    }
}
