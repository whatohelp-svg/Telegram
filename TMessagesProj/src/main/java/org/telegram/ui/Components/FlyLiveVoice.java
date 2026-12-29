package org.telegram.ui.Components;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.os.*;
import android.speech.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FlyRecordingFeed;
import org.telegram.messenger.R;
import java.io.OutputStream;
import java.util.List;
import static org.telegram.messenger.AndroidUtilities.dp;

/** Companion to the voice-note composer. The recorder owns all gestures and the microphone. */
final class FlyLiveVoice extends LinearLayout implements ViewTreeObserver.OnPreDrawListener {
    private static final String[] CODES = {"ru-RU", "en-US", "kk-KZ"};
    private static final String[] LABELS = {"Русский", "English", "Қазақша"};
    private final int account, guid;
    private final FrameLayout host;
    private final View anchor;
    private final SharedPreferences prefs;
    private final TextView language, caption;
    private final int[] at = new int[2], origin = new int[2];
    private String committed = "", text = "";
    private int generation, index;
    private SpeechRecognizer recognizer;
    private ParcelFileDescriptor read;
    private FlyRecordingFeed feed;
    private PopupMenu menu;
    private final Runnable timeout = () -> finish("Нет ответа • Повторить");
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);

    FlyLiveVoice(FrameLayout host, View anchor, int account, int guid) {
        super(host.getContext());
        this.host = host;
        this.anchor = anchor;
        this.account = account;
        this.guid = guid;
        prefs = getContext().getSharedPreferences("fly_voice_" + account, Context.MODE_PRIVATE);
        index = Math.max(0, Math.min(CODES.length - 1, prefs.getInt("language", 0)));
        setOrientation(VERTICAL);
        setPadding(dp(7), 0, dp(7), dp(7));
        LinearLayout toolbar = new LinearLayout(getContext());
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView gear = button("", R.drawable.msg_settings);
        gear.setContentDescription("Настройки голосового ввода");
        gear.setGravity(Gravity.CENTER);
        gear.setPadding(dp(9),0,dp(9),0);
        toolbar.addView(gear, dp(42), dp(42));
        language = button(LABELS[index] + "  ⌃", R.drawable.msg_language);
        LayoutParams lp = new LayoutParams(-2,dp(42));
        lp.leftMargin = dp(7);
        toolbar.addView(language,lp);
        addView(toolbar,-1,dp(46));
        caption = button("",0);
        caption.setHint("Голосовой ввод…");
        caption.setHintTextColor(0xffa5b8d7);
        caption.setTextSize(17);
        caption.setEllipsize(TextUtils.TruncateAt.START);
        caption.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        caption.setPadding(dp(19),0,dp(14),0);
        caption.setBackground(glass(0xef253552, 0xe31b4058));
        LayoutParams bottom = new LayoutParams(-1,dp(46));
        bottom.topMargin = dp(6);
        addView(caption,bottom);
        gear.setOnClickListener(v -> options(v,false));
        language.setOnClickListener(v -> options(v,true));
        caption.setOnClickListener(v -> {
            if (recognizer == null) start();
            else if (!text.isEmpty()) copy();
            else options(v,false);
        });
        caption.setOnLongClickListener(v -> { if (!text.isEmpty()) copy(); else options(v,false); return true; });
        setWillNotDraw(false);
        setAlpha(0f);
        host.addView(this, new FrameLayout.LayoutParams(1, dp(105), Gravity.LEFT | Gravity.TOP));
        host.getViewTreeObserver().addOnPreDrawListener(this);
        animate().alpha(1f).setDuration(155).start();
        if (prefs.getBoolean("auto",true)) start();
        else caption.setText("Включить голосовой ввод");
    }

    private void copy() {
        if (AndroidUtilities.addToClipboard(text)) Toast.makeText(getContext(),"Текст скопирован",Toast.LENGTH_SHORT).show();
    }

    private static GradientDrawable glass(int a, int b) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        d.setCornerRadius(dp(24));
        d.setStroke(1,0x52cfe9ff);
        return d;
    }

    private TextView button(String title, int icon) {
        TextView v = new TextView(getContext());
        v.setSingleLine();
        v.setText(title);
        v.setTextColor(Color.WHITE);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(13),0,dp(13),0);
        v.setBackground(glass(0xef263747,0xee182635));
        if (icon != 0) {
            Drawable d = getContext().getDrawable(icon).mutate();
            d.setTint(Color.WHITE);
            d.setBounds(0,0,dp(24),dp(24));
            v.setCompoundDrawables(d,null,null,null);
            v.setCompoundDrawablePadding(dp(6));
        }
        return v;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0) return;
        rim.setStyle(Paint.Style.STROKE);
        rim.setShader(new LinearGradient(0,0,w,h,new int[]{0xff628cff,0xff90ccff,0xffac82ff,0xff4be4ff},null,Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (recognizer == null || getWidth() <= dp(16)) return;
        float t = (float)Math.sin(SystemClock.uptimeMillis() * 0.004);
        for (int i = 5; i >= 0; i--) {
            rim.setStrokeWidth(i == 0 ? dp(1) : dp(i*2));
            rim.setAlpha((int)(i == 0 ? 190 + t*42 : (6-i)*6 + 4*t));
            c.drawRoundRect(dp(7),dp(52),getWidth()-dp(7),dp(98),dp(23),dp(23),rim);
        }
        postInvalidateDelayed(50);
    }

    @Override public boolean onPreDraw() {
        if (!anchor.isAttachedToWindow() || !anchor.isShown()) {
            setVisibility(INVISIBLE);
            return true;
        }
        anchor.getLocationInWindow(at);
        host.getLocationInWindow(origin);
        int width = anchor.getWidth() - dp(52);
        if (width < dp(164) || at[1]-origin[1] < dp(110)) {
            setVisibility(INVISIBLE);
            return true;
        }
        if (getLayoutParams().width != width) {
            getLayoutParams().width = width;
            requestLayout();
        }
        setVisibility(VISIBLE);
        setX(at[0]-origin[0]);
        setY(at[1]-origin[1]-dp(105));
        return true;
    }

    private void options(View v, boolean languages) {
        menu = new PopupMenu(getContext(),v);
        if (languages) {
            for (int i=0;i<LABELS.length;i++) menu.getMenu().add(0,i,0,LABELS[i]).setCheckable(true).setChecked(index==i);
        } else {
            menu.getMenu().add(0,0,0,"Включать при записи").setCheckable(true).setChecked(prefs.getBoolean("auto",true));
            menu.getMenu().add(0,1,1,recognizer==null ? "Начать распознавание" : "Остановить распознавание");
            if (!text.isEmpty()) menu.getMenu().add(0,2,2,"Скопировать текст");
        }
        menu.setOnMenuItemClickListener(item -> {
            if (languages) {
                index = item.getItemId();
                language.setText(LABELS[index]+"  ⌃");
                prefs.edit().putInt("language",index).apply();
                start();
            } else if (item.getItemId()==0) {
                prefs.edit().putBoolean("auto",!item.isChecked()).apply();
                if (item.isChecked()) finish("Включить голосовой ввод"); else start();
            } else if (item.getItemId()==2) copy();
            else if (recognizer!=null) finish("Продолжить голосовой ввод"); else start();
            return true;
        });
        menu.show();
    }

    void close() {
        if (menu!=null) menu.dismiss();
        if (host.getViewTreeObserver().isAlive()) host.getViewTreeObserver().removeOnPreDrawListener(this);
        finish("");
        text = committed = "";
        caption.setText("");
        host.removeView(this);
    }

    private void finish(String status) {
        generation++;
        removeCallbacks(timeout);
        if (feed != null) { feed.close(); feed = null; }
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (RuntimeException ignored) {}
            recognizer=null;
        }
        if (read!=null) { try { read.close(); } catch (Exception ignored) {} read=null; }
        caption.setText(text.isEmpty() ? status : text);
        invalidate();
    }

    private void start() {
        finish("");
        if (Build.VERSION.SDK_INT < 33) { caption.setText("Нужен Android 13 или новее"); return; }
        final int id = generation;
        committed = text;
        try {
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(getContext())) {
                finish("Нет офлайн-распознавания");
                return;
            }
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(getContext());
            final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            read = pipe[0];
            final FlyRecordingFeed source = feed = new FlyRecordingFeed(account,guid);
            new Thread(() -> {
                try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    byte[] chunk;
                    while ((chunk = source.take()) != null) out.write(chunk);
                } catch (Exception ignored) {
                    AndroidUtilities.runOnUIThread(() -> { if (id==generation) finish("Повторить голосовой ввод"); });
                }
            },"FlyVoiceInput").start();
            recognizer.setRecognitionListener(new RecognitionListener() {
                private void result(Bundle b, boolean commit) {
                    if (generation != id || b==null) return;
                    List<String> matches=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (matches==null || matches.isEmpty() || TextUtils.isEmpty(matches.get(0))) return;
                    text = (committed + " " + matches.get(0)).trim();
                    if (commit) committed=text;
                    caption.setText(text);
                    removeCallbacks(timeout);
                    postDelayed(timeout,45000);
                }
                @Override public void onResults(Bundle b) { if (id==generation) { result(b,true); onEndOfSegmentedSession(); } }
                @Override public void onSegmentResults(Bundle b) { result(b,true); }
                @Override public void onPartialResults(Bundle b) { result(b,false); }
                @Override public void onEndOfSegmentedSession() { if (generation==id) finish("Повторить голосовой ввод"); }
                @Override public void onError(int e) {
                    if (generation==id) finish(e==12 || e==13 ? "Нужен пакет языка • Сменить" : "Не распознано • Повторить");
                }
                @Override public void onReadyForSpeech(Bundle b) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float v) {}
                @Override public void onBufferReceived(byte[] b) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onEvent(int e,Bundle b) {}
            });
            recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE,CODES[index])
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE,read)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE,16000)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT,1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING,AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION,RecognizerIntent.EXTRA_AUDIO_SOURCE));
            postDelayed(timeout,45000);
            invalidate();
        } catch (Exception unavailable) { finish("Офлайн-ввод недоступен"); }
    }
}
