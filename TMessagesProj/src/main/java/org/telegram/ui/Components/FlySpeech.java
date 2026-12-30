package org.telegram.ui.Components;

import static org.telegram.ui.Components.FlyText.flyText;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.MessagesStorage;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MessageObject;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

import static org.telegram.messenger.AndroidUtilities.dp;

/** User-initiated speech only. Never fall back to a network recognizer. */
public final class FlySpeech {
    public static final int MENU = 751602;
    private final Activity activity;
    private Dialog dialog;
    // Only one local recognizer can own the audio source. Never keep a recycled cell.
    private static FlySpeech active;
    private MessageObject voice;
    private View windowRoot;
    private final View.OnAttachStateChangeListener lifecycle = new View.OnAttachStateChangeListener() {
        public void onViewAttachedToWindow(View v) {}
        public void onViewDetachedFromWindow(View v) { if (active == FlySpeech.this) finish(null); }
    };

    static boolean running(MessageObject m) {
        return active != null && active.voice == m;
    }

    static boolean cancel(MessageObject m) {
        if (!running(m)) return false;
        active.finish(null);
        return true;
    }

    private void updateBubble() {
        NotificationCenter.getInstance(voice.currentAccount).postNotificationName(
                NotificationCenter.voiceTranscriptionUpdate, voice, null, null,
                voice.messageOwner.voiceTranscriptionOpen, voice.messageOwner.voiceTranscriptionFinal);
    }

    private final ChatActivityEnterView composer;
    private final File audio;
    private TextView body, status, start, language, insert;
    private android.widget.Chronometer timer;
    private final String[] codes = {"ru-RU", "en-US", "kk-KZ"};
    private final String[] labels = {"Русский", "English", "Қазақша"};
    private int index, generation;
    private String transcript = "";
    private SpeechRecognizer engine;
    private ParcelFileDescriptor read;
    private Thread writer;
    private final Runnable timeout = () -> {
        if (voice != null) transcript = "";
        finish(flyText("Timed out. Check your language pack.", "Время вышло. Проверьте языковой пакет"));
    };

    public static boolean local(MessageObject m) {
        return Build.VERSION.SDK_INT >= 33 && m != null && m.messageOwner != null && m.isVoice()
                && !m.isSecretMedia() && !DialogObject.isEncryptedDialog(m.getDialogId())
                && TextUtils.isEmpty(m.messageOwner.voiceTranscription);
    }

    static void voice(View view, MessageObject m) {
        Activity a = AndroidUtilities.findActivity(view.getContext());
        if (a == null || a.isFinishing()) return;
        File f = FileLoader.getInstance(m.currentAccount).getPathToMessage(m.messageOwner);
        if ((f == null || !f.isFile()) && m.isOutOwner() && !TextUtils.isEmpty(m.messageOwner.attachPath))
            f = new File(m.messageOwner.attachPath);
        if (f == null || !f.isFile() || f.length() == 0 || f.getName().endsWith(".enc")) {
            Toast.makeText(a, flyText("Download the voice message first", "Сначала скачайте голосовое сообщение"), Toast.LENGTH_LONG).show();
        } else if (m.getDuration() > 300) {
            Toast.makeText(a, flyText("Voice messages up to 5 minutes are supported", "Доступно для голосовых до 5 минут"), Toast.LENGTH_LONG).show();
        } else {
            if (active != null) active.finish(null);
            FlySpeech session = new FlySpeech(a, null, f);
            session.voice = m;
            session.index = Math.max(0, Math.min(session.codes.length - 1,
                    a.getSharedPreferences("fly_voice_" + m.currentAccount, 0)
                            .getInt("language", session.index)));
            session.windowRoot = view.getRootView();
            session.windowRoot.addOnAttachStateChangeListener(session.lifecycle);
            active = session;
            session.begin();
        }
    }

    public static void dictate(Activity a, ChatActivityEnterView field) {
        if (a == null || a.isFinishing() || field == null || field.isRecordingAudioVideo()) return;
        new FlySpeech(a, field, null);
    }

    private TextView pill(String label, int color) {
        TextView v = new TextView(activity);
        v.setText(label);
        v.setTextSize(16);
        v.setTextColor(Color.WHITE);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(12), dp(10), dp(12), dp(10));
        v.setMinHeight(dp(48));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{color, android.graphics.Color.argb(225, Color.red(color)*2/3, Color.green(color)*2/3, Color.blue(color)*2/3)});
        g.setStroke(Math.max(1, dp(1)), 0x507bc8ff);
        g.setCornerRadius(dp(24));
        v.setBackground(g);
        return v;
    }

    private FlySpeech(Activity a, ChatActivityEnterView field, File file) {
        activity = a;
        composer = field;
        audio = file;
        index = FlyText.voiceLanguage();
        if (file != null) return;
        dialog = new Dialog(a) {
            @Override public void onWindowFocusChanged(boolean focus) {
                super.onWindowFocusChanged(focus);
                if (!focus && engine != null) finish(flyText("Stopped", "Остановлено"));
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = dialog.getWindow();
        window.setGravity(Gravity.BOTTOM);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.28f);
        boolean glass = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) && Build.VERSION.SDK_INT >= 31;
        if (glass) window.setBackgroundBlurRadius(dp(24));
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout panel = new LinearLayout(a);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(16), dp(14), dp(24));
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{glass ? 0xdf283f63 : 0xff283f63, 0xf4112036, 0xf2222e4a});
        surface.setCornerRadius(dp(32));
        surface.setStroke(dp(1), 0x557ecaff);
        panel.setBackground(surface);
        int w = Math.min(dp(540), a.getResources().getDisplayMetrics().widthPixels - dp(18));
        LinearLayout top = new LinearLayout(a);
        language = pill(labels[index] + " ⌄", 0xc0304c69);
        language.setOnClickListener(v -> {
            index = (index + 1) % codes.length;
            language.setText(labels[index] + " ⌄");
        });
        top.addView(language);
        timer = new android.widget.Chronometer(a);
        timer.setTextColor(0xffe4f3ff);
        timer.setGravity(Gravity.CENTER);
        timer.setTextSize(14);
        timer.setVisibility(View.GONE);
        top.addView(timer, dp(62), dp(48));
        start = pill(flyText("Dictate", "Диктовать"), 0xff168ce1);
        top.addView(start, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(top);
        status = new TextView(a);
        status.setTextColor(0xffbbd7ef);
        status.setTextSize(14);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0,dp(12),0,dp(12));
        status.setText(flyText("On-device voice input", "Голосовой ввод на устройстве"));
        panel.addView(status);
        body = pill(flyText("Voice input…", "Голосовой ввод…"), 0xbf224365);
        body.setTextSize(19);
        body.setTextIsSelectable(true);
        body.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        body.setPadding(dp(18),dp(16),dp(18),dp(16));
        body.setMinHeight(dp(72));
        body.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(body);
        panel.addView(scroll, -1, Math.min(dp(178), a.getResources().getDisplayMetrics().heightPixels/4));
        LinearLayout actions = new LinearLayout(a);
        TextView close = pill(flyText("Cancel", "Отмена"), 0xbb314661);
        close.setOnClickListener(v -> dialog.dismiss());
        actions.addView(close, new LinearLayout.LayoutParams(0, -2, 1));
        insert = pill(flyText("Insert", "Вставить"), 0xff168ce1);
        insert.setVisibility(View.GONE);
        insert.setOnClickListener(v -> {
            if (composer != null && composer.isAttachedToWindow() && !transcript.isEmpty()) {
                CharSequence draft = composer.getFieldText();
                composer.setFieldText(TextUtils.isEmpty(draft) ? transcript : TextUtils.concat(draft, " ", transcript));
                dialog.dismiss();
            }
        });
        actions.addView(insert, new LinearLayout.LayoutParams(0, -2, 1));
        panel.addView(actions);
        ScrollView page = new ScrollView(a);
        page.addView(panel);
        dialog.setContentView(page);
        dialog.setOnDismissListener(d -> release());
        start.setOnClickListener(v -> {
            if (engine == null) begin();
            else if (audio != null) finish(flyText("Stopped", "Остановлено"));
            else {
                try {
                    engine.stopListening();
                } catch (RuntimeException e) {
                    finish(flyText("Stopped", "Остановлено"));
                    return;
                }
                start.setEnabled(false);
                status.setText(flyText("Processing…", "Обработка…"));
                status.removeCallbacks(timeout);
                status.postDelayed(timeout, 5000);
            }
        });
        dialog.show();
        window.setLayout(w, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private void release() {
        if (timer != null) {
            timer.stop();
            timer.setVisibility(View.GONE);
        }
        generation++;
        AndroidUtilities.cancelRunOnUIThread(timeout);
        if (status != null) status.removeCallbacks(timeout);
        if (writer != null) writer.interrupt();
        writer = null;
        if (engine != null) {
            try { engine.cancel(); } catch (RuntimeException ignored) {}
            try { engine.destroy(); } catch (RuntimeException ignored) {}
            engine = null;
        }
        if (read != null) try { read.close(); } catch (IOException ignored) {}
        read = null;
    }

    private void finish(String message) {
        release();
        if (voice != null) {
            if (active != this) return;
            active = null;
            windowRoot.removeOnAttachStateChangeListener(lifecycle);
            boolean success = message != null && !transcript.isEmpty();
            voice.messageOwner.voiceTranscription = success ? transcript : null;
            voice.messageOwner.voiceTranscriptionOpen = success;
            voice.messageOwner.voiceTranscriptionFinal = success;
            if (success) {
                MessagesStorage.getInstance(voice.currentAccount).updateMessageVoiceTranscription(
                        voice.getDialogId(), voice.getId(), transcript, voice.messageOwner);
            } else if (message != null && !activity.isFinishing()) {
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            }
            updateBubble();
            return;
        }
        status.setText(message);
        start.setText(audio != null ? flyText("Retry", "Повторить") : transcript.isEmpty() ? flyText("Dictate", "Диктовать") : flyText("Continue", "Продолжить"));
        language.setEnabled(true);
        start.setEnabled(true);
        if (composer != null && !transcript.isEmpty()) insert.setVisibility(View.VISIBLE);
    }

    private void begin() {
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
            finish(flyText("On-device recognition requires Android 12 or later and a downloaded language pack.", "Нужно локальное распознавание Android 12+ с установленным языковым пакетом"));
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            finish(flyText("Allow microphone access and tap again.", "Разрешите доступ к микрофону и нажмите ещё раз"));
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 7516);
            return;
        }
        final int id = ++generation;
        final StringBuilder completed = new StringBuilder(audio == null ? transcript : "");
        if (audio == null) {
            timer.setBase(android.os.SystemClock.elapsedRealtime());
            timer.setVisibility(View.VISIBLE);
            timer.start();
        }
        if (voice == null) {
            language.setEnabled(false);
            insert.setVisibility(View.GONE);
            if (transcript.isEmpty()) body.setText(flyText("Voice input…", "Голосовой ввод…"));
            start.setText(flyText("Pause", "Пауза"));
            status.setText(labels[index] + flyText(" · on device", " · на устройстве"));
        } else {
            updateBubble();
        }
        try {
            engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, codes[index])
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            if (audio != null) {
                if (Build.VERSION.SDK_INT < 33) throw new IOException("Audio source unavailable");
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                read = pipe[0];
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                        .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
                writer = new Thread(() -> {
                    try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                        FlyVoicePcm.stream(audio, out);
                    } catch (Exception e) {
                        activity.runOnUiThread(() -> {
                            if (generation == id) { transcript = ""; finish(flyText("Couldn’t read the voice message", "Не удалось прочитать голосовое сообщение")); }
                        });
                    }
                }, "FlyVoicePCM");
                writer.start();
            }
            engine.setRecognitionListener(new RecognitionListener() {
                private void show(Bundle b, boolean commit) {
                    if (generation != id || b == null) return;
                    List<String> matches = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches == null || matches.isEmpty() || TextUtils.isEmpty(matches.get(0))) return;
                    transcript = (completed.toString() + " " + matches.get(0)).trim();
                    if (commit) {
                        completed.setLength(0);
                        completed.append(transcript);
                    }
                    if (voice == null) body.setText(transcript);
                    else if (!transcript.equals(voice.messageOwner.voiceTranscription)) {
                        voice.messageOwner.voiceTranscription = transcript;
                        voice.messageOwner.voiceTranscriptionOpen = true;
                        updateBubble();
                    }
                }
                @Override public void onResults(Bundle b) {
                    if (id != generation) return;
                    show(b, true);
                    onEndOfSegmentedSession();
                }
                @Override public void onPartialResults(Bundle b) { show(b, false); }
                @Override public void onSegmentResults(Bundle b) { show(b, true); }
                @Override public void onEndOfSegmentedSession() {
                    if (id == generation) finish(transcript.isEmpty() ? flyText("No speech detected", "Речь не распознана") : flyText("Done", "Готово"));
                }
                @Override public void onError(int e) {
                    if (id == generation) {
                        if (voice != null) transcript = "";
                        finish(e == 12 || e == 13 ? flyText("Download the offline language pack for this language", "Установите офлайн-пакет выбранного языка") :
                            flyText("Recognition error (", "Ошибка распознавания (") + e + flyText("). Check language support and permissions.", "). Проверьте поддержку языка и разрешения"));
                    }
                }
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] bytes) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onEvent(int n, Bundle b) {}
            });
            engine.startListening(intent);
            AndroidUtilities.runOnUIThread(timeout, audio == null ? 90000 : 330000);
        } catch (Exception e) {
            finish(flyText("Speech recognition unavailable", "Системный распознаватель недоступен"));
        }
    }
}
