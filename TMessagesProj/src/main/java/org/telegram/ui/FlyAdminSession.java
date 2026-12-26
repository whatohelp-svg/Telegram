package org.telegram.ui;

import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.UserConfig;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Only used on the single admin IO executor. Account logout clears UserConfig preferences. */
final class FlyAdminSession {
    private final int account;
    private final long user;
    private final String alias;
    private final SharedPreferences preferences;

    FlyAdminSession(int account, long user) {
        this.account = account;
        this.user = user;
        alias = "fly.admin.v1." + account + "." + user;
        preferences = UserConfig.getInstance(account).getPreferences();
    }

    boolean current() {
        return user > 0 && FlyGramAdminTransport.currentUser(account) == user;
    }

    private SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(alias)) return (SecretKey) store.getKey(alias, null);
        if (!create) return null;
        KeyGenerator gen = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }

    private byte[] context() {
        return (BuildVars.RISEGRAM_API_URL + "|" + alias).getBytes(StandardCharsets.UTF_8);
    }

    String read() {
        if (Build.VERSION.SDK_INT < 23 || !current()) return null;
        String saved = preferences.getString(alias, null);
        if (saved == null) return null;
        try {
            byte[] bytes = Base64.decode(saved, Base64.NO_WRAP);
            Cipher decrypt = Cipher.getInstance("AES/GCM/NoPadding");
            decrypt.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Arrays.copyOf(bytes, 12)));
            decrypt.updateAAD(context());
            String cookie = new String(decrypt.doFinal(bytes, 12, bytes.length - 12), StandardCharsets.UTF_8);
            if (cookie.matches("__Host-rise-admin=[A-Za-z0-9_-]{43}(?:; __Host-fly-device=[A-Za-z0-9_-]{43})?")) return cookie;
        } catch (Exception ignored) { }
        // A temporarily locked Android Keystore should not erase a valid session.
        return null;
    }

    boolean save(String cookie) {
        if (Build.VERSION.SDK_INT < 23 || !current()) return false;
        try {
            Cipher encrypt = Cipher.getInstance("AES/GCM/NoPadding");
            encrypt.init(Cipher.ENCRYPT_MODE, key(true));
            encrypt.updateAAD(context());
            byte[] iv = encrypt.getIV();
            if (iv.length != 12) return false;
            byte[] body = encrypt.doFinal(cookie.getBytes(StandardCharsets.UTF_8));
            byte[] bytes = Arrays.copyOf(iv, 12 + body.length);
            System.arraycopy(body, 0, bytes, 12, body.length);
            if (current() && preferences.edit().putString(alias, Base64.encodeToString(bytes, Base64.NO_WRAP)).commit()
                    && current()) return true;
        } catch (Exception ignored) { }
        clear();
        return false;
    }

    void clear() {
        preferences.edit().remove(alias).commit();
    }
}
