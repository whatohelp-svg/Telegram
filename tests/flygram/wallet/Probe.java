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
            TextView copy = find(root, "Copy address");
            if (copy == null || !copy.isShown() || !copy.performClick()) throw new AssertionError("copy");
            ClipboardManager cm = activity.getSystemService(ClipboardManager.class);
            if (!data.contentEquals(cm.getPrimaryClip().getItemAt(0).getText())) throw new AssertionError("address");
        });
        SystemClock.sleep(800);
        ui(() -> {
            TextView qr = find(sheet.getWindow().getDecorView(),"Show QR code");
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
    private static void put(Object o, String name, Object v) throws Exception {
        o.getClass().getField(name).set(o, v);
    }

    private void checkVoice() throws Exception {
        String tg = "org.telegram.tgnet.TLRPC$";
        Class<?> msg = Class.forName("org.telegram.messenger.MessageObject");
        Object raw = Class.forName(tg + "TL_message").newInstance();
        Object peer = Class.forName(tg + "TL_peerUser").newInstance();
        put(peer, "user_id", 123456789L);
        put(raw, "peer_id", peer);
        put(raw, "from_id", peer);
        put(raw, "message", "");
        put(raw, "id", 100);
        Object media = Class.forName(tg + "TL_messageMediaDocument").newInstance();
        Object document = Class.forName(tg + "TL_document").newInstance();
        put(document, "mime_type", "audio/ogg");
        Object audio = Class.forName(tg + "TL_documentAttributeAudio").newInstance();
        put(audio, "voice", true);
        ((java.util.List)document.getClass().getField("attributes").get(document)).add(audio);
        put(media, "document", document);
        put(raw, "media", media);
        Object m = msg.getConstructor(int.class, Class.forName(tg + "Message"), boolean.class, boolean.class)
                .newInstance(0,raw,false,false);
        Class<?> input = Class.forName("org.telegram.ui.Components.ChatActivityEnterView");
        Class<?> engine = Class.forName("org.telegram.ui.Components.FlySpeech");
        java.lang.reflect.Constructor<?> init = engine.getDeclaredConstructor(Activity.class,input,File.class);
        init.setAccessible(true);
        Object session = init.newInstance(activity, null, new File(activity.getFilesDir(), "fixture.ogg"));
        java.lang.reflect.Field dialog = engine.getDeclaredField("dialog");
        dialog.setAccessible(true);
        if (dialog.get(session) != null) throw new AssertionError("voice opened a dialog");
        for (Object[] pair : new Object[][] {{"voice", m}, {"windowRoot", activity.getWindow().getDecorView()},
                {"active", session}, {"transcript","Voice fixture"}}) {
            java.lang.reflect.Field field = engine.getDeclaredField((String)pair[0]);
            field.setAccessible(true);
            field.set(session, pair[1]);
        }
        Method finish = engine.getDeclaredMethod("finish", String.class);
        finish.setAccessible(true);
        finish.invoke(session, "Done");
        if (!Boolean.TRUE.equals(msg.getMethod("isVoiceTranscriptionOpen").invoke(m))
                || !"Voice fixture".equals(msg.getMethod("getVoiceTranscription").invoke(m).toString())
                || ((Float)msg.getMethod("measureVoiceTranscriptionHeight").invoke(m)) <= 0)
            throw new AssertionError("voice did not expand");
        if (!Boolean.TRUE.equals(Class.forName("org.telegram.ui.Components.TranscribeButton")
                .getMethod("isVideoTranscriptionOpen",msg).invoke(null,m))) throw new AssertionError("cannot collapse initial voice");
        put(raw,"voiceTranscriptionOpen",false);
        if (Boolean.TRUE.equals(msg.getMethod("isVoiceTranscriptionOpen").invoke(m))
                || Boolean.TRUE.equals(engine.getMethod("local",msg).invoke(null,m)))
            throw new AssertionError("collapsed voice lost cache");
        android.util.Log.i("WalletProbe","inline voice fixture passed");
    }

    private void checkGiftCard() throws Exception {
        ui(() -> {
            String wallet = "org.telegram.ui.Wallet.";
            Object fragment = Class.forName("org.telegram.ui.LaunchActivity").getMethod("getLastFragment").invoke(null);
            Class<?> userType = Class.forName("org.telegram.tgnet.TLRPC$User");
            Object user = Class.forName("org.telegram.tgnet.TLRPC$TL_user").newInstance();
            put(user,"id",123456789L);
            put(user,"first_name","Test");
            Object layout = Class.forName(wallet + "FlyStarsPanel").getMethod("profileLayout",int.class,userType)
                    .invoke(null,0,user);
            Class<?> card = Class.forName(wallet + "ProfileWalletCardDialog");
            sheet = (Dialog) card.getConstructor(Class.forName("org.telegram.ui.ActionBar.BaseFragment"),
                    Class.forName("org.telegram.ui.Components.ProfileBalanceView"),userType,
                    Class.forName("org.telegram.tgnet.tl.TL_wallet$card"),boolean.class)
                    .newInstance(fragment,null,user,layout,true);
            sheet.show();
        });
        long start = SystemClock.elapsedRealtime();
        boolean[] ready = new boolean[1];
        for (int n=0;n<100 && !ready[0];n++) {
            SystemClock.sleep(180);
            ui(() -> {
                java.lang.reflect.Field progress = sheet.getClass().getDeclaredField("progress");
                progress.setAccessible(true);
                ready[0] = progress.getFloat(sheet) >= .999f && sheet.getWindow().getDecorView().hasWindowFocus();
            });
        }
        if (!ready[0]) throw new AssertionError("gift animation did not settle");
        android.util.Log.i("WalletProbe","card ready after ms " + (SystemClock.elapsedRealtime()-start));
        SystemClock.sleep(2500);
        try (FileOutputStream output = activity.openFileOutput("gift.png",0)) {
            getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,output);
        }
        ui(() -> {
            int previous = -1;
            for (String name : new String[]{"giftPill", "sendPill"}) {
                java.lang.reflect.Field field = sheet.getClass().getDeclaredField(name);
                field.setAccessible(true);
                View v = (View)field.get(sheet);
                String label = name.equals("giftPill") ? "Send a Gift" : "Gift Stars";
                if (!label.contentEquals(v.getContentDescription()) || !v.isShown() || v.getAlpha() < .9f
                        || !v.hasOnClickListeners() || v.getHeight() <= 0 || v.getTop() <= previous)
                    throw new AssertionError("card action " + label + " top=" + v.getTop() + " alpha=" + v.getAlpha());
                previous = v.getBottom();
            }
            sheet.dismiss();
            android.util.Log.i("WalletProbe","gift actions visible, separate and clickable");
        });
        SystemClock.sleep(650);
    }

    private void checkLanguageAndTabs() throws Exception {
        Class<?> lc = Class.forName("org.telegram.messenger.LocaleController");
        Object controller = lc.getMethod("getInstance").invoke(null);
        java.lang.reflect.Field locale = lc.getDeclaredField("currentLocale");
        locale.setAccessible(true);
        Object original = locale.get(controller);
        Method text = Class.forName("org.telegram.ui.Components.FlyText").getMethod("flyText",String.class,String.class);
        try {
            for (String code : new String[]{"ru","en","fr"}) {
                locale.set(controller, new java.util.Locale(code));
                if (!(code.equals("ru") ? "Звёзды":"Stars").equals(text.invoke(null,"Stars","Звёзды")))
                    throw new AssertionError("app locale " + code);
            }
        } finally { locale.set(controller,original); }
        Class<?> tabs = Class.forName("org.telegram.ui.Components.FlySegments");
        LinearLayout panel = (LinearLayout) tabs.getConstructor(Context.class,int.class,int.class)
                .newInstance(activity,0xff1979c2,0xffffce61);
        panel.addView(new TextView(activity),130,60);
        panel.addView(new TextView(activity),170,60);
        panel.measure(View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(60,View.MeasureSpec.EXACTLY));
        panel.layout(0,0,300,60);
        for (boolean right : new boolean[]{false,true,false}) {
            tabs.getMethod("select",boolean.class).invoke(panel,right);
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(300,60,android.graphics.Bitmap.Config.ARGB_8888);
            panel.draw(new android.graphics.Canvas(b));
            int pixel = b.getPixel(right?215:65,30);
            if (android.graphics.Color.alpha(pixel) != 255 ||
                    (android.graphics.Color.red(pixel) > android.graphics.Color.blue(pixel)) != right ||
                    b.getPixel(right?65:215,30) != 0)
                throw new AssertionError("wrong currency highlight");
            b.recycle();
        }
        android.util.Log.i("WalletProbe","app locale and currency tabs passed");
    }

    private LinearLayout glassPanel;
    private void checkGlass() throws Exception {
        Class<?> tabs = Class.forName("org.telegram.ui.Components.FlySegments");
        Method select = tabs.getMethod("select",boolean.class);
        Class<?> lite = Class.forName("org.telegram.messenger.LiteMode");
        int flag = lite.getField("FLAG_LIQUID_GLASS").getInt(null);
        ui(() -> {
            lite.getMethod("setPowerSaverLevel",int.class).invoke(null,0);
            lite.getMethod("toggleFlag",int.class,boolean.class).invoke(null,flag,true);
            glassPanel = (LinearLayout) tabs.getConstructor(Context.class,int.class,int.class)
                    .newInstance(activity,0xff1979c2,0xffffce61);
            glassPanel.setBackgroundColor(0xff17222e);
            for (String name : new String[]{"GRAM","Stars"}) {
                TextView item = new TextView(activity);
                item.setText(name);
                item.setTextColor(0xffffffff);
                item.setGravity(Gravity.CENTER);
                boolean right = name.equals("Stars");
                item.setOnClickListener(v -> {
                    try { select.invoke(glassPanel,right); } catch(Exception e) { throw new AssertionError(e); }
                });
                glassPanel.addView(item,new LinearLayout.LayoutParams(0, -1, 1));
            }
            activity.addContentView(glassPanel,new FrameLayout.LayoutParams(800,124,Gravity.CENTER));
            select.invoke(glassPanel,false);
        });
        SystemClock.sleep(1050);
        ui(() -> glassPanel.getChildAt(1).performClick());
        SystemClock.sleep(700);
        ui(() -> {
            if (!glassPanel.getChildAt(1).isSelected()) throw new AssertionError("tap did not select Stars");
            long now = SystemClock.uptimeMillis();
            for (int i=0;i<5;i++) {
                MotionEvent event = MotionEvent.obtain(now,now+16*i,i==0?MotionEvent.ACTION_DOWN:i==4?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,
                        glassPanel.getWidth()*(.8f-i*.15f),60,0);
                glassPanel.dispatchTouchEvent(event);
                event.recycle();
            }
        });
        SystemClock.sleep(700);
        ui(() -> {
            java.lang.reflect.Field field = tabs.getDeclaredField("glass");
            field.setAccessible(true);
            Object glass = field.get(glassPanel);
            java.lang.reflect.Field lens = glass.getClass().getDeclaredField("lens");
            java.lang.reflect.Field failed = glass.getClass().getDeclaredField("failed");
            lens.setAccessible(true);
            failed.setAccessible(true);
            if (!glassPanel.isHardwareAccelerated() || failed.getBoolean(glass) || lens.get(glass)==null ||
                    !glassPanel.getChildAt(0).isSelected()) throw new AssertionError("hardware glass or drag failed");
            ((ViewGroup)glassPanel.getParent()).removeView(glassPanel);
            android.util.Log.i("WalletProbe","hardware liquid shader, tap and drag passed");
        });
    }

    private void checkStudio() throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(40,40,android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(0xffe20066);
        Method create = Class.forName("org.telegram.ui.FlyStudio").getDeclaredMethod("poster",android.graphics.Bitmap.class);
        create.setAccessible(true);
        byte[] compressed = (byte[])create.invoke(null,b);
        b.recycle();
        try (java.util.zip.GZIPInputStream in = new java.util.zip.GZIPInputStream(new ByteArrayInputStream(compressed))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096]; int n;
            while ((n=in.read(buf)) != -1) out.write(buf,0,n);
            org.json.JSONObject image = new org.json.JSONObject(out.toString("UTF-8"));
            if (image.getInt("w") != 512 || image.getInt("h") != 512 ||
                    image.getJSONArray("layers").getJSONObject(0).getJSONArray("shapes").length()!=40)
                throw new AssertionError("gift conversion");
        }
        Class<?> balance = Class.forName("org.telegram.ui.Components.ProfileBalanceView");
        Class<?> provider = Class.forName("org.telegram.ui.ActionBar.Theme$ResourcesProvider");
        View v = (View)balance.getConstructor(Context.class,provider).newInstance(activity,null);
        for (boolean gram : new boolean[]{true,false}) {
            balance.getMethod("setHasGram",boolean.class).invoke(v,gram);
            balance.getMethod("setBalance",long.class).invoke(v,gram?3000000000L:1001L);
            String label = v.getContentDescription().toString();
            if (gram ? !label.contains("3") : !label.replaceAll("[^0-9]","").equals("1001")) throw new AssertionError("balance");
            balance.getMethod("setBalance",long.class).invoke(v,-1L);
            if (v.getContentDescription().toString().matches(".*[0-9].*")) throw new AssertionError("public balance");
        }
        android.util.Log.i("WalletProbe","gift poster, private and hidden amounts passed");
    }

    private View action(View v, String label) {
        if (label.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++) {
                View hit=action(g.getChildAt(i),label);
                if(hit!=null) return hit;
            }
        }
        return null;
    }

    private void username(String code, String name, int kind) throws Exception {
        final boolean ru=code.equals("ru");
        final String prefix="org.telegram.";
        Class<?> lc=Class.forName(prefix+"messenger.LocaleController");
        Object controller=lc.getMethod("getInstance").invoke(null);
        java.lang.reflect.Field locale=lc.getDeclaredField("currentLocale");
        locale.setAccessible(true);
        Object original=locale.get(controller);
        ui(()->{
            locale.set(controller,new java.util.Locale(code));
            Object user=Class.forName(prefix+"tgnet.TLRPC$TL_user").newInstance();
            put(user,"id",135796L); put(user,"first_name","Alex"); put(user,"username","cloud_test");
            Class<?> details=Class.forName(prefix+"tgnet.tl.TL_fragment$TL_collectibleInfo");
            Object info=details.newInstance();
            put(info,"purchase_date",1788609600);
            put(info,"currency",kind==1?"XTR":"USD"); put(info,"amount",kind==1?50L:1700L);
            put(info,"crypto_currency",kind==1?"":"TON"); put(info,"crypto_amount",kind==1?0L:25000000000L);
            put(info,"url","https://fragment.com/username/"+name);
            Class.forName(prefix+"ui.FragmentUsernameBottomSheet").getMethod("open",Context.class,int.class,String.class,
                Class.forName(prefix+"tgnet.TLObject"),details,Class.forName(prefix+"ui.ActionBar.Theme$ResourcesProvider"))
                .invoke(null,activity,0,name,user,kind==2?null:info,null);
        });
        SystemClock.sleep(2400);
        try (FileOutputStream out=activity.openFileOutput("username"+kind+".png",0)) {
            getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
        }
        ui(()->{
            View root=null;
            for(View v:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                if (find(v,"@"+name)!=null && v.isShown()) root=v;
            }
            if(root==null)throw new AssertionError("username window");
            TextView title=find(root,"@"+name);
            if(!title.isShown() || title.getHeight()<5 || title.getLineCount()!=1)throw new AssertionError("title geometry");
            if(title.getLayout().getEllipsisCount(0)!=0 || title.getLayout().getLineEnd(0)!=name.length()+1
                || title.getPaint().measureText("@"+name)>title.getWidth()+1)
                throw new AssertionError("cropped username " + name);
            android.util.Log.i("WalletProbe","handle width "+title.getPaint().measureText("@"+name)+" inside "+title.getWidth());
            if(find(root,"cloud_test.t.me")==null||find(root,ru?"Привязано к Alex":"Assigned to Alex")==null ||
                find(root,ru?"Имя пользователя FlyGram":"FlyGram Username")==null)throw new AssertionError("owner or locale");
            if ((find(root,ru?"Дата покупки":"Purchase date")!=null)!=(kind!=2))throw new AssertionError("date row");
            if(kind==0 && (find(root,"\uFFFC 25 ≈17 $")==null))throw new AssertionError("crypto and fiat");
            if(kind==1 && find(root,"50 ★")==null)throw new AssertionError("XTR");
            View button=action(root,ru?"Копировать ссылку":"Copy link");
            if(button==null ||!button.isShown()||!button.performClick())throw new AssertionError("copy action");
            ClipboardManager clipboard=activity.getSystemService(ClipboardManager.class);
            CharSequence link=clipboard.getPrimaryClip().getItemAt(0).getText();
            if (!("https://t.me/"+name).contentEquals(link))throw new AssertionError("unexpected link "+link);
            android.util.Log.i("WalletProbe","username card "+kind+" "+code+" passed");
        });
        sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        SystemClock.sleep(6200);
        ui(()->locale.set(controller,original));
    }

    private void testMarketAndProfile() throws Exception {
        String prefix="org.telegram.";
        String tl=prefix+"tgnet.tl.TL_stars$";
        Class<?> baseGift=Class.forName(tl+"StarGift");
        Method matches=Class.forName(prefix+"ui.Gifts.GiftSheet").getDeclaredMethod("matchesMarket",baseGift,String.class);
        matches.setAccessible(true);
        Object bear=Class.forName(tl+"TL_starGiftUnique").newInstance();
        put(bear,"title","Santa Bear"); put(bear,"num",321); put(bear,"slug","SantaBear-321");
        Object attr=Class.forName(tl+"starGiftAttributeBackdrop").newInstance();
        put(attr,"name","Emerald");
        ((java.util.List)baseGift.getField("attributes").get(bear)).add(attr);
        for(String q:new String[]{"santa","bear","#321","emerald","santabear-321",""}) {
            if(!(boolean)matches.invoke(null,bear,q))throw new AssertionError("market "+q);
        }
        if((boolean)matches.invoke(null,bear,"diamond"))throw new AssertionError("market unrelated hit");
        String stars=prefix+"ui.Stars.";
        Class<?> viewType=Class.forName(stars+"ProfileGiftsView");
        Class<?> photo=Class.forName(prefix+"ui.ProfileActivity$AvatarImageView");
        Class<?> resources=Class.forName(prefix+"ui.ActionBar.Theme$ResourcesProvider");
        float d=activity.getResources().getDisplayMetrics().density;
        int w=Math.round(400*d), h=Math.round(302*d), r=Math.round(48*d);
        View avatar=new View(activity);
        avatar.layout(w/2-r,Math.round(103*d)-r,w/2+r,Math.round(103*d)+r);
        View view=(View)viewType.getConstructor(Context.class,int.class,long.class,View.class,photo,resources)
            .newInstance(activity,0,123456789L,avatar,null,null);
        java.lang.reflect.Field bubbles=viewType.getDeclaredField("bubbles");
        bubbles.setAccessible(true); bubbles.setBoolean(view,true);
        View front=(View)viewType.getMethod("getFrontLayer").invoke(view);
        view.layout(0,0,w,h);front.layout(0,0,w,h);
        viewType.getMethod("setBounds",float.class,float.class,float.class,boolean.class,int.class)
            .invoke(view,0f,(float)w,35*d,false,Math.round(171*d));
        viewType.getMethod("setExpandCoords",float.class).invoke(view,(float)h);
        Method collapse=viewType.getMethod("setCollapseProgress",float.class,boolean.class);
        collapse.invoke(view,1f,false);
        java.lang.reflect.Field field=viewType.getDeclaredField("orbit");
        field.setAccessible(true);
        Object orbit=field.get(view);
        orbit.getClass().getMethod("setIds",long[].class,boolean.class).invoke(orbit,new long[]{1,2,3,4,5,6},false);
        Class<?> status=Class.forName(prefix+"tgnet.TLRPC$TL_emojiStatusCollectible");
        Class<?> gift=Class.forName(stars+"ProfileGiftsView$Gift");
        java.util.List gifts=(java.util.List)viewType.getField("gifts").get(view);
        java.lang.reflect.Field sparkles=gift.getDeclaredField("sparkles");
        sparkles.setAccessible(true);
        for(long i=1;i<=6;i++) {
            Object emoji=status.newInstance();
            put(emoji,"collectible_id",i);put(emoji,"center_color",0x5577bb);
            Object item=gift.getConstructor(viewType,status).newInstance(view,emoji);
            put(item,"drop",Class.forName(stars+"GiftDropShader").getMethod("create",int.class).invoke(null,0xff5577bb));
            sparkles.set(item,Class.forName(stars+"ProfileGiftSparkles").getConstructor(long.class).newInstance(i));
            gifts.add(item);
        }
        android.graphics.RenderNode node=new android.graphics.RenderNode("testProfile");
        node.setPosition(0,0,w,h);
        android.graphics.Canvas canvas=node.beginRecording();
        view.draw(canvas);front.draw(canvas);
        node.endRecording();
        for(Object item:gifts) {
            android.graphics.RectF box=(android.graphics.RectF)gift.getField("bounds").get(item);
            if(box.isEmpty()||!Float.isFinite(box.centerX()))throw new AssertionError("bubble placement "+box);
        }
        collapse.invoke(view,0f,false);
        canvas=node.beginRecording();
        view.draw(canvas);front.draw(canvas);
        node.endRecording();
        java.lang.reflect.Field visible=viewType.getDeclaredField("bubblesVisible");
        visible.setAccessible(true);
        if(visible.getBoolean(view))throw new AssertionError("collapsed gifts");
        android.util.Log.i("WalletProbe","market, 6 hardware drops and collapse passed");
    }

    private void telegramStyle() throws Exception {
        String base = "org.telegram.ui.";
        Class<?> codes = Class.forName(base+"SecurityCodeChatHiddenActivity");
        Method protectedChat = codes.getMethod("isSecurityCodeChat",long.class);
        for (long id : new long[]{777000,489000,12345,-777000}) {
            if ((boolean)protectedChat.invoke(null,id) != (id == 777000 || id == 489000)) throw new AssertionError("code chat");
        }
        Class<?> picker = Class.forName(base+"Components.MessageStylePickerView");
        View view=(View)picker.getConstructor(Context.class,Class.forName(base+"ActionBar.Theme$ResourcesProvider")).newInstance(activity,null);
        int w=activity.getResources().getDisplayMetrics().widthPixels;
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),0);
        int h=view.getMeasuredHeight();
        view.layout(0,0,w,h);
        for(int i=0;i<2;i++) {
            picker.getMethod("setSelected",int.class,boolean.class).invoke(view,i,false);
            android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
            b.eraseColor(0xff1e2a38);
            view.draw(new android.graphics.Canvas(b));
            try(FileOutputStream out=activity.openFileOutput("style"+i+".png",0)){
                b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);
            }
        }
        String stars=base+"Stars.";
        if(Class.forName(stars+"GiftDropShader").getMethod("create",int.class).invoke(null,0xff3388ff)==null ||
            Class.forName(stars+"GiftLightShader").getMethod("create").invoke(null)==null)throw new AssertionError("AGSL");
        Class<?> orbit=Class.forName(stars+"ProfileGiftOrbit");
        Object rings=orbit.newInstance();
        orbit.getField("centerX").setDouble(rings,200);
        orbit.getField("centerY").setDouble(rings,150);
        orbit.getMethod("setIds",long[].class,boolean.class).invoke(rings,new long[]{1,2,3,4,5,6},false);
        Method tick=orbit.getMethod("step",double.class,double.class,boolean.class,Class.forName(stars+"ProfileMusicPulseSource"));
        for(int n=0;n<80;n++) tick.invoke(rings,1d/60,n/60d,false,null);
        Object first=orbit.getMethod("find",long.class).invoke(rings,1L);
        java.lang.reflect.Field x=first.getClass().getField("x");
        double before=x.getDouble(first);
        orbit.getMethod("startSpin").invoke(rings);
        orbit.getMethod("drag",double.class,double.class).invoke(rings,155d,1d);
        tick.invoke(rings,1d/60,81d/60,false,null);
        double after=x.getDouble(first);
        if(!Double.isFinite(after) || Math.abs(after-before)<.01)throw new AssertionError("orbit swipe");
        orbit.getMethod("cancelTouch").invoke(rings);
        android.util.Log.i("WalletProbe","AGSL, orbit, security and picker passed "+before+" -> "+after);
    }

    private void usernames() throws Exception {
        ui(()->{
            Class<?> theme=Class.forName("org.telegram.ui.ActionBar.Theme");
            Object night=theme.getMethod("getTheme",String.class).invoke(null,"Dark Blue");
            theme.getMethod("applyTheme",Class.forName("org.telegram.ui.ActionBar.Theme$ThemeInfo"),boolean.class,boolean.class)
                    .invoke(null,night,false,true);
        });
        SystemClock.sleep(850);
        username("ru","monkdefi",0);
        username("ru","crow",3);
        username("en","long_username_for_a_test_profile",1);
        username("ru","testuser",2);
        ui(this::telegramStyle);
        ui(this::testMarketAndProfile);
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
            ui(this::checkLanguageAndTabs);
            ui(this::checkVoice);
            checkGiftCard();
            checkGlass();
            ui(this::checkStudio);
            usernames();
            out.putString("probe", "passed");
            finish(Activity.RESULT_OK, out);
        } catch (Throwable t) {
            out.putString("failure",android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, out);
        }
    }
}
