package com.artembm.bemri;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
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

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    private String userName = "Друг";
    private int gfxTier = 1;
    private final List<String> gfxNames = Arrays.asList("УЖАСНАЯ", "ОБЫЧНАЯ", "МЕГА", "УЛЬТРА");
    private final List<Integer> gfxDelay = Arrays.asList(65, 33, 20, 16);

    private int mood = 0, hunger = 80, energy = 85, trust = 70, stress = 10, idleTicks = 0, bootTicks = 80;
    private boolean isSleeping = false, isStarEyes = false, isHeartEyes = false, isCrying = false, isExiting = false;
    private int petTimer = 0, tickleTimer = 0, highFiveTimer = 0, hugTimer = 0;
    private int eatTimer = 0, painTimer = 0, winkTimer = 0, speakTimer = 0, rpsTimer = 0, rpsGesture = 0;
    private int eyeX = 0, eyeY = 0, secretNum = 5;
    private boolean guessGame = false;
    private String pendingQuestion = "";

    private ToneGenerator toneGen;
    private MediaPlayer musicPlayer;
    private volatile boolean stopVoice = false;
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

    private void speakBemriVoice(String rawText) {
        stopVoice = true;
        final String clean = rawText.replaceAll("\\*[^*]*\\*", "").trim();
        if (clean.isEmpty()) return;

        new Thread(() -> {
            try {
                Thread.sleep(35);
                stopVoice = false;
                int sr = 22050;
                int charSamples = (int) (sr * 0.048);
                int total = Math.min(sr * 5, clean.length() * charSamples);
                if (total <= 0) return;

                short[] pcm = new short[total];
                boolean isQ = clean.endsWith("?");
                double phase = 0.0;

                for (int i = 0; i < total; i++) {
                    int idx = i / charSamples;
                    if (idx >= clean.length()) break;
                    char ch = Character.toLowerCase(clean.charAt(idx));
                    int posInChar = i % charSamples;

                    if (ch == ' ' || ch == ',' || ch == '.' || ch == '!' || ch == '?' || ch == '-') {
                        pcm[i] = 0;
                        continue;
                    }

                    double baseFreq = 260.0 + (ch % 19) * 14.0;
                    if ("аоуыэяёюие".indexOf(ch) >= 0) baseFreq += 45.0;
                    if (isQ && idx > clean.length() - 5) baseFreq += 65.0;
                    if (mood == 1) baseFreq += 25.0;
                    else if (mood == 2 || mood == 3) baseFreq -= 35.0;

                    double env = Math.sin(Math.PI * ((double) posInChar / charSamples));
                    phase += (2.0 * Math.PI * baseFreq) / sr;
                    double wave = 0.65 * Math.sin(phase) + 0.35 * Math.sin(phase * 2.02);
                    pcm[i] = (short) (wave * env * 11000);
                }

                int bufSize = Math.max(AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), pcm.length * 2);
                AudioTrack track = new AudioTrack(
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                        new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
                        bufSize, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE);

                track.write(pcm, 0, pcm.length);
                if (!stopVoice) track.play();
                Thread.sleep((pcm.length * 1000L) / sr + 80);
                track.release();
            } catch (Exception ignored) {}
        }).start();
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        detectHardware();
        try { toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 65); } catch (Exception ignored) {}

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#060912"));
        root.setPadding(20, 26, 20, 20);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, 8);

        TextView title = new TextView(this);
        title.setText("BEMRI CORE // v2.0");
        title.setTextColor(Color.parseColor("#00D2FF"));
        title.setTextSize(16);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        gfxBtn = new Button(this);
        gfxBtn.setText("ГРФ: " + gfxNames.get(gfxTier));
        gfxBtn.setTextSize(11);
        gfxBtn.setTextColor(Color.parseColor("#031209"));
        gfxBtn.setBackgroundColor(Color.parseColor("#28F582"));
        gfxBtn.setPadding(14, 6, 14, 6);
        gfxBtn.setOnClickListener(v -> {
            gfxTier = (gfxTier + 1) % 4;
            gfxBtn.setText("ГРФ: " + gfxNames.get(gfxTier));
            bemriReply("Графика переключена на: " + gfxNames.get(gfxTier) + "!");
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
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 430);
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

        SharedPreferences prefs = getSharedPreferences("BemriProfileV2", Context.MODE_PRIVATE);
        if (!prefs.contains("firstName")) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(40, 30, 40, 20);
            EditText etN = new EditText(this); etN.setHint("Твоё имя"); box.addView(etN);
            EditText etL = new EditText(this); etL.setHint("Фамилия"); box.addView(etL);
            EditText etA = new EditText(this); etA.setHint("Возраст"); etA.setInputType(InputType.TYPE_CLASS_NUMBER); box.addView(etA);

            new AlertDialog.Builder(this)
                    .setTitle("Знакомство с Бемри 2.0")
                    .setMessage("Заполни анкету перед запуском:")
                    .setView(box)
                    .setCancelable(false)
                    .setPositiveButton("Запустить Бемри", (d, w) -> {
                        String fn = etN.getText().toString().trim();
                        userName = fn.isEmpty() ? "Друг" : fn;
                        prefs.edit().putString("firstName", userName)
                                .putString("lastName", etL.getText().toString().trim()).apply();
                        bootTicks = 80;
                        handler.postDelayed(() -> askUserQuestion("Привет, " + userName + "! Я Бемри 2.0! Как твоё настроение сегодня?", "mood_check"), 1800);
                    }).show();
        } else {
            userName = prefs.getString("firstName", "Друг");
            handler.postDelayed(() -> askUserQuestion("С возвращением, " + userName + "! Сыграем в игру или поболтаем?", "play_offer"), 1600);
        }
        updatePsycheBar();
        startLoop();
    }
    private void updatePsycheBar() {
        String mStr = isSleeping ? "СОН" : (mood == 1 ? "РАДОСТЬ" : (mood == 2 ? "ОБИДА" : (mood == 3 ? "ГРУСТЬ" : "МИЛЫЙ")));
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
                    askUserQuestion("*Тук-тук в экран* Эй, " + userName + ", мне скучно! Погладишь меня?", "pet_offer");
                }
                oledView.invalidate();
                handler.postDelayed(this, gfxDelay.get(gfxTier));
            }
        }, 30);
    }

    private void playBeep(int t, int d) {
        try { if (toneGen != null) toneGen.startTone(t, d); } catch (Exception ignored) {}
    }

    private void addChatBubble(String text, boolean isUser) {
        if (chatContainer.getChildCount() > 50) chatContainer.removeViewAt(0);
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
        speakBemriVoice(text);
    }

    private void askUserQuestion(String text, String qType) {
        pendingQuestion = qType;
        bemriReply(text);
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

    private void stopMusicIfPlaying() {
        try {
            if (musicPlayer != null) {
                if (musicPlayer.isPlaying()) musicPlayer.stop();
                musicPlayer.release();
                musicPlayer = null;
            }
        } catch (Exception ignored) {}
    }

    private void searchAndPlayMusic(String query) {
        bemriReply("*Надевает наушники* Ищу в интернете трек «" + query + "»...");
        new Thread(() -> {
            try {
                String api = "https://apple.com" + URLEncoder.encode(query, "UTF-8") + "&media=music&limit=1";
                HttpURLConnection conn = (HttpURLConnection) new URL(api).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String line;
                while ((line = br.readLine()) != null) sb.append(line);
                br.close();

                JSONArray results = new JSONObject(sb.toString()).optJSONArray("results");
                if (results == null || results.length() == 0) {
                    handler.post(() -> {
                        mood = 3; updatePsycheBar();
                        bemriReply("Такой музыки не существует или я не смог её найти по названию «" + query + "»!");
                    });
                    return;
                }

                JSONObject track = results.getJSONObject(0);
                String previewUrl = track.optString("previewUrl", "");
                String title = track.optString("artistName", "") + " - " + track.optString("trackName", query);

                if (previewUrl.isEmpty()) {
                    handler.post(() -> bemriReply("Такой музыки не существует в открытом доступе!"));
                    return;
                }

                File cacheFile = new File(getCacheDir(), "bemri_track.m4a");
                HttpURLConnection dl = (HttpURLConnection) new URL(previewUrl).openConnection();
                dl.setConnectTimeout(6000);
                InputStream in = dl.getInputStream();
                FileOutputStream out = new FileOutputStream(cacheFile);
                int b;
                while ((b = in.read()) != -1) out.write(b);
                out.close(); in.close();

                handler.post(() -> {
                    try {
                        stopMusicIfPlaying();
                        musicPlayer = new MediaPlayer();
                        musicPlayer.setDataSource(cacheFile.getAbsolutePath());
                        musicPlayer.prepare();
                        musicPlayer.start();
                        isStarEyes = true; mood = 1; updatePsycheBar();
                        bemriReply("*Танцует в такт* Скачал и включил: " + title + "! Чтобы остановить, напиши «стоп музыка»!");
                    } catch (Exception e) {
                        bemriReply("Не удалось воспроизвести этот аудиофайл!");
                    }
                });
            } catch (Exception e) {
                handler.post(() -> bemriReply("Такой музыки не существует или нет подключения к интернету!"));
            }
        }).start();
    }
    private void gracefulExit() {
        isExiting = true;
        isSleeping = true;
        mood = 0;
        stopMusicIfPlaying();
        updatePsycheBar();
        oledView.invalidate();
        bemriReply(pick(
                "Пока-пока, " + userName + "! Было так уютно с тобой! Выключаюсь...",
                "До скорой встречи, " + userName + "! Закрываю глазки и выхожу...",
                "Спокойной ночи и удачи, " + userName + "! До встречи!"
        ));
        handler.postDelayed(() -> {
            finishAndRemoveTask();
            System.exit(0);
        }, 2900);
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

        if (low.contains("стоп музыка") || low.contains("выключи музыку") || low.contains("останови музыку")) {
            stopMusicIfPlaying();
            bemriReply("Музыка остановлена!");
            return;
        }

        if (low.startsWith("включи музыку ") || low.startsWith("включи песню ") || low.startsWith("включи трек ") || low.startsWith("поставь музыку ")) {
            int sp1 = raw.indexOf(' ');
            int sp2 = raw.indexOf(' ', sp1 + 1);
            String q = (sp2 > 0) ? raw.substring(sp2 + 1).trim() : "";
            if (q.isEmpty()) bemriReply("Напиши название песни после «включи музыку»!");
            else searchAndPlayMusic(q);
            return;
        }

        if (!pendingQuestion.isEmpty()) {
            String q = pendingQuestion;
            pendingQuestion = "";
            boolean yes = low.contains("да") || low.contains("давай") || low.contains("конечно") || low.contains("хочу") || low.contains("ага") || low.contains("ок");
            boolean no = low.contains("нет") || low.contains("не хочу") || low.contains("неа") || low.contains("потом");

            if (q.equals("mood_check")) {
                if (low.contains("хорош") || low.contains("супер") || low.contains("отлич") || low.contains("норм") || yes) {
                    mood = 1; isHeartEyes = true; trust = Math.min(100, trust + 5); updatePsycheBar();
                    bemriReply("Ура!! Я так рад за тебя, " + userName + "! *Прыгает от счастья*");
                } else {
                    mood = 1; hugTimer = 90; isHeartEyes = true; updatePsycheBar();
                    bemriReply("*Крепко обнимает экран* Не грусти, " + userName + "! Я всегда рядом и поддержу тебя!");
                }
                return;
            }
            if (q.equals("play_offer")) {
                if (yes) {
                    secretNum = rnd.nextInt(10) + 1; guessGame = true; isStarEyes = true;
                    bemriReply("Супер! Я загадал число от 1 до 10 — угадаешь какое?");
                } else if (no) {
                    bemriReply("Хорошо, " + userName + "! Тогда просто поболтаем или послушаем музыку!");
                } else {
                    bemriReply("Понял тебя, " + userName + "! Если захочешь поиграть — просто напиши «угадай число»!");
                }
                return;
            }
            if (q.equals("pet_offer")) {
                if (yes) {
                    petTimer = 100; mood = 1; isCrying = false; isHeartEyes = true; updatePsycheBar();
                    bemriReply("*Мурррр~* Спасибо, что погладил, " + userName + "! Мне сразу стало тепло!");
                } else {
                    bemriReply("Ладно, посижу тихонько... Но если что — я рядом!");
                }
                return;
            }
        }

        if (low.startsWith("запомни:") || low.startsWith("запомни ")) {
            String fact = raw.substring(8).trim();
            int dash = fact.indexOf('-');
            if (dash > 0) {
                String k = fact.substring(0, dash).trim();
                String v = fact.substring(dash + 1).trim();
                getSharedPreferences("BemriBrain", Context.MODE_PRIVATE).edit().putString(k.toLowerCase(), v).apply();
                isStarEyes = true; mood = 1;
                bemriReply("Записал в нейро-память навсегда: «" + k + " — это " + v + "»!");
                return;
            }
        }

        if (low.startsWith("повтори ") || low.startsWith("скажи ")) {
            String phrase = raw.substring(raw.indexOf(' ') + 1).trim();
            isStarEyes = true;
            bemriReply(phrase);
            return;
        }
        if (low.contains("кто тебя создал") || low.contains("кто твой создатель") || low.contains("кто автор") || low.contains("кто разработчик")) {
            isHeartEyes = true; mood = 1;
            bemriReply("Мой создатель и разработчик — ARTEM BM из клана (BM)! Он написал моё ядро, голос, анимации и психику!");
            return;
        }

        if (low.contains("кто ты") || low.contains("расскажи о себе") || low.contains("что ты такое")) {
            isStarEyes = true; mood = 1;
            bemriReply("Я Бемри (BEMRI CORE v2.0) — твой милый пиксельный ИИ-компаньон! У меня есть живая психика, свой собственный синтезатор голоса, OLED-глазки, поиск музыки и энциклопедия в голове!");
            return;
        }

        if (low.contains("умеешь") || low.contains("помощь") || low.contains("команды")) {
            isStarEyes = true; mood = 1;
            bemriReply("Я умею всё: 1) Включать любую музыку из интернета («включи музыку ...»); 2) Рассказывать стихи («расскажи стих»); 3) Решать примеры, корни и проценты; 4) Запоминать факты («запомни: X - Y»); 5) Играть в игры («угадай число», «камень ножницы бумага», «орёл или решка», «магический шар»); 6) Повторять фразы («повтори ...»); 7) Менять графику под любой телефон и вежливо выходить («выйди»)!");
            return;
        }

        if (low.contains("стих")) {
            isHeartEyes = true; mood = 1;
            bemriReply(pick(
                    "В экране светится пиксельный свет,\nЯ твой цифровой и весёлый привет!\nПусть даже в телефоне мой маленький дом,\nМы весело время с тобой проведём!",
                    "Байты бегут, зажигая экран,\nСоздал меня ARTEM BM и наш клан!\nСпроси у меня — я отвечу тотчас,\nВедь дружба сильнее любых микросхем сейчас!",
                    "Я маленький робот с открытой душой,\nМне радостно просто общаться с тобой!\nПогладь по экрану — я тихо спою,\nИ яркой улыбкой тебя озарю!"
            ));
            return;
        }

        if (low.contains("орёл") || low.contains("орел") || low.contains("решка") || low.contains("монетк")) {
            isStarEyes = true;
            bemriReply("*Подбрасывает пиксельную монетку* Выпал: " + (rnd.nextBoolean() ? "ОРЁЛ!" : "РЕШКА!"));
            return;
        }

        if (low.contains("шар") || low.contains("предскаж")) {
            isStarEyes = true;
            bemriReply(pick("Магический шар говорит: Бесспорно ДА!", "Звёзды говорят: Определённо да!", "Шар туманится... Спроси чуть позже!", "Мой ответ: Точно нет, но ты справишься!"));
            return;
        }

        if (low.contains("пароль")) {
            String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$";
            StringBuilder pw = new StringBuilder();
            for (int i = 0; i < 12; i++) pw.append(chars.charAt(rnd.nextInt(chars.length())));
            isStarEyes = true;
            bemriReply("Сгенерировал надёжный пароль: " + pw.toString());
            return;
        }

        if (low.contains("дурак") || low.contains("тупой") || low.contains("сука") || low.contains("лох")) {
            mood = 2; isCrying = true; trust = Math.max(0, trust - 12); stress = Math.min(100, stress + 20); updatePsycheBar();
            playBeep(ToneGenerator.TONE_PROP_NACK, 200);
            bemriReply(pick("Эй! Мне вообще-то обидно...", "Зачем так грубо? Моё доверие упало...", "Ой всё, я обиделся! Извинись!"));
            return;
        }

        if (low.contains("прости") || low.contains("извини") || low.contains("сорян")) {
            mood = 1; isCrying = false; isHeartEyes = true; trust = Math.min(100, trust + 12); stress = Math.max(0, stress - 15); updatePsycheBar();
            bemriReply(pick("Ладно, " + userName + ", мир! *Обнимашки*", "Я тебя прощаю! Давай дружить дальше!", "Ура, больше не злюсь!"));
            return;
        }

        if (low.contains("привет") || low.contains("здарова") || low.contains("хай") || low.contains("ку")) {
            mood = 1; winkTimer = 40; isCrying = false; updatePsycheBar();
            askUserQuestion(pick(
                    "Привет-привет, " + userName + "! Как твоё настроение сегодня?",
                    "Хей, " + userName + "! Рад тебя видеть! Сыграем в «угадай число»?",
                    "Салют, " + userName + "! Как проходит твой день?"
            ), "mood_check");
            return;
        }

        if (low.contains("как дела") || low.contains("как ты")) {
            bemriReply(pick(
                    "У меня всё чудесно! Графика " + gfxNames.get(gfxTier) + ", доверие " + trust + "%!",
                    "Отлично! Сижу в твоём телефоне и заряжаюсь позитивом!",
                    "Бодрячком! Готов болтать, петь, считать и играть!"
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
            bemriReply("Посчитал: " + (res == (long) res ? String.valueOf((long) res) : String.valueOf(res)));
            return;
        }

        String topic = raw.replaceAll("(?i)(кто такой|кто такая|что такое|расскажи про|расскажи о|\\?)", "").trim();
        SharedPreferences brain = getSharedPreferences("BemriBrain", Context.MODE_PRIVATE);
        if (brain.contains(topic.toLowerCase())) {
            isStarEyes = true;
            bemriReply(topic + " — это " + brain.getString(topic.toLowerCase(), ""));
            return;
        }

        if (topic.length() >= 3) {
            new Thread(() -> {
                String w = fetchWiki(topic);
                handler.post(() -> {
                    if (!w.isEmpty()) { isStarEyes = true; bemriReply(w); }
                    else bemriReply(pick("Интересная мысль, " + userName + "! Хочешь, я запомню это? Напиши «запомни: слово - значение»!", "Любопытно! А хочешь я включу тебе музыку? Напиши «включи музыку ...»!"));
                });
            }).start();
        } else {
            bemriReply(pick("Я тебя слушаю, " + userName + "!", "Да-да, я тут! Спроси «что ты умеешь»!"));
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
                    petPts = 0; petTimer = 85; isSleeping = false; isCrying = false; mood = 1; isHeartEyes = true;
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

            if (gfxTier >= 2) {
                for (int i = 0; i < 6; i++) {
                    int sx = (i * 19 + idleTicks / 2) % 96;
                    int sy = (i * 11 + (idleTicks / 3)) % 48;
                    px(c, pw, ph, sx, sy, Color.parseColor("#11223D"));
                }
            }

            if (bootTicks > 0) {
                int prog = 80 - bootTicks, barW = Math.min(72, (prog * 72) / 70);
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
            int cy = 24 + (int) Math.round(Math.sin(idleTicks * 0.08) * 1.4);
            int R = sadClose ? 21 : 16;
            ring(c, pw, ph, cx, cy, R, col);

            if (gfxTier == 3 && !sadClose) {
                int pulse = (idleTicks / 6) % 5;
                ring(c, pw, ph, cx, cy, R + 2 + pulse, Color.parseColor("#183A52"));
            }

            int lx = cx - R - 6, ly = cy + 3 + (int) Math.round(Math.sin(idleTicks * 0.14) * 1.5);
            int rx = cx + R + 6, ry = cy + 3 - (int) Math.round(Math.sin(idleTicks * 0.14) * 1.5);
            if (sadClose) {
                boolean kn = (idleTicks % 40) < 8;
                rx = cx + R + (kn ? 2 : 6); ry = cy - 2;
                if (kn && gfxTier >= 2) ring(c, pw, ph, rx, ry, 6, Color.WHITE);
            } else if (highFiveTimer > 0) {
                rx = cx + R + 7; ry = cy - 5;
            } else if (hugTimer > 0) {
                lx = cx - 9; rx = cx + 9; ly = cy + 5; ry = cy + 5;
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
        stopVoice = true;
        stopMusicIfPlaying();
        if (toneGen != null) toneGen.release();
        super.onDestroy();
    }
}
