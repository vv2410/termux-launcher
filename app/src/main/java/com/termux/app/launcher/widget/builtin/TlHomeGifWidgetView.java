package com.termux.app.launcher.widget.builtin;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.R;

import java.io.File;
import java.util.Collections;
import java.util.List;

/**
 * Borderless animated GIF widget matching TL-Home's chroma-keyed floating GIF.
 */
public class TlHomeGifWidgetView extends BuiltinWidgetView {
    public static final String KEY_PATH = "path";

    @Nullable private ImageView imageView;
    @Nullable private TextView emptyHint;
    @Nullable private TlHomeHelper.GifAnimation animation;
    private int frameIndex;
    private boolean loading;

    private final Runnable frameTick = new Runnable() {
        @Override public void run() {
            TlHomeHelper.GifAnimation anim = animation;
            if (!isStarted() || anim == null || anim.frames.isEmpty() || imageView == null) return;
            frameIndex = (frameIndex + 1) % anim.frames.size();
            imageView.setImageBitmap(anim.frames.get(frameIndex));
            services.main().postDelayed(this, anim.frameDelayMs);
        }
    };

    public TlHomeGifWidgetView(@NonNull Context context, @NonNull BuiltinWidgetServices services,
                               @NonNull BuiltinWidgetStyle style) {
        super(context, BuiltinWidgetKind.TLHOME_GIF, services, style);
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
        imageView = iv;
        frame.addView(iv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView hint = ui.text(getContext().getString(R.string.tlhome_gif_empty), 11f,
            ui.style.sansMedium, ui.style.onSurfaceVariant);
        hint.setGravity(Gravity.CENTER);
        emptyHint = hint;
        frame.addView(hint, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (isPreview()) {
            iv.setVisibility(GONE);
            hint.setVisibility(VISIBLE);
        } else {
            hint.setVisibility(GONE);
        }
    }

    @Override protected void onStart() {
        if (animation != null && !animation.frames.isEmpty()) {
            startAnimLoop();
            return;
        }
        if (loading) return;
        loading = true;
        final String path = configString(KEY_PATH, "");
        services.io().execute(() -> {
            File file = TlHomeHelper.findGifFile(path);
            TlHomeHelper.GifAnimation decoded = file == null ? null
                : TlHomeHelper.decodeGifAnimation(file);
            services.main().post(() -> {
                loading = false;
                if (!isStarted()) {
                    recycleAnim(decoded);
                    return;
                }
                recycleAnim(animation);
                animation = decoded;
                frameIndex = 0;
                if (decoded != null && !decoded.frames.isEmpty()) {
                    if (emptyHint != null) emptyHint.setVisibility(GONE);
                    if (imageView != null) {
                        imageView.setVisibility(VISIBLE);
                        imageView.setImageBitmap(decoded.frames.get(0));
                    }
                    if (decoded.frames.size() > 1) startAnimLoop();
                } else if (emptyHint != null) {
                    emptyHint.setVisibility(VISIBLE);
                }
            });
        });
    }

    private void startAnimLoop() {
        services.main().removeCallbacks(frameTick);
        TlHomeHelper.GifAnimation anim = animation;
        if (anim != null && anim.frames.size() > 1) {
            services.main().postDelayed(frameTick, anim.frameDelayMs);
        }
    }

    @Override protected void onStop() {
        services.main().removeCallbacks(frameTick);
        if (imageView != null) imageView.setImageDrawable(null);
        recycleAnim(animation);
        animation = null;
        loading = false;
    }

    private static void recycleAnim(@Nullable TlHomeHelper.GifAnimation anim) {
        if (anim == null) return;
        for (Bitmap bmp : anim.frames) {
            if (bmp != null && !bmp.isRecycled()) bmp.recycle();
        }
    }
}
