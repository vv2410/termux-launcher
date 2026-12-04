package com.termux.app.launcher.widget.builtin;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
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
import com.termux.app.statusbar.TopPaneFeed;
import com.termux.app.statusbar.TopPaneMediaState;

import java.util.Collections;
import java.util.List;

/**
 * TL-Home Music Player widget: plays local tracks from Music/Download via MediaPlayer,
 * falls back to mirroring active system media sessions, and provides a YT Music launcher pill.
 */
public class TlHomeMusicWidgetView extends BuiltinWidgetView {
    private static final long TICK_MS = 500L;

    private static final String[] YT_MUSIC_PACKAGES = {
        "com.google.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "app.rvx.android.apps.youtube.music"
    };

    @NonNull private List<TlHomeHelper.Track> tracks = Collections.emptyList();
    private int trackIndex;
    @Nullable private MediaPlayer player;
    private boolean playing;
    private boolean paused;
    private long durationMs;
    private long positionMs;
    private boolean tracksLoaded;

    @Nullable private TextView titleView;
    @Nullable private TextView queueView;
    @Nullable private TextView elapsedView;
    @Nullable private TextView totalView;
    @Nullable private BuiltinWidgetUi.BarView progressBar;
    @Nullable private TextView playBtn;

    private final TopPaneFeed.Observer feedObserver = () -> {
        if (isStarted() && tracks.isEmpty()) refreshUi();
    };

    private final Runnable tickTask = new Runnable() {
        @Override public void run() {
            if (!isStarted()) return;
            syncPlaybackProgress();
            services.main().postDelayed(this, TICK_MS);
        }
    };

    public TlHomeMusicWidgetView(@NonNull Context context, @NonNull BuiltinWidgetServices services,
                                 @NonNull BuiltinWidgetStyle style) {
        super(context, BuiltinWidgetKind.TLHOME_MUSIC, services, style);
    }

    @Override protected boolean zoomsToFill(@NonNull BuiltinWidgetSpan span) {
        return span != BuiltinWidgetSpan.ONE_BY_ONE;
    }

    @Override protected void onBuild(@NonNull FrameLayout frame, @NonNull BuiltinWidgetSpan span,
                                     @NonNull BuiltinWidgetUi ui) {
        titleView = queueView = elapsedView = totalView = playBtn = null;
        progressBar = null;

        View root;
        switch (span) {
            case ONE_BY_ONE: root = buildOneByOne(ui); break;
            case TWO_BY_ONE: root = buildTwoByOne(ui); break;
            case TWO_BY_TWO:
            case FOUR_BY_TWO: root = buildFullDeck(ui); break;
            case FOUR_BY_ONE:
            default: root = buildFourByOne(ui); break;
        }

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xC20D1221);
        bg.setCornerRadius(ui.style.cornerRadiusPx);
        bg.setStroke(Math.max(1, ui.dp(1)), 0x40A6BFF9);
        root.setBackground(bg);

        frame.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (isPreview()) {
            bindSample();
        } else {
            refreshUi();
        }
    }

    @Override protected void onStart() {
        TopPaneFeed.addObserver(feedObserver);
        if (!tracksLoaded && !isPreview()) {
            tracksLoaded = true;
            services.io().execute(() -> {
                List<TlHomeHelper.Track> scanned = TlHomeHelper.scanLocalTracks();
                services.main().post(() -> {
                    tracks = scanned;
                    if (trackIndex >= tracks.size()) trackIndex = 0;
                    if (isStarted()) refreshUi();
                });
            });
        }
        services.main().removeCallbacks(tickTask);
        services.main().post(tickTask);
    }

    @Override protected void onStop() {
        TopPaneFeed.removeObserver(feedObserver);
        services.main().removeCallbacks(tickTask);
    }

    @Override protected void onDetachedFromWindow() {
        releasePlayer();
        super.onDetachedFromWindow();
    }

    @NonNull private TextView singleLine(@NonNull BuiltinWidgetUi ui, float sp, int color, boolean bold) {
        TextView tv = ui.text("", sp, bold ? ui.style.sansBold : ui.style.sans, color);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        return tv;
    }

    @NonNull private View buildOneByOne(@NonNull BuiltinWidgetUi ui) {
        titleView = singleLine(ui, 9f, 0xFFF5F8FF, true);
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);
        playBtn = makeCircleButton("▶", 24, 0xFF3D9EF9, ui, v -> onPlayPauseClicked());
        FitStack col = FitStack.column(getContext()).centerAcross().centerAlong()
            .add(playBtn, FitStack.ESSENTIAL, 0)
            .add(titleView, 10, ui.dp(2));
        inset(col, 5, 4, 5, 4, ui);
        return col;
    }

    @NonNull private View buildTwoByOne(@NonNull BuiltinWidgetUi ui) {
        titleView = singleLine(ui, 9.5f, 0xFFF5F8FF, true);
        View controls = buildControlRow(ui, 22, 6);
        FitStack stack = FitStack.column(getContext()).centerAlong()
            .add(titleView, FitStack.ESSENTIAL, 0)
            .add(controls, FitStack.ESSENTIAL, ui.dp(3));
        inset(stack, 8, 4, 8, 4, ui);
        return stack;
    }

    @NonNull private View buildFourByOne(@NonNull BuiltinWidgetUi ui) {
        View top = buildHeaderRow(ui, false, 18);
        View bar = buildProgressRow(ui);
        View controls = buildControlRow(ui, 22, 12);

        FitStack stack = FitStack.column(getContext()).centerAlong()
            .add(top, FitStack.ESSENTIAL, 0)
            .add(bar, 30, ui.dp(3))
            .add(controls, FitStack.ESSENTIAL, ui.dp(2));
        inset(stack, 8, 4, 8, 4, ui);
        return stack;
    }

    @NonNull private View buildFullDeck(@NonNull BuiltinWidgetUi ui) {
        View top = buildHeaderRow(ui, true, 20);
        View bar = buildProgressRow(ui);
        View controls = buildControlRow(ui, 26, 4);

        FitStack stack = FitStack.column(getContext()).centerAlong()
            .add(top, FitStack.ESSENTIAL, 0)
            .add(bar, 30, ui.dp(5))
            .add(controls, FitStack.ESSENTIAL, ui.dp(6));
        inset(stack, 10, 6, 10, 6, ui);
        return stack;
    }

    @NonNull private View buildHeaderRow(@NonNull BuiltinWidgetUi ui, boolean withQueue, int discDp) {
        TextView disc = ui.text("●", discDp * 0.65f, ui.style.sansBold, 0xFFF5476B);
        GradientDrawable discBg = new GradientDrawable();
        discBg.setShape(GradientDrawable.OVAL);
        discBg.setColor(0x38F03D61);
        discBg.setStroke(Math.max(1, ui.dp(1)), 0xD8F55C80);
        disc.setBackground(discBg);
        disc.setGravity(Gravity.CENTER);
        BuiltinWidgetUi.size(disc, ui.dp(discDp), ui.dp(discDp));

        titleView = singleLine(ui, 10f, 0xFFF5F8FF, true);
        View titleBlock;
        if (withQueue) {
            queueView = singleLine(ui, 8f, 0xFFA6BDEC, false);
            titleBlock = ui.column(1, titleView, queueView);
        } else {
            titleBlock = titleView;
        }

        TextView ytPill = singleLine(ui, 8f, Color.WHITE, true);
        ytPill.setText(R.string.tlhome_yt_music);
        ytPill.setGravity(Gravity.CENTER);
        ytPill.setPadding(ui.dp(6), ui.dp(2), ui.dp(6), ui.dp(2));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(0xD2E62E4D);
        pillBg.setCornerRadius(99f * ui.style.density);
        ytPill.setBackground(pillBg);
        ytPill.setOnClickListener(v -> launchYtMusic());

        LinearLayout row = ui.row(5, disc, BuiltinWidgetUi.flex(titleBlock), ytPill);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    @NonNull private View buildProgressRow(@NonNull BuiltinWidgetUi ui) {
        elapsedView = ui.text("00:00", 8f, ui.style.monoMedium, 0xFFC7DCF5);
        totalView = ui.text("--:--", 8f, ui.style.monoMedium, 0xFFC7DCF5);
        progressBar = ui.bar(0f, 0xFF47D1FF, 4);
        LinearLayout row = ui.row(5, elapsedView, BuiltinWidgetUi.flex(progressBar), totalView);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    @NonNull private View buildControlRow(@NonNull BuiltinWidgetUi ui, int playDp, int gapDp) {
        TextView prev = makeFlatButton("⏮", playDp, ui, v -> onPrevClicked());
        playBtn = makeCircleButton("▶", playDp, 0xFF3D9EF9, ui, v -> onPlayPauseClicked());
        TextView next = makeFlatButton("⏭", playDp, ui, v -> onNextClicked());

        FitStack row = FitStack.row(getContext()).centerAlong()
            .add(prev, 20, 0)
            .add(playBtn, FitStack.ESSENTIAL, ui.dp(gapDp))
            .add(next, 20, ui.dp(gapDp));
        row.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    @NonNull private TextView makeCircleButton(@NonNull String glyph, int dpSize, int color,
                                               @NonNull BuiltinWidgetUi ui,
                                               @NonNull OnClickListener listener) {
        TextView tv = ui.text(glyph, Math.max(10f, dpSize * 0.42f), ui.style.sansBold, Color.WHITE);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(color);
        tv.setBackground(circle);
        BuiltinWidgetUi.size(tv, ui.dp(dpSize), ui.dp(dpSize));
        tv.setOnClickListener(listener);
        return tv;
    }

    @NonNull private TextView makeFlatButton(@NonNull String glyph, int dpSize,
                                             @NonNull BuiltinWidgetUi ui,
                                             @NonNull OnClickListener listener) {
        TextView tv = ui.text(glyph, Math.max(10f, dpSize * 0.45f), ui.style.sansBold, 0xFFEBF5FF);
        tv.setGravity(Gravity.CENTER);
        BuiltinWidgetUi.size(tv, ui.dp(dpSize), ui.dp(dpSize));
        tv.setOnClickListener(listener);
        return tv;
    }

    private void onPlayPauseClicked() {
        if (isPreview()) return;
        if (!tracks.isEmpty()) {
            if (player == null) {
                startLocalTrack(trackIndex);
            } else if (paused) {
                try {
                    player.start();
                    paused = false;
                    playing = true;
                } catch (IllegalStateException ignored) { }
            } else if (playing) {
                try {
                    player.pause();
                    paused = true;
                    playing = false;
                } catch (IllegalStateException ignored) { }
            } else {
                startLocalTrack(trackIndex);
            }
            refreshUi();
            return;
        }
        TopPaneMediaState ext = TopPaneFeed.getMedia();
        if (ext != null) {
            boolean play = !ext.playing;
            TopPaneFeed.togglePlayPause(play);
            TopPaneFeed.applyOptimisticPlayState(play);
        }
    }

    private void onPrevClicked() {
        if (isPreview()) return;
        if (!tracks.isEmpty()) {
            int nextIdx = (trackIndex - 1 + tracks.size()) % tracks.size();
            startLocalTrack(nextIdx);
            refreshUi();
            return;
        }
        TopPaneFeed.skipPrevious();
    }

    private void onNextClicked() {
        if (isPreview()) return;
        if (!tracks.isEmpty()) {
            int nextIdx = (trackIndex + 1) % tracks.size();
            startLocalTrack(nextIdx);
            refreshUi();
            return;
        }
        TopPaneFeed.skipNext();
    }

    private void startLocalTrack(int idx) {
        if (tracks.isEmpty()) return;
        releasePlayer();
        trackIndex = ((idx % tracks.size()) + tracks.size()) % tracks.size();
        TlHomeHelper.Track track = tracks.get(trackIndex);
        MediaPlayer mp = new MediaPlayer();
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
            mp.setDataSource(track.path);
            mp.setOnPreparedListener(ready -> {
                durationMs = Math.max(0L, ready.getDuration());
                positionMs = 0L;
                ready.start();
                playing = true;
                paused = false;
                refreshUi();
            });
            mp.setOnCompletionListener(done -> {
                playing = false;
                paused = false;
                startLocalTrack(trackIndex + 1);
            });
            mp.prepareAsync();
            player = mp;
        } catch (Exception ignored) {
            try { mp.release(); } catch (Exception ignored2) { }
        }
    }

    private void releasePlayer() {
        MediaPlayer mp = player;
        player = null;
        playing = false;
        paused = false;
        if (mp != null) {
            try { mp.stop(); } catch (Exception ignored) { }
            try { mp.release(); } catch (Exception ignored) { }
        }
    }

    private void syncPlaybackProgress() {
        MediaPlayer mp = player;
        if (mp != null && (playing || paused)) {
            try {
                positionMs = Math.max(0L, mp.getCurrentPosition());
                durationMs = Math.max(durationMs, mp.getDuration());
            } catch (IllegalStateException ignored) { }
        }
        refreshUi();
    }

    private void refreshUi() {
        if (!tracks.isEmpty()) {
            TlHomeHelper.Track cur = tracks.get(trackIndex);
            TlHomeHelper.Track prev = tracks.get((trackIndex - 1 + tracks.size()) % tracks.size());
            TlHomeHelper.Track next = tracks.get((trackIndex + 1) % tracks.size());
            if (titleView != null) titleView.setText(cur.title);
            if (queueView != null) {
                queueView.setText(tracks.size() > 1
                    ? "‹ " + prev.title + " | " + next.title + " ›"
                    : cur.title);
            }
            updateProgressViews(positionMs, durationMs, playing && !paused);
            return;
        }

        TopPaneMediaState ext = TopPaneFeed.getMedia();
        if (ext != null && ext.title != null && !ext.title.trim().isEmpty()) {
            if (titleView != null) titleView.setText(ext.title);
            if (queueView != null) queueView.setText(ext.artist == null ? "" : ext.artist);
            updateProgressViews(ext.positionMs, ext.durationMs, ext.playing);
            return;
        }

        if (titleView != null) titleView.setText(R.string.tlhome_no_tracks);
        if (queueView != null) queueView.setText("");
        updateProgressViews(0L, 0L, false);
    }

    private void bindSample() {
        if (titleView != null) titleView.setText("Midnight City");
        if (queueView != null) queueView.setText("‹ Track 1 | Track 3 ›");
        updateProgressViews(78_000L, 214_000L, false);
    }

    private void updateProgressViews(long posMs, long durMs, boolean isPlayingNow) {
        if (elapsedView != null) elapsedView.setText(TlHomeHelper.formatMmSs(posMs));
        if (totalView != null) totalView.setText(durMs > 0L ? TlHomeHelper.formatMmSs(durMs) : "--:--");
        if (progressBar != null) {
            float ratio = durMs > 0L ? Math.max(0f, Math.min(1f, (float) posMs / durMs)) : 0f;
            progressBar.set(ratio, 0xFF47D1FF);
        }
        if (playBtn != null) {
            playBtn.setText(isPlayingNow ? "❚❚" : "▶");
            if (playBtn.getBackground() instanceof GradientDrawable) {
                ((GradientDrawable) playBtn.getBackground()).setColor(
                    isPlayingNow ? 0xFFF04770 : 0xFF3D9EF9);
            }
        }
    }

    private void launchYtMusic() {
        if (isPreview()) return;
        Context ctx = getContext();
        for (String pkg : YT_MUSIC_PACKAGES) {
            try {
                Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(launch);
                    return;
                }
            } catch (RuntimeException ignored) { }
        }
        try {
            Intent fallback = new Intent(Intent.ACTION_MAIN);
            fallback.addCategory(Intent.CATEGORY_APP_MUSIC);
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(fallback);
        } catch (ActivityNotFoundException ignored) { }
    }
}
