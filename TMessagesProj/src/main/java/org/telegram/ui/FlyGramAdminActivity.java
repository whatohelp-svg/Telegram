package org.telegram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Stars.StarsController;

import java.text.NumberFormat;
import java.util.ArrayList;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Read-only native admin view. All authority remains with the FlyGram server. */
public final class FlyGramAdminActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int TIMEOUT_MS = 8_000;
    private FlyGramAdminCapabilityGate access;
    private LinearLayout column;
    private enum Section { MENU, OVERVIEW, DROPS, MARKET }
    private Section section = Section.MENU;
    private final ArrayList<FlyGramAdminTransport.Drop> dropRows = new ArrayList<>();
    private long nextBefore;
    private long dropRequest;
    private boolean dropsLoading;
    private boolean dropsLoaded;
    private boolean dropError;
    private String dropSearch = "";
    private FlyGramAdminListFilter.Status dropStatus = FlyGramAdminListFilter.Status.ALL;
    private FlyGramAdminOverview overview;
    private long overviewRequest;
    private boolean overviewLoading;
    private FlyGramAdminGiftMarket giftMarket;
    private long marketRequest;
    private boolean marketLoading;

    static FlyGramAdminCapabilityGate createAccessGate(int account) {
        return new FlyGramAdminCapabilityGate(() -> FlyGramAdminTransport.currentUser(account),
                callback -> FlyGramAdminTransport.checkStatus(account, callback),
                timeout -> AndroidUtilities.runOnUIThread(timeout, TIMEOUT_MS));
    }

    static String title() {
        return label(R.string.FlyGramNativeAdminTitle);
    }

    private static String label(int id) {
        return FlyGramAdminStrings.get(id);
    }

    @Override
    public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) {
            return false;
        }
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.starGiftsLoaded);
        NotificationCenter.getInstance(currentAccount).addObserver(this, NotificationCenter.appDidLogout);
        NotificationCenter.getGlobalInstance().addObserver(this, NotificationCenter.activeAccountChanged);
        return true;
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id == NotificationCenter.activeAccountChanged
                || id == NotificationCenter.appDidLogout && account == currentAccount) {
            clearAccess();
        } else if (id == NotificationCenter.starGiftsLoaded && account == currentAccount && section == Section.DROPS) {
            renderAuthorizedContent();
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setTitle(title());
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1 && onBackPressed(true)) {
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
        clearAccess();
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
            if (!isAvailable(pending.getGrant(), section)) section = Section.MENU;
            requestSelectedSection();
        });
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (!super.onBackPressed(invoked)) return false;
        if (section == Section.MENU) return true;
        if (invoked) select(Section.MENU);
        return false;
    }

    @Override
    public void onPause() {
        clearAccess();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.starGiftsLoaded);
        NotificationCenter.getInstance(currentAccount).removeObserver(this, NotificationCenter.appDidLogout);
        NotificationCenter.getGlobalInstance().removeObserver(this, NotificationCenter.activeAccountChanged);
        clearAccess();
        column = null;
        super.onFragmentDestroy();
    }

    private void clearAccess() {
        if (access != null) {
            access.invalidate();
            access = null;
        }
        clearReads();
        if (column != null) column.removeAllViews();
    }

    private void clearReads() {
        dropRequest++;
        overviewRequest++;
        marketRequest++;
        giftMarket = null;
        marketLoading = false;
        overview = null;
        overviewLoading = false;
        dropRows.clear();
        dropSearch = "";
        dropStatus = FlyGramAdminListFilter.Status.ALL;
        nextBefore = 0;
        dropsLoaded = false;
        dropsLoading = false;
        dropError = false;
    }

    private static boolean isAvailable(FlyGramAdminCapabilityGate.Grant grant, Section target) {
        if (grant == null) return false;
        switch (target) {
            case OVERVIEW: return grant.canReadOverview;
            case DROPS: return grant.canReadDrops;
            case MARKET: return grant.canReadGiftMarket;
            default: return true;
        }
    }

    private void select(Section target) {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (!isAvailable(grant, target) || section == target) return;
        clearReads();
        section = target;
        if (fragmentView instanceof ScrollView) ((ScrollView) fragmentView).scrollTo(0, 0);
        requestSelectedSection();
    }

    private void requestSelectedSection() {
        switch (section) {
            case OVERVIEW: loadOverview(); break;
            case DROPS: loadDrops(0); break;
            case MARKET: loadGiftMarket(); break;
            default: renderAuthorizedContent();
        }
    }

    private boolean canReadGiftMarket() {
        return isAvailable(access == null ? null : access.getGrant(), Section.MARKET);
    }

    private void loadGiftMarket() {
        if (!canReadGiftMarket() || marketLoading) return;
        final long viewer = FlyGramAdminTransport.currentUser(currentAccount);
        if (viewer == 0) return;
        final long request = ++marketRequest;
        giftMarket = null;
        marketLoading = true;
        renderAuthorizedContent();
        final FlyGramAdminTransport.GiftMarketResult done = result -> {
            if (request != marketRequest) return;
            marketRequest++;
            marketLoading = false;
            giftMarket = canReadGiftMarket() && FlyGramAdminTransport.currentUser(currentAccount) == viewer ? result : null;
            renderAuthorizedContent();
        };
        try {
            FlyGramAdminTransport.readGiftMarket(currentAccount, done);
            if (request == marketRequest) AndroidUtilities.runOnUIThread(() -> done.finish(null), TIMEOUT_MS);
        } catch (RuntimeException unavailable) {
            done.finish(null);
        }
    }

    private boolean canReadDrops() {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        return grant != null && grant.canReadDrops;
    }

    private boolean canReadOverview() {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        return grant != null && grant.canReadOverview;
    }

    private void loadOverview() {
        if (!canReadOverview() || overviewLoading) return;
        final long user = FlyGramAdminTransport.currentUser(currentAccount);
        if (user == 0) return;
        final long request = ++overviewRequest;
        overview = null;
        overviewLoading = true;
        renderAuthorizedContent();
        final FlyGramAdminTransport.OverviewResult done = result -> {
            if (request != overviewRequest) return;
            overviewRequest++;
            overviewLoading = false;
            overview = canReadOverview() && FlyGramAdminTransport.currentUser(currentAccount) == user ? result : null;
            renderAuthorizedContent();
        };
        try {
            FlyGramAdminTransport.readOverview(currentAccount, done);
            if (request == overviewRequest) {
                AndroidUtilities.runOnUIThread(() -> done.finish(null), TIMEOUT_MS);
            }
        } catch (RuntimeException e) {
            done.finish(null);
        }
    }

    private void loadDrops(long before) {
        if (!canReadDrops() || dropsLoading) {
            return;
        }
        final long sameUser = FlyGramAdminTransport.currentUser(currentAccount);
        final long request = ++dropRequest;
        dropsLoading = true;
        dropError = false;
        renderAuthorizedContent();
        final FlyGramAdminTransport.DropResult done = page -> {
            if (request != dropRequest) {
                return;
            }
            dropRequest++;
            dropsLoading = false;
            if (page == null || !canReadDrops() || FlyGramAdminTransport.currentUser(currentAccount) != sameUser) {
                // Do not retain a previously read page if the server denies a fresh read.
                dropRows.clear();
                nextBefore = 0;
                dropsLoaded = false;
                dropError = true;
            } else {
                if (before == 0) {
                    dropRows.clear();
                }
                dropRows.addAll(page.items);
                nextBefore = dropRows.size() < 200 ? page.nextBefore : 0;
                dropsLoaded = true;
            }
            renderAuthorizedContent();
        };
        try {
            FlyGramAdminTransport.readDrops(currentAccount, before, done);
            if (request == dropRequest) {
                AndroidUtilities.runOnUIThread(() -> done.finish(null), TIMEOUT_MS);
            }
        } catch (RuntimeException e) {
            done.finish(null);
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
        if (!isAvailable(grant, section)) {
            section = Section.MENU;
            clearReads();
        }
        actionBar.setTitle(label(section == Section.OVERVIEW ? R.string.FlyGramNativeAdminOverview
                : section == Section.DROPS ? R.string.FlyGramNativeAdminDrops
                : section == Section.MARKET ? R.string.FlyGramNativeAdminGiftMarket : R.string.FlyGramNativeAdminTitle));
        if (section == Section.MENU) {
            showMenu(context, grant);
            return;
        }
        if (section == Section.MARKET) {
            showGiftMarket(context);
            return;
        }
        if (section == Section.DROPS) {
            showDropSection(context);
            return;
        }
        if (overview != null) {
            showOverview(context, overview);
            return;
        }
        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(18), dp(20), dp(18), dp(20));
        card.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final LinearLayout.LayoutParams cardLayout = new LinearLayout.LayoutParams(-1, -2);
        cardLayout.topMargin = dp(10);
        column.addView(card, cardLayout);

        final ImageView icon = new ImageView(context);
        icon.setImageResource(R.drawable.settings_privacy);
        icon.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4), PorterDuff.Mode.SRC_IN);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(icon, dp(40), dp(40));

        final TextView heading = new TextView(context);
        heading.setText(label(R.string.FlyGramNativeAdminOverview));
        heading.setTextSize(18);
        heading.setGravity(Gravity.CENTER);
        heading.setTypeface(AndroidUtilities.bold());
        heading.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        heading.setPadding(0, dp(10), 0, dp(6));
        card.addView(heading, -1, -2);

        final TextView status = new TextView(context);
        status.setText(label(overviewLoading ? R.string.Loading : R.string.FlyGramNativeAdminOverviewUnavailable));
        status.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        card.addView(status, -1, -2);
        if (grant.canReadOverview && !overviewLoading) appendAction(context, R.string.FlyGramNativeAdminRetry, this::loadOverview);
    }

    private void showDropSection(Context context) {
        final LinearLayout results = new LinearLayout(context);
        results.setOrientation(LinearLayout.VERTICAL);
        if (dropsLoaded || !dropRows.isEmpty()) {
            column.addView(FlyGramAdminListControls.search(context, getResourceProvider(), dropSearch,
                    FlyGramAdminListControls.label("Название или ID подарка", "Title or gift ID"), value -> {
                        dropSearch = value;
                        renderDropResults(context, results);
                    }), -1, -2);
            final String[] choices = {
                FlyGramAdminListControls.label("Все", "All"),
                FlyGramAdminListControls.label("Активные", "Active"),
                FlyGramAdminListControls.label("Приостановлены", "Paused")
            };
            final String statusTitle = FlyGramAdminListControls.label("Статус", "Status");
            final TextCell status = new TextCell(context, getResourceProvider());
            status.setTextAndValue(statusTitle, choices[dropStatus.ordinal()], false);
            status.setBackground(Theme.createRoundRectDrawable(dp(16), getThemedColor(Theme.key_windowBackgroundWhite)));
            status.setOnClickListener(v -> {
                if (!canReadDrops() || getParentActivity() == null) return;
                showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(statusTitle).setItems(choices, (dialog, which) -> {
                    if (!canReadDrops() || which < 0 || which >= choices.length) return;
                    dropStatus = FlyGramAdminListFilter.Status.values()[which];
                    status.setTextAndValue(statusTitle, choices[which], false);
                    renderDropResults(context, results);
                }).create());
            });
            LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(-1, -2);
            spacing.topMargin = dp(8);
            column.addView(status, spacing);
            appendAction(column, FlyGramAdminListControls.label("Фильтры только по загруженным дропам", "Filters only include loaded drops"), null);
        }
        column.addView(results, -1, -2);
        renderDropResults(context, results);
    }

    private void renderDropResults(Context context, LinearLayout results) {
        results.removeAllViews();
        if (!canReadDrops()) return;
        int shown = 0;
        for (FlyGramAdminTransport.Drop drop : dropRows) {
            if (!FlyGramAdminListFilter.drop(drop.title, drop.id, drop.enabled, dropSearch, dropStatus)) continue;
            shown++;
            showDrop(context, results, drop);
        }
        if (dropsLoading) {
            appendAction(results, label(R.string.Loading), null);
            return;
        }
        if (!dropsLoaded) {
            appendAction(results, label(R.string.FlyGramNativeAdminDropsUnavailable), null);
            if (dropError) appendAction(results, label(R.string.FlyGramNativeAdminRetry), () -> loadDrops(0));
            return;
        }
        if (dropRows.isEmpty()) appendAction(results, label(R.string.FlyGramNativeAdminDropsEmpty), null);
        else if (shown == 0) appendAction(results, FlyGramAdminListControls.label("Нет совпадений среди загруженных", "No matches among loaded drops"), null);
        if (nextBefore != 0) appendAction(results, label(R.string.FlyGramNativeAdminMore), () -> loadDrops(nextBefore));
        appendAction(results, label(R.string.FlyGramNativeAdminRefresh), () -> loadDrops(0));
    }

    private void showMenu(Context context, FlyGramAdminCapabilityGate.Grant grant) {
        // Keep the web panel's operative groups and the New Year screen's native cards.
        if (grant.canReadOverview) {
            LinearLayout group = addMenuGroup(context, R.string.FlyGramNativeAdminGroupManagement);
            addMenuRow(group, R.string.FlyGramNativeAdminOverview, () -> select(Section.OVERVIEW), false);
        }
        if (grant.canReadUsers) {
            LinearLayout group = addMenuGroup(context, R.string.FlyGramNativeAdminGroupAccounts);
            addMenuRow(group, R.string.FlyGramNativeAdminUsers, this::openUsers, false);
        }
        if (grant.canReadDrops || grant.canReadGiftMarket) {
            LinearLayout group = addMenuGroup(context, R.string.FlyGramNativeAdminGroupEconomy);
            if (grant.canReadDrops) {
                addMenuRow(group, R.string.FlyGramNativeAdminDrops, () -> select(Section.DROPS), grant.canReadGiftMarket);
            }
            if (grant.canReadGiftMarket) {
                addMenuRow(group, R.string.FlyGramNativeAdminGiftMarket, () -> select(Section.MARKET), false);
            }
        }
        if (column.getChildCount() == 0) appendAction(context, R.string.FlyGramNativeAdminNoSections, null);
    }

    private LinearLayout addMenuGroup(Context context, int title) {
        final TextView heading = new TextView(context);
        heading.setText(label(title));
        heading.setTextSize(14);
        heading.setTypeface(AndroidUtilities.bold());
        heading.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
        heading.setPaddingRelative(dp(14), dp(14), dp(14), dp(7));
        column.addView(heading, -1, -2);
        final LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        group.setClipToOutline(true);
        column.addView(group, -1, -2);
        return group;
    }

    private void addMenuRow(LinearLayout group, int title, Runnable open, boolean divider) {
        final TextCell row = new TextCell(group.getContext(), getResourceProvider());
        row.setText(label(title), divider);
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setOnClickListener(v -> open.run());
        group.addView(row, -1, -2);
    }

    private void showGiftMarket(Context context) {
        if (marketLoading) {
            appendAction(context, R.string.Loading, null);
        } else if (giftMarket == null) {
            appendAction(context, R.string.FlyGramNativeAdminMarketUnavailable, null);
            appendAction(context, R.string.FlyGramNativeAdminRetry, this::loadGiftMarket);
        } else {
            final LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
            column.addView(card, -1, -2);
            final NumberFormat numbers = NumberFormat.getIntegerInstance(LocaleController.getInstance().getCurrentLocale());
            appendMetric(card, R.string.FlyGramNativeAdminMarketActive, numbers.format(giftMarket.activeListings), true);
            appendMetric(card, R.string.FlyGramNativeAdminMarketPaused, numbers.format(giftMarket.suspendedListings), true);
            appendMetric(card, R.string.FlyGramNativeAdminMarketOffers, numbers.format(giftMarket.openOffers), false);
            appendAction(context, R.string.FlyGramNativeAdminMarketScope, null);
            appendAction(context, R.string.FlyGramNativeAdminRefresh, this::loadGiftMarket);
        }
    }

    private void showOverview(Context context, FlyGramAdminOverview totals) {
        final LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        column.addView(card, lp);
        final NumberFormat numbers = NumberFormat.getIntegerInstance(LocaleController.getInstance().getCurrentLocale());
        appendMetric(card, R.string.FlyGramNativeAdminUsersTotal, numbers.format(totals.usersTotal), true);
        appendMetric(card, R.string.FlyGramNativeAdminPublishedDrops, numbers.format(totals.publishedDrops), true);
        appendMetric(card, R.string.FlyGramNativeAdminActiveDrops, numbers.format(totals.activeDrops), false);
        appendAction(context, R.string.FlyGramNativeAdminRefresh, this::loadOverview);
    }

    private void appendMetric(LinearLayout card, int title, String value, boolean divider) {
        final TextCell row = new TextCell(card.getContext(), getResourceProvider());
        row.setTextAndValue(label(title), value, divider);
        card.addView(row, -1, -2);
    }

    private void showDrop(Context context, LinearLayout results, FlyGramAdminTransport.Drop drop) {
        final LinearLayout item = new LinearLayout(context);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(14), dp(12), dp(14), dp(12));
        item.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        final TL_stars.StarGift gift = drop.previewGift == 0 ? null
                : StarsController.getInstance(currentAccount).getStarGift(drop.previewGift);
        final BackupImageView preview = new BackupImageView(context);
        preview.getImageReceiver().setCurrentAccount(currentAccount);
        Drawable placeholder = context.getDrawable(R.drawable.wallet_nft);
        if (placeholder != null) {
            placeholder = placeholder.mutate();
            placeholder.setColorFilter(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2), PorterDuff.Mode.SRC_IN);
        }
        if (gift != null && gift.sticker != null && gift.id == drop.id
                && (drop.previewDocument == null || gift.sticker.id == drop.previewDocument.id)) {
            preview.setImage(ImageLocation.getForDocument(gift.sticker), "80_80", placeholder, gift);
        } else {
            final TLRPC.Document document = nativePreview(drop);
            if (document != null) {
                // Use only the document linked to this authorized native row, never an external URL.
                preview.setImage(ImageLocation.getForDocument(document), "80_80", placeholder, null);
            } else {
                preview.setImageDrawable(placeholder);
            }
        }
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(preview, dp(55), dp(55));

        final LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPaddingRelative(dp(12), 0, 0, 0);
        item.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView title = new TextView(context);
        title.setText(drop.title);
        title.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        title.setTextSize(16);
        title.setTypeface(AndroidUtilities.bold());
        copy.addView(title, -1, -2);

        final TextView meta = new TextView(context);
        meta.setText(FlyGramAdminStrings.get(
                R.string.FlyGramNativeAdminDropDetails, drop.price, drop.remaining, drop.supply,
                label(drop.enabled ? R.string.FlyGramNativeAdminDropEnabled : R.string.FlyGramNativeAdminDropDisabled)));
        meta.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        meta.setTextSize(14);
        meta.setPadding(0, dp(4), 0, 0);
        copy.addView(meta, -1, -2);
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (drop.previewGift == drop.id && grant != null && grant.canReadDrops && grant.canPreviewDrops) {
            final TextView open = new TextView(context);
            open.setText(label(R.string.FlyGramAdminPreviewTitle));
            open.setTextSize(14);
            open.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
            open.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            open.setMinHeight(dp(48));
            open.setBackground(Theme.getSelectorDrawable(false));
            open.setOnClickListener(v -> openDropPreview(drop));
            copy.addView(open, -1, -2);
        }

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        results.addView(item, lp);
    }

    private TLRPC.Document nativePreview(FlyGramAdminTransport.Drop drop) {
        final FlyGramAdminPreviewDocument media = drop.previewDocument;
        if (media == null) return null;
        final byte[] reference = media.referenceFor(FlyGramAdminTransport.currentUser(currentAccount), drop.id, canReadDrops());
        if (reference == null) return null;
        final TLRPC.TL_document document = new TLRPC.TL_document();
        document.id = media.id;
        document.access_hash = media.accessHash;
        document.file_reference = reference;
        document.dc_id = media.dcId;
        document.size = media.size;
        document.mime_type = media.mime;
        return document;
    }

    private void openUsers() {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (grant == null || !grant.canReadUsers) return;
        final FlyGramAdminUsersActivity users = new FlyGramAdminUsersActivity();
        users.setCurrentAccount(currentAccount);
        presentFragment(users);
    }

    private void openDropPreview(FlyGramAdminTransport.Drop drop) {
        final FlyGramAdminCapabilityGate.Grant grant = access == null ? null : access.getGrant();
        if (drop == null || drop.id <= 0 || drop.previewGift != drop.id || grant == null || !grant.canReadDrops || !grant.canPreviewDrops
                || !dropRows.contains(drop)) {
            return;
        }
        final FlyGramDropPreviewActivity preview = new FlyGramDropPreviewActivity(drop);
        preview.setCurrentAccount(currentAccount);
        presentFragment(preview);
    }

    private void appendAction(Context context, int label, Runnable action) {
        appendAction(column, label(label), action);
    }

    private void appendAction(LinearLayout target, String label, Runnable action) {
        final TextView view = new TextView(target.getContext());
        view.setText(label);
        view.setPadding(dp(8), dp(6), dp(8), dp(6));
        view.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
        view.setTextSize(15);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(48));
        if (action != null) {
            view.setBackground(Theme.getSelectorDrawable(false));
            view.setOnClickListener(v -> action.run());
        }
        target.addView(view, -1, -2);
    }

}
