package org.telegram.ui;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.OutlineTextContainerView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

import static org.telegram.messenger.AndroidUtilities.dp;

/** Stock-style country picker and local number input for FlyGram-specific forms. */
final class FlyGramPhoneField extends LinearLayout {
    private static final String FRAGMENT_CODE = "888";
    private final OutlineTextContainerView countryOutline;
    private final TextView countryLabel, prefixLabel;
    private final EditTextBoldCursor local;
    private final ArrayList<CountrySelectActivity.Country> countries = new ArrayList<>();
    private final ArrayList<String> callingCodes = new ArrayList<>();
    private final Locale locale;
    private final boolean russian;
    private String code = "";
    private boolean updating;

    FlyGramPhoneField(Context context, BaseFragment owner, String initialPhone) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(14), dp(16), dp(8));
        locale = LocaleController.getInstance().getCurrentLocale();
        russian = locale != null && "ru".equals(locale.getLanguage());
        Theme.ResourcesProvider resources = owner.getResourceProvider();
        loadCountries(context);

        countryOutline = new OutlineTextContainerView(context, resources);
        countryOutline.setText(LocaleController.getString(R.string.Country));
        countryOutline.setForceUseCenter(true);
        countryOutline.setFocusable(true);
        countryOutline.setOnFocusChangeListener((v, focused) -> countryOutline.animateSelection(focused));
        countryLabel = label(context, resources);
        countryLabel.setPadding(dp(16), 0, dp(16), 0);
        countryOutline.addView(countryLabel, new android.widget.FrameLayout.LayoutParams(-1, -1));
        addView(countryOutline, -1, dp(54));

        OutlineTextContainerView numberOutline = new OutlineTextContainerView(context, resources);
        numberOutline.setText(LocaleController.getString(R.string.PhoneNumber));
        numberOutline.setForceUseCenter(true);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), 0, dp(16), 0);
        numberOutline.addView(row, new android.widget.FrameLayout.LayoutParams(-1, -1));
        prefixLabel = label(context, resources);
        prefixLabel.setMinWidth(dp(48));
        prefixLabel.setPadding(0, 0, dp(8), 0);
        row.addView(prefixLabel, -2, -1);
        View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider, resources));
        row.addView(divider, dp(1), dp(22));
        local = new EditTextBoldCursor(context);
        local.setSingleLine(true);
        local.setInputType(InputType.TYPE_CLASS_PHONE);
        local.setTextDirection(View.TEXT_DIRECTION_LTR);
        local.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        local.setTextSize(17);
        local.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resources));
        local.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText, resources));
        local.setBackground(null);
        local.setPadding(dp(12), 0, 0, 0);
        local.setOnFocusChangeListener((v, focused) -> numberOutline.animateSelection(focused));
        row.addView(local, new LayoutParams(0, -1, 1f));
        LayoutParams numberParams = new LayoutParams(-1, dp(54));
        numberParams.topMargin = dp(12);
        addView(numberOutline, numberParams);

        countryOutline.setOnClickListener(v -> {
            if (!isEnabled()) return;
            AndroidUtilities.hideKeyboard(local);
            CountrySelectActivity picker = new CountrySelectActivity(true);
            picker.setCurrentAccount(owner.getCurrentAccount());
            picker.setCountrySelectActivityDelegate(country -> {
                chooseCountry(country);
                local.requestFocus();
                AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(local), 300);
            });
            owner.presentFragment(picker);
        });

        String initial = digits(initialPhone);
        if (!setInternational(initial)) {
            String localeCountry = locale == null ? "" : locale.getCountry();
            for (CountrySelectActivity.Country candidate : countries) {
                if (candidate.shortname.equalsIgnoreCase(localeCountry)) {
                    chooseCountry(candidate);
                    break;
                }
            }
            if (code.isEmpty()) chooseCountry(null);
        }
        local.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            private boolean wholePaste;
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                wholePaste = start == 0 && count > 1 && count == s.length();
            }
            @Override public void afterTextChanged(Editable text) {
                if (updating) return;
                String raw = text.toString().trim();
                String normalized = digits(raw);
                if (raw.startsWith("+") || wholePaste
                        && normalized.length() == 7 && normalized.startsWith(FRAGMENT_CODE)) {
                    setInternational(normalized);
                }
            }
        });
    }

    private TextView label(Context context, Theme.ResourcesProvider resources) {
        TextView view = new TextView(context);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setSingleLine(true);
        view.setTextSize(17);
        view.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resources));
        return view;
    }

    private void loadCountries(Context context) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("countries.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split(";");
                if (parts.length < 3) continue;
                CountrySelectActivity.Country country = new CountrySelectActivity.Country();
                country.code = parts[0];
                country.shortname = parts[1];
                country.name = parts[2];
                countries.add(country);
                callingCodes.add(country.code);
            }
        } catch (Exception error) {
            FileLog.e(error);
        }
    }

    static String digits(CharSequence text) {
        if (text == null) return "";
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            int value = Character.digit(text.charAt(i), 10);
            if (value >= 0) result.append((char) ('0' + value));
        }
        return result.toString();
    }

    static String matchingCode(String digits, Iterable<String> callingCodes) {
        if (digits.startsWith(FRAGMENT_CODE) && digits.length() > FRAGMENT_CODE.length()) {
            return FRAGMENT_CODE;
        }
        String best = "";
        for (String candidate : callingCodes) {
            if (candidate.length() > best.length() && digits.length() > candidate.length() && digits.startsWith(candidate)) {
                best = candidate;
            }
        }
        return best;
    }

    private boolean setInternational(String phone) {
        String match = matchingCode(phone, callingCodes);
        if (match.isEmpty()) return false;
        CountrySelectActivity.Country best = null;
        for (CountrySelectActivity.Country country : countries) {
            if (match.equals(country.code)) {
                if (best == null) best = country;
                if (locale != null && country.shortname.equalsIgnoreCase(locale.getCountry())) {
                    best = country;
                    break;
                }
            }
        }
        if (best == null) return false;
        chooseCountry(best);
        updating = true;
        local.setText(phone.substring(match.length()));
        local.setSelection(local.length());
        updating = false;
        return true;
    }

    private void chooseCountry(CountrySelectActivity.Country country) {
        code = country == null ? "" : country.code;
        String name;
        if (FRAGMENT_CODE.equals(code)) name = russian ? "Анонимные номера (Fragment)" : "Anonymous numbers (Fragment)";
        else if (country == null) name = russian ? "Выберите страну" : "Choose a country";
        else {
            String localized = LocaleController.getCountryName(country.shortname);
            name = localized == null || localized.isEmpty() ? country.name : localized;
        }
        countryLabel.setText(name);
        countryOutline.setContentDescription(name);
        prefixLabel.setText(code.isEmpty() ? "+" : "+" + code);
        local.setHint(FRAGMENT_CODE.equals(code) ? "8888" : (russian ? "Номер телефона" : "Phone number"));
    }

    String getCanonicalPhone() {
        String raw = local.getText().toString();
        if (code.isEmpty() || raw.trim().startsWith("+")) return "";
        String number = digits(raw);
        return number.isEmpty() ? "" : code + number;
    }

    @Override public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (countryOutline != null) countryOutline.setEnabled(enabled);
        if (local != null) local.setEnabled(enabled);
    }
}
