package com.handydev.financier.activity;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.test.core.app.ApplicationProvider;

import com.handydev.financier.R;
import com.handydev.financier.model.MultiChoiceItem;
import com.handydev.financier.view.NodeInflater;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class UiThemeContrastTest {

    private static final int LIGHT_TOAST_SURFACE = 0xFFEEEEEE;
    private static final int DARK_TOAST_SURFACE = 0xFF333333;
    private static final double WCAG_AA_MIN_CONTRAST = 4.5;

    @Test
    public void toastContext_resolvesDarkHighContrastText_whenSystemIsInLightMode() {
        // Arrange
        Context base = createUiModeContext(Configuration.UI_MODE_NIGHT_NO);
        Context darkAppThemedActivity = new ContextThemeWrapper(base, R.style.AppTheme);

        // Act
        Context toastCtx = UiUtils.toastContext(darkAppThemedActivity);
        int toastPrimaryText = resolvePrimaryTextColor(toastCtx);
        Toast toast = UiUtils.makeToast(darkAppThemedActivity, R.string.ok, Toast.LENGTH_SHORT);

        // Assert
        assertNotNull(toast);
        double contrast = ColorUtils.calculateContrast(opaque(toastPrimaryText), LIGHT_TOAST_SURFACE);
        assertTrue("Expected WCAG AA contrast (>= 4.5) in light mode toast, actual: " + contrast,
                contrast >= WCAG_AA_MIN_CONTRAST);
    }

    @Test
    public void toastContext_resolvesLightHighContrastText_whenSystemIsInDarkMode() {
        // Arrange
        Context base = createUiModeContext(Configuration.UI_MODE_NIGHT_YES);
        Context darkAppThemedActivity = new ContextThemeWrapper(base, R.style.AppTheme);

        // Act
        Context toastCtx = UiUtils.toastContext(darkAppThemedActivity);
        int toastPrimaryText = resolvePrimaryTextColor(toastCtx);

        // Assert
        double contrast = ColorUtils.calculateContrast(opaque(toastPrimaryText), DARK_TOAST_SURFACE);
        assertTrue("Expected WCAG AA contrast (>= 4.5) in dark mode toast, actual: " + contrast,
                contrast >= WCAG_AA_MIN_CONTRAST);
    }

    @Test
    public void addFilterNode_appliesMainTextColorOnlyWhenDarkUiEnabled_preservingDarkTransactionScreens() {
        // Arrange
        Context dialogCtx = new ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(),
                androidx.appcompat.R.style.Theme_AppCompat_Dialog
        );
        NodeInflater nodeInflater = new NodeInflater(LayoutInflater.from(dialogCtx));
        ActivityLayout activityLayout = new ActivityLayout(nodeInflater, new NoOpLayoutListener());
        LinearLayout lightFilterContainer = new LinearLayout(dialogCtx);
        LinearLayout darkTransactionContainer = new LinearLayout(dialogCtx);
        int expectedMainText = ContextCompat.getColor(dialogCtx, R.color.main_text_color);
        int lightBeigeBg = ContextCompat.getColor(dialogCtx, R.color.accent_light_color);

        // Act
        ActivityLayout.FilterNode lightFilterNode = activityLayout.addFilterNode(
                lightFilterContainer, R.id.category, -1, R.id.category_clear,
                R.string.category, R.string.no_filter,
                R.id.category_show_list, R.id.category_close_filter, R.id.category_show_filter,
                true
        );
        ActivityLayout.FilterNode darkScreenNode = activityLayout.addFilterNode(
                darkTransactionContainer, R.id.category, -1, R.id.category_clear,
                R.string.category, R.string.no_filter,
                R.id.category_show_list, R.id.category_close_filter, R.id.category_show_filter,
                false
        );

        // Assert
        TextView lightLabel = lightFilterNode.getNodeLayout().findViewById(R.id.label);
        assertEquals(expectedMainText, lightLabel.getCurrentTextColor());
        assertEquals(expectedMainText, lightFilterNode.getTextView().getCurrentTextColor());
        assertEquals(expectedMainText, lightFilterNode.getAutoCompleteTextView().getCurrentTextColor());
        assertTrue(ColorUtils.calculateContrast(expectedMainText, lightBeigeBg) >= WCAG_AA_MIN_CONTRAST);

        assertNotEquals(expectedMainText, darkScreenNode.getTextView().getCurrentTextColor());
    }

    @Test
    public void lightSurfaceLayouts_maintainWcagContrastOnAllTextViews_underDarkDialogTheme() {
        // Arrange
        Context dialogCtx = new ContextThemeWrapper(
                ApplicationProvider.getApplicationContext(),
                androidx.appcompat.R.style.Theme_AppCompat_Dialog
        );
        LayoutInflater inflater = LayoutInflater.from(dialogCtx);
        int beigeSurface = ContextCompat.getColor(dialogCtx, R.color.accent_light_color);
        int calcTitleSurface = ContextCompat.getColor(dialogCtx, R.color.calculator_title);

        // Act & Assert: Calculator display header (#fff6f1)
        View calcRoot = inflater.inflate(R.layout.calculator, null);
        TextView calcOp = calcRoot.findViewById(R.id.op);
        TextView calcResult = calcRoot.findViewById(R.id.result);
        assertTrue(ColorUtils.calculateContrast(opaque(calcOp.getCurrentTextColor()), calcTitleSurface) >= WCAG_AA_MIN_CONTRAST);
        assertTrue(ColorUtils.calculateContrast(opaque(calcResult.getCurrentTextColor()), calcTitleSurface) >= WCAG_AA_MIN_CONTRAST);

        // Act & Assert: Recurrence sub-layouts inflated onto @color/accent_light_color (#ffe7d5)
        int[] recurLayouts = new int[]{
                R.layout.recur_every_x_day,
                R.layout.recur_exactly_n_times,
                R.layout.recur_semi_monthly,
                R.layout.recur_weekly
        };
        for (int layoutResId : recurLayouts) {
            View root = inflater.inflate(layoutResId, null);
            assertAllTextViewsReadableOnLightSurface(root, beigeSurface);
        }
    }

    private static void assertAllTextViewsReadableOnLightSurface(View view, int backgroundColor) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            double contrast = ColorUtils.calculateContrast(opaque(tv.getCurrentTextColor()), backgroundColor);
            assertTrue("Insufficient contrast (" + contrast + ") on " + tv.getClass().getSimpleName(),
                    contrast >= WCAG_AA_MIN_CONTRAST);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                assertAllTextViewsReadableOnLightSurface(group.getChildAt(i), backgroundColor);
            }
        }
    }

    private static Context createUiModeContext(int nightFlag) {
        Context app = ApplicationProvider.getApplicationContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | nightFlag;
        return app.createConfigurationContext(config);
    }

    private static int resolvePrimaryTextColor(Context context) {
        TypedArray ta = context.obtainStyledAttributes(new int[]{android.R.attr.textColorPrimary});
        try {
            ColorStateList csl = ta.getColorStateList(0);
            if (csl != null) {
                return csl.getDefaultColor();
            }
            return ta.getColor(0, 0xFFFFFFFF);
        } finally {
            ta.recycle();
        }
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }

    private static class NoOpLayoutListener implements ActivityLayoutListener {
        @Override
        public void onClick(View v) {}

        @Override
        public void onSelected(int id, List<? extends MultiChoiceItem> items) {}

        @Override
        public void onSelectedId(int id, long selectedId) {}

        @Override
        public void onSelectedPos(int id, int selectedPos) {}
    }
}
