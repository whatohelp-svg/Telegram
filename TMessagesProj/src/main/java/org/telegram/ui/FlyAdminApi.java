package org.telegram.ui;

import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildVars;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;

/** Server decides whether an owner session can survive closing the panel. */
final class FlyAdminApi {
    private static final java.util.concurrent.Executor IO = Executors.newSingleThreadExecutor();
    private final FlyAdminSession session;
    private boolean remembered;
    FlyAdminApi(int account, long user) {
        session = new FlyAdminSession(account, user);
    }
    private volatile boolean closed;
    private volatile String cookie;
    boolean signedIn() { return cookie != null && !closed; }
    interface Callback { void finish(JSONObject data, String error); }

    void close() {
        closed = true;
        IO.execute(() -> {
            if (cookie != null && !remembered) {
                try { post("console", new JSONObject().put("mode","logout")); } catch(Exception ignored) {}
            }
            cookie = null;
        });
    }

    void request(String mode, Object value, int revision, Callback callback) {
        IO.execute(() -> {
            if (closed || !session.current()) return;
            JSONObject result = null;
            String error = null;
            try {
                if ("restore".equals(mode)) {
                    if (cookie == null) {
                        cookie = session.read();
                        remembered = cookie != null;
                    }
                    if (cookie == null) throw new Failure("");
                    result = post("console",new JSONObject().put("mode","overview"));
                } else if ("logout".equals(mode)) {
                    try {
                        result = post("console",new JSONObject().put("mode","logout"));
                    } finally {
                        session.clear();
                        cookie = null;
                        remembered = false;
                    }
                } else if ("login".equals(mode)) {
                    post("login", new JSONObject().put("code",value).put("remember",android.os.Build.VERSION.SDK_INT >= 23));
                    if (closed || !session.current()) return;
                    result = post("console",new JSONObject().put("mode","overview"));
                } else {
                    result = post("console",new JSONObject().put("mode",mode).put("value",value).put("revision",revision));
                }
            } catch (Exception e) {
                error = e instanceof Failure ? e.getMessage() : "Ответ не получен. Проверьте состояние перед повтором.";
            }
            final JSONObject data = result;
            final String message = error;
            AndroidUtilities.runOnUIThread(() -> { if (!closed) callback.finish(data,message); });
        });
    }

    private static class Failure extends IOException { Failure(String text) { super(text); } }
    private JSONObject post(String path, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection)new URL(BuildVars.RISEGRAM_API_URL+"/admin/"+path).openConnection();
        try {
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(9000);
            c.setReadTimeout(30000);
            c.setUseCaches(false);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            c.setRequestProperty("X-RiseGram-Admin","1");
            if (cookie != null) c.setRequestProperty("Cookie",cookie);
            byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(bytes.length);
            try(OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status==401){session.clear(); remembered=false; cookie=null;throw new Failure("Сеанс завершён или код недействителен. Запросите новый код.");}
            if(status==403) throw new Failure("Нет прав на это действие.");
            if(status==409) throw new Failure("Данные изменились. Обновите раздел.");
            if(status==400) throw new Failure("Проверьте введённые данные и формат команды.");
            if(status!=200) throw new Failure("Сервер временно недоступен ("+status+").");
            if ("login".equals(path)) {
                String raw=c.getHeaderField("Set-Cookie");
                if(raw==null || !raw.startsWith("__Host-rise-admin=")) throw new Failure("Не удалось подтвердить вход.");
                cookie=raw.split(";",2)[0];
                // The server only grants a 30-day cookie to a verified owner.
                for (String attribute : raw.split(";")) {
                    if ("Max-Age=2592000".equalsIgnoreCase(attribute.trim())) {
                        remembered = session.save(cookie);
                        break;
                    }
                }
            }
            try(InputStream in=c.getInputStream(); ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];
                int n;
                while((n=in.read(b))!=-1){
                    if(out.size()+n>2097152) throw new IOException();
                    out.write(b,0,n);
                }
                return new JSONObject(out.toString("UTF-8"));
            }
        } finally { c.disconnect(); }
    }
}
