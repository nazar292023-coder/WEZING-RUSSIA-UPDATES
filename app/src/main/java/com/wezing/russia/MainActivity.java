package com.wezing.russia;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
    private UpdateManager updateManager;
    private String serverName = "🎄ZERO";
    private String serverIp = "54.38.117.79";
    private int serverPort = 1525;
    private int serverMaxPlayers = 150;
    private boolean updateCheckStarted = false;

    private Runnable internetRetry;


    private static final int WHITE = Color.WHITE;
    private static final int RED = Color.rgb(210, 25, 38);
    private static final int GOLD = Color.rgb(255, 190, 65);

    private SharedPreferences prefs;
    private MediaPlayer menuPlayer;
    private android.media.SoundPool clickSoundPool;
    private int clickSoundId;
    private boolean clickSoundLoaded = false;
    private String activeMusicSeason = "";
    private EditText nicknameField;
    private TextView onlineInfo;
    private TextView serverMenuOnlineInfo;

    private final Runnable serverStatusRefresh = new Runnable() {
        @Override
        public void run() {
            queryServerStatus();
            handler.postDelayed(this, 15000);
        }
    };
    private final Handler handler = new Handler();
    private boolean loading = true;

    private android.net.ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkCallbackRegistered = false;

    private final Runnable networkLossCheck = () -> {
        if (!loading && !isFinishing() && !hasInternetConnection()) {
            handler.removeCallbacks(serverStatusRefresh);
            showLoadingScreen();
        }
    };

    private void registerInternetMonitor() {
        if (networkCallbackRegistered || android.os.Build.VERSION.SDK_INT < 23) {
            return;
        }

        android.net.ConnectivityManager cm =
                (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        if (cm == null) return;

        networkCallback = new android.net.ConnectivityManager.NetworkCallback() {
            @Override
            public void onLost(android.net.Network network) {
                handler.removeCallbacks(networkLossCheck);
                handler.postDelayed(networkLossCheck, 700);
            }

            @Override
            public void onAvailable(android.net.Network network) {
                android.net.ConnectivityManager cm =
                        (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                android.net.NetworkCapabilities caps =
                        cm != null ? cm.getNetworkCapabilities(network) : null;

                handler.removeCallbacks(networkLossCheck);
                if (caps != null
                        && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                    return;
                }
                handler.postDelayed(networkLossCheck, 700);
            }

            @Override
            public void onCapabilitiesChanged(
                    android.net.Network network,
                    android.net.NetworkCapabilities capabilities) {

                boolean usable =
                        capabilities.hasCapability(
                                android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && capabilities.hasCapability(
                                android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);

                handler.removeCallbacks(networkLossCheck);
                if (!usable) {
                    handler.postDelayed(networkLossCheck, 700);
                }
            }
        };

        try {
            android.net.NetworkRequest request =
                    new android.net.NetworkRequest.Builder()
                            .addCapability(
                                    android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                            .build();

            cm.registerNetworkCallback(request, networkCallback);
            networkCallbackRegistered = true;
        } catch (Exception e) {
            networkCallback = null;
            networkCallbackRegistered = false;
        }
    }

    private void unregisterInternetMonitor() {
        if (!networkCallbackRegistered || networkCallback == null) return;

        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

            if (cm != null) {
                cm.unregisterNetworkCallback(networkCallback);
            }
        } catch (Exception ignored) {
        }

        networkCallback = null;
        networkCallbackRegistered = false;
        handler.removeCallbacks(networkLossCheck);
    }


    private int dp(float value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable panel(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), Color.argb(65, 255, 255, 255));
        return d;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setTextColor(WHITE);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setAllCaps(false);
        b.setBackground(panel(RED, 10));
        enableClickSound(b);
        return b;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(
                w < 0 ? w : dp(w), h < 0 ? h : dp(h));
    }

    private void openLink(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setData(android.net.Uri.parse(url));
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось открыть ссылку",
                    Toast.LENGTH_SHORT).show();
        }
    }


    private void initClickSound() {
        try {
            android.media.AudioAttributes attributes =
                    new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();

            clickSoundPool = new android.media.SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attributes)
                    .build();

            clickSoundPool.setOnLoadCompleteListener((pool, sampleId, status) -> {
                if (status == 0 && sampleId == clickSoundId) {
                    clickSoundLoaded = true;
                }
            });

            clickSoundId = clickSoundPool.load(this, R.raw.wezing_click, 1);
        } catch (Exception e) {
            clickSoundLoaded = false;
            e.printStackTrace();
        }
    }

    private void playClickSound() {
        try {
            if (prefs == null ||
                    !prefs.getBoolean("effects_enabled", true) ||
                    clickSoundPool == null ||
                    !clickSoundLoaded) {
                return;
            }

            float volume = prefs.getInt("effects_volume", 65) / 100f;
            volume = Math.max(0f, Math.min(1f, volume));

            if (volume > 0f) {
                clickSoundPool.play(
                        clickSoundId, volume, volume, 1, 0, 1f);
            }
        } catch (Exception ignored) {}
    }

    private void enableClickSound(View view) {
        if (view == null) return;
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    && v.isPressed()) {
                playClickSound();
            }
            return false;
        });
    }

    private void releaseClickSound() {
        try {
            clickSoundLoaded = false;
            if (clickSoundPool != null) {
                clickSoundPool.release();
                clickSoundPool = null;
            }
        } catch (Exception ignored) {}
    }

    private void startMusic() {
        if (!prefs.getBoolean("music_enabled", true)) {
            stopMusic();
            return;
        }

        try {
            int month = java.util.Calendar.getInstance()
                    .get(java.util.Calendar.MONTH);

            String[] monthNames = {
                "january", "february", "march", "april",
                "may", "june", "july", "august",
                "september", "october", "november", "december"
            };

            String musicKey = monthNames[month];

            if (menuPlayer == null ||
                    !musicKey.equals(activeMusicSeason)) {

                if (menuPlayer != null) {
                    menuPlayer.release();
                    menuPlayer = null;
                }

                int musicRes;

                switch (musicKey) {
                    case "january":
                        musicRes = R.raw.wezing_january_music;
                        break;
                    case "february":
                        musicRes = R.raw.wezing_february_music;
                        break;
                    case "march":
                        musicRes = R.raw.wezing_march_music;
                        break;
                    case "april":
                        musicRes = R.raw.wezing_april_music;
                        break;
                    case "may":
                        musicRes = R.raw.wezing_may_music;
                        break;
                    case "june":
                        musicRes = R.raw.wezing_june_music;
                        break;
                    case "july":
                        musicRes = R.raw.wezing_july_music;
                        break;
                    case "august":
                        musicRes = R.raw.wezing_august_music;
                        break;
                    case "september":
                        musicRes = R.raw.wezing_september_music;
                        break;
                    case "october":
                        musicRes = R.raw.wezing_october_music;
                        break;
                    case "november":
                        musicRes = R.raw.wezing_november_music;
                        break;
                    case "december":
                        musicRes = R.raw.wezing_december_music;
                        break;
                    case "spring":
                        musicRes = R.raw.wezing_spring_music;
                        break;
                    case "summer":
                        musicRes = R.raw.wezing_summer_music;
                        break;
                    case "autumn":
                        musicRes = R.raw.wezing_autumn_music;
                        break;
                    default:
                        musicRes = R.raw.wezing_winter_music;
                        break;
                }

                menuPlayer = MediaPlayer.create(this, musicRes);
                if (menuPlayer == null) return;

                activeMusicSeason = musicKey;
                menuPlayer.setLooping(true);
            }

            float volume = prefs.getInt("music", 70) / 100f;
            menuPlayer.setVolume(volume, volume);

            if (!menuPlayer.isPlaying()) {
                menuPlayer.start();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void stopMusic() {
        try {
            if (menuPlayer != null && menuPlayer.isPlaying()) menuPlayer.pause();
        } catch (Exception ignored) {}
    }

    private void releaseMusic() {
        try {
            if (menuPlayer != null) {
                menuPlayer.release();
                menuPlayer = null;
            }
        } catch (Exception ignored) {}
    }



    private void showSettings() {
        LinearLayout root = column();
        root.setPadding(dp(16), dp(10), dp(16), dp(12));
        root.setBackground(panel(Color.rgb(17, 19, 27), 14));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text("WEZING RUSSIA — НАСТРОЙКИ",
                19, WHITE, true);
        title.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        header.addView(title,
                new LinearLayout.LayoutParams(0, dp(48), 1));

        TextView close = text("✕", 25, RED, true);
        close.setBackground(panel(Color.rgb(38, 20, 27), 9));
        header.addView(close, lp(48, 42));
        root.addView(header);

        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabScroll.addView(tabs);
        root.addView(tabScroll, lp(-1, 48));

        View line = new View(this);
        line.setBackgroundColor(Color.argb(90, 255, 255, 255));
        root.addView(line, lp(-1, 1));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout body = column();
        body.setPadding(dp(8), dp(12), dp(8), dp(12));
        scroll.addView(body);

        root.addView(scroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        View bottomLine = new View(this);
        bottomLine.setBackgroundColor(Color.argb(90, 255, 255, 255));
        root.addView(bottomLine, lp(-1, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER);
        bottom.setOrientation(LinearLayout.HORIZONTAL);

        Button reset = button("СБРОСИТЬ НАСТРОЙКИ");
        reset.setTextSize(11);
        bottom.addView(reset,
                new LinearLayout.LayoutParams(0, dp(44), 1));

        Button done = button("СОХРАНИТЬ");
        done.setTextSize(11);
        bottom.addView(done,
                new LinearLayout.LayoutParams(0, dp(44), 1));

        root.addView(bottom, lp(-1, 50));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(root)
                .create();

        String[] tabNames = {
                "УПРАВЛЕНИЕ", "ЗВУК",
                "НАСТРОЙКИ ГРАФИКИ", "РАСПОЛОЖЕНИЕ КНОПОК"
        };

        String[] tabKeys = {
                "control", "sound", "graphics", "buttons"
        };

        final TextView[] tabViews = new TextView[4];

        for (int i = 0; i < tabNames.length; i++) {
            final int index = i;
            TextView tab = text(tabNames[i], 10, WHITE, true);
            tab.setPadding(dp(12), 0, dp(12), 0);
            tab.setBackground(panel(Color.rgb(35, 37, 46), 7));
            LinearLayout.LayoutParams tabParams =
                    new LinearLayout.LayoutParams(-2, dp(39));
            tabParams.setMargins(dp(3), dp(4), dp(3), dp(4));
            tabs.addView(tab, tabParams);
            tabViews[i] = tab;

            enableClickSound(tab);

            tab.setOnClickListener(v -> {
                for (TextView item : tabViews) {
                    item.setBackground(panel(
                            Color.rgb(35, 37, 46), 7));
                    item.setTextColor(WHITE);
                }

                tabViews[index].setBackground(panel(RED, 7));
                tabViews[index].setTextColor(WHITE);
                renderSettingsTab(body, tabKeys[index]);
                scroll.scrollTo(0, 0);
            });
        }

        tabViews[0].performClick();

        enableClickSound(close);

        close.setOnClickListener(v -> dialog.dismiss());
        enableClickSound(done);
        done.setOnClickListener(v -> {
            Toast.makeText(this, "Настройки сохранены",
                    Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        });

        enableClickSound(reset);

        reset.setOnClickListener(v -> {
            prefs.edit()
                    .putInt("graphics", 2)
                    .putBoolean("fps", false)
                    .putInt("control_type", 0)
                    .putInt("sensitivity", 50)
                    .putBoolean("music_enabled", true)
                    .putInt("music", 70)
                    .putBoolean("effects_enabled", true)
                    .putInt("interface_style", 1)
                    .putInt("chat_style", 1)
                    .putBoolean("reflection", false)
                    .putInt("draw_distance", 2)
                    .putInt("vegetation", 0)
                    .putInt("fps_limit", 60)
                    .putBoolean("ssaa", false)
                    .apply();

            Toast.makeText(this, "Настройки сброшены",
                    Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            showSettings();
        });

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
            dialog.getWindow().setLayout(
                    getResources().getDisplayMetrics().widthPixels * 9 / 10,
                    getResources().getDisplayMetrics().heightPixels * 9 / 10);
        }
    }

    private void settingsLabel(LinearLayout body, String name) {
        TextView label = text(name, 13, RED, true);
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        body.addView(label, lp(-1, 35));
    }

    private void settingsToggle(LinearLayout body,
                                String name, String key, boolean def) {
        CheckBox check = new CheckBox(this);
        check.setText(name);
        check.setTextColor(WHITE);
        check.setTextSize(13);
        check.setButtonTintList(ColorStateList.valueOf(RED));
        check.setChecked(prefs.getBoolean(key, def));
        check.setOnCheckedChangeListener((b, value) ->
                prefs.edit().putBoolean(key, value).apply());
        body.addView(check, lp(-1, 43));
    }

    private void settingsSlider(LinearLayout body,
                               String name, String key,
                               int max, int def, String suffix) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView label = text(name, 12, WHITE, false);
        label.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        row.addView(label,
                new LinearLayout.LayoutParams(0, dp(32), 1));

        TextView value = text("", 12, WHITE, true);
        row.addView(value, lp(65, 32));
        body.addView(row);

        SeekBar seek = new SeekBar(this);
        seek.setMax(max);
        seek.setProgress(Math.min(max,
                Math.max(0, prefs.getInt(key, def))));
        seek.setProgressTintList(ColorStateList.valueOf(RED));
        seek.setThumbTintList(ColorStateList.valueOf(WHITE));

        value.setText(seek.getProgress() + suffix);
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(
                    SeekBar bar, int progress, boolean fromUser) {
                value.setText(progress + suffix);
                if (fromUser) {
                    prefs.edit().putInt(key, progress).apply();
                }
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });

        body.addView(seek, lp(-1, 38));
    }

    private void settingsChoice(LinearLayout body, String name,
                                String key, String[] values, int def) {
        settingsLabel(body, name);

        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);

        int selected = Math.max(0, Math.min(
                values.length - 1, prefs.getInt(key, def)));
        spinner.setSelection(selected);

        spinner.setOnItemSelectedListener(
                new android.widget.AdapterView.OnItemSelectedListener() {
            public void onItemSelected(
                    android.widget.AdapterView<?> parent,
                    View view, int position, long id) {
                prefs.edit().putInt(key, position).apply();
            }
            public void onNothingSelected(
                    android.widget.AdapterView<?> parent) {}
        });

        body.addView(spinner, lp(-1, 42));
    }

    private void renderSettingsTab(LinearLayout body, String tab) {
        body.removeAllViews();

        if ("control".equals(tab)) {
            settingsLabel(body, "УПРАВЛЕНИЕ");
            settingsChoice(body, "Тип управления",
                    "control_type",
                    new String[]{"Классическое", "Удобное", "Компактное"}, 0);
            settingsSlider(body, "Чувствительность",
                    "sensitivity", 100, 50, "%");
            settingsToggle(body, "Показывать FPS", "fps", false);
            settingsChoice(body, "Стиль интерфейса",
                    "interface_style",
                    new String[]{"Старый", "Новый"}, 1);
            settingsChoice(body, "Стиль чата",
                    "chat_style",
                    new String[]{"Старый", "Новый"}, 1);
        }

        if ("sound".equals(tab)) {
            settingsLabel(body, "ЗВУК");
            settingsToggle(body, "Музыка в главном меню",
                    "music_enabled", true);
            settingsSlider(body, "Громкость музыки",
                    "music", 100, 70, "%");
            settingsToggle(body, "Звуковые эффекты",
                    "effects_enabled", true);
            settingsSlider(body, "Громкость эффектов",
                    "effects_volume", 100, 65, "%");
            TextView note = text(
                    "Музыка автоматически выбирается по календарю.",
                    11, Color.LTGRAY, false);
            body.addView(note, lp(-1, 40));
        }

        if ("graphics".equals(tab)) {
            settingsLabel(body, "НАСТРОЙКИ ГРАФИКИ");
            settingsToggle(body, "Качество отражений",
                    "reflection", false);
            settingsChoice(body, "Дальность прорисовки",
                    "draw_distance",
                    new String[]{"Низкая", "Средняя", "Высокая",
                            "Максимальная"}, 2);
            settingsChoice(body, "Качество растительности",
                    "vegetation",
                    new String[]{"Низкое", "Среднее", "Высокое"}, 0);
            settingsChoice(body, "Максимальный FPS",
                    "fps_limit",
                    new String[]{"30", "45", "60", "90", "120"}, 2);
            settingsToggle(body, "SSAA", "ssaa", false);
        }

        if ("buttons".equals(tab)) {
            settingsLabel(body, "РАСПОЛОЖЕНИЕ КНОПОК");
            settingsChoice(body, "Схема расположения",
                    "control_type",
                    new String[]{"Классическое", "Удобное", "Компактное"}, 0);

            TextView note = text(
                    "Выбранная схема сохранится в лаунчере. "
                    + "Применение расположения непосредственно в игре "
                    + "потребует подключения игрового клиента.",
                    12, Color.LTGRAY, false);
            note.setGravity(Gravity.CENTER);
            body.addView(note, lp(-1, 90));
        }
    }

    private void buildMainUi() {
        FrameLayout root = new FrameLayout(this);
        try {
            applyLauncherBackground(root, "winter".equals(getSelectedSeason()));
        } catch (Exception e) {
            root.setBackgroundColor(Color.rgb(10, 15, 25));
        }

        View shade = new View(this);
        shade.setBackgroundColor(Color.argb(105, 5, 8, 16));
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout page = column();
        page.setPadding(dp(13), dp(9), dp(13), dp(9));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        // ВЕРХНЯЯ ПАНЕЛЬ
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(10), dp(4), dp(8), dp(4));
        top.setBackgroundColor(Color.TRANSPARENT);

        TextView logoW = text("W", 25, Color.rgb(235, 35, 55), true);
        logoW.setGravity(Gravity.CENTER);
        top.addView(logoW, lp(30, 35));

        LinearLayout brand = column();
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(text("WEZING RUSSIA", 17, WHITE, true), lp(-1, 23));
        brand.addView(text("ROLE PLAY  •  WINTER SEASON",
                8, GOLD, true), lp(-1, 15));
        top.addView(brand, new LinearLayout.LayoutParams(
                dp(155), dp(42)));

        nicknameField = new EditText(this);
        nicknameField.setSingleLine(true);
        nicknameField.setTextSize(11);
        nicknameField.setTextColor(Color.WHITE);
        nicknameField.setHintTextColor(Color.LTGRAY);
        nicknameField.setHint("Введите никнейм");
        nicknameField.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        );
        nicknameField.setFilters(new android.text.InputFilter[] {
                new android.text.InputFilter.LengthFilter(41)
        });
        nicknameField.setText(prefs.getString("nickname", ""));
        nicknameField.setBackground(panel(Color.rgb(25, 28, 38), 8));
        nicknameField.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout.LayoutParams nickParams =
                new LinearLayout.LayoutParams(dp(125), dp(32));
        nickParams.leftMargin = dp(8);
        nickParams.rightMargin = dp(5);
        top.addView(nicknameField, nickParams);

        TextView nicknameHint = text(
                "← Введите свой игровой никнейм, под которым будете играть",
                8, GOLD, true);
        nicknameHint.setGravity(Gravity.CENTER_VERTICAL);
        nicknameHint.setMaxLines(2);

        LinearLayout.LayoutParams hintParams =
                new LinearLayout.LayoutParams(dp(125), dp(36));
        hintParams.rightMargin = dp(8);
        top.addView(nicknameHint, hintParams);

        nicknameField.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().matches(".*[А-Яа-яЁё].*")) {
                    nicknameField.setError(
                            "Напишите ваш игровой никнейм на английском"
                    );
                } else {
                    nicknameField.setError(null);
                }
            }
            public void afterTextChanged(android.text.Editable e) {}
        });

        android.widget.ImageButton telegram =
                new android.widget.ImageButton(this);
        telegram.setImageResource(R.drawable.social_telegram);
        telegram.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        telegram.setPadding(dp(6), dp(6), dp(6), dp(6));
        telegram.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams telegramParams = lp(31, 31);
        telegramParams.leftMargin = dp(3);
        top.addView(telegram, telegramParams);
        enableClickSound(telegram);
        telegram.setOnClickListener(v ->
                openLink("https://t.me/WezingRussia_crmp"));

        android.widget.ImageButton discord =
                new android.widget.ImageButton(this);
        discord.setImageResource(R.drawable.social_discord);

        discord.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        discord.setPadding(dp(6), dp(6), dp(6), dp(6));
        discord.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams discordParams = lp(31, 31);
        discordParams.leftMargin = dp(8);
        top.addView(discord, discordParams);
        enableClickSound(discord);
        discord.setOnClickListener(v ->
                Toast.makeText(this, "Нас пока нет в Discord",
                        Toast.LENGTH_SHORT).show());

        android.widget.ImageButton vk =
                new android.widget.ImageButton(this);
        vk.setImageResource(R.drawable.social_vk);
        vk.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        vk.setPadding(dp(6), dp(6), dp(6), dp(6));
        vk.setBackgroundColor(Color.TRANSPARENT);
        LinearLayout.LayoutParams vkParams = lp(31, 31);
        vkParams.leftMargin = dp(8);
        top.addView(vk, vkParams);
        enableClickSound(vk);
        vk.setOnClickListener(v ->
                Toast.makeText(this, "Нас пока нет во ВКонтакте",
                        Toast.LENGTH_SHORT).show());

        TextView seasonButton = text("🌤 СЕЗОН", 9, GOLD, true);
        seasonButton.setBackground(panel(Color.argb(150, 30, 35, 48), 8));
        LinearLayout.LayoutParams seasonParams = lp(58, 31);
        seasonParams.leftMargin = dp(8);
        top.addView(seasonButton, seasonParams);
        enableClickSound(seasonButton);
        seasonButton.setOnClickListener(v -> showSeasonMenu());

        android.widget.ImageButton settings =
                new android.widget.ImageButton(this);
        settings.setImageResource(R.drawable.ic_settings);
        settings.setColorFilter(Color.WHITE);
        settings.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        settings.setPadding(dp(2), dp(2), dp(2), dp(2));
        settings.setBackground(panel(Color.argb(150, 42, 49, 65), 9));
        LinearLayout.LayoutParams settingsParams = lp(31, 31);
        settingsParams.leftMargin = dp(8);
        top.addView(settings, settingsParams);
        enableClickSound(settings);
        settings.setOnClickListener(v -> showSettings());

        page.addView(top, lp(-1, 51));

        // ОСНОВНАЯ ЧАСТЬ
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams bodyParams = lp(-1, 0);
        bodyParams.weight = 1;
        bodyParams.topMargin = dp(9);
        bodyParams.bottomMargin = dp(5);
        page.addView(body, bodyParams);

        // ВЫБОР СЕРВЕРА СЛЕВА
        LinearLayout serverPanel = column();
        serverPanel.setGravity(Gravity.CENTER);
        serverPanel.setPadding(dp(8), dp(8), dp(8), dp(8));
        serverPanel.setBackgroundColor(Color.TRANSPARENT);

        Button chooseServer = button("ВЫБРАТЬ СЕРВЕР");
        chooseServer.setTextSize(6.5f);
        chooseServer.setMinWidth(0);
        chooseServer.setMinimumWidth(0);
        chooseServer.setMinHeight(0);
        chooseServer.setMinimumHeight(0);
        chooseServer.setPadding(0, 0, 0, 0);
        chooseServer.setTextColor(Color.rgb(25, 22, 10));
        chooseServer.setBackground(
                panel(Color.rgb(255, 195, 45), 9));

        LinearLayout.LayoutParams chooseParams = lp(dp(28), dp(14));
        chooseParams.gravity = Gravity.CENTER;
        serverPanel.addView(chooseServer, chooseParams);
        enableClickSound(chooseServer);
        chooseServer.setOnClickListener(v -> showServerMenu());

        Button supportButton = button("ПОДДЕРЖКА");
        supportButton.setTextSize(8);
        supportButton.setTextColor(Color.WHITE);
        supportButton.setMinWidth(0);
        supportButton.setMinimumWidth(0);
        supportButton.setMinHeight(0);
        supportButton.setMinimumHeight(0);
        supportButton.setPadding(0, 0, 0, 0);
        supportButton.setBackground(
                panel(Color.rgb(180, 28, 42), 9));
        supportButton.setContentDescription("Поддержка");

        LinearLayout.LayoutParams supportParams =
                new LinearLayout.LayoutParams(dp(100), dp(32));
        supportParams.gravity = Gravity.CENTER;
        supportParams.topMargin = dp(7);
        serverPanel.addView(supportButton, supportParams);
        enableClickSound(supportButton);
        supportButton.setOnClickListener(v -> showSupportDialog());


        if (!hasInternetConnection()) {
            TextView offline = text(
                    "⚠ НЕТ ИНТЕРНЕТА", 9,
                    Color.rgb(255, 105, 90), true);
            offline.setGravity(Gravity.CENTER);
            serverPanel.addView(offline, lp(-1, 25));
        }

        body.addView(serverPanel,
                new LinearLayout.LayoutParams(dp(145), -1));

        View centerSpace = new View(this);
        body.addView(centerSpace,
                new LinearLayout.LayoutParams(0, -1, 1));

        // КАРТОЧКА СЕРВЕРА И КНОПКА ИГРЫ СПРАВА
        LinearLayout right = column();
        right.setGravity(Gravity.BOTTOM);

        if ("01WEZING".equals(
                prefs.getString("selected_server", ""))) {
            prefs.edit().putString("selected_server", "🎄ZERO").apply();
        }

        LinearLayout serverCard = column();
        serverCard.setGravity(Gravity.CENTER);
        serverCard.setPadding(dp(9), dp(8), dp(9), dp(8));
        serverCard.setBackgroundColor(Color.TRANSPARENT);

        serverCard.addView(text(
                "ВАШ СЕРВЕР", 11, GOLD, true), lp(-1, 24));

        TextView server = text(
                prefs.getString("selected_server", serverName),
                18, Color.rgb(25, 22, 10), true);
        server.setGravity(Gravity.CENTER);
        server.setBackground(panel(Color.rgb(255, 195, 45), 10));
        serverCard.addView(server, lp(-1, 42));

        TextView serverInfo = text(
                "ОСНОВНОЙ СЕРВЕР", 9, Color.LTGRAY, true);
        serverInfo.setGravity(Gravity.CENTER);
        serverCard.addView(serverInfo, lp(-1, 25));

        onlineInfo = text(
                "ПРОВЕРКА СЕРВЕРА...", 10, Color.LTGRAY, true);
        onlineInfo.setGravity(Gravity.CENTER);
        serverCard.addView(onlineInfo, lp(-1, 25));

        right.addView(serverCard, lp(-1, 125));
        View rightSpace = new View(this);
        right.addView(rightSpace,
                new LinearLayout.LayoutParams(1, 0, 1));

        Button play = button("▶  ИГРАТЬ");
        play.setTextSize(12);
        play.setTextColor(Color.rgb(25, 22, 10));
        play.setBackground(panel(Color.rgb(255, 195, 45), 10));
        right.addView(play, lp(-1, 38));

        enableClickSound(play);

        play.setOnClickListener(v -> {
            if (!hasInternetConnection()) {
                Toast.makeText(this,
                        "Нет подключения к интернету. Проверьте сеть.",
                        Toast.LENGTH_LONG).show();
                scheduleInternetRetry();
                return;
            }

            String nickname = nicknameField.getText()
                    .toString().trim();

            if (!nickname.matches(
                    "[A-Za-z]{2,20}_[A-Za-z]{2,20}")) {
                nicknameField.setError(
                        "Напишите ваш игровой никнейм на английском");
                return;
            }

            prefs.edit().putString("nickname", nickname).apply();

            AlertDialog loadingDialog =
                    new AlertDialog.Builder(this).create();

            LinearLayout loadingLayout = column();
            loadingLayout.setGravity(Gravity.CENTER);
            loadingLayout.setPadding(
                    dp(24), dp(24), dp(24), dp(24));
            loadingLayout.setBackground(new android.graphics.drawable.ColorDrawable(Color.rgb(10, 5, 10)));

            TextView loadingTitle = text(
                    "WEZING RUSSIA", 21, WHITE, true);
            loadingTitle.setGravity(Gravity.CENTER);
            loadingLayout.addView(
                    loadingTitle, lp(-1, 45));

            TextView loadingStatus = text(
                    "Подготовка к запуску...",
                    12, GOLD, true);
            loadingStatus.setGravity(Gravity.CENTER);
            loadingLayout.addView(
                    loadingStatus, lp(-1, 35));

            android.widget.ProgressBar progress =
                    new android.widget.ProgressBar(
                            this, null,
                            android.R.attr.progressBarStyleHorizontal);
            progress.setMax(100);
            progress.setProgress(0);
            loadingLayout.addView(
                    progress, lp(-1, 12));

            loadingDialog.setView(loadingLayout);
            loadingDialog.setCancelable(false);
            loadingDialog.show();

            android.os.Handler handler =
                    new android.os.Handler(
                            android.os.Looper.getMainLooper());

            final int[] value = {0};

            Runnable loadingTask = new Runnable() {
                @Override
                public void run() {
                    value[0] += 5;
                    progress.setProgress(value[0]);

                    if (value[0] < 100) {
                        loadingStatus.setText(
                                "Загрузка... " + value[0] + "%");
                        handler.postDelayed(this, 150);
                    } else {
                        loadingDialog.dismiss();

                        AlertDialog dialog = new AlertDialog.Builder(
                                MainActivity.this)
                                .setTitle("WEZING RUSSIA")
                                .setMessage(
                                        "К сожалению, к лаунчеру не подключён кэш.\n\n"
                                        + "Следите за новостями проекта.\n"
                                        + "Разработчик Keva_God сообщит вам об обновлении.")
                                .setPositiveButton("ПОНЯТНО", null)
                                .create();
        dialog.setOnShowListener(d -> {
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        });
        dialog.show();
                    }
                }
            };

            loadingStatus.setText("Загрузка... 0%");
            handler.postDelayed(loadingTask, 150);
        });

        body.addView(right,
                new LinearLayout.LayoutParams(dp(165), -1));

        if ("winter".equals(getSelectedSeason())) {
            root.addView(new SnowView(),
                    new FrameLayout.LayoutParams(-1, -1));
        }

        setContentView(root);
        startServerStatusMonitoring();
    }




    private void startServerStatusMonitoring() {
        handler.removeCallbacks(serverStatusRefresh);
        handler.post(serverStatusRefresh);
    }

    private void queryServerStatus() {
        new Thread(() -> {
            boolean online = false;
            int players = 0;
            int maxPlayers = serverMaxPlayers;

            try {
                byte[] ip = java.net.InetAddress
                        .getByName(serverIp).getAddress();

                byte[] packet = new byte[11];
                packet[0] = 'S';
                packet[1] = 'A';
                packet[2] = 'M';
                packet[3] = 'P';
                System.arraycopy(ip, 0, packet, 4, 4);
                packet[8] = (byte) (serverPort & 0xff);
                packet[9] = (byte) ((serverPort >> 8) & 0xff);
                packet[10] = 'i';

                try (java.net.DatagramSocket socket =
                             new java.net.DatagramSocket()) {
                    socket.setSoTimeout(3000);
                    socket.send(new java.net.DatagramPacket(
                            packet, packet.length,
                            java.net.InetAddress.getByName(serverIp),
                            serverPort));

                    byte[] buffer = new byte[2048];
                    java.net.DatagramPacket response =
                            new java.net.DatagramPacket(buffer, buffer.length);
                    socket.receive(response);

                    int length = response.getLength();
                    if (length >= 16
                            && buffer[0] == 'S'
                            && buffer[1] == 'A'
                            && buffer[2] == 'M'
                            && buffer[3] == 'P'
                            && buffer[10] == 'i') {
                        java.nio.ByteBuffer data =
                                java.nio.ByteBuffer.wrap(buffer, 12, 4)
                                        .order(java.nio.ByteOrder.LITTLE_ENDIAN);
                        players = data.getShort() & 0xffff;
                        maxPlayers = data.getShort() & 0xffff;
                        online = maxPlayers > 0;
                    }
                }
            } catch (Exception ignored) {
                online = false;
            }

            final boolean resultOnline = online;
            final int resultPlayers = players;
            final int resultMax = maxPlayers;

            handler.post(() -> {
                String status = resultOnline
                        ? "ОНЛАЙН: " + resultPlayers + "/" + resultMax
                        : "ОФЛАЙН";
                int color = resultOnline
                        ? Color.rgb(100, 230, 145)
                        : Color.rgb(230, 100, 100);

                if (onlineInfo != null) {
                    onlineInfo.setText(status);
                    onlineInfo.setTextColor(color);
                }

                if (serverMenuOnlineInfo != null) {
                    serverMenuOnlineInfo.setText(status);
                    serverMenuOnlineInfo.setTextColor(color);
                }
            });
        }, "WezingServerStatus").start();
    }

    private void onServerStatusScreenReady() {
        startServerStatusMonitoring();
    }

    // Выбор сезона сохраняется отдельно на телефоне игрока

    private void loadServerConfig() {
        try (java.io.InputStream input = getAssets().open("wezing/config/server.json")) {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) output.write(buffer, 0, length);

            org.json.JSONObject json = new org.json.JSONObject(output.toString("UTF-8"));
            String name = json.optString("name", "🎄ZERO").trim();
            String ip = json.optString("ip", "54.38.117.79").trim();
            int port = json.optInt("port", 1525);
            int max = json.optInt("maxPlayers", 150);

            boolean validIp = ip.matches("\\d{1,3}(\\.\\d{1,3}){3}");
            if (validIp) {
                for (String part : ip.split("\\.")) {
                    int value = Integer.parseInt(part);
                    if (value < 0 || value > 255) validIp = false;
                }
            }
            if (!name.isEmpty() && name.length() <= 30) serverName = name;
            if (validIp) serverIp = ip;
            if (port >= 1 && port <= 65535) serverPort = port;
            if (max >= 1 && max <= 10000) serverMaxPlayers = max;
        } catch (Exception e) {
            android.util.Log.e("WEZING", "Server config error", e);
        }
    }


private android.graphics.drawable.Drawable getLoadingBackgroundDrawable() {
    try {
        android.graphics.BitmapFactory.Options bounds =
                new android.graphics.BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;

        try (java.io.InputStream input =
                getAssets().open("wezing/backgrounds/loading.jpg")) {
            android.graphics.BitmapFactory.decodeStream(input, null, bounds);
        }

        int width = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        int height = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        int sample = 1;

        while (bounds.outWidth / (sample * 2) >= width
                && bounds.outHeight / (sample * 2) >= height) {
            sample *= 2;
        }

        android.graphics.BitmapFactory.Options options =
                new android.graphics.BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;

        android.graphics.Bitmap bitmap;
        try (java.io.InputStream input =
                getAssets().open("wezing/backgrounds/loading.jpg")) {
            bitmap = android.graphics.BitmapFactory.decodeStream(input, null, options);
        }

        if (bitmap != null) {
            return new android.graphics.drawable.BitmapDrawable(getResources(), bitmap);
        }
    } catch (Exception e) {
        android.util.Log.e("WEZING", "Loading background error", e);
    }

    return new android.graphics.drawable.ColorDrawable(Color.rgb(10, 5, 10));
}

private void applyLoadingBackground(FrameLayout root) {
    root.setBackground(getLoadingBackgroundDrawable());
}

private void applyLauncherBackground(FrameLayout root, boolean winter) {
        String asset = winter ? "wezing/backgrounds/winter.jpg"
                              : "wezing/backgrounds/main.jpg";
        int fallback = winter ? R.drawable.wezing_winter_fullscreen
                              : R.drawable.wezing_background;
        try {
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (java.io.InputStream input = getAssets().open(asset)) {
                android.graphics.BitmapFactory.decodeStream(input, null, bounds);
            }

            int width = Math.max(1, getResources().getDisplayMetrics().widthPixels);
            int height = Math.max(1, getResources().getDisplayMetrics().heightPixels);
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= width
                    && bounds.outHeight / (sample * 2) >= height) sample *= 2;

            android.graphics.BitmapFactory.Options options =
                    new android.graphics.BitmapFactory.Options();
            options.inSampleSize = sample;
            options.inPreferredConfig = android.graphics.Bitmap.Config.RGB_565;

            android.graphics.Bitmap bitmap;
            try (java.io.InputStream input = getAssets().open(asset)) {
                bitmap = android.graphics.BitmapFactory.decodeStream(input, null, options);
            }
            if (bitmap != null) {
                root.setBackground(new android.graphics.drawable.BitmapDrawable(
                        getResources(), bitmap));
            } else {
                root.setBackgroundResource(fallback);
            }
        } catch (Exception e) {
            root.setBackgroundResource(fallback);
            android.util.Log.e("WEZING", "Background asset error", e);
        }
    }

    private String getSelectedSeason() {
        String mode = prefs.getString("season_mode", "auto");

        if (!"auto".equals(mode)) return mode;

        int month = java.util.Calendar.getInstance()
                .get(java.util.Calendar.MONTH);

        if (month == 11 || month == 0 || month == 1) return "winter";
        if (month >= 2 && month <= 4) return "spring";
        if (month >= 5 && month <= 7) return "summer";
        return "autumn";
    }

    private void showSeasonMenu() {
        String[] names = {
                "🌐 Автоматически",
                "❄️ Зима",
                "🌸 Весна",
                "☀️ Лето",
                "🍂 Осень"
        };

        String[] values = {
                "auto", "winter", "spring", "summer", "autumn"
        };

        String current = prefs.getString("season_mode", "auto");
        int selected = 0;

        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) selected = i;
        }

        AlertDialog seasonDialog = new AlertDialog.Builder(this)
                .setTitle("ВЫБОР СЕЗОНА")
                .setSingleChoiceItems(names, selected, (dialog, which) -> {
                    prefs.edit()
                            .putString("season_mode", values[which])
                            .apply();

                    dialog.dismiss();
                    buildMainUi();
                    startMusic();

                    Toast.makeText(this,
                            "Сезон изменён: " + names[which],
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("ЗАКРЫТЬ", null)
                .create();

        seasonDialog.setOnShowListener(d ->
                enableClickSound(
                        seasonDialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                )
        );
        seasonDialog.show();
    }


    // Реалистичный снег: три слоя с разной глубиной
    private class SnowView extends View {
        private final android.graphics.Paint paint =
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final java.util.Random random = new java.util.Random();
        private final int count = 110;
        private final float[] x = new float[count];
        private final float[] y = new float[count];
        private final float[] size = new float[count];
        private final float[] speed = new float[count];
        private final float[] drift = new float[count];
        private final float[] phase = new float[count];
        private final int[] alpha = new int[count];
        private long frame = 0;

        public SnowView() {
            super(MainActivity.this);
            setClickable(false);
            setFocusable(false);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            for (int i = 0; i < count; i++) {
                x[i] = random.nextFloat() * w;
                y[i] = random.nextFloat() * h;

                int layer = i % 3;
                if (layer == 0) {
                    size[i] = dp(1.2f) + random.nextFloat() * dp(1.3f);
                    speed[i] = 0.7f + random.nextFloat() * 0.8f;
                    alpha[i] = 80 + random.nextInt(65);
                } else if (layer == 1) {
                    size[i] = dp(2) + random.nextFloat() * dp(2);
                    speed[i] = 1.2f + random.nextFloat() * 1.1f;
                    alpha[i] = 120 + random.nextInt(75);
                } else {
                    size[i] = dp(3) + random.nextFloat() * dp(3);
                    speed[i] = 2.0f + random.nextFloat() * 1.5f;
                    alpha[i] = 150 + random.nextInt(75);
                }

                drift[i] = -0.45f + random.nextFloat() * 0.9f;
                phase[i] = random.nextFloat() * 6.28f;
            }
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);

            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;

            frame++;
            for (int i = 0; i < count; i++) {
                float sway = (float) Math.sin(frame * 0.025f + phase[i]) * 0.65f;
                float drawX = x[i] + sway;

                paint.setColor(Color.WHITE);
                paint.setAlpha(alpha[i]);

                float radius = size[i] / 2f;
                canvas.drawCircle(drawX, y[i], radius, paint);

                if (size[i] >= dp(4)) {
                    paint.setAlpha(alpha[i] / 5);
                    canvas.drawCircle(drawX, y[i], radius * 2.1f, paint);
                }

                y[i] += speed[i];
                x[i] += drift[i] + sway * 0.12f;

                if (y[i] > h + dp(8)) {
                    y[i] = -dp(8);
                    x[i] = random.nextFloat() * w;
                }
                if (x[i] < -dp(8)) x[i] = w + dp(8);
                if (x[i] > w + dp(8)) x[i] = -dp(8);
            }

            postInvalidateDelayed(33);
        }
    }


    private void showSupportDialog() {
        AlertDialog dialog = new AlertDialog.Builder(this).create();

        LinearLayout root = column();
        root.setPadding(dp(14), dp(10), dp(14), dp(10));
        root.setBackground(panel(Color.rgb(12, 10, 15), 18));

        TextView title = text("ЦЕНТР ПОДДЕРЖКИ", 20, WHITE, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, lp(-1, 38));

        TextView subtitle = text(
            "WEZING RUSSIA  •  МЫ ПОМОЖЕМ ВАМ",
            10, GOLD, true
        );
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, lp(-1, 25));

        TextView hint = text("ВЫБЕРИТЕ ВАШУ ПРОБЛЕМУ", 11, Color.LTGRAY, true);
        root.addView(hint, lp(-1, 30));

        String[] categories = {
            "Не работают кнопки",
            "Ошибка при запуске",
            "Проблемы с интернетом",
            "Лаунчер вылетает",
            "Не работает обновление",
            "Не отображается онлайн",
            "Не работает выбор сервера",
            "Не сохраняется никнейм",
            "Проблемы со звуком",
            "Не открываются настройки",
            "Не загружается главный экран",
            "Другая проблема"
        };

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);

        LinearLayout grid = column();
        grid.setPadding(dp(2), dp(5), dp(2), dp(5));

        for (int i = 0; i < categories.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            for (int j = i; j < i + 2; j++) {
                final String category = categories[j];

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.HORIZONTAL);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(8), dp(5), dp(6), dp(5));
                card.setBackground(panel(
                    j == 11 ? Color.rgb(100, 25, 38)
                            : Color.rgb(39, 34, 43),
                    10
                ));
                card.setClickable(true);
                card.setFocusable(true);

                TextView number = new TextView(this);
                number.setText(String.valueOf(j + 1));
                number.setTextColor(GOLD);
                number.setTextSize(18);
                number.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                number.setGravity(Gravity.CENTER);
                card.addView(number, lp(25, -1));

                TextView name = new TextView(this);
                name.setText(category);
                name.setTextColor(Color.WHITE);
                name.setTextSize(11);
                name.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                name.setGravity(Gravity.CENTER_VERTICAL);
                name.setMaxLines(2);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                card.addView(name, new LinearLayout.LayoutParams(0, -1, 1f));

                LinearLayout.LayoutParams cardParams =
                    new LinearLayout.LayoutParams(0, dp(58), 1f);
                if (j == i + 1) cardParams.leftMargin = dp(6);
                row.addView(card, cardParams);

                enableClickSound(card);

                card.setOnClickListener(v -> {
                    dialog.dismiss();
                    if (category.equals("Другая проблема")) {
                        showSupportOtherForm();
                    } else {
                        showSupportStatus(category);
                    }
                });
            }

            LinearLayout.LayoutParams rowParams = lp(-1, 58);
            rowParams.bottomMargin = dp(7);
            grid.addView(row, rowParams);
        }

        scroll.addView(grid, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button close = button("ЗАКРЫТЬ");
        close.setTextColor(Color.BLACK);
        close.setTextSize(12);
        close.setBackground(panel(GOLD, 10));
        LinearLayout.LayoutParams closeParams = lp(-1, 40);
        closeParams.topMargin = dp(7);
        root.addView(close, closeParams);
        enableClickSound(close);
        close.setOnClickListener(v -> dialog.dismiss());

        dialog.setView(root);
        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                android.R.color.transparent
            );
            dialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                (int) (getResources().getDisplayMetrics().heightPixels * 0.90f)
            );
        }
    }

    private void showSupportStatus(String category) {
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle(category)
            .setMessage(
                "Разработчики уже работают над исправлением этой проблемы.\n\n"
                + "Пожалуйста, ожидайте. Мы стараемся сделать WEZING RUSSIA лучше!\n\n"
                + "Официальный форум скоро будет доступен. Ожидайте!"
            )
            .setPositiveButton("ПОНЯТНО", null)
            .create();
        dialog.setOnShowListener(d -> {
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        });
        dialog.show();
    }

    private void showSupportOtherForm() {
        AlertDialog formDialog = new AlertDialog.Builder(this).create();

        LinearLayout root = column();
        root.setPadding(dp(18), dp(16), dp(18), dp(16));
        root.setBackground(panel(Color.rgb(13, 10, 16), 18));

        TextView title = text("ДРУГАЯ ПРОБЛЕМА", 19, GOLD, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title, lp(-1, 42));

        TextView subtitle = text(
            "Расскажите подробнее, что произошло:",
            12, Color.LTGRAY, false
        );
        root.addView(subtitle, lp(-1, 38));

        EditText problem = new EditText(this);
        problem.setSingleLine(false);
        problem.setMinLines(5);
        problem.setMaxLines(8);
        problem.setGravity(Gravity.TOP | Gravity.LEFT);
        problem.setTextSize(13);
        problem.setTextColor(WHITE);
        problem.setHintTextColor(Color.GRAY);
        problem.setHint("Опишите вашу проблему здесь...");
        problem.setPadding(dp(13), dp(12), dp(13), dp(12));
        problem.setBackground(panel(Color.rgb(34, 27, 35), 11));
        root.addView(problem, lp(-1, 145));

        Button send = button("ОТПРАВИТЬ");
        send.setTextColor(Color.BLACK);
        send.setTextSize(12);
        send.setBackground(panel(GOLD, 10));
        LinearLayout.LayoutParams sendParams = lp(-1, 42);
        sendParams.topMargin = dp(10);
        root.addView(send, sendParams);

        Button close = button("ЗАКРЫТЬ");
        close.setTextColor(Color.BLACK);
        close.setTextSize(12);
        close.setBackground(panel(Color.rgb(75, 65, 75), 10));
        LinearLayout.LayoutParams closeParams = lp(-1, 40);
        closeParams.topMargin = dp(7);
        root.addView(close, closeParams);
        enableClickSound(close);
        close.setOnClickListener(v -> formDialog.dismiss());

        enableClickSound(send);

        send.setOnClickListener(v -> {
            String description = problem.getText().toString().trim();

            if (description.isEmpty()) {
                Toast.makeText(
                    this,
                    "Сначала опишите вашу проблему",
                    Toast.LENGTH_SHORT
                ).show();
                return;
            }

            formDialog.dismiss();

            AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("ОБРАЩЕНИЕ")
                .setMessage(
                    "К сожалению, пока что нету возможности решить вашу проблему, "
                    + "так как у нас нету официального форума. "
                    + "Так что ждите, когда он будет!"
                )
                .setPositiveButton("ПОНЯТНО", null)
                .create();
        dialog.setOnShowListener(d -> {
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
            enableClickSound(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        });
        dialog.show();
        });

        formDialog.setView(root);
        formDialog.show();

        if (formDialog.getWindow() != null) {
            formDialog.getWindow().setBackgroundDrawableResource(
                android.R.color.transparent
            );
            formDialog.getWindow().setLayout(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.88f),
                -2
            );
        }
    }

    private void showServerMenu() {
        AlertDialog dialog = new AlertDialog.Builder(this).create();

        LinearLayout root = column();
        root.setPadding(dp(18), dp(16), dp(18), dp(16));
        root.setBackground(panel(Color.rgb(12, 16, 27), 16));

        TextView title = text("ВЫБОР СЕРВЕРА", 22, WHITE, true);
        root.addView(title, lp(-1, 42));

        root.addView(
                text("WEZING RUSSIA  •  ИГРОВЫЕ СЕРВЕРЫ",
                        10, GOLD, true),
                lp(-1, 27));

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(WHITE);
        search.setHintTextColor(Color.LTGRAY);
        search.setHint("⌕  Поиск по названию сервера...");
        search.setPadding(dp(14), 0, dp(14), 0);
        search.setBackground(panel(Color.rgb(31, 37, 51), 11));
        root.addView(search, lp(-1, 48));

        root.addView(
                text("ДОСТУПНЫЕ СЕРВЕРЫ", 11, GOLD, true),
                lp(-1, 42));

        ScrollView scroll = new ScrollView(this);
        LinearLayout serverList = column();
        scroll.addView(serverList);
        root.addView(scroll,
                new LinearLayout.LayoutParams(-1, 0, 1));

        String[] servers = {serverName};

        Runnable updateList = () -> {
            serverList.removeAllViews();

            String query = search.getText().toString()
                    .trim().toLowerCase();

            for (String name : servers) {
                String searchable = (name + " WEZING RUSSIA")
                        .toLowerCase();

                if (!searchable.contains(query)) continue;

                LinearLayout card = column();
                card.setPadding(dp(13), dp(10), dp(13), dp(10));
                card.setBackground(
                        panel(Color.rgb(29, 35, 49), 12));

                card.addView(
                        text(name, 20, GOLD, true),
                        lp(-1, 38));

                card.addView(
                        text("ОСНОВНОЙ СЕРВЕР WEZING RUSSIA",
                                9, Color.LTGRAY, true),
                        lp(-1, 25));

                serverMenuOnlineInfo = text(
                        "ПРОВЕРКА СЕРВЕРА...", 10, Color.LTGRAY, false);
                card.addView(serverMenuOnlineInfo, lp(-1, 25));

                card.setClickable(true);
                card.setFocusable(true);
                enableClickSound(card);
                card.setOnClickListener(v -> {
                    prefs.edit()
                            .putString("selected_server", name)
                            .apply();
                    dialog.dismiss();
                    buildMainUi();
                    Toast.makeText(this,
                            "Выбран сервер: " + name,
                            Toast.LENGTH_SHORT).show();
                });

                LinearLayout.LayoutParams params = lp(-1, -2);
                params.bottomMargin = dp(10);
                serverList.addView(card, params);
            }

            if (serverList.getChildCount() == 0) {
                TextView empty = text(
                        "Серверы не найдены",
                        13, Color.LTGRAY, false);
                empty.setGravity(Gravity.CENTER);
                serverList.addView(empty, lp(-1, 70));
            }
        };

        updateList.run();

        search.addTextChangedListener(
                new android.text.TextWatcher() {
                    public void beforeTextChanged(
                            CharSequence s, int start,
                            int count, int after) {}

                    public void onTextChanged(
                            CharSequence s, int start,
                            int before, int count) {
                        updateList.run();
                    }

                    public void afterTextChanged(
                            android.text.Editable e) {}
                });

        Button close = button("ЗАКРЫТЬ");
        close.setTextSize(11);
        root.addView(close, lp(-1, 42));
        enableClickSound(close);
        close.setOnClickListener(v -> dialog.dismiss());

        dialog.setView(root);
        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(
                    android.R.color.transparent);
            dialog.getWindow().setLayout(-1, -1);
            dialog.getWindow().addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
            dialog.getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        }
    }

    private boolean hasInternetConnection() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return false;

            if (android.os.Build.VERSION.SDK_INT >= 23) {
                android.net.Network network = cm.getActiveNetwork();
                if (network == null) return false;

                android.net.NetworkCapabilities caps =
                        cm.getNetworkCapabilities(network);

                return caps != null
                        && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            }

            android.net.NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception e) {
            return false;
        }
    }

    private void scheduleInternetRetry() {
        if (internetRetry != null) {
            handler.removeCallbacks(internetRetry);
        }

        internetRetry = () -> {
            if (hasInternetConnection()) {
                handler.removeCallbacks(internetRetry);
                showLoadingScreen();
            } else {
                handler.postDelayed(internetRetry, 4000);
            }
        };

        handler.postDelayed(internetRetry, 4000);
    }


private void showOfflineScreen() {
    loading = true;
    stopMusic();

    FrameLayout root = new FrameLayout(this);

    try {
        applyLoadingBackground(root);
    } catch (Exception e) {
        root.setBackgroundColor(Color.rgb(10, 5, 10));
    }

    View shade = new View(this);
    shade.setBackgroundColor(Color.argb(100, 5, 0, 8));
    root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

    LinearLayout content = column();
    content.setGravity(Gravity.CENTER);
    content.setPadding(dp(28), dp(12), dp(28), dp(12));

    TextView logo = text("W", 64, RED, true);
    logo.setIncludeFontPadding(false);
    content.addView(logo, lp(-1, 76));

    TextView title = text("НЕТ ПОДКЛЮЧЕНИЯ", 18, WHITE, true);
    title.setMaxLines(1);
    title.setIncludeFontPadding(false);
    content.addView(title, lp(-1, 38));

    TextView message = text(
        "ПОДКЛЮЧИТЕ ИНТЕРНЕТ\nЛАУНЧЕР ПРОДОЛЖИТ ЗАГРУЗКУ АВТОМАТИЧЕСКИ",
        13, Color.LTGRAY, true
    );
    message.setMaxLines(2);
    message.setIncludeFontPadding(false);
    content.addView(message, lp(-1, 52));

    ProgressBar progress = new ProgressBar(
        this, null, android.R.attr.progressBarStyleHorizontal
    );
    progress.setIndeterminate(true);
    progress.setIndeterminateTintList(ColorStateList.valueOf(RED));

    LinearLayout.LayoutParams progressParams = lp(-1, 9);
    progressParams.topMargin = dp(12);
    content.addView(progress, progressParams);

    TextView status = text(
        "ПОИСК ПОДКЛЮЧЕНИЯ К ИНТЕРНЕТУ...",
        12, GOLD, true
    );
    status.setMaxLines(2);
    status.setIncludeFontPadding(false);

    LinearLayout.LayoutParams statusParams = lp(-1, 38);
    statusParams.topMargin = dp(5);
    content.addView(status, statusParams);

    Button retry = button("ПОВТОРИТЬ");
    retry.setTextColor(Color.BLACK);
    retry.setTextSize(12);
    retry.setBackground(panel(GOLD, 9));

    LinearLayout.LayoutParams retryParams = lp(160, 44);
    retryParams.topMargin = dp(8);
    retryParams.gravity = Gravity.CENTER;
    content.addView(retry, retryParams);

    root.addView(content, new FrameLayout.LayoutParams(
        -1, -2, Gravity.CENTER
    ));

    setContentView(root);
    hideSystemBars();

    final Runnable[] reconnectCheck = new Runnable[1];

    reconnectCheck[0] = () -> {
        if (!loading || isFinishing()) return;

        if (hasInternetConnection()) {
            handler.removeCallbacks(reconnectCheck[0]);
            status.setText("ИНТЕРНЕТ НАЙДЕН! ПРОДОЛЖАЕМ...");
            showLoadingScreen();
        } else {
            status.setText("ОЖИДАНИЕ ИНТЕРНЕТА...\nПРОВЕРКА ПРОДОЛЖАЕТСЯ");
            handler.postDelayed(reconnectCheck[0], 1000);
        }
    };

    enableClickSound(retry);

    retry.setOnClickListener(v -> {
        handler.removeCallbacks(reconnectCheck[0]);
        showLoadingScreen();
    });

    handler.postDelayed(reconnectCheck[0], 1000);
}

private void showLoadingScreen() {
        handler.removeCallbacks(serverStatusRefresh);
        onlineInfo = null;
        serverMenuOnlineInfo = null;

        FrameLayout root = new FrameLayout(this);

        try {
            applyLoadingBackground(root);
        } catch (Exception e) {
            root.setBackgroundColor(Color.rgb(10, 5, 10));
        }

        View shade = new View(this);
        android.graphics.drawable.GradientDrawable gradient =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[] {
                                Color.rgb(55, 0, 12),
                                Color.rgb(12, 7, 13),
                                Color.rgb(30, 0, 7)
                        });
        shade.setBackground(gradient);
        shade.setAlpha(0.42f);
        root.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp(30), dp(15), dp(30), dp(15));

        TextView brand = text("WEZING RUSSIA", 25, RED, true);
        brand.setGravity(Gravity.CENTER);
        content.addView(brand, lp(-1, 42));

        TextView loadingText = text(
                "ЗАГРУЗКА ЛАУНЧЕРА...", 15, WHITE, true);
        loadingText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams textParams = lp(-1, 35);
        textParams.topMargin = dp(20);
        content.addView(loadingText, textParams);

        ProgressBar progress = new ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgress(0);
        progress.setProgressTintList(ColorStateList.valueOf(RED));
        progress.setProgressBackgroundTintList(
                ColorStateList.valueOf(Color.DKGRAY));
        content.addView(progress, lp(-1, 12));

        TextView percent = text("0%", 14, GOLD, true);
        percent.setGravity(Gravity.CENTER);
        content.addView(percent, lp(-1, 30));

        TextView status = text(
                "ПРОВЕРКА ПОДКЛЮЧЕНИЯ...",
                11, Color.LTGRAY, false);
        status.setGravity(Gravity.CENTER);
        content.addView(status, lp(-1, 35));

        FrameLayout.LayoutParams contentParams =
                new FrameLayout.LayoutParams(
                        -1, -2,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        root.addView(content, contentParams);

        setContentView(root);
        hideSystemBars();

        root.post(() -> {
            int bottomPosition = root.getHeight()
                    - content.getHeight() - dp(32);
            content.setY(Math.max(0, bottomPosition));
        });
        loading = true;

        final int[] onlineSeconds = {0};
        final int[] offlineSeconds = {0};

        Runnable connectionCheck = new Runnable() {
            @Override
            public void run() {
                if (!loading || isFinishing()) return;

                boolean connected = hasInternetConnection();

                if (connected) {
                    onlineSeconds[0]++;
                    offlineSeconds[0] = 0;

                    int targetProgress = onlineSeconds[0] * 20;
                    android.animation.ValueAnimator animator =
                            android.animation.ValueAnimator.ofInt(
                                    progress.getProgress(), targetProgress);
                    animator.setDuration(900);
                    animator.addUpdateListener(animation -> {
                        int value = (int) animation.getAnimatedValue();
                        progress.setProgress(value);
                        percent.setText(value + "%");
                    });
                    animator.start();
                    status.setText("ПОДКЛЮЧЕНИЕ УСТАНОВЛЕНО");

                    if (onlineSeconds[0] >= 5) {
                        if (!updateCheckStarted && updateManager != null) {
                            updateCheckStarted = true;
                            updateManager.checkForUpdate(() -> {
                                if (isFinishing()) return;
                                loading = false;
                                buildMainUi();
                                startMusic();
                                showUpdateThanksIfNeeded();
                            });
                        } else {
                            loading = false;
                            buildMainUi();
                            startMusic();
                            showUpdateThanksIfNeeded();
                        }
                        return;
                    }
                } else {
                    onlineSeconds[0] = 0;
                    progress.setProgress(0);
                    percent.setText("0%");
                    offlineSeconds[0]++;

                    int remaining = 15 - offlineSeconds[0];

                    if (remaining > 0) {
                        status.setText(
                                "ПЕРЕПОДКЛЮЧЕНИЕ ЧЕРЕЗ "
                                + remaining + " СЕК.");
                    } else {
                        showOfflineScreen();
                        return;
                    }
                }

                handler.postDelayed(this, 1000);
            }
        };

        handler.postDelayed(connectionCheck, 1000);
    }

    private void showUpdateThanksIfNeeded() {
        if (prefs == null || !prefs.getBoolean("show_update_thanks", false)) {
            return;
        }

        prefs.edit().putBoolean("show_update_thanks", false).apply();

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(dp(12), dp(8), dp(12), dp(8));
        layout.setBackground(panel(Color.rgb(17, 17, 21), 16));

        TextView heading = text("WEZING RUSSIA", 14, RED, true);
        heading.setGravity(Gravity.CENTER);
        layout.addView(heading, lp(-1, dp(22)));

        TextView thanks = text("СПАСИБО, ЧТО ВЫ С НАМИ!", 11, WHITE, true);
        thanks.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams thanksParams = lp(-1, dp(22));
        thanksParams.topMargin = dp(5);
        layout.addView(thanks, thanksParams);

        TextView message = text(
                "Спасибо за поддержку нашего проекта ♥",
                10, WHITE, false
        );
        message.setGravity(Gravity.CENTER);
        message.setPadding(dp(2), dp(2), dp(2), dp(4));
        layout.addView(message, lp(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(layout)
                .setCancelable(false)
                .create();

        TextView button = text("ПРОДОЛЖИТЬ", 10, Color.rgb(25, 25, 25), true);
        button.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable buttonBg =
                new android.graphics.drawable.GradientDrawable();
        buttonBg.setColor(Color.rgb(255, 190, 65));
        buttonBg.setCornerRadius(dp(9));
        button.setBackground(buttonBg);
        button.setClickable(true);
        button.setFocusable(true);

        LinearLayout.LayoutParams buttonParams = lp(dp(180), dp(30));
        buttonParams.gravity = Gravity.CENTER_HORIZONTAL;
        buttonParams.topMargin = dp(5);
        layout.addView(button, buttonParams);

        enableClickSound(button);

        button.setOnClickListener(v -> dialog.dismiss());

        dialog.show();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int width = Math.min(screenWidth - dp(40), dp(360));
            dialog.getWindow().setLayout(width, dp(190));
        }
    }

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = getSharedPreferences(
                "wezing_settings", MODE_PRIVATE);
        initClickSound();
        loadServerConfig();
        updateManager = new UpdateManager(this);

        setRequestedOrientation(
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);

        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        hideSystemBars();


        getWindow().addFlags(
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        showLoadingScreen();
    }

    @Override
    protected void onStart() {
        super.onStart();
        registerInternetMonitor();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!loading) startMusic();
        if (updateManager != null) updateManager.onResume();
    }

    @Override
    protected void onPause() {
        stopMusic();
        super.onPause();
    }

    @Override
    protected void onStop() {
        unregisterInternetMonitor();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        unregisterInternetMonitor();
        handler.removeCallbacksAndMessages(null);
        releaseMusic();
        releaseClickSound();
        super.onDestroy();
    }
}
