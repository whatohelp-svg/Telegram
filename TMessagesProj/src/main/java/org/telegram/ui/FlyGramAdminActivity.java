package org.telegram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Native admin layout. This screen does not perform admin operations. */
public final class FlyGramAdminActivity extends BaseFragment {
    private FlyGramAdminCapabilityGate access;
    private LinearLayout column;
    private boolean dropsSelected;

    static FlyGramAdminCapabilityGate createAccessGate(int account) {
        return new FlyGramAdminCapabilityGate(() -> {
            if (UserConfig.selectedAccount != account) {
                return 0;
            }
            final UserConfig user = UserConfig.getInstance(account);
            return user.isClientActivated() ? user.getClientUserId() : 0;
        }, FlyGramAdminCapabilityGate.CLOSED_UNTIL_SERVER_SUPPORT,
                timeout -> AndroidUtilities.runOnUIThread(timeout, 8_000));
    }

    static String title() {
        return label(R.string.FlyGramNativeAdminTitle);
    }

    private static String label(int id) {
        return ApplicationLoader.applicationContext.getString(id);
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(title());
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        final ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(14), dp(18), dp(14), dp(32));
        scroll.addView(column);
        return fragmentView = scroll;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (access != null) {
            access.invalidate();
        }
        access = createAccessGate(currentAccount);
        final FlyGramAdminCapabilityGate pending = access;
        pending.refresh(() -> {
            if (pending != access || column == null) {
                return;
            }
            if (pending.getGrant() == null) {
                // Avoid closing a fragment synchronously inside its first onResume dispatch.
                AndroidUtilities.runOnUIThread(() -> {
                    if (pending == access && pending.getGrant() == null && getParentActivity() != null) {
                        finishFragment();
                    }
                });
                return;
            }
            renderAuthorizedContent();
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
        if (column != null) {
            column.removeAllViews();
        }
    }

    private void renderAuthorizedContent() {
        if (column == null) {
            return;
        }
        column.removeAllViews();
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (grant == null) {
            return;
        }
        final Context context = column.getContext();
        final LinearLayout tabs = new LinearLayout(context);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(5), dp(5), dp(5), dp(5));
        tabs.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final boolean showDrops = grant.canReadDrops && dropsSelected;
        tabs.addView(tab(context, R.string.FlyGramNativeAdminOverview, !showDrops, false),
                new LinearLayout.LayoutParams(0, -2, 1));
        if (grant.canReadDrops) {
            tabs.addView(tab(context, R.string.FlyGramNativeAdminDrops, showDrops, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
        }
        column.addView(tabs, -1, -2);

        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(18), dp(20), dp(18), dp(20));
        card.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final LinearLayout.LayoutParams cardLayout = new LinearLayout.LayoutParams(-1, -2);
        cardLayout.topMargin = dp(10);
        column.addView(card, cardLayout);

        final ImageView icon = new ImageView(context);
        icon.setImageResource(showDrops ? R.drawable.wallet_nft : R.drawable.settings_privacy);
        icon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4), PorterDuff.Mode.SRC_IN);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(icon, dp(40), dp(40));

        final TextView heading = new TextView(context);
        heading.setText(label(showDrops ? R.string.FlyGramNativeAdminDrops : R.string.FlyGramNativeAdminOverview));
        heading.setTextSize(18);
        heading.setGravity(Gravity.CENTER);
        heading.setTypeface(AndroidUtilities.bold());
        heading.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        heading.setPadding(0, dp(10), 0, dp(6));
        card.addView(heading, -1, -2);

        final TextView status = new TextView(context);
        status.setText(label(showDrops ? R.string.FlyGramNativeAdminDropsUnavailable : R.string.FlyGramNativeAdminOverviewUnavailable));
        status.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        card.addView(status, -1, -2);
    }

    private TextView tab(Context context, int label, boolean selected, boolean drops) {
        final TextView view = new TextView(context);
        view.setText(label(label));
        view.setTextSize(14);
        view.setTypeface(AndroidUtilities.bold());
        view.setTextColor(getThemedColor(selected ? Theme.key_windowBackgroundWhiteBlueText4 : Theme.key_windowBackgroundWhiteGrayText2));
        view.setGravity(Gravity.CENTER);
        view.setSelected(selected);
        view.setMinHeight(dp(48));
        view.setPadding(dp(6), dp(6), dp(6), dp(6));
        if (selected) {
            view.setBackground(Theme.createRoundRectDrawable(dp(14), getThemedColor(Theme.key_windowBackgroundGray)));
        } else {
            view.setBackground(Theme.getSelectorDrawable(false));
        }
        view.setOnClickListener(v -> {
            final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
            if (grant != null && (!drops || grant.canReadDrops)) {
                dropsSelected = drops;
            }
            renderAuthorizedContent();
        });
        return view;
    }
}
