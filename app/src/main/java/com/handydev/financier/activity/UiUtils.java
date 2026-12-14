package com.handydev.financier.activity;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.ContextThemeWrapper;
import android.widget.Toast;

import com.wdullaer.materialdatetimepicker.date.DatePickerDialog;
import com.wdullaer.materialdatetimepicker.time.TimePickerDialog;

import com.handydev.financier.R;

public class UiUtils {

    public static void applyTheme(Context context, DatePickerDialog d) {
        d.setAccentColor(context.getResources().getColor(R.color.colorPrimary));
        d.setThemeDark(true);
    }

    public static void applyTheme(Context context, TimePickerDialog d) {
        d.setAccentColor(context.getResources().getColor(R.color.colorPrimary));
        d.setThemeDark(true);
    }

    public static Context toastContext(Context context) {
        Context base = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        int themeResId;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            int nightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            themeResId = (nightMode == Configuration.UI_MODE_NIGHT_YES)
                    ? android.R.style.Theme_Material
                    : android.R.style.Theme_Material_Light;
        } else {
            themeResId = android.R.style.Theme_Material;
        }
        return new ContextThemeWrapper(base, themeResId);
    }

    public static Toast makeToast(Context context, int resId, int duration) {
        return Toast.makeText(toastContext(context), context.getText(resId), duration);
    }

    public static Toast makeToast(Context context, CharSequence text, int duration) {
        return Toast.makeText(toastContext(context), text, duration);
    }

}
