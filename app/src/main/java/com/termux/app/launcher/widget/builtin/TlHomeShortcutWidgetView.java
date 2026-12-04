package com.termux.app.launcher.widget.builtin;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;
import com.termux.shared.termux.TermuxConstants;

import java.util.Arrays;
import java.util.List;

/**
 * Floating borderless street-graffiti shortcut widget matching TL-Home's wallet-browser,
 * instamail, and agy shortcuts.
 */
public class TlHomeShortcutWidgetView extends BuiltinWidgetView {
    public static final String KEY_LABEL = "label";
    public static final String KEY_COMMAND = "command";
    public static final String KEY_TITLE = "title";
    public static final String KEY_COLORS = "colors";

    private static final int DEFAULT_C1 = 0xFF52D1FF;
    private static final int DEFAULT_C2 = 0xFF8C80FF;
    private static final int FLASH_C1 = 0xFFFFFA8C;
    private static final int FLASH_C2 = 0xFF59FFD1;

    @Nullable private GraffitiCanvasView graffitiView;
    private boolean pressedFlash;

    private final Runnable clearFlash = () -> {
        pressedFlash = false;
        if (graffitiView != null) graffitiView.invalidate();
    };

    public TlHomeShortcutWidgetView(@NonNull Context context, @NonNull BuiltinWidgetServices services,
                                    @NonNull BuiltinWidgetStyle style) {
        super(context, BuiltinWidgetKind.TLHOME_SHORTCUT, services, style);
    }

    @Override protected boolean hasCardChrome() { return false; }
    @Override protected boolean zoomsToFill(@NonNull BuiltinWidgetSpan span) { return false; }

    @Override @NonNull public List<ConfigField> configFields() {
        String defCmd = TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/wallet-browser open";
        return Arrays.asList(
            new ConfigField(KEY_LABEL, getContext().getString(R.string.tlhome_cfg_label),
                ConfigField.Type.TEXT, "wallet-browser"),
            new ConfigField(KEY_COMMAND, getContext().getString(R.string.tlhome_cfg_command),
                ConfigField.Type.TEXT, defCmd),
            new ConfigField(KEY_TITLE, getContext().getString(R.string.tlhome_cfg_title),
                ConfigField.Type.TEXT, "WalletBrowser"),
            new ConfigField(KEY_COLORS, getContext().getString(R.string.tlhome_cfg_gradient),
                ConfigField.Type.TEXT, "#52D1FF,#8C80FF")
        );
    }

    @Override protected void onBuild(@NonNull FrameLayout frame, @NonNull BuiltinWidgetSpan span,
                                     @NonNull BuiltinWidgetUi ui) {
        GraffitiCanvasView view = new GraffitiCanvasView(getContext(),
            TlHomeHelper.loadGraffitiTypeface(getContext()));
        graffitiView = view;
        applyConfigToView(view);
        frame.addView(view, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void applyConfigToView(@NonNull GraffitiCanvasView view) {
        String label = configString(KEY_LABEL, "wallet-browser");
        int[] cols = parseColors(configString(KEY_COLORS, "#52D1FF,#8C80FF"));
        view.setData(label, cols[0], cols[1]);
        setContentDescription(label);
    }

    @Override protected void onTap() {
        if (isPreview()) return;
        pressedFlash = true;
        if (graffitiView != null) graffitiView.invalidate();
        services.main().removeCallbacks(clearFlash);
        services.main().postDelayed(clearFlash, 240L);

        String rawCmd = configString(KEY_COMMAND,
            TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/wallet-browser open").trim();
        String title = configString(KEY_TITLE, configString(KEY_LABEL, "Termux"));
        if (rawCmd.startsWith("app:")) {
            String pkg = rawCmd.substring(4).trim();
            if (!pkg.isEmpty()) {
                try {
                    Intent launch = getContext().getPackageManager().getLaunchIntentForPackage(pkg);
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        getContext().startActivity(launch);
                    }
                } catch (RuntimeException ignored) { }
            }
            return;
        }
        services.host().openCommandWindow(Arrays.asList("bash", "-lc", rawCmd), title);
    }

    @Override protected void onStop() {
        services.main().removeCallbacks(clearFlash);
        pressedFlash = false;
    }

    @NonNull private static int[] parseColors(@NonNull String spec) {
        String[] parts = spec.split(",");
        int c1 = DEFAULT_C1;
        int c2 = DEFAULT_C2;
        if (parts.length >= 1) c1 = parseHexColor(parts[0], DEFAULT_C1);
        c2 = parts.length >= 2 ? parseHexColor(parts[1], c1) : c1;
        return new int[] {c1, c2};
    }

    @ColorInt private static int parseHexColor(@NonNull String raw, @ColorInt int fallback) {
        try {
            String s = raw.trim();
            if (!s.startsWith("#")) s = "#" + s;
            return Color.parseColor(s);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private final class GraffitiCanvasView extends View {
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String label = "wallet-browser";
        @ColorInt private int c1 = DEFAULT_C1;
        @ColorInt private int c2 = DEFAULT_C2;

        GraffitiCanvasView(@NonNull Context context, @NonNull Typeface face) {
            super(context);
            shadowPaint.setTypeface(face);
            shadowPaint.setStyle(Paint.Style.FILL);
            shadowPaint.setColor(0xB800000A);

            strokePaint.setTypeface(face);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setColor(0xF20D121F);

            fillPaint.setTypeface(face);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        void setData(@NonNull String text, @ColorInt int start, @ColorInt int end) {
            label = text;
            c1 = start;
            c2 = end;
            invalidate();
        }

        @Override protected void onDraw(@NonNull Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0 || label.isEmpty()) return;

            float density = getResources().getDisplayMetrics().density;
            float padX = 6f * density;
            float padY = 4f * density;
            float maxW = Math.max(8f, w - padX * 2f);
            float maxH = Math.max(8f, h - padY * 2f);

            // Find largest text size that fits cleanly inside bounds including stroke
            float textSize = Math.min(maxH * 0.72f, 52f * density);
            float minSize = 10f * density;
            while (textSize > minSize) {
                fillPaint.setTextSize(textSize);
                float tw = fillPaint.measureText(label) + textSize * 0.24f;
                Paint.FontMetrics fm = fillPaint.getFontMetrics();
                float th = (fm.descent - fm.ascent) + textSize * 0.2f;
                if (tw <= maxW && th <= maxH) break;
                textSize *= 0.88f;
            }

            shadowPaint.setTextSize(textSize);
            strokePaint.setTextSize(textSize);
            fillPaint.setTextSize(textSize);

            float strokeW = Math.max(2f * density, Math.min(6f * density, textSize * 0.13f));
            strokePaint.setStrokeWidth(strokeW);

            float textW = fillPaint.measureText(label);
            Paint.FontMetrics fm = fillPaint.getFontMetrics();
            float baselineY = (h - (fm.descent + fm.ascent)) * 0.5f;
            float startX = Math.max(padX, (w - textW) * 0.5f);

            int topCol = pressedFlash ? FLASH_C1 : c1;
            int botCol = pressedFlash ? FLASH_C2 : c2;
            fillPaint.setShader(new LinearGradient(
                startX, baselineY + fm.ascent,
                startX + Math.max(40f, textW), baselineY + fm.descent,
                topCol, botCol, Shader.TileMode.CLAMP));

            canvas.save();
            canvas.rotate(-1.4f, w * 0.5f, h * 0.5f);
            float shOff = Math.max(1.5f * density, strokeW * 0.55f);
            canvas.drawText(label, startX + shOff, baselineY + shOff, shadowPaint);
            canvas.drawText(label, startX, baselineY, strokePaint);
            canvas.drawText(label, startX, baselineY, fillPaint);
            canvas.restore();
        }
    }
}
