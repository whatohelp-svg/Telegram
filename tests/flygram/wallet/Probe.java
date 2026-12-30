package org.flygram.walletcheck;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;

public class Probe extends Instrumentation {
    Activity activity;
    Dialog sheet;
    Throwable failure;
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    private TextView find(View v, String label) {
        if (v instanceof TextView && label.contentEquals(((TextView)v).getText())) return (TextView)v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0; i<group.getChildCount(); i++) {
                TextView hit = find(group.getChildAt(i), label);
                if (hit!=null) return hit;
            }
        }
        return null;
    }
    interface Step { void run() throws Exception; }
    void ui(Step task) {
        runOnMainSync(() -> { try { task.run(); } catch (Throwable t) { failure = t; } });
        if (failure != null) throw new AssertionError(failure);
    }
    void check(String data, boolean stars) throws Exception {
        ui(() -> {
            Class<?> wallet = Class.forName("org.telegram.ui.Wallet.WalletActivity");
            Class<?> provider = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
            Method open = wallet.getDeclaredMethod("createReceiveSheet", Context.class, String.class, provider, boolean.class);
            open.setAccessible(true);
            sheet = (Dialog) open.invoke(null, activity, data, null, stars);
            android.util.Log.i("WalletProbe", "QR sheet stars=" + stars);
            sheet.show();
        });
        SystemClock.sleep(3200);
        try (FileOutputStream output = activity.openFileOutput(stars ? "stars.png" : "gram.png", 0)) {
            getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output);
        }
        ui(() -> {
            View root = sheet.getWindow().getDecorView();
            if (find(root, "LOC_ERR:null") != null) throw new AssertionError("missing translation");
            TextView copy = find(root, "Копировать адрес");
            if (copy == null || !copy.isShown() || !copy.performClick()) throw new AssertionError("copy");
            ClipboardManager cm = activity.getSystemService(ClipboardManager.class);
            if (!data.contentEquals(cm.getPrimaryClip().getItemAt(0).getText())) throw new AssertionError("address");
        });
        SystemClock.sleep(800);
        ui(() -> {
            TextView qr = find(sheet.getWindow().getDecorView(),"Показать QR-код");
            if (qr == null || !qr.isShown() || !qr.performClick()) throw new AssertionError("flip");
        });
        SystemClock.sleep(600);
        ui(() -> sheet.dismiss());
        SystemClock.sleep(500);
    }
    private void checkHeader() throws Exception {
        Class<?> header = Class.forName("org.telegram.ui.Components.ChatAvatarContainer");
        Class<?> fragment = Class.forName("org.telegram.ui.ActionBar.BaseFragment");
        Class<?> text = Class.forName("org.telegram.ui.ActionBar.SimpleTextView");
        View bar = (View)header.getConstructor(Context.class, fragment, boolean.class).newInstance(activity, null, false);
        header.getMethod("centerFlyContact").invoke(bar);
        header.getMethod("setOccupyStatusBar",boolean.class).invoke(bar, false);
        header.getMethod("setSubtitle",CharSequence.class).invoke(bar, "last seen at 15:38");
        Object title = header.getMethod("getTitleTextView").invoke(bar);
        text.getMethod("setText",CharSequence.class).invoke(title, "Пример#тест");
        android.graphics.drawable.Drawable badge = activity.getDrawable(android.R.drawable.btn_star_big_on);
        text.getMethod("setRightDrawable",android.graphics.drawable.Drawable.class).invoke(title, badge);
        float density = bar.getResources().getDisplayMetrics().density;
        int w = (int)(220*density), h = (int)(64*density);
        bar.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        bar.layout(0,0,w,h);
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xff252d3d);
        bar.draw(new android.graphics.Canvas(bitmap));
        try (FileOutputStream output = activity.openFileOutput("header.png", 0)) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output);
        }
        int nameWidth = (int) text.getMethod("getTextWidth").invoke(title);
        if (nameWidth <= 0 || badge.getBounds().left < nameWidth) throw new AssertionError("status overlap");
    }
    private void checkComposer() throws Exception {
        Class<?> input = Class.forName("org.telegram.ui.Components.ChatActivityEnterView");
        Class<?> container = Class.forName("org.telegram.ui.Components.SizeNotifierFrameLayout");
        Class<?> chat = Class.forName("org.telegram.ui.ChatActivity");
        Class<?> controls = Class.forName("org.telegram.ui.Components.chat.layouts.ChatActivitySideControlsButtonsLayout");
        Object frame = container.getConstructor(Context.class).newInstance(activity);
        View view = (View)input.getConstructor(Activity.class,container,chat,boolean.class).newInstance(activity, frame, null, true);
        input.getMethod("enableFlyDirectInput").invoke(view);
        // ChatActivity sets the delegate before binding the side controls. No actual dialog is attached.
        Class<?> callbacks = Class.forName(input.getName() + "$ChatActivityEnterViewDelegate");
        Object delegate = java.lang.reflect.Proxy.newProxyInstance(callbacks.getClassLoader(), new Class<?>[]{callbacks},
            (proxy, method, args) -> {
                Class<?> type = method.getReturnType();
                if (type == boolean.class) return false;
                if (type == int.class) return 0;
                if (type == long.class) return 0L;
                if (type == float.class) return 0f;
                return null;
            });
        input.getMethod("setDelegate", callbacks).invoke(view, delegate);
        Object side = controls.getConstructors()[0].newInstance(activity,null,null,null);
        input.getMethod("setSideButtonsForAttach",controls).invoke(view,side);
        int w = (int)(360 * activity.getResources().getDisplayMetrics().density);
        for (String draft : new String[]{"", "Вложение", "Проверяем поле ввода и скрепку при переносе текста на несколько строк. Пример сообщения.", ""}) {
            input.getMethod("setFieldText",CharSequence.class).invoke(view, draft);
            input.getMethod("checkSendButton",boolean.class).invoke(view,false);
            view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.AT_MOST));
            view.layout(0,0,w,view.getMeasuredHeight());
            View clip = (View)input.getMethod("getAttachButton").invoke(view);
            View emoji = (View)input.getMethod("getEmojiButton").invoke(view);
            EditText text = (EditText)input.getMethod("getEditField").invoke(view);
            android.util.Log.i("WalletProbe","draft length " + draft.length() + " clip " + clip.getAlpha() + " right " + clip.getRight() + " text " + text.getLeft() + ".." + text.getRight() + " emoji " + emoji.getLeft());
            if (clip.getVisibility()!=View.VISIBLE || clip.getAlpha()<.9f || clip.getWidth()==0
                    || text.getWidth()==0 || clip.getRight() > text.getLeft() || text.getRight() > emoji.getLeft()) {
                throw new AssertionError("attachment or emoji bounds");
            }
        }
    }
    @Override public void onStart() {
        Bundle out = new Bundle();
        try {
            Intent launch = new Intent().setClassName(getTargetContext().getPackageName(),"org.telegram.ui.LaunchActivity");
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ActivityMonitor monitor = addMonitor("org.telegram.ui.LaunchActivity", null, false);
            android.util.Log.i("WalletProbe","launch");
            getTargetContext().startActivity(launch);
            activity = waitForMonitorWithTimeout(monitor, 20000);
            removeMonitor(monitor);
            if (activity == null) throw new AssertionError("no launcher");
            SystemClock.sleep(3500);
            check("EQ"+ "abcdef1234567890abcdef1234567890abcdef12345678",false);
            check("flygram://stars/123456789/fixture",true);
            android.util.Log.i("WalletProbe","chat status");
            ui(this::checkHeader);
            ui(this::checkComposer);
            out.putString("probe", "passed");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable t) {
            out.putString("failure",android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, out);
        }
    }
}
