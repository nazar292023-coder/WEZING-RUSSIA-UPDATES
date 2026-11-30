package com.wezing.russia;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;

public class UpdateManager {
    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());

    private String downloadUrl;
    private String releaseTag;
    private long expectedSize;
    private String expectedSha256;
    private boolean waitingForPermission = false;
    private boolean downloading = false;
    private AlertDialog progressDialog;
    private ProgressBar progressBar;
    private TextView progressText;
    private Runnable continueStartup;

    private static final String API =
        "https://api.github.com/repos/nazar292023-coder/WEZING-RUSSIA-UPDATES/releases/latest";

    private static final int RED = Color.rgb(210, 25, 38);
    private static final int DARK = Color.rgb(17, 17, 21);
    private static final int WHITE = Color.WHITE;

    public UpdateManager(Activity activity) {
        this.activity = activity;
    }

    private int dp(int value) {
        return (int)(value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable shape(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(18);
        d.setStroke(1, Color.rgb(90, 35, 42));
        return d;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private TextView makeButton(String value, int color) {
        TextView b = new TextView(activity);
        b.setText(value);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(shape(color));
        b.setClickable(true);
        b.setFocusable(true);
        b.setMinHeight(dp(46));
        return b;
    }

    private void continueWithoutUpdate() {
        if (continueStartup != null) {
            Runnable callback = continueStartup;
            continueStartup = null;
            callback.run();
        }
    }

    public void checkForUpdate(Runnable onNoUpdate) {
        continueStartup = onNoUpdate;

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(API).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(12000);
                connection.setRequestProperty("User-Agent", "WEZING-RUSSIA-Launcher");
                connection.setRequestProperty("Accept", "application/vnd.github+json");

                if (connection.getResponseCode() != 200) {
                    main.post(this::continueWithoutUpdate);
                    return;
                }

                StringBuilder response = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                }

                JSONObject release = new JSONObject(response.toString());
                String tag = release.optString("tag_name", "");
                String notes = release.optString("body", "");

                String currentVersion = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;

                main.post(() -> Toast.makeText(activity,
                    "Проверка обновления: найдено " + tag
                    + ", установлено " + currentVersion,
                    Toast.LENGTH_LONG).show());

                if (tag.isEmpty() || compareVersions(tag, currentVersion) <= 0) {
                    main.post(this::continueWithoutUpdate);
                    return;
                }

                JSONArray assets = release.optJSONArray("assets");
                String apk = null;
                long size = 0;
                String digest = null;

                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        if ("WEZING-RUSSIA.apk".equals(asset.optString("name"))) {
                            apk = asset.optString("browser_download_url");
                            size = asset.optLong("size", 0);
                            digest = asset.optString("digest", "");
                            break;
                        }
                    }
                }

                if (apk == null || apk.isEmpty()) {
                    main.post(this::continueWithoutUpdate);
                    return;
                }

                if (!isTrustedHttpsUrl(apk)) {
                    main.post(this::continueWithoutUpdate);
                    return;
                }

                downloadUrl = apk;
                releaseTag = tag;
                expectedSize = size;
                expectedSha256 = normalizeSha256(digest);

                String finalNotes = notes;
                main.post(() -> {
                    if (activity.isFinishing()) return;
                    showUpdateDialog(finalNotes);
                });

            } catch (Exception e) {
                android.util.Log.e("WEZING_UPDATE", "Update check failed", e);
                main.post(() -> {
                    Toast.makeText(activity,
                        "Ошибка проверки: " + e.getClass().getSimpleName(),
                        Toast.LENGTH_LONG).show();
                    continueWithoutUpdate();
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private int compareVersions(String remote, String current) {
        try {
            remote = remote.replaceFirst("^[vV]", "");
            current = current.replaceFirst("^[vV]", "");
            String[] a = remote.split("\\.");
            String[] b = current.split("\\.");

            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? Integer.parseInt(a[i]) : 0;
                int y = i < b.length ? Integer.parseInt(b[i]) : 0;
                if (x != y) return Integer.compare(x, y);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private void showUpdateDialog(String notes) {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(20, 12, 20, 10);
        layout.setBackgroundColor(DARK);

        TextView title = label("ДОСТУПНО ОБНОВЛЕНИЕ", 18, RED, true);
        layout.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView version = label("НОВАЯ ВЕРСИЯ " + releaseTag, 13, WHITE, true);
        version.setPadding(0, 12, 0, 12);
        layout.addView(version);

        TextView message = label(
            "На данный момент уже обновили лаунчер. Обновите версию, чтобы пользоваться новыми возможностями.",
            14, WHITE, false
        );
        layout.addView(message);

        TextView changesTitle = label("ЧТО ДОБАВЛЕНО:", 14, RED, true);
        changesTitle.setGravity(Gravity.CENTER_VERTICAL);
        changesTitle.setPadding(0, 12, 0, 6);
        layout.addView(changesTitle);

        String changes = (notes == null || notes.trim().isEmpty())
            ? "Список изменений пока не указан."
            : notes.trim();

        TextView changesText = label(changes, 12, WHITE, false);
        changesText.setGravity(Gravity.CENTER_VERTICAL);
        changesText.setPadding(12, 10, 12, 10);
        changesText.setBackground(shape(Color.rgb(28, 28, 33)));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(changesText);
        layout.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView update = makeButton("ОБНОВИТЬ", RED);
        TextView exit = makeButton("НЕТ, ВЫЙТИ", Color.rgb(75, 75, 80));

        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(0, 16, 0, 0);
        buttons.addView(update, new LinearLayout.LayoutParams(0, dp(46), 1));
        LinearLayout.LayoutParams exitParams =
            new LinearLayout.LayoutParams(0, dp(46), 1);
        exitParams.leftMargin = 10;
        buttons.addView(exit, exitParams);
        layout.addView(buttons);

        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setView(layout)
            .setCancelable(false)
            .create();

        update.setOnClickListener(v -> {
            dialog.dismiss();
            beginDownload();
        });

        exit.setOnClickListener(v -> {
            dialog.dismiss();
            showMandatoryWarning();
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(DARK));
            dialog.getWindow().setLayout(
                (int)(activity.getResources().getDisplayMetrics().widthPixels * 0.92),
                (int)(activity.getResources().getDisplayMetrics().heightPixels * 0.90)
            );
        }
    }

    private void showMandatoryWarning() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 22, 24, 18);
        layout.setBackgroundColor(DARK);

        layout.addView(label("ВНИМАНИЕ!", 20, RED, true));
        TextView message = label(
            "Если вы не скачаете новую версию лаунчера, ваш лаунчер перестанет работать.",
            15, WHITE, false
        );
        message.setPadding(0, 20, 0, 20);
        layout.addView(message);

        TextView update = makeButton("СКАЧАТЬ ОБНОВЛЕНИЕ", RED);
        TextView exit = makeButton("ВЫЙТИ ИЗ ЛАУНЧЕРА", Color.rgb(75, 75, 80));
        layout.addView(update, new LinearLayout.LayoutParams(-1, 52));
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, 52);
        ep.topMargin = 10;
        layout.addView(exit, ep);

        AlertDialog dialog = new AlertDialog.Builder(activity)
            .setView(layout).setCancelable(false).create();

        update.setOnClickListener(v -> {
            dialog.dismiss();
            beginDownload();
        });
        exit.setOnClickListener(v -> {
            dialog.dismiss();
            activity.finishAffinity();
            if (Build.VERSION.SDK_INT >= 21) activity.finishAndRemoveTask();
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(DARK));
        }
    }

    private void beginDownload() {
        if (Build.VERSION.SDK_INT >= 26 &&
            !activity.getPackageManager().canRequestPackageInstalls()) {
            waitingForPermission = true;
            try {
                Intent intent = new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.getPackageName())
                );
                activity.startActivity(intent);
            } catch (Exception e) {
                waitingForPermission = false;
                Toast.makeText(activity, "Не удалось открыть настройки установки",
                    Toast.LENGTH_LONG).show();
            }
            return;
        }
        downloadApk();
    }

    public void onResume() {
        if (!waitingForPermission) return;

        if (Build.VERSION.SDK_INT >= 26 &&
            activity.getPackageManager().canRequestPackageInstalls()) {
            waitingForPermission = false;
            downloadApk();
        } else {
            waitingForPermission = false;
            Toast.makeText(activity, "Разрешите установку приложений для обновления",
                Toast.LENGTH_LONG).show();
        }
    }

    private String mb(long bytes) {
        return String.format(Locale.US, "%.1f МБ", bytes / 1048576.0);
    }


    private boolean isTrustedHttpsUrl(String address) {
        try {
            URL url = new URL(address);
            String host = url.getHost().toLowerCase(Locale.US);
            int port = url.getPort();

            return "https".equalsIgnoreCase(url.getProtocol())
                && url.getUserInfo() == null
                && (port == -1 || port == 443)
                && (
                    host.equals("github.com")
                    || host.equals("objects.githubusercontent.com")
                    || host.equals("release-assets.githubusercontent.com")
                );
        } catch (Exception e) {
            return false;
        }
    }

    private String normalizeSha256(String digest) throws IOException {
        if (digest == null || digest.trim().isEmpty()) return null;

        String value = digest.trim().toLowerCase(Locale.US);
        if (value.startsWith("sha256:")) {
            value = value.substring(7);
        }

        if (!value.matches("[0-9a-f]{64}")) {
            throw new IOException("Некорректный SHA-256 в релизе");
        }
        return value;
    }

    private HttpURLConnection openTrustedDownloadConnection(String address)
            throws IOException {
        URL current = new URL(address);

        for (int redirects = 0; redirects <= 5; redirects++) {
            if (!isTrustedHttpsUrl(current.toString())) {
                throw new IOException("Недоверенный адрес загрузки");
            }

            HttpURLConnection connection =
                (HttpURLConnection) current.openConnection();

            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty(
                "User-Agent", "WEZING-RUSSIA-Launcher"
            );
            connection.setInstanceFollowRedirects(false);

            int code = connection.getResponseCode();
            if (code == 200) return connection;

            if (code == 301 || code == 302 || code == 303
                    || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();

                if (location == null || location.trim().isEmpty()) {
                    throw new IOException("Пустой адрес перенаправления");
                }

                current = new URL(current, location);
                continue;
            }

            connection.disconnect();
            throw new IOException("HTTP " + code);
        }

        throw new IOException("Слишком много перенаправлений");
    }

    private String sha256ToHex(byte[] hash) {
        StringBuilder result = new StringBuilder();
        for (byte b : hash) {
            result.append(String.format(Locale.US, "%02x", b & 0xff));
        }
        return result.toString();
    }

    private void downloadApk() {
        if (downloading || downloadUrl == null) return;
        downloading = true;

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(28, 24, 28, 24);
        layout.setBackgroundColor(DARK);

        progressText = label("Подготовка загрузки...", 15, WHITE, true);
        layout.addView(progressText);

        progressBar = new ProgressBar(activity, null,
            android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 12);
        bp.topMargin = 18;
        layout.addView(progressBar, bp);

        progressDialog = new AlertDialog.Builder(activity)
            .setTitle("ЗАГРУЗКА ОБНОВЛЕНИЯ")
            .setView(layout)
            .setCancelable(false)
            .create();
        progressDialog.show();
        if (progressDialog.getWindow() != null) {
            progressDialog.getWindow().setBackgroundDrawable(shape(DARK));
        }

        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                File directory = activity.getExternalFilesDir(
                    Environment.DIRECTORY_DOWNLOADS);
                if (directory == null) directory = activity.getFilesDir();
                if (!directory.exists()) directory.mkdirs();

                File apk = new File(directory, "WEZING-RUSSIA-update.apk");
                connection = openTrustedDownloadConnection(downloadUrl);

                int responseCode = connection.getResponseCode();
                if (responseCode != 200)
                    throw new IOException("HTTP " + responseCode);

                long total = connection.getContentLengthLong();
                if (total <= 0) total = expectedSize;
                final long totalBytes = total;
                long downloaded = 0;
                MessageDigest sha256 = expectedSha256 == null
                    ? null : MessageDigest.getInstance("SHA-256");

                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(apk)) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                        if (sha256 != null) sha256.update(buffer, 0, count);
                        downloaded += count;

                        final long current = downloaded;
                        final int percent = totalBytes > 0
                            ? (int)(current * 100 / totalBytes) : 0;

                        main.post(() -> {
                            if (progressBar != null && totalBytes > 0)
                                progressBar.setProgress(percent);

                            String totalText = totalBytes > 0
                                ? mb(totalBytes) : "размер неизвестен";
                            String percentText = totalBytes > 0
                                ? percent + "%" : "загрузка";
                            if (progressText != null) {
                                progressText.setText(
                                    "Скачано: " + mb(current) + " / " +
                                    totalText + "\n" + percentText
                                );
                            }
                        });
                    }
                }

                if (apk.length() < 100000)
                    throw new IOException("APK повреждён или слишком мал");

                if (expectedSize > 0 && apk.length() != expectedSize) {
                    throw new IOException("Размер APK не совпадает с релизом");
                }

                if (sha256 != null) {
                    String actualHash = sha256ToHex(sha256.digest());
                    if (!actualHash.equalsIgnoreCase(expectedSha256)) {
                        throw new IOException("SHA-256 APK не совпадает");
                    }
                }

                main.post(() -> {
                    if (progressDialog != null && progressDialog.isShowing())
                        progressDialog.dismiss();
                    downloading = false;
                    installApk(apk);
                });

            } catch (Exception e) {
                main.post(() -> {
                    downloading = false;
                    if (progressDialog != null && progressDialog.isShowing())
                        progressDialog.dismiss();

                    new AlertDialog.Builder(activity)
                        .setTitle("ОШИБКА ЗАГРУЗКИ")
                        .setMessage("Не удалось скачать обновление. Проверьте интернет и попробуйте ещё раз.")
                        .setPositiveButton("ПОВТОРИТЬ", (d, w) -> downloadApk())
                        .setNegativeButton("ВЫЙТИ", (d, w) -> activity.finishAffinity())
                        .setCancelable(false)
                        .show();
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        }).start();
    }

    private void installApk(File apk) {
        try {
            PackageInstaller installer =
                activity.getPackageManager().getPackageInstaller();

            PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(activity.getPackageName());

            int sessionId = installer.createSession(params);
            PackageInstaller.Session session = installer.openSession(sessionId);

            try {
                try (InputStream input = new FileInputStream(apk);
                     OutputStream output = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = input.read(buffer)) != -1)
                        output.write(buffer, 0, count);
                    session.fsync(output);
                }

                Intent callback = new Intent(activity, UpdateInstallReceiver.class);
                callback.setAction(activity.getPackageName() + ".UPDATE_STATUS");

                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;

                PendingIntent pending = PendingIntent.getBroadcast(
                    activity, sessionId, callback, flags);
                session.commit(pending.getIntentSender());
            } finally {
                session.close();
            }
        } catch (Exception e) {
            new AlertDialog.Builder(activity)
                .setTitle("ОШИБКА УСТАНОВКИ")
                .setMessage("Не удалось запустить установку. Проверьте разрешение на установку приложений.")
                .setPositiveButton("ОК", null)
                .show();
        }
    }
}
