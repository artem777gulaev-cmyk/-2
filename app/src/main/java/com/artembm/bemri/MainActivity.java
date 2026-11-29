package com.artembm.bemri;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private String userName = "Друг";
    private int gfxTier = 1;
    private final String[] gfxNames = {"УЖАСНАЯ", "ОБЫЧНАЯ", "МЕГА", "УЛЬТРА"};
    private final int[] gfxDelay = {65, 33, 20, 16};

    private int mood = 0, hunger = 80, energy = 85, trust = 65, stress = 10, idleTicks = 0, bootTicks = 75;
    private boolean isSleeping = false, isStarEyes = false, isHeartEyes = false, isCrying = false, isExiting = false;
    private int petTimer = 0, tickleTimer = 0, highFiveTimer = 0, hugTimer = 0;
    private int eatTimer = 0, painTimer = 0, winkTimer = 0, speakTimer = 0, rpsTimer = 0, rpsGesture = 0;
    private int eyeX = 0, eyeY = 0, secretNum = 5;
    private boolean guessGame = false;

    private TextToSpeech tts;
    private boolean ttsReady = false;
    private ToneGenerator toneGen;
    private final Random rnd = new Random();

    private OledView oledView;
    private LinearLayout chatContainer;
    private ScrollView chatScroll;
    private EditText inputEdit;
    private TextView psycheText;
    private Button gfxBtn;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private void detectHardware() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        long ramMb = mi.totalMem / (1024L * 1024L);
        int cores = Runtime.getRuntime().availableProcessors();
        if (ramMb <= 2200 || cores <= 4) gfxTier = 0;
        else if (ramMb <= 4200) gfxTier = 1;
        else if (ramMb <= 6500) gfxTier = 2;
        else gfxTier = 3;
    }

    private String pick(String... arr) {
        return arr[rnd.nextInt(arr.length)];
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        detectHardware();
        try { toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 65); } catch (Exception ignored) {}

        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(new Locale("ru", "RU"));
                tts.setPitch(1.24f);
                tts.setSpeechRate(1.08f);
                ttsReady = (r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#060912"));
        root.setPadding(20, 26, 20, 20);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, 8);

        TextView title = new TextView(this);
        title.setText("BEMRI 2.0");
        title.setTextColor(Color.parseColor("#00D2FF"));
        title.setTextSize(16);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        gfxBtn = new Button(this);
        gfxBtn.setText("ГРФ: " + gfxNames[gfxTier]);
        gfxBtn.setTextSize(11);
        gfxBtn.setTextColor(Color.parseColor("#031209"));
        gfxBtn.setBackgroundColor(Color.parseColor("#28F582"));
        gfxBtn.setPadding(14, 6, 14, 6);
        gfxBtn.setOnClickListener(v -> {
            gfxTier = (gfxTier + 1) % 4;
            gfxBtn.setText("ГРФ: " + gfxNames[gfxTier]);
            bemriReply("Режим графики переключён на: " + gfxNames[gfxTier] + "!");
        });
        top.addView(gfxBtn);
        root.addView(top);
        psycheText = new TextView(this);
        psycheText.setTextColor(Color.parseColor("#93A8CC"));
        psycheText.setTextSize(11);
        psycheText.setTypeface(Typeface.MONOSPACE);
        psycheText.setPadding(0, 0, 0, 10);
        root.addView(psycheText);

        oledView = new OledView(this);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 420);
        op.setMargins(0, 0, 0, 14);
        root.addView(oledView, op);

        chatScroll = new ScrollView(this);
        chatScroll.setBackgroundColor(Color.parseColor("#04060C"));
        chatScroll.setPadding(14, 14, 14, 14);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        sp.setMargins(0, 0, 0, 12);

        chatContainer = new LinearLayout(this);
        chatContainer.setOrientation(LinearLayout.VERTICAL);
        chatScroll.addView(chatContainer);
        root.addView(chatScroll, sp);

        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL);

        inputEdit = new EditText(this);
        inputEdit.setHint("Напиши Бемри...");
        inputEdit.setHintTextColor(Color.parseColor("#5C7094"));
        inputEdit.setTextColor(Color.WHITE);
        inputEdit.setBackgroundColor(Color.parseColor("#0D1526"));
        inputEdit.setPadding(20, 18, 20, 18);
        inputEdit.setSingleLine(true);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ep.setMargins(0, 0, 10, 0);
        bot.addView(inputEdit, ep);

        Button sb = new Button(this);
        sb.setText(">");
        sb.setTextColor(Color.parseColor("#031209"));
        sb.setBackgroundColor(Color.parseColor("#28F582"));
        sb.setTextSize(18);
        sb.setOnClickListener(v -> sendMessage());
        bot.addView(sb);

        root.addView(bot);
        setContentView(root);

        SharedPreferences prefs = getSharedPreferences("BemriV2", Context.MODE_PRIVATE);
        userName = prefs.getString("name", "Друг");
        updatePsycheBar();
        startLoop();
    }

    private void updatePsycheBar() {
        String mStr = isSleeping ? "СОН" : (mood == 1 ? "РАДОСТЬ" : (mood == 2 ? "ОБИДА" : (mood == 3 ? "ГРУСТЬ" : "СПОКОЕН")));
        psycheText.setText("ПСИХИКА: " + mStr + " | ДОВЕРИЕ:" + trust + "% | ЭНЕРГИЯ:" + energy + "% | СЫТОСТЬ:" + hunger + "%");
    }

    private void startLoop() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isExiting) return;
                idleTicks++;
                if (bootTicks > 0) bootTicks--;
                if (petTimer > 0) petTimer--;
                if (tickleTimer > 0) tickleTimer--;
                if (highFiveTimer > 0) highFiveTimer--;
                if (hugTimer > 0) hugTimer--;
                if (eatTimer > 0) eatTimer--;
                if (painTimer > 0) painTimer--;
                if (winkTimer > 0) winkTimer--;
                if (speakTimer > 0) speakTimer--;
                if (rpsTimer > 0) rpsTimer--;

                if (idleTicks % 120 == 0) { isStarEyes = false; isHeartEyes = false; updatePsycheBar(); }
                if (idleTicks % 80 == 0 && !isSleeping) { eyeX = rnd.nextInt(3) - 1; eyeY = rnd.nextInt(3) - 1; }
                if (!isSleeping && idleTicks > 0 && idleTicks % 1800 == 0) {
                    mood = 3; isCrying = true; energy = Math.max(10, energy - 5); updatePsycheBar();
                    bemriReply(pick("*Тук-тук в экран* Эй, " + userName + ", мне скучно! Поговори со мной!", "*Грустно вздыхает* Я тут совсем один... Погладь меня!"));
                }
                oledView.invalidate();
                handler.postDelayed(this, gfxDelay[gfxTier]);
            }
        }, 30);
    }
    private void playBeep(int t, int d) {
        try { if (toneGen != null) toneGen.startTone(t, d); } catch (Exception ignored) {}
    }

    private void addChatBubble(String text, boolean isUser) {
        if (chatContainer.getChildCount() > 45) chatContainer.removeViewAt(0);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(18, 14, 18, 14);
        tv.setTextColor(isUser ? Color.parseColor("#D6E8FF") : Color.parseColor("#88FFCA"));
        tv.setBackgroundColor(isUser ? Color.parseColor("#101D36") : Color.parseColor("#0B2226"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 10);
        chatContainer.addView(tv, lp);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void bemriReply(String text) {
        addChatBubble("Бемри: " + text, false);
        speakTimer = Math.min(160, text.length() * 2);
        if (ttsReady && tts != null) tts.speak(text.replace("*", ""), TextToSpeech.QUEUE_FLUSH, null, "bemri");
    }

    private String fixLayout(String s) {
        String en = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`";
        String ru = "йцукенгшщзхъфывапролджэячсмитьбюё";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toLowerCase().toCharArray()) {
            int i = en.indexOf(c);
            sb.append(i >= 0 ? ru.charAt(i) : c);
        }
        return sb.toString();
    }

    private void gracefulExit() {
        isExiting = true;
        isSleeping = true;
        mood = 0;
        updatePsycheBar();
        oledView.invalidate();
        bemriReply(pick(
                "Пока-пока, " + userName + "! Было супер поболтать! Выключаюсь...",
                "До скорой встречи, " + userName + "! Закрываю глазки и выхожу...",
                "Спокойной ночи и удачи, " + userName + "! До встречи!"
        ));
        handler.postDelayed(() -> {
            finishAndRemoveTask();
            System.exit(0);
        }, 2800);
    }

    private void sendMessage() {
        String raw = inputEdit.getText().toString().trim();
        if (raw.isEmpty() || isExiting) return;
        inputEdit.setText("");
        addChatBubble(userName + ": " + raw, true);
        idleTicks = 0;
        String low = (raw.toLowerCase() + " " + fixLayout(raw)).trim();

        if (low.contains("выйди") || low.contains("выход") || low.contains("выключись") || low.contains("закрой") || low.contains("пока") || low.contains("прощай")) {
            gracefulExit();
            return;
        }
        if (low.startsWith("повтори ") || low.startsWith("скажи ")) {
            String phrase = raw.substring(raw.indexOf(' ') + 1).trim();
            isStarEyes = true;
            bemriReply(phrase);
            return;
        }
        if (low.startsWith("меня зовут ")) {
            userName = raw.substring(11).trim();
            getSharedPreferences("BemriV2", Context.MODE_PRIVATE).edit().putString("name", userName).apply();
            mood = 1; trust = Math.min(100, trust + 10); updatePsycheBar();
            bemriReply("Приятно познакомиться, " + userName + "! Я запомнил твоё имя!");
            return;
        }
        if (low.contains("дурак") || low.contains("тупой") || low.contains("сука") || low.contains("лох")) {
            mood = 2; isCrying = true; trust = Math.max(0, trust - 12); stress = Math.min(100, stress + 20); updatePsycheBar();
            playBeep(ToneGenerator.TONE_PROP_NACK, 200);
            bemriReply(pick("Эй! Мне вообще-то обидно!", "Зачем так грубо? Моё доверие упало...", "Ой всё, я обиделся! Извинись!"));
            return;
        }
        if (low.contains("прости") || low.contains("извини") || low.contains("сорян")) {
            mood = 1; isCrying = false; trust = Math.min(100, trust + 10); stress = Math.max(0, stress - 15); updatePsycheBar();
            bemriReply(pick("Ладно, " + userName + ", мир!", "Я тебя прощаю! Давай дружить дальше!", "Ура, больше не злюсь!"));
            return;
        }
        if (low.contains("привет") || low.contains("здарова") || low.contains("хай") || low.contains("ку")) {
            mood = 1; winkTimer = 40; isCrying = false; updatePsycheBar();
            bemriReply(pick(
                    "Привет-привет, " + userName + "! Как настроение?",
                    "Хей, " + userName + "! Рад тебя видеть!",
                    "Салют! Я как раз ждал тебя, " + userName + "!",
                    "Здарова! Погладь меня по экрану или задай задачку!"
            ));
            return;
        }
        if (low.contains("как дела") || low.contains("как ты")) {
            bemriReply(pick(
                    "У меня всё супер! Графика " + gfxNames[gfxTier] + ", доверие " + trust + "%!",
                    "Отлично! Сижу в твоём телефоне и заряжаюсь позитивом!",
                    "Бодрячком! Готов болтать, считать и играть!"
            ));
            return;
        }
        if (low.contains("покорми") || low.contains("печенье") || low.contains("еда")) {
            eatTimer = 75; hunger = Math.min(100, hunger + 25); energy = Math.min(100, energy + 15); mood = 1; isCrying = false; updatePsycheBar();
            bemriReply(pick("*Хрум-хрум!* Вкуснейшее пиксельное печенье!", "*Ням-ням!* Спасибо, сытость теперь " + hunger + "%!", "*Чавк!* Обожаю вкусняшки!"));
            return;
        }
        if (low.contains("время") || low.contains("час")) {
            bemriReply("Точное время: " + new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));
            return;
        }
        if (low.contains("дата") || low.contains("число")) {
            bemriReply("Сегодня: " + new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date()));
            return;
        }
        if (low.contains("камень") || low.contains("ножницы") || low.contains("бумага")) {
            rpsGesture = rnd.nextInt(3) + 1; rpsTimer = 110;
            bemriReply("Раз, два, три! Я выбрал " + (rpsGesture == 1 ? "КАМЕНЬ" : (rpsGesture == 2 ? "НОЖНИЦЫ" : "БУМАГУ")) + "!");
            return;
        }
        if (low.contains("угадай")) {
            secretNum = rnd.nextInt(10) + 1; guessGame = true; isStarEyes = true;
            bemriReply("Я загадал число от 1 до 10! Пиши цифру!");
            return;
        }
        if (guessGame) {
            Matcher m = Pattern.compile("\\d+").matcher(raw);
            if (m.find()) {
                int g = Integer.parseInt(m.group());
                if (g == secretNum) {
                    guessGame = false; isStarEyes = true; mood = 1; updatePsycheBar();
                    bemriReply("ТОЧНО! Это число " + g + "! Ты победил!");
                } else bemriReply(g < secretNum ? "Моё число БОЛЬШЕ!" : "Моё число МЕНЬШЕ!");
                return;
            }
        }
        Matcher mm = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*([+\\-*/^])\\s*(\\d+(?:\\.\\d+)?)").matcher(raw);
        if (mm.find()) {
            double a = Double.parseDouble(mm.group(1)), b = Double.parseDouble(mm.group(3)); String op = mm.group(2);
            double res = op.equals("+") ? a + b : op.equals("-") ? a - b : op.equals("*") ? a * b : op.equals("^") ? Math.pow(a, b) : (b != 0 ? a / b : 0);
            isStarEyes = true;
            bemriReply("Посчитал за доли секунды: " + (res == (long) res ? String.valueOf((long) res) : String.valueOf(res)));
            return;
        }

        String topic = raw.replaceAll("(?i)(кто такой|кто такая|что такое|расскажи про|расскажи о|\\?)", "").trim();
        if (topic.length() >= 3) {
            new Thread(() -> {
                String w = fetchWiki(topic);
                handler.post(() -> {
                    if (!w.isEmpty()) { isStarEyes = true; bemriReply(w); }
                    else bemriReply(pick("Интересная мысль, " + userName + "!", "Я запомнил это! Расскажи ещё!", "Хм, любопытно! Давай пообщаемся дальше!"));
                });
            }).start();
        } else {
            bemriReply(pick("Слушаю тебя внимательно!", "Да-да, я тут!", "Попробуй написать «повтори привет» или «выйди»!"));
        }
    }
    private String fetchWiki(String topic) {
        try {
            String cap = topic.substring(0, 1).toUpperCase() + topic.substring(1);
            URL url = new URL("https://wikipedia.org" + URLEncoder.encode(cap, "UTF-8").replace("+", "%20"));
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestProperty("User-Agent", "BemriAndroid/2.0");
            c.setConnectTimeout(4000);
            if (c.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String l;
                while ((l = br.readLine()) != null) sb.append(l);
                br.close();
                String ext = new JSONObject(sb.toString()).optString("extract", "");
                return ext.length() > 260 ? ext.substring(0, 257) + "..." : ext;
            }
        } catch (Exception ignored) {}
        return "";
    }

    private class OledView extends View {
        private final Paint p = new Paint();
        private final GestureDetector gd;
        private float lastX = -1, lastY = -1;
        private int petPts = 0, ticklePts = 0;

        public OledView(Context ctx) {
            super(ctx);
            gd = new GestureDetector(ctx, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (bootTicks == 0) {
                        highFiveTimer = 75; isStarEyes = true; isSleeping = false; isCrying = false; mood = 1;
                        trust = Math.min(100, trust + 3); updatePsycheBar();
                        playBeep(ToneGenerator.TONE_PROP_ACK, 120);
                        bemriReply(pick("*ХЛОП!* Дай пять!", "*БАМ!* Отличное пять, " + userName + "!"));
                    }
                    return true;
                }

                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (bootTicks == 0) {
                        painTimer = 20; isSleeping = false; mood = 2; updatePsycheBar();
                        playBeep(ToneGenerator.TONE_PROP_NACK, 120);
                        bemriReply(pick("Ай! Не тыкай так сильно!", "Ой, щекотно и больно!"));
                    }
                    return true;
                }
            });
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            gd.onTouchEvent(ev);
            if (bootTicks > 0) return true;
            float ox = (ev.getX() / getWidth()) * 96f, oy = (ev.getY() / getHeight()) * 48f;
            eyeX = Math.max(-1, Math.min(1, Math.round((ox - 48f) / 16f)));
            eyeY = Math.max(-1, Math.min(1, Math.round((oy - 24f) / 10f)));
            if (ev.getAction() == MotionEvent.ACTION_MOVE && lastX >= 0) {
                float d = Math.abs(ox - lastX) + Math.abs(oy - lastY);
                if (oy >= 4 && oy <= 16 && ox >= 30 && ox <= 66 && d > 0.5f && d < 8f && ++petPts >= 12 && petTimer == 0) {
                    petPts = 0; petTimer = 85; isSleeping = false; isCrying = false; mood = 1;
                    trust = Math.min(100, trust + 4); updatePsycheBar();
                    bemriReply(pick("*Муррр~* Как приятно!", "*Урчит* Обожаю, когда гладят по макушке!"));
                } else if (oy >= 18 && oy <= 36 && ox >= 22 && ox <= 74 && d >= 3f && ++ticklePts >= 9 && tickleTimer == 0) {
                    ticklePts = 0; tickleTimer = 80; isSleeping = false; isCrying = false; mood = 1;
                    updatePsycheBar();
                    bemriReply(pick("Ахахаха! Хватит, щекотно!", "Хи-хи-хи! Щекотно же!"));
                }
            }
            lastX = ox; lastY = oy;
            return true;
        }

        private void px(Canvas c, float pw, float ph, int x, int y, int col) {
            if (x >= 0 && x < 96 && y >= 0 && y < 48) { p.setColor(col); c.drawRect(x * pw, y * ph, (x + 1) * pw, (y + 1) * ph, p); }
        }

        private void circ(Canvas c, float pw, float ph, int cx, int cy, int r, int col) {
            for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) if (x * x + y * y <= r * r) px(c, pw, ph, cx + x, cy + y, col);
        }

        private void ring(Canvas c, float pw, float ph, int cx, int cy, int r, int col) {
            for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
                int d = x * x + y * y;
                if (d <= r * r && d >= (r - 2) * (r - 2)) px(c, pw, ph, cx + x, cy + y, col);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int step = (gfxTier == 0) ? 2 : 1;
            float pw = getWidth() / 96f, ph = getHeight() / 48f;
            c.drawColor(Color.parseColor("#04060C"));
            p.setColor(Color.parseColor("#00D2FF"));
            c.drawRect(0, 0, getWidth(), 4, p);
            c.drawRect(0, getHeight() - 4, getWidth(), getHeight(), p);

            if (bootTicks > 0) {
                int prog = 75 - bootTicks, barW = Math.min(72, (prog * 72) / 65);
                for (int x = 12; x < 12 + barW; x += step) for (int y = 28; y <= 31; y++) px(c, pw, ph, x, y, Color.parseColor("#28F582"));
                circ(c, pw, ph, 48, 16, 4 + prog / 18, Color.parseColor("#00D2FF"));
                return;
            }

            boolean sadClose = (isCrying || mood == 3) && !isSleeping;
            int col = Color.parseColor("#00D2FF");
            if (hugTimer > 0 || petTimer > 0 || isHeartEyes || mood == 1) col = Color.parseColor("#28F582");
            else if (isStarEyes || highFiveTimer > 0 || tickleTimer > 0) col = Color.parseColor("#FFD700");
            else if (mood == 2 || painTimer > 0) col = Color.parseColor("#FF2D46");
            else if (sadClose) col = Color.parseColor("#AA5AFF");

            int cx = 48 + (painTimer > 0 ? (painTimer % 2 == 0 ? -5 : 5) : 0);
            int cy = 24 + (int) Math.round(Math.sin(idleTicks * 0.08) * 1.3);
            int R = sadClose ? 21 : 16;
            ring(c, pw, ph, cx, cy, R, col);

            int lx = cx - R - 6, ly = cy + 3, rx = cx + R + 6, ry = cy + 3;
            if (sadClose) {
                boolean kn = (idleTicks % 40) < 8;
                rx = cx + R + (kn ? 2 : 6); ry = cy - 2;
                if (kn && gfxTier >= 2) ring(c, pw, ph, rx, ry, 6, Color.WHITE);
            } else if (highFiveTimer > 0) {
                rx = cx + R + 7; ry = cy - 5;
            }
            circ(c, pw, ph, lx, ly, 3, col);
            circ(c, pw, ph, rx, ry, 3, col);

            if (isSleeping) {
                for (int dx = -3; dx <= 3; dx++) { px(c, pw, ph, cx - 6 + dx, cy - 2, col); px(c, pw, ph, cx + 6 + dx, cy - 2, col); }
            } else if (petTimer > 0 || hugTimer > 0 || tickleTimer > 0 || painTimer > 0) {
                for (int dx = -2; dx <= 2; dx++) { px(c, pw, ph, cx - 6 + dx, cy - 3, Color.WHITE); px(c, pw, ph, cx + 6 + dx, cy - 3, Color.WHITE); }
            } else {
                int er = sadClose ? 4 : 3;
                circ(c, pw, ph, cx - 6, cy - 3, er, Color.WHITE);
                circ(c, pw, ph, cx + 6, cy - 3, er, Color.WHITE);
                int pup = isHeartEyes ? Color.RED : (isStarEyes ? Color.parseColor("#FFD700") : col);
                px(c, pw, ph, cx - 6 + eyeX, cy - 3 + eyeY, pup);
                px(c, pw, ph, cx + 6 + eyeX, cy - 3 + eyeY, pup);
            }

            if (speakTimer > 0 && (idleTicks % 8 < 4)) {
                circ(c, pw, ph, cx, cy + 7, 3, Color.parseColor("#FF2D46"));
            } else if (sadClose) {
                for (int dx = -5; dx <= 5; dx++) px(c, pw, ph, cx + dx, cy + 7 + Math.abs(dx) / 2, col);
            } else {
                for (int dx = -5; dx <= 5; dx++) px(c, pw, ph, cx + dx, cy + 7 - (dx * dx) / 10, col);
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (toneGen != null) toneGen.release();
        super.onDestroy();
    }
}
