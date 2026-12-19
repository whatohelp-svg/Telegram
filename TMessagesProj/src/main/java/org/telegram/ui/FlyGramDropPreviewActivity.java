package org.telegram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.R;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Stars.StarsController;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Date;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Form for read-only validation of parameters for an existing native gift drop. */
final class FlyGramDropPreviewActivity extends BaseFragment {
    interface Result {
        void finish(String revision, String title, int quantity, int price, long start, boolean upgrade);
    }

    interface Source {
        void preview(long giftId, int quantity, int price, boolean upgrade, long startsAt, String revision, Result done);
    }

    private final FlyGramAdminTransport.Drop selected;
    private FlyGramAdminCapabilityGate access;
    private LinearLayout column;
    private EditText quantity;
    private EditText price;
    private EditText schedule;
    private TextView message;
    private TextView button;
    private boolean upgrade;
    private boolean loading;
    private long requestGeneration;
    private String revision = "0";

    FlyGramDropPreviewActivity(FlyGramAdminTransport.Drop selected) {
        this.selected = selected;
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(label(R.string.FlyGramAdminPreviewTitle));
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });
        final ScrollView page = new ScrollView(context);
        page.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(14), dp(18), dp(14), dp(32));
        page.addView(column);
        return fragmentView = page;
    }

    @Override
    public void onResume() {
        super.onResume();
        clearAccess();
        final FlyGramAdminCapabilityGate pending = FlyGramAdminActivity.createAccessGate(currentAccount);
        access = pending;
        pending.refresh(() -> {
            if (access != pending || column == null) {
                return;
            }
            if (canPreview()) {
                buildForm();
            } else {
                AndroidUtilities.runOnUIThread(() -> {
                    if (access == pending && !canPreview() && getParentActivity() != null) {
                        finishFragment();
                    }
                });
            }
        });
    }

    @Override
    public void onPause() {
        clearAccess();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        clearAccess();
        column = null;
        super.onFragmentDestroy();
    }

    private void clearAccess() {
        if (access != null) {
            access.invalidate();
            access = null;
        }
        requestGeneration++;
        loading = false;
        upgrade = false;
        revision = "0";
        if (column != null) {
            column.removeAllViews();
        }
        quantity = price = schedule = null;
        message = button = null;
    }

    private boolean canPreview() {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        return grant != null && grant.canReadDrops && grant.canPreviewDrops;
    }

    private LinearLayout group(Context context) {
        final LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        column.addView(group, lp);
        return group;
    }

    private void buildForm() {
        final Context context = column.getContext();
        final LinearLayout fields = group(context);
        final TL_stars.StarGift gift = StarsController.getInstance(currentAccount).getStarGift(selected.previewGift);
        if (gift != null && gift.sticker != null) {
            final BackupImageView artwork = new BackupImageView(context);
            artwork.getImageReceiver().setCurrentAccount(currentAccount);
            artwork.setImage(ImageLocation.getForDocument(gift.sticker), "80_80", (android.graphics.drawable.Drawable) null, gift);
            artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(72), dp(72));
            params.gravity = Gravity.CENTER_HORIZONTAL;
            params.topMargin = dp(16);
            fields.addView(artwork, params);
        }
        final TextView heading = text(context, selected.title, true);
        fields.addView(heading, -1, -2);
        fields.addView(text(context, label(R.string.FlyGramAdminPreviewReadOnly), false), -1, -2);
        quantity = editField(fields, R.string.FlyGramAdminPreviewQuantity, InputType.TYPE_CLASS_NUMBER);
        price = editField(fields, R.string.FlyGramAdminPreviewPrice, InputType.TYPE_CLASS_NUMBER);
        if (selected.price > 0 && selected.price <= Integer.MAX_VALUE) {
            price.setText(Long.toString(selected.price));
        }
        schedule = editField(fields, R.string.FlyGramAdminPreviewStart,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        schedule.setHint("YYYY-MM-DD HH:mm");
        fields.addView(text(context, localLabel(R.string.FlyGramAdminPreviewZone, ZoneId.systemDefault().getId()), false), -1, -2);

        final TextCheckCell toggle = new TextCheckCell(context, getResourceProvider());
        toggle.setTextAndCheck(label(R.string.FlyGramAdminPreviewUpgrade), false, false);
        toggle.setOnClickListener(v -> {
            upgrade = !upgrade;
            toggle.setChecked(upgrade);
        });
        fields.addView(toggle, -1, -2);

        final LinearLayout result = group(context);
        button = text(context, label(R.string.FlyGramAdminPreviewCheck), true);
        button.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setBackground(Theme.getSelectorDrawable(false));
        result.addView(button, -1, -2);
        button.setOnClickListener(v -> requestPreview());
        message = text(context, "", false);
        message.setVisibility(View.GONE);
        result.addView(message, -1, -2);
    }

    private void requestPreview() {
        if (!canPreview() || loading || quantity == null || button == null) {
            return;
        }
        final int qty, stars;
        final long start;
        try {
            qty = FlyGramDropPreviewDraft.positiveInt(quantity.getText().toString());
            stars = FlyGramDropPreviewDraft.positiveInt(price.getText().toString());
            start = FlyGramDropPreviewDraft.optionalStart(schedule.getText().toString(),
                    ZoneId.systemDefault(), Instant.now().getEpochSecond());
        } catch (IllegalArgumentException | DateTimeException error) {
            showMessage(label(R.string.FlyGramAdminPreviewInvalid));
            return;
        }
        final long request = ++requestGeneration;
        final boolean withUpgrade = upgrade;
        loading = true;
        button.setEnabled(false);
        showMessage(label(R.string.Loading));
        final Result done = (checkedRevision, title, count, starPrice, startsAt, upgradeAllowed) -> {
            if (request != requestGeneration || button == null || message == null) {
                return;
            }
            requestGeneration++;
            loading = false;
            button.setEnabled(true);
            if (checkedRevision == null || !canPreview()) {
                showMessage(label(R.string.FlyGramAdminPreviewUnavailable));
                return;
            }
            revision = checkedRevision;
            final String timing = startsAt == 0 ? label(R.string.FlyGramAdminPreviewImmediate)
                    : java.text.DateFormat.getDateTimeInstance().format(new Date(startsAt * 1000L));
            showMessage(localLabel(R.string.FlyGramAdminPreviewResult, title, count, starPrice, timing,
                    label(upgradeAllowed ? R.string.FlyGramAdminPreviewUpgradeOn : R.string.FlyGramAdminPreviewUpgradeOff)));
            final String draft = selected.id + "/" + count + "/" + starPrice + "/" +
                    (upgradeAllowed ? "1" : "0") + "/" + startsAt + "/" + checkedRevision;
            if (getParentActivity() == null || !access.getGrant().canWriteDrops) return;
            showDialog(new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity())
                    .setTitle("Сохранить черновик?").setMessage(message.getText())
                    .setNegativeButton("Изменить", null)
                    .setPositiveButton("Сохранить", (dialog, index) -> {
                        if (!canPreview() || requestGeneration != request + 1) return;
                        final long generation = ++requestGeneration;
                        FlyActions.send(currentAccount, "draft", draft, 0, null, result -> {
                            if (generation != requestGeneration || !canPreview()) return;
                            showMessage(result == null ? "Проверьте список черновиков и доступ к серверу."
                                    : result.optString("status"));
                        });
                    }).create());
        };
        final Source source = previewSource();
        try {
            source.preview(selected.id, qty, stars, withUpgrade, start, revision, done);
            if (request == requestGeneration) {
                AndroidUtilities.runOnUIThread(() -> done.finish(null, null, 0, 0, 0, false), 8_000);
            }
        } catch (RuntimeException error) {
            done.finish(null, null, 0, 0, 0, false);
        }
    }

    private Source previewSource() {
        return (giftId, qty, stars, withUpgrade, start, rev, done) -> {
            if (!canPreview()) {
                done.finish(null, null, 0, 0, 0, false);
                return;
            }
            FlyGramAdminTransport.previewDrop(currentAccount, giftId, qty, stars, withUpgrade, start, rev, done);
        };
    }

    private void showMessage(String value) {
        if (message != null) {
            message.setText(value);
            message.setVisibility(View.VISIBLE);
        }
    }

    private EditText editField(LinearLayout parent, int key, int inputType) {
        parent.addView(text(parent.getContext(), label(key), true), -1, -2);
        final EditText input = new EditText(parent.getContext());
        input.setSingleLine(true);
        input.setInputType(inputType);
        input.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        input.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        input.setPadding(dp(16), dp(4), dp(16), dp(4));
        input.setMinHeight(dp(46));
        input.setContentDescription(label(key));
        parent.addView(input, -1, -2);
        return input;
    }

    private TextView text(Context context, String value, boolean heading) {
        final TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(heading ? 16 : 14);
        view.setTextColor(getThemedColor(heading ? Theme.key_windowBackgroundWhiteBlackText : Theme.key_windowBackgroundWhiteGrayText2));
        if (heading) {
            view.setTypeface(AndroidUtilities.bold());
        }
        view.setPadding(dp(16), dp(10), dp(16), dp(10));
        return view;
    }

    private static String label(int id) {
        return ApplicationLoader.applicationContext.getString(id);
    }

    private static String localLabel(int id, Object... values) {
        return ApplicationLoader.applicationContext.getString(id, values);
    }
}
