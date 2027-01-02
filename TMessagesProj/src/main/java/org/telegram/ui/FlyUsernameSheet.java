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
import android.graphics.Matrix;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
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
import org.telegram.messenger.Utilities;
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
import java.util.Random;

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
        TextView title = text(context, 39, Color.WHITE);
        android.text.SpannableString label = new android.text.SpannableString(handle);
        label.setSpan(new android.text.style.CharacterStyle() {
            @Override public void updateDrawState(android.text.TextPaint tp) {
                tp.baselineShift += Math.round(tp.getTextSize() * .0375f);
            }
        }, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(label);
        header.usernameView = title;
        title.setTypeface(AndroidUtilities.getTypeface("fonts/username.ttf"));
        // singleLine enables horizontal scrolling, which makes Android size
        // the text against a virtual width instead of the visible card.
        title.setMaxLines(1);
        title.setHorizontallyScrolling(false);
        if (Build.VERSION.SDK_INT >= 26) {
            title.setAutoSizeTextTypeUniformWithConfiguration(10, 39, 1, TypedValue.COMPLEX_UNIT_DIP);
        } else {
            title.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
                if (r > l && r-l != or-ol) {
                    float fit = title.getTextSize() * (r-l-2) / Math.max(1f, title.getPaint().measureText(handle));
                    title.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.min(dp(39), fit));
                }
            });
        }
        header.addView(title, LayoutHelper.createFrame(MATCH_PARENT, 58, Gravity.TOP, 18, 50, 18, 0));
        TextView subtitle = text(context, 14, 0xcfffffff);
        subtitle.setText(flyText("FlyGram Username", "Имя пользователя FlyGram"));
        header.addView(subtitle, LayoutHelper.createFrame(MATCH_PARENT, 24, Gravity.TOP, 12, 106, 12, 0));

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
            header.addView(chip, LayoutHelper.createFrame(WRAP_CONTENT, 20, Gravity.TOP | Gravity.CENTER_HORIZONTAL, 20, 137, 20, 0));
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
        private final Path bounds = new Path();
        // Stable across profiles, devices and app languages. The connected layer has no backdrop field.
        private static final int[][] PALETTE = {
            {0xFFA46E58, 0xFF74443B, 0xFF3E0A02}, // Chocolate
            {0xFFC2AF64, 0xFF887E45, 0xFF594C04}, // Light Olive
            {0xFF95B457, 0xFF3D9755, 0xFF046B06}, // Malachite
            {0xFF6BA97C, 0xFF3E7970, 0xFF0B4833}, // Pine Green
            {0xFF5ABEA6, 0xFF3D95BA, 0xFF02648D}, // Pacific Cyan
            {0xFF6C9EDD, 0xFF5C6EC9, 0xFF1239A2}, // Navy Blue
            {0xFFA980F3, 0xFF5B62D8, 0xFF3722AB}, // Electric Indigo
            {0xFFCA70C6, 0xFF9662D4, 0xFF620FB4}, // Electric Purple
            {0xFFE36692, 0xFFC9497C, 0xFF750230}, // Mexican Pink
            {0xFFF05F4F, 0xFFC43949, 0xFF690009}, // Fire Engine
            {0xFFA35E66, 0xFF6D414A, 0xFF340307}, // Burgundy
            {0xFFDA896B, 0xFFC4654F, 0xFF891200}, // Coral Red
            {0xFF97A2AC, 0xFF63727C, 0xFF334552}, // Steel Grey
            {0xFF78C585, 0xFF42A171, 0xFF006532}, // Emerald
            {0xFFDAB345, 0xFFB1802A, 0xFF7A3100}, // Amber
            {0xFF363738, 0xFF0E0F0F, 0xFF6C6868}, // Black
            {0xFF537991, 0xFF416479, 0xFF031B29}, // Indigo Dye
            {0xFF7596F9, 0xFF6862E4, 0xFF2828BC}, // Neon Blue
            {0xFF9D74C1, 0xFF794DA0, 0xFF3E0A6B}, // Grape
        };
        private final int[] colors;
        private RadialGradient backdrop;
        private final boolean animate = Build.VERSION.SDK_INT >= 26 && android.animation.ValueAnimator.areAnimatorsEnabled()
                && org.telegram.messenger.LiteMode.isEnabled(org.telegram.messenger.LiteMode.FLAG_LIQUID_GLASS);

        private TextView usernameView;
        private final Rect textBounds = new Rect();
        private final RectF textArea = new RectF();
        private final Path sparkle = new Path();
        private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable[] icons = new Drawable[5];
        private static final float PATTERN_DY_DP = -13.33f;
        private static final long TWINKLE_DURATION = 1400;
        private static final int TWINKLES_MAX = 3;

        /** x, y on a 360 × 200 card, size, icon (0 sparkle, 1 Gram, 2 crown, 3 plane, 4 star). */
        private static final float[] PATTERN = {
            150, 22, 7, 0,   210, 22, 7, 0,   120, 35, 6, 0,   240, 35, 6, 0,
            181, 42, 20, 1,  114, 56, 17, 2,  246, 56, 17, 3,  15, 59, 15, 3,
            80, 59, 6, 0,    280, 58, 6, 0,   339, 60, 15, 4,  66, 80, 15, 4,
            297, 83, 17, 2,  62, 118, 17, 3,
            299, 124, 18, 1, 45, 129, 6, 0,   316, 130, 6, 0,  27, 152, 13, 1,
            85, 148, 6, 0,   276, 148, 6, 0,  348, 152, 14, 4, 83, 168, 17, 4,
            277, 170, 15, 2, 179, 180, 15, 3,
        };

        private final float[] twinkles = new float[TWINKLES_MAX * 4];
        private final long[] twinkleStart = new long[TWINKLES_MAX];
        private long nextTwinkle;

        Header(Context context, String name) {
            super(context);
            colors = PALETTE[(name.toLowerCase(Locale.ROOT).hashCode() & Integer.MAX_VALUE) % PALETTE.length];
            setWillNotDraw(false);
            final int[] iconRes = { 0, R.drawable.wallet_gram_large, R.drawable.filled_crown_on, R.drawable.send_plane_24, R.drawable.star_small_inner };
            for (int i = 1; i < icons.length; ++i) {
                icons[i] = context.getResources().getDrawable(iconRes[i]).mutate();
                icons[i].setColorFilter(new PorterDuffColorFilter(colors[2], PorterDuff.Mode.SRC_IN));
            }
            sparklePaint.setColor(Color.WHITE);
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            if (w == 0 || h == 0) return;
            final float r = dp(20);
            bounds.rewind();
            bounds.addRoundRect(0, 0, w, h + r, r, r, Path.Direction.CW);
            backdrop = new RadialGradient(0, 0, w / 2f, colors[0], colors[1], Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.postScale(1, dp(220) / (float) w);
            matrix.postTranslate(w / 2f, dp(94));
            backdrop.setLocalMatrix(matrix);
            paint.setShader(backdrop);
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            canvas.save();
            canvas.clipPath(bounds);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            final String title = usernameView.getText().toString();
            usernameView.getPaint().getTextBounds(title, 0, title.length(), textBounds);
            final float textWidth = usernameView.getPaint().measureText(title);
            final float left = usernameView.getX() + (usernameView.getWidth() - textWidth) / 2f, right = left + textWidth;
            final float baseline = usernameView.getY() + usernameView.getBaseline();
            // the pattern gives way to a long username
            textArea.set(left + textBounds.left, baseline + textBounds.top, left + textBounds.right, baseline + textBounds.bottom);
            textArea.inset(-dp(4), -dp(4));
            // the card is drawn for a 360dp width, centred on a wider one
            final float dx = (getWidth() - dp(360)) / 2f;
            for (int i = 0; i < PATTERN.length; i += 4) {
                final float cx = dx + dp(PATTERN[i]), cy = dp(PATTERN[i + 1] + PATTERN_DY_DP), half = dp(PATTERN[i + 2]) / 2f;
                if (textArea.intersects(cx - half, cy - half, cx + half, cy + half)) {
                    continue;
                }
                // the signs fade out towards the card's sides
                final float side = Math.abs(PATTERN[i] - 180) / 180f;
                final float fade = 1f - .55f * Utilities.clamp((side - .55f) / .45f, 1, 0);
                final int icon = (int) PATTERN[i + 3];
                if (icon == 0) {
                    drawSparkle(canvas, cx, cy, half, (int) (0x33 * fade));
                } else {
                    drawIcon(canvas, icon, cx, cy, half, (int) (0x44 * fade));
                }
            }
            super.dispatchDraw(canvas);
            final float lettersTop = baseline + textBounds.top;
            drawSparkle(canvas, left + dp(11), lettersTop - dp(11), dp(3), 0x33);
            drawSparkle(canvas, right - dp(30), lettersTop - dp(11), dp(3), 0x33);
            if (animate && isShown()) drawTwinkles(canvas, left, right, lettersTop, baseline);
            canvas.restore();
        }

        private void drawIcon(Canvas canvas, int icon, float cx, float cy, float half, int alpha) {
            final Drawable d = icons[icon];
            // the Gram's gem fills less of its box than the other signs do theirs
            final float r = icon == 1 ? half * 1.26f : half;
            d.setBounds((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r));
            d.setAlpha(alpha);
            if (icon != 1) {
                d.draw(canvas);
                return;
            }
            // the Gram has its sparkle cut out of it
            final float size = r * 2;
            sparklePath(d.getBounds().left + size * .582f, d.getBounds().top + size * .43f, size * .143f);
            canvas.save();
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutPath(sparkle);
            } else {
                canvas.clipPath(sparkle, Region.Op.DIFFERENCE);
            }
            d.draw(canvas);
            canvas.restore();
        }

        /** White sparkles flash up one by one at random places around the username, a few at a time. */
        private void drawTwinkles(Canvas canvas, float left, float right, float top, float bottom) {
            final long now = SystemClock.elapsedRealtime();
            if (now >= nextTwinkle) {
                for (int i = 0; i < TWINKLES_MAX; ++i) {
                    if (twinkleStart[i] == 0 || now - twinkleStart[i] >= TWINKLE_DURATION) {
                        placeTwinkle(i, left, right, top, bottom);
                        twinkleStart[i] = now;
                        break;
                    }
                }
                nextTwinkle = now + 350 + Utilities.fastRandom.nextInt(400);
            }
            for (int i = 0; i < TWINKLES_MAX; ++i) {
                if (twinkleStart[i] == 0) {
                    continue;
                }
                final float t = (now - twinkleStart[i]) / (float) TWINKLE_DURATION;
                if (t >= 1) {
                    continue;
                }
                final float v = (float) Math.sin(Math.PI * t);
                drawSparkle(canvas, twinkles[i * 4], twinkles[i * 4 + 1], dp(twinkles[i * 4 + 2]) / 2f * (.5f + .5f * v), (int) (0xE6 * v));
            }
            postInvalidateDelayed(33);
        }

        /** A place just off the letters: beside them mostly, sometimes over or under, apart from the other sparkles. */
        private void placeTwinkle(int index, float left, float right, float top, float bottom) {
            final Random random = Utilities.fastRandom;
            float x = 0, y = 0;
            for (int attempt = 0; attempt < 8; ++attempt) {
                if (random.nextInt(3) > 0) {
                    x = random.nextBoolean() ? left - dp(6 + random.nextFloat() * 10) : right + dp(6 + random.nextFloat() * 10);
                    y = top + (bottom - top) * random.nextFloat();
                } else {
                    x = left + (right - left) * random.nextFloat();
                    y = random.nextBoolean() ? top - dp(6 + random.nextFloat() * 8) : bottom + dp(10 + random.nextFloat() * 6);
                }
                boolean free = true;
                for (int j = 0; j < TWINKLES_MAX; ++j) {
                    if (j != index && twinkleStart[j] != 0 && Math.hypot(twinkles[j * 4] - x, twinkles[j * 4 + 1] - y) < dp(24)) {
                        free = false;
                        break;
                    }
                }
                if (free) {
                    break;
                }
            }
            twinkles[index * 4] = x;
            twinkles[index * 4 + 1] = y;
            twinkles[index * 4 + 2] = 3.5f + random.nextFloat() * 2.5f;
        }

        /** A four-pointed sparkle. */
        private void drawSparkle(Canvas canvas, float cx, float cy, float r, int alpha) {
            sparklePath(cx, cy, r);
            sparklePaint.setAlpha(alpha);
            canvas.drawPath(sparkle, sparklePaint);
        }

        private void sparklePath(float cx, float cy, float r) {
            final float w = r * .28f;
            sparkle.rewind();
            sparkle.moveTo(cx, cy - r);
            sparkle.quadTo(cx + w * .3f, cy - w * .3f, cx + r, cy);
            sparkle.quadTo(cx + w * .3f, cy + w * .3f, cx, cy + r);
            sparkle.quadTo(cx - w * .3f, cy + w * .3f, cx - r, cy);
            sparkle.quadTo(cx - w * .3f, cy - w * .3f, cx, cy - r);
        }
    }

}
