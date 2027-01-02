package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.Components.FlyText.flyText;
import static org.telegram.ui.Components.LayoutHelper.MATCH_PARENT;
import static org.telegram.ui.Components.LayoutHelper.WRAP_CONTENT;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.FlyPublicLinks;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_fragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ColoredImageSpan;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TableView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** The assignment and purchase belong to the tapped username, not necessarily the primary handle. */
final class FlyUsernameSheet {
    private static final String UNKNOWN = "—";

    static void open(Context context, String name, TLObject peer, TL_fragment.TL_collectibleInfo info,
                     Theme.ResourcesProvider theme) {
        if (context == null || TextUtils.isEmpty(name)) return;
        String handle = "@" + name;
        String link = "https://" + FlyPublicLinks.HOST + "/" + name;
        String display = null, primary = null;
        if (peer instanceof TLRPC.User) {
            TLRPC.User user = (TLRPC.User) peer;
            display = TextUtils.isEmpty(user.first_name) ? user.last_name : user.first_name;
            primary = UserObject.getPublicUsername(user);
        } else if (peer instanceof TLRPC.Chat) {
            TLRPC.Chat chat = (TLRPC.Chat) peer;
            display = chat.title;
            primary = ChatObject.getPublicUsername(chat);
        }
        if (TextUtils.isEmpty(display)) display = handle;
        String owner = TextUtils.isEmpty(primary) ? display : primary + "." + FlyPublicLinks.HOST;
        BottomSheet sheet = new BottomSheet(context, false, theme);
        sheet.setApplyTopPadding(false);
        sheet.setApplyBottomPadding(false);
        sheet.fixNavigationBarKey(Theme.key_dialogBackground);
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        Header header = new Header(context, name);
        body.addView(header, LayoutHelper.createLinear(MATCH_PARENT, 198));
        TextView title = text(context, 36, Color.WHITE);
        title.setText(handle);
        title.setTypeface(AndroidUtilities.getTypeface("fonts/username.ttf"));
        // singleLine enables horizontal scrolling, which makes Android size
        // the text against a virtual width instead of the visible card.
        title.setMaxLines(1);
        title.setHorizontallyScrolling(false);
        if (Build.VERSION.SDK_INT >= 26) {
            title.setAutoSizeTextTypeUniformWithConfiguration(10, 36, 1, TypedValue.COMPLEX_UNIT_DIP);
        } else {
            title.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                if (r > l && r-l != or-ol) {
                    float fit = title.getTextSize() * (r-l-2) / Math.max(1f, title.getPaint().measureText(handle));
                    title.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.min(dp(36), fit));
                }
            });
        }
        header.addView(title, LayoutHelper.createFrame(MATCH_PARENT, 54, Gravity.TOP, 18, 48, 18, 0));
        TextView subtitle = text(context, 14, 0xcfffffff);
        subtitle.setText(flyText("FlyGram Username", "Имя пользователя FlyGram"));
        header.addView(subtitle, LayoutHelper.createFrame(MATCH_PARENT, 24, Gravity.TOP, 12, 100, 12, 0));

        if (peer instanceof TLRPC.User || peer instanceof TLRPC.Chat) {
            LinearLayout chip = new LinearLayout(context);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackground(Theme.createRoundRectDrawable(dp(12), 0x39000000));
            chip.setPadding(dp(2), 0, dp(8), 0);
            BackupImageView avatar = new BackupImageView(context);
            avatar.setRoundRadius(dp(9));
            AvatarDrawable initials = new AvatarDrawable();
            initials.setInfo(peer);
            avatar.setForUserOrChat(peer, initials);
            chip.addView(avatar, LayoutHelper.createLinear(16, 16));
            TextView assignment = text(context, 11, Color.WHITE);
            assignment.setSingleLine();
            assignment.setEllipsize(TextUtils.TruncateAt.END);
            assignment.setText(Emoji.replaceEmoji(flyText("Assigned to ", "Привязано к ") + display,
                    assignment.getPaint().getFontMetricsInt(), false));
            chip.addView(assignment, LayoutHelper.createLinear(WRAP_CONTENT, WRAP_CONTENT, 5, 0, 0, 0));
            header.addView(chip, LayoutHelper.createFrame(WRAP_CONTENT, 20, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 20, 131, 20, 0));
        }

        ImageView menu = new ImageView(context);
        menu.setContentDescription(flyText("More options", "Ещё"));
        menu.setImageResource(R.drawable.ic_ab_other);
        menu.setColorFilter(Color.WHITE);
        menu.setScaleType(ImageView.ScaleType.CENTER);
        menu.setBackground(Theme.createSelectorDrawable(0x22ffffff, 1));
        menu.setOnClickListener(v -> {
            ItemOptions options = ItemOptions.makeOptions(sheet.getContainer(), theme, v);
            options.add(R.drawable.msg_copy, flyText("Copy username", "Копировать имя"), () -> {
                AndroidUtilities.addToClipboard(handle);
                BulletinFactory.of(sheet.getContainer(), theme).createCopyBulletin(LocaleController.getString(R.string.UsernameCopied)).show();
            });
            if (info != null && !TextUtils.isEmpty(info.url) && info.url.startsWith("https://")) {
                options.add(R.drawable.msg_openin, LocaleController.getString(R.string.FragmentUsernameOpen),
                        () -> Browser.openUrl(context, info.url));
            }
            options.show();
        });
        header.addView(menu, LayoutHelper.createFrame(44, 44, Gravity.TOP | Gravity.RIGHT, 0, 5, 5, 0));

        TableView table = new TableView(context, theme);
        row(table, flyText("Owner", "Владелец"), owner, theme);
        if (info != null) {
            row(table, flyText("Purchase date", "Дата покупки"), date(info.purchase_date), theme);
            row(table, flyText("Purchase price", "Цена покупки"), price(info, theme), theme);
        }
        body.addView(table, LayoutHelper.createLinear(MATCH_PARENT, WRAP_CONTENT, 13, 13, 13, 0));
        ButtonWithCounterView copy = new ButtonWithCounterView(context, theme).setRound();
        String copyLabel = flyText("Copy link", "Копировать ссылку");
        copy.setText(copyLabel, false);
        copy.setContentDescription(copyLabel);
        copy.setOnClickListener(v -> {
            AndroidUtilities.addToClipboard(link);
            BulletinFactory.of(sheet.getContainer(), theme).createCopyLinkBulletin().show();
        });
        body.addView(copy, LayoutHelper.createLinear(MATCH_PARENT, 46, 13, 13, 13, 16));
        sheet.setCustomView(scroll);
        sheet.show();
    }

    private static TextView text(Context context, int size, int color) {
        TextView view = new TextView(context);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(AndroidUtilities.bold());
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        return view;
    }

    private static void row(TableView table, String label, CharSequence value, Theme.ResourcesProvider theme) {
        TextView view = text(table.getContext(), 14, Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, theme));
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        view.setText(value);
        table.addRow(label, view);
    }

    private static Locale locale() {
        Locale locale = LocaleController.getInstance().getCurrentLocale();
        return locale == null ? Locale.ENGLISH : locale;
    }

    private static String date(int unix) {
        if (unix <= 0) return UNKNOWN;
        String value = new SimpleDateFormat("LLLL d, yyyy", locale()).format(new Date(unix * 1000L));
        return value.substring(0, 1).toUpperCase(locale()) + value.substring(1);
    }

    private static String number(long amount, int scale) {
        NumberFormat format = NumberFormat.getNumberInstance(locale());
        format.setMaximumFractionDigits(scale);
        return format.format(BigDecimal.valueOf(amount, scale));
    }

    private static CharSequence price(TL_fragment.TL_collectibleInfo info, Theme.ResourcesProvider theme) {
        SpannableStringBuilder result = new SpannableStringBuilder();
        long nano = "TON".equalsIgnoreCase(info.crypto_currency) ? info.crypto_amount :
                "TON".equalsIgnoreCase(info.currency) ? info.amount : 0;
        if (nano > 0) {
            ColoredImageSpan diamond = new ColoredImageSpan(R.drawable.mini_gram_16);
            diamond.recolorDrawable = false;
            diamond.setWidth(dp(14));
            result.append("\uFFFC");
            result.setSpan(diamond, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            result.append(" ").append(number(nano, 9));
        }
        if (info.amount > 0 && !"TON".equalsIgnoreCase(info.currency) && !TextUtils.isEmpty(info.currency)) {
            boolean approx = result.length() > 0;
            int start = result.length();
            if (approx) result.append(" ≈");
            if ("USD".equalsIgnoreCase(info.currency)) result.append(number(info.amount, 2)).append(" $");
            else if ("XTR".equalsIgnoreCase(info.currency)) result.append(number(info.amount, 0)).append(" ★");
            else result.append(number(info.amount, 0)).append(" ").append(info.currency);
            if (approx) result.setSpan(new ForegroundColorSpan(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, theme)),
                    start, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return result.length() == 0 ? UNKNOWN : result;
    }

    /** Draw the pattern once per layout. Only the small highlights pulse. */
    private static final class Header extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bounds = new Path(), motifs = new Path(), light = new Path();
        private final Path[] symbols = new Path[4];
        // Stable across profiles, devices and app languages. The connected layer has no backdrop field.
        private static final int[][] PALETTE = {
            {0xFFA46E58, 0xFF74443B, 0xFF3E0A02}, // Chocolate
            {0xFFDAB345, 0xFFB1802A, 0xFF7A3100}, // Amber
            {0xFF95B457, 0xFF3D9755, 0xFF046B06}, // Malachite
            {0xFF78C585, 0xFF42A171, 0xFF006532}, // Emerald
            {0xFF5ABEA6, 0xFF3D95BA, 0xFF02648D}, // Pacific Cyan
            {0xFF6C9EDD, 0xFF5C6EC9, 0xFF1239A2}, // Navy Blue
            {0xFFA980F3, 0xFF5B62D8, 0xFF3722AB}, // Electric Indigo
            {0xFFCA70C6, 0xFF9662D4, 0xFF620FB4}, // Electric Purple
            {0xFFE36692, 0xFFC9497C, 0xFF750230}, // Mexican Pink
            {0xFFF05F4F, 0xFFC43949, 0xFF690009}, // Fire Engine
            {0xFFA35E66, 0xFF6D414A, 0xFF340307}, // Burgundy
            {0xFFDA896B, 0xFFC4654F, 0xFF891200}, // Coral Red
            {0xFF97A2AC, 0xFF63727C, 0xFF334552}, // Steel Grey
            {0xFF6BA97C, 0xFF3E7970, 0xFF0B4833}, // Pine Green
            {0xFFC2AF64, 0xFF887E45, 0xFF594C04}, // Light Olive
            {0xFF363738, 0xFF0E0F0F, 0xFF6C6868}, // Black
            {0xFF537991, 0xFF416479, 0xFF031B29}, // Indigo Dye
            {0xFF7596F9, 0xFF6862E4, 0xFF2828BC}, // Neon Blue
            {0xFF9D74C1, 0xFF794DA0, 0xFF3E0A6B}, // Grape
        };
        private final int[] colors;
        private RadialGradient backdrop;
        private final boolean animate = Build.VERSION.SDK_INT >= 26 && android.animation.ValueAnimator.areAnimatorsEnabled()
                && org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS);

        Header(Context context, String name) {
            super(context);
            colors = PALETTE[(name.toLowerCase(Locale.ROOT).hashCode() & Integer.MAX_VALUE) % PALETTE.length];
            setWillNotDraw(false);
            symbols[0] = polygon(-7,-2, -4,-6, 4,-6, 7,-2, 0,6);
            symbols[0].setFillType(Path.FillType.EVEN_ODD);
            symbols[0].addPath(polygon(-4,-2, -2,-5, 0,-2, 2,-5, 4,-2));
            symbols[1] = polygon(-7,-4, -3,-1, 0,-6, 3,-1, 7,-4, 5,3, -5,3);
            symbols[1].addRoundRect(-5,4,5,5.5f,0.7f,0.7f,Path.Direction.CW);
            symbols[2] = polygon(-7,0, 7,-6, 4,6, -1,2, 4,-3, -3,1);
            symbols[3] = polygon(0,-7,2,-2,7,-2,3,1,4,6,0,3,-4,6,-3,1,-7,-2,-2,-2);
        }

        private static Path polygon(float... xy) {
            Path p = new Path();
            p.moveTo(xy[0], xy[1]);
            for (int i=2; i<xy.length; i+=2) p.lineTo(xy[i], xy[i+1]);
            p.close();
            return p;
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            float r = dp(20);
            bounds.rewind();
            bounds.addRoundRect(0, 0, w, h, new float[]{r,r,r,r,0,0,0,0}, Path.Direction.CW);
            backdrop = new RadialGradient(w*.5f, dp(94), w*.45f,
                    colors[0], colors[1], Shader.TileMode.CLAMP);
            motifs.rewind();
            light.rewind();
            float[][] positions = {{2,37,45,.82f},{1,132,41,.94f},{0,197,27,1.12f},{2,262,41,1},
                    {3,348,46,.93f},{0,50,132,.74f},{3,104,148,.94f},{2,195,160,.85f},
                    {1,292,149,.82f},{0,317,104,.95f},{3,357,132,.91f},{0,91,104,.8f}};
            android.graphics.Matrix placement = new android.graphics.Matrix();
            for (float[] point : positions) {
                placement.setScale(getResources().getDisplayMetrics().density * point[3], getResources().getDisplayMetrics().density * point[3]);
                placement.postTranslate(point[1]*w/392,point[2]*h/189);
                motifs.addPath(symbols[(int)point[0]],placement);
            }
            Path spark = polygon(0,-3,.6f,-.6f,2.6f,0,.6f,.6f,0,3,-.6f,.6f,-2.6f,0,-.6f,-.6f);
            for(int i=0;i<24;i++) {
                float size = getResources().getDisplayMetrics().density * (.35f + (i%4)*.16f);
                placement.setScale(size,size);
                placement.postTranslate((.09f+.82f*((i*37)%97)/97f)*w,(.05f+.86f*((i*47)%79)/79f)*h);
                light.addPath(spark,placement);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            paint.setColor(Color.WHITE);
            paint.setShader(backdrop);
            canvas.drawPath(bounds,paint);
            paint.setShader(null);
            paint.setColor(Theme.multAlpha(colors[2], .145f));
            canvas.drawPath(motifs,paint);
            paint.setColor(Color.WHITE);
            paint.setAlpha(animate ? 66 + (int)(30*Math.sin(android.os.SystemClock.uptimeMillis()*.002)) : 65);
            canvas.drawPath(light,paint);
            if (animate && isShown()) postInvalidateDelayed(66);
        }
    }
}
