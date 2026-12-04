package com.termux.app.launcher.widget.builtin;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Movie;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.telephony.TelephonyManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.termux.app.launcher.widget.LauncherWidgetHostController;
import com.termux.app.launcher.widget.LauncherWidgetRepository;
import com.termux.app.launcher.widget.WidgetCellRect;
import com.termux.app.launcher.widget.WidgetGridDefinition;
import com.termux.shared.termux.TermuxConstants;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Shared asset loaders, system/audio probes, chroma-key GIF decoder, and initial layout seeder
 * for the TL-Home style widgets.
 */
public final class TlHomeHelper {
    private static final String PREFS_SEED = "launcher_tlhome_seed";
    private static final String KEY_SEEDED = "tlhome_default_seeded_v1";
    private static final int MAX_TRACKS = 128;
    private static final int GIF_MAX_FRAMES = 48;
    private static final int GIF_MAX_DIM_PX = 240;

    @Nullable private static volatile Typeface cachedGraffitiFace;

    public static final class PhoneState {
        @NonNull public String operator = "Cellular";
        @NonNull public String netType = "Online";
        public double ramUsedGb;
        public double ramTotalGb;
        public int ramPct;
        public double romUsedGb;
        public double romTotalGb;
        public int romPct;
        public double cpuTempC;
        public double batTempC;
        public int batPct = -1;
    }

    public static final class Track {
        @NonNull public final String path;
        @NonNull public final String title;
        public Track(@NonNull String path, @NonNull String title) {
            this.path = path;
            this.title = title;
        }
    }

    public static final class GifAnimation {
        @NonNull public final List<Bitmap> frames;
        public final int frameDelayMs;
        public GifAnimation(@NonNull List<Bitmap> frames, int frameDelayMs) {
            this.frames = frames;
            this.frameDelayMs = frameDelayMs;
        }
    }

    private TlHomeHelper() { }

    @NonNull public static File tlHomeDir() {
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".tl-home");
    }

    @NonNull public static File downloadTlHomeDir() {
        File ext = Environment.getExternalStorageDirectory();
        return new File(new File(ext, "Download"), "tlhome");
    }

    @NonNull public static Typeface loadGraffitiTypeface(@NonNull Context context) {
        Typeface cached = cachedGraffitiFace;
        if (cached != null) return cached;

        File custom = new File(new File(tlHomeDir(), "fonts"), "Graffiti.ttf");
        if (custom.isFile() && custom.canRead()) {
            try {
                Typeface loaded = Typeface.createFromFile(custom);
                cachedGraffitiFace = loaded;
                return loaded;
            } catch (RuntimeException ignored) { }
        }
        try {
            Typeface asset = Typeface.createFromAsset(context.getAssets(), "tlhome/Graffiti.ttf");
            cachedGraffitiFace = asset;
            return asset;
        } catch (RuntimeException ignored) { }

        Typeface fallback = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC);
        cachedGraffitiFace = fallback;
        return fallback;
    }

    @Nullable public static Bitmap loadCardBitmap(@NonNull Context context,
                                                  @Nullable String overridePath) {
        List<File> candidates = new ArrayList<>();
        if (overridePath != null && !overridePath.trim().isEmpty()) {
            candidates.add(new File(FilesWidgetPaths.expand(overridePath, FilesWidgetPaths.home())));
        }
        candidates.add(new File(downloadTlHomeDir(), "bg.png"));
        candidates.add(new File(tlHomeDir(), "card.png"));

        for (File file : candidates) {
            if (file.isFile() && file.canRead()) {
                Bitmap bmp = decodeSampledFile(file, 512);
                if (bmp != null) return bmp;
            }
        }
        try (InputStream is = context.getAssets().open("tlhome/card.png")) {
            return BitmapFactory.decodeStream(is);
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable private static Bitmap decodeSampledFile(@NonNull File file, int maxDim) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            int sample = 1;
            int w = opts.outWidth, h = opts.outHeight;
            while (w / sample > maxDim || h / sample > maxDim) sample *= 2;
            BitmapFactory.Options real = new BitmapFactory.Options();
            real.inSampleSize = sample;
            return BitmapFactory.decodeFile(file.getAbsolutePath(), real);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Nullable public static File findGifFile(@Nullable String overridePath) {
        if (overridePath != null && !overridePath.trim().isEmpty()) {
            File custom = new File(FilesWidgetPaths.expand(overridePath, FilesWidgetPaths.home()));
            if (custom.isFile() && custom.canRead()) return custom;
        }
        File dir = downloadTlHomeDir();
        if (dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                File best = null;
                long bestMtime = Long.MIN_VALUE;
                int bestPrio = -1;
                for (File f : files) {
                    if (!f.isFile() || !f.canRead()) continue;
                    String name = f.getName().toLowerCase(Locale.ROOT);
                    if (!name.endsWith(".gif")) continue;
                    int prio = "bg_gr.gif".equals(name) ? 2 : ("bg.gif".equals(name) ? 1 : 0);
                    long mtime = f.lastModified();
                    if (best == null || mtime > bestMtime || (mtime == bestMtime && prio > bestPrio)) {
                        best = f;
                        bestMtime = mtime;
                        bestPrio = prio;
                    }
                }
                if (best != null) return best;
            }
        }
        File local = new File(tlHomeDir(), "card.gif");
        return (local.isFile() && local.canRead()) ? local : null;
    }

    @SuppressWarnings("deprecation")
    @Nullable public static GifAnimation decodeGifAnimation(@NonNull File file) {
        Movie movie;
        try (InputStream is = new FileInputStream(file)) {
            movie = Movie.decodeStream(is);
        } catch (Throwable ignored) {
            return null;
        }
        if (movie == null || movie.width() <= 0 || movie.height() <= 0) return null;

        int mw = movie.width();
        int mh = movie.height();
        float scale = Math.min(1f, (float) GIF_MAX_DIM_PX / Math.max(mw, mh));
        int w = Math.max(8, Math.round(mw * scale));
        int h = Math.max(8, Math.round(mh * scale));

        int duration = movie.duration();
        if (duration <= 0) duration = 1000;
        int frameCount = Math.min(GIF_MAX_FRAMES, Math.max(1, duration / 70));
        int delayMs = Math.max(55, Math.min(140, duration / frameCount));

        List<int[]> rawFrames = new ArrayList<>(frameCount);
        int minX = w, minY = h, maxX = -1, maxY = -1;
        Bitmap scratch = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(scratch);

        for (int i = 0; i < frameCount; i++) {
            int t = frameCount == 1 ? 0 : Math.round((i * (float) duration) / frameCount);
            scratch.eraseColor(Color.TRANSPARENT);
            canvas.save();
            canvas.scale((float) w / mw, (float) h / mh);
            movie.setTime(t);
            movie.draw(canvas, 0f, 0f);
            canvas.restore();

            int[] px = new int[w * h];
            scratch.getPixels(px, 0, w, 0, 0, w, h);
            int[] bounds = stripGifBackground(px, w, h);
            if (bounds[2] >= bounds[0] && bounds[3] >= bounds[1]) {
                minX = Math.min(minX, bounds[0]);
                minY = Math.min(minY, bounds[1]);
                maxX = Math.max(maxX, bounds[2]);
                maxY = Math.max(maxY, bounds[3]);
            }
            rawFrames.add(px);
        }
        scratch.recycle();

        if (maxX < minX || maxY < minY) {
            minX = 0; minY = 0; maxX = w - 1; maxY = h - 1;
        }
        int cw = Math.max(1, maxX - minX + 1);
        int ch = Math.max(1, maxY - minY + 1);
        List<Bitmap> out = new ArrayList<>(frameCount);
        for (int[] px : rawFrames) {
            Bitmap cropped = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
            cropped.setPixels(px, minY * w + minX, w, 0, 0, cw, ch);
            out.add(cropped);
        }
        return new GifAnimation(out, delayMs);
    }

    private static boolean isLightNeutral(int c) {
        int a = (c >>> 24) & 0xFF;
        if (a < 16) return true;
        int r = (c >>> 16) & 0xFF;
        int g = (c >>> 8) & 0xFF;
        int b = c & 0xFF;
        int mn = Math.min(r, Math.min(g, b));
        int mx = Math.max(r, Math.max(g, b));
        return mn >= 200 && (mx - mn) <= 34;
    }

    private static boolean isGreenScreen(int c) {
        int a = (c >>> 24) & 0xFF;
        if (a < 16) return false;
        int r = (c >>> 16) & 0xFF;
        int g = (c >>> 8) & 0xFF;
        int b = c & 0xFF;
        int mxrb = Math.max(r, b);
        return g >= 85 && (g - mxrb) >= 34;
    }

    @NonNull private static int[] stripGifBackground(@NonNull int[] px, int w, int h) {
        boolean[] bg = new boolean[w * h];
        boolean hasGreen = false;
        for (int i = 0; i < px.length; i++) {
            if (isGreenScreen(px[i])) {
                bg[i] = true;
                hasGreen = true;
            }
        }
        if (!hasGreen) {
            for (int i = 0; i < px.length; i++) {
                if (isLightNeutral(px[i])) bg[i] = true;
            }
        }
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int idx = y * w + x;
                if (bg[idx]) {
                    px[idx] = 0;
                    continue;
                }
                int a = (px[idx] >>> 24) & 0xFF;
                if (a < 16) {
                    px[idx] = 0;
                    continue;
                }
                if (hasGreen) {
                    int r = (px[idx] >>> 16) & 0xFF;
                    int g = (px[idx] >>> 8) & 0xFF;
                    int b = px[idx] & 0xFF;
                    int bgN = 0;
                    for (int dy = -1; dy <= 1; dy++) {
                        int ny = y + dy;
                        if (ny < 0 || ny >= h) continue;
                        for (int dx = -1; dx <= 1; dx++) {
                            int nx = x + dx;
                            if (nx >= 0 && nx < w && bg[ny * w + nx]) bgN++;
                        }
                    }
                    int mxrb = Math.max(r, b);
                    if (g > mxrb + 8) g = Math.min(g, mxrb + 2);
                    if (bgN > 0) a = Math.max(0, Math.round(a * (1f - bgN / 9f)));
                    px[idx] = (a << 24) | (r << 16) | (g << 8) | b;
                }
                if (((px[idx] >>> 24) & 0xFF) > 12) {
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                }
            }
        }
        return new int[] {minX, minY, maxX, maxY};
    }

    @NonNull public static List<Track> scanLocalTracks() {
        List<Track> tracks = new ArrayList<>();
        File ext = Environment.getExternalStorageDirectory();
        scanTrackDir(new File(ext, "Music"), tracks);
        scanTrackDir(new File(ext, "Download"), tracks);
        Collections.sort(tracks, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return tracks;
    }

    private static void scanTrackDir(@NonNull File dir, @NonNull List<Track> out) {
        if (!dir.isDirectory() || out.size() >= MAX_TRACKS) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (out.size() >= MAX_TRACKS) break;
            if (!f.isFile() || f.getName().startsWith(".")) continue;
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".mp3") || lower.endsWith(".m4a")
                || lower.endsWith(".ogg") || lower.endsWith(".wav")
                || lower.endsWith(".flac")) {
                String name = f.getName();
                int dot = name.lastIndexOf('.');
                String title = dot > 0 ? name.substring(0, dot) : name;
                out.add(new Track(f.getAbsolutePath(), title));
            }
        }
    }

    @NonNull public static PhoneState readPhoneState(@NonNull Context context) {
        PhoneState st = new PhoneState();

        // Operator & network type
        try {
            TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
            if (tm != null) {
                String op = tm.getNetworkOperatorName();
                if (op != null && !op.trim().isEmpty()) st.operator = op.trim();
            }
        } catch (Throwable ignored) { }

        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network active = cm.getActiveNetwork();
                NetworkCapabilities caps = active == null ? null : cm.getNetworkCapabilities(active);
                if (caps == null) {
                    st.netType = "Offline";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    st.netType = "Wi-Fi";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
                    st.netType = "Cellular";
                } else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                    st.netType = "Ethernet";
                } else {
                    st.netType = "Online";
                }
            }
        } catch (Throwable ignored) { }

        // RAM
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                if (mi.totalMem > 0) {
                    long used = Math.max(0L, mi.totalMem - mi.availMem);
                    double div = 1024.0 * 1024.0 * 1024.0;
                    st.ramTotalGb = mi.totalMem / div;
                    st.ramUsedGb = used / div;
                    st.ramPct = (int) Math.round(used * 100.0 / mi.totalMem);
                }
            }
        } catch (Throwable ignored) { }

        // ROM (/data)
        try {
            StatFs vfs = new StatFs(Environment.getDataDirectory().getAbsolutePath());
            long total = vfs.getTotalBytes();
            long avail = vfs.getAvailableBytes();
            if (total > 0) {
                long used = Math.max(0L, total - avail);
                double div = 1024.0 * 1024.0 * 1024.0;
                st.romTotalGb = total / div;
                st.romUsedGb = used / div;
                st.romPct = (int) Math.round(used * 100.0 / total);
            }
        } catch (Throwable ignored) { }

        // Battery % and temperature
        try {
            Intent bat = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (bat != null) {
                int level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                if (level >= 0 && scale > 0) {
                    st.batPct = Math.round(level * 100f / scale);
                }
                int tenths = bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
                if (tenths != Integer.MIN_VALUE) {
                    st.batTempC = tenths / 10.0;
                }
            }
        } catch (Throwable ignored) { }

        // CPU temp (falls back to battery temp if sysfs thermal zone is restricted)
        st.cpuTempC = readThermalTempC();
        if (st.cpuTempC <= 0.0) st.cpuTempC = st.batTempC;

        return st;
    }

    private static double readThermalTempC() {
        String[] paths = {
            "/sys/class/thermal/thermal_zone1/temp",
            "/sys/class/thermal/thermal_zone0/temp"
        };
        for (String p : paths) {
            File f = new File(p);
            if (!f.canRead()) continue;
            try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                String line = br.readLine();
                if (line != null && !line.trim().isEmpty()) {
                    long raw = Long.parseLong(line.trim());
                    return raw > 1000L ? raw / 1000.0 : (double) raw;
                }
            } catch (Throwable ignored) { }
        }
        return 0.0;
    }

    /**
     * Populates page 0 of an untouched launcher widget wall with the TL-Home layout.
     * Runs once per install when the wall is empty; user edits and removals persist afterward.
     */
    public static boolean seedDefaultLayoutIfNeeded(@NonNull Context context,
                                                    @NonNull LauncherWidgetHostController widgets) {
        LauncherWidgetRepository repo = widgets.repository();
        if (!repo.records().isEmpty()) return false;

        SharedPreferences prefs = context.getSharedPreferences(PREFS_SEED, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SEEDED, false)) return false;
        prefs.edit().putBoolean(KEY_SEEDED, true).apply();

        WidgetGridDefinition grid = repo.gridDefinition();
        if (grid.columns < 4 || grid.rows < 5) {
            widgets.applyGrid(Math.max(5, grid.rows), Math.max(4, grid.columns));
        }

        String bin = TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH;
        String home = TermuxConstants.TERMUX_HOME_DIR_PATH;

        addSeed(widgets, BuiltinWidgetKind.TLHOME_ART, new WidgetCellRect(0, 0, 1, 2), null);
        addSeed(widgets, BuiltinWidgetKind.TLHOME_STATE, new WidgetCellRect(1, 0, 4, 2), null);

        Bundle walletCfg = new Bundle();
        walletCfg.putString(TlHomeShortcutWidgetView.KEY_LABEL, "wallet-browser");
        walletCfg.putString(TlHomeShortcutWidgetView.KEY_COMMAND, bin + "/wallet-browser open");
        walletCfg.putString(TlHomeShortcutWidgetView.KEY_TITLE, "WalletBrowser");
        walletCfg.putString(TlHomeShortcutWidgetView.KEY_COLORS, "#52D1FF,#8C80FF");
        addSeed(widgets, BuiltinWidgetKind.TLHOME_SHORTCUT, new WidgetCellRect(0, 2, 2, 3), walletCfg);

        Bundle mailCfg = new Bundle();
        mailCfg.putString(TlHomeShortcutWidgetView.KEY_LABEL, "instamail");
        mailCfg.putString(TlHomeShortcutWidgetView.KEY_COMMAND, bin + "/instamail open");
        mailCfg.putString(TlHomeShortcutWidgetView.KEY_TITLE, "InstaMail");
        mailCfg.putString(TlHomeShortcutWidgetView.KEY_COLORS, "#C280FF,#FF73C7");
        addSeed(widgets, BuiltinWidgetKind.TLHOME_SHORTCUT, new WidgetCellRect(0, 3, 1, 4), mailCfg);

        Bundle agyCfg = new Bundle();
        agyCfg.putString(TlHomeShortcutWidgetView.KEY_LABEL, "agy");
        agyCfg.putString(TlHomeShortcutWidgetView.KEY_COMMAND, home + "/.local/bin/agy");
        agyCfg.putString(TlHomeShortcutWidgetView.KEY_TITLE, "Agy");
        agyCfg.putString(TlHomeShortcutWidgetView.KEY_COLORS, "#FFC747,#FF6B61");
        addSeed(widgets, BuiltinWidgetKind.TLHOME_SHORTCUT, new WidgetCellRect(1, 3, 2, 4), agyCfg);

        addSeed(widgets, BuiltinWidgetKind.TLHOME_GIF, new WidgetCellRect(2, 2, 4, 4), null);
        addSeed(widgets, BuiltinWidgetKind.TLHOME_MUSIC, new WidgetCellRect(0, 4, 4, 5), null);
        return true;
    }

    private static void addSeed(@NonNull LauncherWidgetHostController widgets,
                                @NonNull BuiltinWidgetKind kind,
                                @NonNull WidgetCellRect rect,
                                @Nullable Bundle config) {
        widgets.addBuiltin(kind.id, rect, 0, widgets.repository().revision(), config);
    }

    @NonNull public static String formatMmSs(long ms) {
        long sec = Math.max(0L, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
    }
}
