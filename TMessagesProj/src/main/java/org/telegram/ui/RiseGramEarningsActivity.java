package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;
import static org.telegram.messenger.AndroidUtilities.dp;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class RiseGramEarningsActivity extends BaseFragment {
    private static final String PREFS = "risegram_api_session";
    private static final String TOKEN_KEY = "session_token";
    private static final String SESSION_GENERATION_KEY = "session_generation";
    private static final java.util.concurrent.Executor NETWORK = java.util.concurrent.Executors.newSingleThreadExecutor();
    private FlyGramPhoneField phoneInput;
    private EditText codeInput, amountInput;
    private TextView statusView;
    private TextSettingsCell gram, stars, direction;
    private LinearLayout loginPanel, wallet;
    private ButtonWithCounterView submit;
    private boolean reverse, ready, disposed, confirming;
    private String sessionToken;
    private long sessionOwner;
    private SharedPreferences sessionPreferences;
    private boolean busy;

    private interface ApiCall { JSONObject run() throws Exception; }
    private interface ApiResult { void onResult(JSONObject result); }

    private static final class ApiException extends IOException {
        final int status;
        final String code;
        ApiException(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    @Override public View createView(Context context) {
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle("Обмен");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) { if (id == -1) finishFragment(); }
        });
        sessionOwner = getUserConfig().getClientUserId();
        sessionPreferences = sessionOwner == 0 ? null : context.getSharedPreferences(PREFS + "_" + sessionOwner, Context.MODE_PRIVATE);
        sessionToken = sessionPreferences == null ? null : sessionPreferences.getString(TOKEN_KEY, null);
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        LinearLayout content = column(scroll.getContext());
        content.setPadding(dp(14), dp(6), dp(14), dp(32));
        scroll.addView(content);
        loginPanel = column(context);
        content.addView(loginPanel);
        LinearLayout auth = group(loginPanel);
        phoneInput = new FlyGramPhoneField(context, this, UserConfig.getInstance(currentAccount).getClientPhone());
        auth.addView(phoneInput, -1, -2);
        codeInput = input(auth, "Код из бота", InputType.TYPE_CLASS_NUMBER);
        codeInput.setVisibility(View.GONE);
        action(auth, "Открыть @flygramauthbot", () ->
            org.telegram.messenger.browser.Browser.openUrl(context, "https://t.me/flygramauthbot"));
        wallet = column(context);
        content.addView(wallet);
        LinearLayout balances = group(wallet);
        gram = cell(balances);
        stars = cell(balances);
        action(balances, "Обновить баланс", this::loadBalances);
        LinearLayout conversion = group(wallet);
        direction = cell(conversion);
        direction.setBackground(Theme.getSelectorDrawable(false));
        direction.setOnClickListener(v -> {
            if (busy) return;
            reverse = !reverse;
            amountInput.setText("");
            updateDirection();
            setStatus("");
        });
        amountInput = input(conversion, "Сумма в GRAM", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        cell(conversion).setTextAndValue("Курс", "1 GRAM = 100 RiseStars", false);
        updateDirection();
        statusView = new TextView(context);
        statusView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        statusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        statusView.setPadding(dp(16), dp(12), dp(16), dp(12));
        content.addView(statusView);
        submit = new ButtonWithCounterView(context, getResourceProvider()).setRound();
        content.addView(submit, -1, dp(50));
        submit.setOnClickListener(v -> {
            if (busy || confirming) return;
            if (wallet.getVisibility() == View.VISIBLE) {
                if (ready) exchange(reverse ? "stars_to_gram" : "gram_to_stars");
                else loadBalances();
            } else if (codeInput.getVisibility() == View.VISIBLE) verifyCode();
            else requestCode();
        });
        secondary = action(group(content), "Другой аккаунт", () -> {
            if (busy) return;
            if (wallet.getVisibility() == View.VISIBLE) clearSession();
            else showLogin();
        });
        fragmentView = scroll;
        if (android.text.TextUtils.isEmpty(sessionToken)) showLogin();
        else showWallet();
        return scroll;
    }

    private TextSettingsCell secondary;
    private LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout group(LinearLayout parent) {
        LinearLayout layout = column(parent.getContext());
        layout.setBackground(Theme.createRoundRectDrawable(dp(18), getThemedColor(Theme.key_windowBackgroundWhite)));
        layout.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        parent.addView(layout, lp);
        return layout;
    }

    private TextSettingsCell cell(LinearLayout parent) {
        TextSettingsCell cell = new TextSettingsCell(parent.getContext(), getResourceProvider());
        parent.addView(cell, -1, -2);
        return cell;
    }

    private TextSettingsCell action(LinearLayout parent, String text, Runnable click) {
        TextSettingsCell cell = cell(parent);
        cell.setText(text, false);
        cell.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        cell.setBackground(Theme.getSelectorDrawable(false));
        cell.setOnClickListener(v -> click.run());
        return cell;
    }

    private EditText input(LinearLayout parent, String hint, int type) {
        EditTextBoldCursor edit = new EditTextBoldCursor(parent.getContext());
        edit.setSingleLine(true);
        edit.setHint(hint);
        edit.setInputType(type);
        edit.setTextSize(17);
        edit.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        edit.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
        edit.setBackground(null);
        edit.setPadding(dp(21), dp(12), dp(21), dp(12));
        edit.setMinHeight(dp(54));
        parent.addView(edit, -1, -2);
        return edit;
    }

    private void updateDirection() {
        direction.setTextAndValue("Поменять ⇄", reverse ? "RiseStars → GRAM" : "GRAM → RiseStars", true);
        amountInput.setHint(reverse ? "Целое число RiseStars" : "Сумма в GRAM");
        amountInput.setInputType(InputType.TYPE_CLASS_NUMBER | (reverse ? 0 : InputType.TYPE_NUMBER_FLAG_DECIMAL));
    }

    private void showLogin() {
        ready = false;
        wallet.setVisibility(View.GONE);
        loginPanel.setVisibility(View.VISIBLE);
        codeInput.setText("");
        amountInput.setText("");
        codeInput.setVisibility(View.GONE);
        phoneInput.setEnabled(true);
        ((View) secondary.getParent()).setVisibility(View.GONE);
        submit.setText("Получить код");
        setStatus("Запустите бота FlyGram и укажите номер из вашего профиля.");
    }

    private void showWallet() {
        codeInput.setText("");
        loginPanel.setVisibility(View.GONE);
        wallet.setVisibility(View.VISIBLE);
        secondary.setText("Другой аккаунт", false);
        ((View) secondary.getParent()).setVisibility(View.VISIBLE);
        gram.setTextAndValue("GRAM", "—", true);
        stars.setTextAndValue("RiseStars", "—", true);
        loadBalances();
    }

    @Override public void onFragmentDestroy() {
        disposed = true;
        super.onFragmentDestroy();
    }

    private void setStatus(String value) { if (statusView != null) statusView.setText(value); }

    private void runApi(String loading, ApiCall call, ApiResult result) {
        runApi(loading, call, result, null, false);
    }

    private void runApi(String loading, ApiCall call, ApiResult result, String authenticatedToken, boolean persistVerification) {
        if (busy) return;
        final SharedPreferences preferences = sessionPreferences;
        final long owner = sessionOwner;
        final int account = currentAccount;
        if (preferences == null || owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner) {
            setStatus("Сначала войдите в аккаунт FlyGram.");
            return;
        }
        final long generation = preferences.getLong(SESSION_GENERATION_KEY, 0);
        busy = true;
        phoneInput.setEnabled(false);
        setStatus(loading);
        submit.setLoading(true);
        NETWORK.execute(() -> {
            JSONObject response = null;
            Exception failure = null;
            try { response = call.run(); } catch (Exception e) { failure = e; }
            JSONObject finalResponse = response;
            Exception finalFailure = failure;
            AndroidUtilities.runOnUIThread(() -> {
                if (UserConfig.getInstance(account).getClientUserId() != owner) return;
                if (preferences.getLong(SESSION_GENERATION_KEY, 0) != generation) {
                    if (!disposed && getParentActivity() != null) {
                        busy = false;
                        submit.setLoading(false);
                        sessionToken = preferences.getString(TOKEN_KEY, null);
                        if (sessionToken == null || sessionToken.isEmpty()) showLogin();
                        else showWallet();
                    }
                    return;
                }
                // A successful OTP response consumes the code. Save its session even if
                // the user left this screen while the verified response was in flight.
                if (persistVerification && finalFailure == null && finalResponse != null) {
                    String verifiedToken = finalResponse.optString("token", "");
                    if (!verifiedToken.isEmpty() && !preferences.contains(TOKEN_KEY)) {
                        preferences.edit().putString(TOKEN_KEY, verifiedToken).apply();
                    }
                }
                boolean invalidated = finalFailure instanceof ApiException
                    && shouldForgetSession(authenticatedToken, preferences.getString(TOKEN_KEY, null),
                        ((ApiException) finalFailure).status, ((ApiException) finalFailure).code);
                if (invalidated) preferences.edit().remove(TOKEN_KEY).apply();
                if (disposed || getParentActivity() == null) return;
                busy = false;
                submit.setLoading(false);
                phoneInput.setEnabled(codeInput.getVisibility() != View.VISIBLE);
                if (finalFailure != null) {
                    if (invalidated) {
                        sessionToken = null;
                        showLogin();
                        setStatus("Сессия обмена истекла или была отозвана. Подтвердите вход заново.");
                    } else {
                        showRequestError(finalFailure);
                    }
                    return;
                }
                result.onResult(finalResponse == null ? new JSONObject() : finalResponse);
            });
        });
    }

    static boolean shouldForgetSession(String sentToken, String storedToken, int status, String code) {
        return status == 401 && "unauthorized".equals(code) && sentToken != null && sentToken.equals(storedToken);
    }

    private void showRequestError(Exception error) {
        if (error instanceof ApiException) {
            String code = ((ApiException) error).code;
            if ("invalid_code".equals(code)) {
                setStatus("Код неверный или истёк. Введите актуальный код из бота или запросите новый.");
                return;
            }
            if ("terms_acceptance_required".equals(code)) {
                setStatus("Примите условия в @flygramauthbot, затем запросите новый код.");
                return;
            }
        }
        setStatus(error.getMessage() == null ? "Ошибка запроса к серверу FlyGram" : error.getMessage());
    }

    private JSONObject apiRequest(String method, String path, String token, JSONObject body) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BuildVars.RISEGRAM_API_URL + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            if ("/api/exchange".equals(path)) connection.setRequestProperty("Idempotency-Key", java.util.UUID.randomUUID().toString());
            connection.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            byte[] bytes;
            try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                if (stream != null) {
                    try (InputStream input = stream) {
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                    }
                }
                bytes = output.toByteArray();
            }
            JSONObject json = bytes.length == 0 ? new JSONObject() : new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            if (status < 200 || status >= 300 || !json.optBoolean("ok", true)) {
                throw new ApiException(status, json.optString("error", ""), json.optString("message", json.optString("error", "HTTP " + status)));
            }
            return json;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void requestCode() {
        // A previous, now-closed exchange screen may have saved the verified
        // session since this instance was created.
        if (sessionPreferences != null && getUserConfig().getClientUserId() == sessionOwner) {
            String saved = sessionPreferences.getString(TOKEN_KEY, null);
            if (saved != null && !saved.isEmpty()) {
                sessionToken = saved;
                showWallet();
                return;
            }
        }
        String phone = phoneInput == null ? "" : phoneInput.getCanonicalPhone();
        if (phone.isEmpty()) { setStatus("Выберите страну и введите номер аккаунта FlyGram."); return; }
        runApi("Отправляем код…", () -> {
            JSONObject body = new JSONObject();
            body.put("phone", phone);
            return apiRequest("POST", "/api/auth/request", null, body);
        }, response -> {
            codeInput.setVisibility(View.VISIBLE);
            phoneInput.setEnabled(false);
            codeInput.requestFocus();
            AndroidUtilities.showKeyboard(codeInput);
            submit.setText("Подтвердить");
            secondary.setText("Изменить номер или запросить новый код", false);
            ((View) secondary.getParent()).setVisibility(View.VISIBLE);
            setStatus("Введите код из @flygramauthbot. Если бот предложил принять условия, примите их и запросите новый код.");
        });
    }

    private void verifyCode() {
        String phone = phoneInput == null ? "" : phoneInput.getCanonicalPhone();
        String code = codeInput == null ? "" : codeInput.getText().toString().trim();
        if (phone.isEmpty() || code.isEmpty()) { setStatus("Введи номер и код из бота FlyGram"); return; }
        runApi("Проверяем код…", () -> {
            JSONObject body = new JSONObject();
            body.put("phone", phone);
            body.put("code", code);
            return apiRequest("POST", "/api/auth/verify", null, body);
        }, response -> {
            sessionToken = sessionPreferences.getString(TOKEN_KEY, null);
            if (sessionToken == null || sessionToken.isEmpty()) { setStatus("Сервер не выдал сессию"); return; }
            AndroidUtilities.hideKeyboard(codeInput);
            showWallet();
        }, null, true);
    }

    private void clearSession() {
        sessionToken = null;
        if (sessionPreferences != null && getUserConfig().getClientUserId() == sessionOwner) {
            sessionPreferences.edit().remove(TOKEN_KEY)
                .putLong(SESSION_GENERATION_KEY, sessionPreferences.getLong(SESSION_GENERATION_KEY, 0) + 1).apply();
        }
        showLogin();
    }

    private void loadBalances() {
        if (busy || android.text.TextUtils.isEmpty(sessionToken)) return;
        ready = false;
        submit.setText("Обновить баланс");
        final String token = sessionToken;
        runApi("Обновляем баланс…", () -> apiRequest("GET", "/api/me", token, null), response -> {
            if (!updateBalances(response.optJSONObject("user"))) setStatus("Не удалось получить баланс.");
            else setStatus("");
        }, token, false);
    }

    private void exchange(String direction) {
        if (sessionToken == null || sessionToken.isEmpty()) { setStatus("Сначала подключи аккаунт FlyGram"); return; }
        String value = amountInput == null ? "" : amountInput.getText().toString().trim().replace(',', '.');
        final BigDecimal amount;
        try {
            amount = new BigDecimal(value).setScale(2, RoundingMode.UNNECESSARY);
        } catch (Exception e) {
            setStatus("Введи положительную сумму с точностью до 2 знаков после запятой");
            return;
        }
        if (amount.signum() <= 0) { setStatus("Сумма должна быть больше нуля"); return; }
        BigDecimal converted = reverse ? amount.movePointLeft(2) : amount.movePointRight(2);
        if ((reverse ? amount : converted).stripTrailingZeros().scale() > 0) {
            setStatus("Укажите целое число RiseStars");
            return;
        }
        AndroidUtilities.hideKeyboard(amountInput);
        String summary = amount.stripTrailingZeros().toPlainString() + (reverse ? " RiseStars → " : " GRAM → ")
                + converted.stripTrailingZeros().toPlainString() + (reverse ? " GRAM" : " RiseStars");
        confirming = true;
        AlertDialog dialog = new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle("Подтвердить обмен?")
                .setMessage(summary)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Обменять", (d, which) -> performExchange(direction, amount))
                .create();
        showDialog(dialog, d -> confirming = false);
    }

    private void performExchange(String direction, BigDecimal amount) {
        final String token = sessionToken;
        runApi("Проводим обмен…", () -> {
            JSONObject body = new JSONObject();
            body.put("amount", amount.toPlainString());
            body.put("direction", direction);
            return apiRequest("POST", "/api/exchange", token, body);
        }, response -> {
            JSONObject user = response.optJSONObject("user");
            JSONObject balances = response.optJSONObject("balances");
            amountInput.setText("");
            if (updateBalances(balances) || updateBalances(user)) setStatus("Обмен выполнен");
            else loadBalances();
        }, token, false);
    }

    private boolean updateBalances(JSONObject user) {
        if (user == null || user.isNull("gram_balance") || user.isNull("risestars")) return false;
        try {
            String g = new BigDecimal(user.optString("gram_balance")).stripTrailingZeros().toPlainString();
            String r = new BigDecimal(user.optString("risestars")).stripTrailingZeros().toPlainString();
            gram.setTextAndValue("GRAM", g, true);
            stars.setTextAndValue("RiseStars", r, true);
        } catch (NumberFormatException e) { return false; }
        ready = true;
        submit.setText("Обменять");
        return true;
    }
}
