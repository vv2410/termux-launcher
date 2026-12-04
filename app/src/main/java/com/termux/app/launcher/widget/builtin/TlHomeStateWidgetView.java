package com.termux.app.launcher.widget.builtin;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;

import java.util.Locale;

/**
 * TL-Home Phone State card: Signal/Operator, Battery %, RAM bar, ROM bar, and CPU/Battery temp.
 */
public class TlHomeStateWidgetView extends BuiltinWidgetView {
    private static final long REFRESH_MS = 3000L;

    @Nullable private TextView headerBat;
    @Nullable private TextView signalText;
    @Nullable private TextView ramText;
    @Nullable private TextView romText;
    @Nullable private TextView tempText;
    @Nullable private BuiltinWidgetUi.BarView ramBar;
    @Nullable private BuiltinWidgetUi.BarView romBar;

    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            if (!isStarted()) return;
            refreshAsync();
            services.main().postDelayed(this, REFRESH_MS);
        }
    };

    public TlHomeStateWidgetView(@NonNull Context context, @NonNull BuiltinWidgetServices services,
                                 @NonNull BuiltinWidgetStyle style) {
        super(context, BuiltinWidgetKind.TLHOME_STATE, services, style);
    }

    @Override protected boolean zoomsToFill(@NonNull BuiltinWidgetSpan span) {
        return span != BuiltinWidgetSpan.ONE_BY_ONE;
    }

    @Override protected void onBuild(@NonNull FrameLayout frame, @NonNull BuiltinWidgetSpan span,
                                     @NonNull BuiltinWidgetUi ui) {
        headerBat = signalText = ramText = romText = tempText = null;
        ramBar = romBar = null;

        View root;
        switch (span) {
            case ONE_BY_ONE: root = buildOneByOne(ui); break;
            case TWO_BY_ONE: root = buildTwoByOne(ui); break;
            case FOUR_BY_ONE: root = buildFourByOne(ui); break;
            case FOUR_BY_TWO:
            case TWO_BY_TWO:
            default: root = buildFullCard(ui); break;
        }

        // Frosted dark TL-Home card tint inside the card outline
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xAD0D1424);
        bg.setCornerRadius(ui.style.cornerRadiusPx);
        bg.setStroke(Math.max(1, ui.dp(1)), 0x408CB2F2);
        root.setBackground(bg);

        frame.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (isPreview()) {
            bindState(sampleState());
        } else {
            bindState(TlHomeHelper.readPhoneState(getContext()));
        }
    }

    @Override protected void onStart() {
        services.main().removeCallbacks(refreshTask);
        refreshTask.run();
    }

    @Override protected void onStop() {
        services.main().removeCallbacks(refreshTask);
    }

    private void refreshAsync() {
        services.io().execute(() -> {
            TlHomeHelper.PhoneState st = TlHomeHelper.readPhoneState(getContext());
            services.main().post(() -> {
                if (isStarted()) bindState(st);
            });
        });
    }

    @NonNull private TextView singleLine(@NonNull BuiltinWidgetUi ui, float sp, int color, boolean bold) {
        TextView tv = ui.text("", sp, bold ? ui.style.sansBold : ui.style.sans, color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    @NonNull private View buildOneByOne(@NonNull BuiltinWidgetUi ui) {
        headerBat = singleLine(ui, 9.5f, 0xFF59EB94, true);
        ramText = singleLine(ui, 9.5f, 0xFFD9E6FA, false);
        tempText = singleLine(ui, 9f, 0xFFFABD57, true);
        FitStack col = FitStack.column(getContext()).centerAlong()
            .add(headerBat, FitStack.ESSENTIAL, 0)
            .add(ramText, 20, ui.dp(2))
            .add(tempText, 10, ui.dp(2));
        inset(col, 6, 5, 6, 5, ui);
        return col;
    }

    @NonNull private View buildTwoByOne(@NonNull BuiltinWidgetUi ui) {
        TextView title = singleLine(ui, 9f, 0xFF94C7FF, true);
        title.setText(R.string.tlhome_state_title);
        headerBat = singleLine(ui, 9f, 0xFF59EB94, true);
        headerBat.setGravity(Gravity.END);
        LinearLayout top = ui.row(4, BuiltinWidgetUi.flex(title), headerBat);

        ramText = singleLine(ui, 9.5f, 0xFFD9E6FA, false);
        ramBar = ui.bar(0f, 0xFF3DADFA, 4);
        romText = singleLine(ui, 9.5f, 0xFFD9E6FA, false);
        romBar = ui.bar(0f, 0xFFB373FA, 4);

        FitStack stack = FitStack.column(getContext())
            .add(top, FitStack.ESSENTIAL, 0)
            .add(ramText, FitStack.ESSENTIAL, ui.dp(2))
            .add(ramBar, 30, ui.dp(2))
            .add(romText, 20, ui.dp(3))
            .add(romBar, 10, ui.dp(2));
        inset(stack, 10, 6, 10, 6, ui);
        return stack;
    }

    @NonNull private View buildFourByOne(@NonNull BuiltinWidgetUi ui) {
        signalText = singleLine(ui, 9.5f, 0xFFF0F7FF, true);
        headerBat = singleLine(ui, 9.5f, 0xFF59EB94, true);
        ramText = singleLine(ui, 9f, 0xFFD9E6FA, false);
        ramBar = ui.bar(0f, 0xFF3DADFA, 4);
        romText = singleLine(ui, 9f, 0xFFD9E6FA, false);
        romBar = ui.bar(0f, 0xFFB373FA, 4);
        tempText = singleLine(ui, 9f, 0xFFFABD57, true);

        FitStack left = FitStack.column(getContext()).centerAlong()
            .add(signalText, FitStack.ESSENTIAL, 0)
            .add(headerBat, 20, ui.dp(2))
            .add(tempText, 10, ui.dp(2));
        FitStack right = FitStack.column(getContext()).centerAlong()
            .add(ramText, FitStack.ESSENTIAL, 0)
            .add(ramBar, 30, ui.dp(2))
            .add(romText, 20, ui.dp(2))
            .add(romBar, 10, ui.dp(2));

        LinearLayout row = ui.row(8, BuiltinWidgetUi.flex(left), BuiltinWidgetUi.flex(right));
        row.setGravity(Gravity.CENTER_VERTICAL);
        inset(row, 10, 5, 10, 5, ui);
        return row;
    }

    @NonNull private View buildFullCard(@NonNull BuiltinWidgetUi ui) {
        TextView title = singleLine(ui, 9.5f, 0xFF94C7FF, true);
        title.setText(R.string.tlhome_state_title);
        headerBat = singleLine(ui, 9.5f, 0xFF59EB94, true);
        headerBat.setGravity(Gravity.END);
        LinearLayout header = ui.row(6, BuiltinWidgetUi.flex(title), headerBat);

        signalText = singleLine(ui, 10.5f, 0xFFF0F7FF, true);
        ramText = singleLine(ui, 9.5f, 0xFFD9E6FA, false);
        ramBar = ui.bar(0f, 0xFF3DADFA, 5);
        romText = singleLine(ui, 9.5f, 0xFFD9E6FA, false);
        romBar = ui.bar(0f, 0xFFB373FA, 5);
        tempText = singleLine(ui, 9.5f, 0xFFFABD57, true);

        FitStack stack = FitStack.column(getContext())
            .add(header, FitStack.ESSENTIAL, 0)
            .add(signalText, 40, ui.dp(4))
            .add(ramText, FitStack.ESSENTIAL, ui.dp(5))
            .add(ramBar, 35, ui.dp(3))
            .add(romText, 30, ui.dp(5))
            .add(romBar, 25, ui.dp(3))
            .add(tempText, 20, ui.dp(5));
        inset(stack, 11, 8, 11, 8, ui);
        return stack;
    }

    private void bindState(@NonNull TlHomeHelper.PhoneState st) {
        if (headerBat != null) {
            headerBat.setText(st.batPct >= 0
                ? String.format(Locale.US, "BAT %d%%", st.batPct)
                : "BAT --");
        }
        if (signalText != null) {
            signalText.setText(String.format(Locale.US, "Sinyal: %s (%s)", st.netType, st.operator));
        }
        if (ramText != null) {
            if (span() == BuiltinWidgetSpan.ONE_BY_ONE) {
                ramText.setText(String.format(Locale.US, "RAM %d%%", st.ramPct));
            } else {
                ramText.setText(String.format(Locale.US, "RAM: %.1f / %.1f GB (%d%%)",
                    st.ramUsedGb, st.ramTotalGb, st.ramPct));
            }
        }
        if (ramBar != null) {
            ramBar.set(Math.max(0f, Math.min(1f, st.ramPct / 100f)), 0xFF3DADFA);
        }
        if (romText != null) {
            romText.setText(String.format(Locale.US, "ROM: %.0f / %.0f GB (%d%%)",
                st.romUsedGb, st.romTotalGb, st.romPct));
        }
        if (romBar != null) {
            romBar.set(Math.max(0f, Math.min(1f, st.romPct / 100f)), 0xFFB373FA);
        }
        if (tempText != null) {
            if (span() == BuiltinWidgetSpan.ONE_BY_ONE) {
                tempText.setText(String.format(Locale.US, "%.1f°C", st.cpuTempC));
            } else {
                tempText.setText(String.format(Locale.US, "Suhu: CPU %.1f°C | Bat %.1f°C",
                    st.cpuTempC, st.batTempC));
            }
        }
    }

    @NonNull private static TlHomeHelper.PhoneState sampleState() {
        TlHomeHelper.PhoneState st = new TlHomeHelper.PhoneState();
        st.operator = "Telkomsel";
        st.netType = "Wi-Fi";
        st.batPct = 86;
        st.ramUsedGb = 4.2;
        st.ramTotalGb = 8.0;
        st.ramPct = 53;
        st.romUsedGb = 186.0;
        st.romTotalGb = 256.0;
        st.romPct = 73;
        st.cpuTempC = 37.5;
        st.batTempC = 34.0;
        return st;
    }
}
