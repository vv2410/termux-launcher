package com.termux.app.launcher.widget.builtin;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;

import java.util.Collections;
import java.util.List;

/**
 * Borderless PNG artwork widget matching TL-Home's top-left character/card art.
 */
public class TlHomeArtWidgetView extends BuiltinWidgetView {
    public static final String KEY_PATH = "path";

    @Nullable private ImageView imageView;
    @Nullable private Bitmap loadedBitmap;

    public TlHomeArtWidgetView(@NonNull Context context, @NonNull BuiltinWidgetServices services,
                               @NonNull BuiltinWidgetStyle style) {
        super(context, BuiltinWidgetKind.TLHOME_ART, services, style);
    }

    @Override protected boolean hasCardChrome() { return false; }
    @Override protected boolean zoomsToFill(@NonNull BuiltinWidgetSpan span) { return false; }

    @Override @NonNull public List<ConfigField> configFields() {
        return Collections.singletonList(new ConfigField(
            KEY_PATH, getContext().getString(R.string.tlhome_cfg_path),
            ConfigField.Type.TEXT, ""));
    }

    @Override protected void onBuild(@NonNull FrameLayout frame, @NonNull BuiltinWidgetSpan span,
                                     @NonNull BuiltinWidgetUi ui) {
        ImageView iv = new ImageView(getContext());
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(false);
        imageView = iv;
        frame.addView(iv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (isPreview()) {
            Bitmap bmp = TlHomeHelper.loadCardBitmap(getContext(), configString(KEY_PATH, ""));
            if (bmp != null) iv.setImageBitmap(bmp);
        }
    }

    @Override protected void onStart() {
        final String path = configString(KEY_PATH, "");
        final ImageView target = imageView;
        if (target == null) return;
        services.io().execute(() -> {
            Bitmap bmp = TlHomeHelper.loadCardBitmap(getContext(), path);
            services.main().post(() -> {
                if (!isStarted() || imageView != target) return;
                loadedBitmap = bmp;
                target.setImageBitmap(bmp);
            });
        });
    }

    @Override protected void onStop() {
        if (imageView != null) imageView.setImageDrawable(null);
        loadedBitmap = null;
    }
}
