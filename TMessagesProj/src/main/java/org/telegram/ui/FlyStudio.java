package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.text.InputType;
import android.util.Base64;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stars.StarsController;
import java.io.*;
import java.util.UUID;
import java.util.zip.GZIPOutputStream;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.Components.FlyText.flyText;

/** The server decides both capabilities and the recipient on every write. */
final class FlyStudio {
    static final int PICK = 7521;
    private final FlyGramAdminActivity host;
    private long actor;
    private int account;
    private boolean sending;
    private byte[] artwork;
    private Bitmap thumbnail;
    private String pending, fingerprint;
    private String fileInfo;

    FlyStudio(FlyGramAdminActivity host) { this.host = host; }

    private boolean valid() {
        return host.getParentActivity() != null && actor > 0 && account == host.getCurrentAccount()
                && FlyGramAdminTransport.currentUser(account) == actor;
    }

    void bind(LinearLayout column, boolean drops) {
        account = host.getCurrentAccount();
        actor = FlyGramAdminTransport.currentUser(account);
        LinearLayout box = new LinearLayout(column.getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        column.addView(box, -1, -2);
        FlyActions.send(account, "studio.info", "", 0, null, data -> {
            if (box.getParent() != column || !valid() || data == null) return;
            if (data.optBoolean("drops")) FlyPanel.row(box, flyText("Add Files", "Добавить файлы"),
                    flyText("Gift or NFT", "Подарок или NFT"), false, this::pick);
            if (!drops && data.optBoolean("stars")) FlyPanel.row(box,
                    flyText("Credit My Stars", "Выдать себе звёзды"), null, false, () -> form(false));
        });
    }

    private void pick() {
        if (!valid() || sending) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        host.startActivityForResult(intent, PICK);
    }

    private void alert(String message) {
        if (valid()) host.showDialog(new AlertDialog.Builder(host.getParentActivity()).setTitle("FlyGram")
                .setMessage(message).setPositiveButton("OK", null).create());
    }

    void result(int code, Intent data) {
        if (!valid() || code != Activity.RESULT_OK || data == null || data.getData() == null || sending) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme()) || AndroidUtilities.isInternalUri(uri)) return;
        Context context = host.getParentActivity().getApplicationContext();
        sending = true;
        Utilities.globalQueue.postRunnable(() -> {
            byte[] bytes = null;
            Bitmap photo = null;
            try {
                String mime = context.getContentResolver().getType(uri);
                if (mime != null && mime.startsWith("video/")) {
                    MediaMetadataRetriever reader = new MediaMetadataRetriever();
                    try {
                        reader.setDataSource(context, uri);
                        if (android.os.Build.VERSION.SDK_INT >= 27) photo = reader.getScaledFrameAtTime(0,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 256, 256);
                    } finally { reader.release(); }
                } else {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inJustDecodeBounds = true;
                    try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                        BitmapFactory.decodeStream(input, null, options);
                    }
                    if (options.outWidth > 0 && options.outHeight > 0) {
                        options.inJustDecodeBounds = false;
                        options.inSampleSize = Math.max(1,Math.max(options.outWidth,options.outHeight)/256);
                        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
                            photo = BitmapFactory.decodeStream(input, null, options);
                        }
                    } else {
                        try (InputStream input = context.getContentResolver().openInputStream(uri);
                             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                            byte[] chunk = new byte[8192];
                            int n;
                            while ((n = input.read(chunk)) > 0) {
                                if (n + out.size() > 2097152) throw new IOException();
                                out.write(chunk,0,n);
                            }
                            byte[] raw = out.toByteArray();
                            if (raw.length > 2 && raw[0] == 31 && raw[1] == (byte)139) bytes = raw;
                            else {
                                JSONObject obj = new JSONObject(new String(raw,"UTF-8"));
                                if (obj.optInt("w") == 512 && obj.optInt("h") == 512 && obj.has("layers")) bytes = gzip(raw);
                            }
                        }
                    }
                }
                if (photo != null) {
                    photo = Bitmap.createScaledBitmap(photo, 40, 40, true);
                    bytes = poster(photo);
                }
            } catch (Exception ignored) { bytes = null; }
            final byte[] asset = bytes;
            final Bitmap preview = photo;
            AndroidUtilities.runOnUIThread(() -> {
                sending = false;
                if (!valid()) return;
                if (asset == null || asset.length > 524288) {
                    alert(flyText("Use a 512×512 TGS or Lottie JSON (up to 512 KB compressed), image or video.",
                            "Выберите TGS или Lottie JSON 512×512 до 512 КБ в сжатом виде, изображение или видео."));
                    return;
                }
                artwork = asset;
                thumbnail = preview;
                fileInfo = preview == null ? "TGS / Lottie" : flyText("Static pixel art · first frame", "Статичный пиксельный рисунок · первый кадр");
                form(true);
            });
        });
    }

    private static byte[] gzip(byte[] raw) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(out)) { zip.write(raw); }
        return out.toByteArray();
    }

    // The sticker renderer accepts vector shapes, never file attachments or embedded bitmap assets.
    static byte[] poster(Bitmap b) throws Exception {
        JSONArray shapes = new JSONArray();
        for (int y=0; y<40; y++) for (int x=0; x<40;) {
            int pixel=b.getPixel(x,y), end=x+1;
            while(end<40 && b.getPixel(end,y)==pixel) end++;
            if ((pixel>>>24)>12) {
                JSONArray color=new JSONArray().put(((pixel>>16)&255)/255d).put(((pixel>>8)&255)/255d).put((pixel&255)/255d).put(1);
                JSONObject rect=new JSONObject("{\"ty\":\"rc\",\"r\":{\"a\":0,\"k\":0}}")
                        .put("p",constant(new JSONArray().put(16+(end+x)*6).put(22+y*12)))
                        .put("s",constant(new JSONArray().put((end-x)*12).put(12)));
                JSONObject fill=new JSONObject().put("ty","fl").put("c",constant(color)).put("o",constant((pixel>>>24)*100/255));
                shapes.put(new JSONObject().put("ty","gr").put("it",new JSONArray().put(rect).put(fill)
                        .put(new JSONObject("{\"ty\":\"tr\",\"p\":{\"a\":0,\"k\":[0,0]},\"s\":{\"a\":0,\"k\":[100,100]},\"o\":{\"a\":0,\"k\":100},\"r\":{\"a\":0,\"k\":0},\"a\":{\"a\":0,\"k\":[0,0]}}"))));
            }
            x=end;
        }
        if (shapes.length()==0) throw new IOException();
        JSONObject layer=new JSONObject("{\"ty\":4,\"ind\":1,\"ip\":0,\"op\":60,\"st\":0,\"ks\":{\"o\":{\"a\":0,\"k\":100},\"r\":{\"a\":0,\"k\":0},\"p\":{\"a\":0,\"k\":[0,0]},\"a\":{\"a\":0,\"k\":[0,0]},\"s\":{\"a\":0,\"k\":[100,100]}}}");
        JSONObject obj=new JSONObject("{\"v\":\"5.7.4\",\"fr\":30,\"w\":512,\"h\":512,\"ip\":0,\"op\":60}");
        obj.put("layers",new JSONArray().put(layer.put("shapes",shapes)));
        return gzip(obj.toString().getBytes("UTF-8"));
    }

    private static JSONObject constant(Object v) throws Exception {return new JSONObject().put("a",0).put("k",v);}

    private EditText field(LinearLayout box, String title, boolean number) {
        EditText edit = new EditText(box.getContext());
        edit.setHint(title);
        edit.setTextColor(host.getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        edit.setHintTextColor(host.getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        edit.setSingleLine();
        if (number) edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(edit,-1,dp(48));
        return edit;
    }

    private void form(boolean drop) {
        if (!valid() || sending) return;
        Activity a = host.getParentActivity();
        LinearLayout box = new LinearLayout(a);
        box.setPadding(dp(20),0,dp(20),dp(6));
        box.setOrientation(LinearLayout.VERTICAL);
        if (drop && thumbnail != null) {
            ImageView icon = new ImageView(a);
            icon.setImageBitmap(thumbnail);
            box.addView(icon,-1,dp(78));
        }
        EditText title = drop ? field(box,flyText("Name", "Название"),false) : null;
        EditText amount = field(box,drop ? flyText("Price in Stars","Цена в звёздах") : "★ 1 – 1 000 000",true);
        EditText supply = drop ? field(box,flyText("Supply", "Тираж"),true) : null;
        CheckBox nft = new CheckBox(a);
        if (drop) {
            nft.setText(flyText("Upgrade to NFT for 1 Star","Улучшение до NFT за 1 звезду"));
            nft.setTextColor(host.getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            box.addView(nft);
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        String submit = drop ? flyText("Publish","Опубликовать") : flyText("Credit My Stars","Выдать себе звёзды");
        host.showDialog(new AlertDialog.Builder(a).setTitle(drop?fileInfo:submit).setView(scroll)
                .setNegativeButton(flyText("Cancel","Отмена"),null)
                .setPositiveButton(flyText("Continue","Далее"),(d,i)->{
            try {
                int n = Integer.parseInt(amount.getText().toString());
                JSONObject spec = new JSONObject().put("amount",n);
                String description = "★ " + n;
                if (n<1 || n>1000000) throw new NumberFormatException();
                if (drop) {
                    int count = Integer.parseInt(supply.getText().toString());
                    String name = title.getText().toString().trim();
                    if (count<1 || count>1000000 || name.isEmpty() || name.length()>60) throw new NumberFormatException();
                    spec.put("title",name).put("supply",count).put("nft",nft.isChecked());
                    description = name + (nft.isChecked() ? " · NFT" : "") + "\n" + description + " × " + count;
                }
                String key = spec.toString() + (drop ? java.util.Arrays.hashCode(artwork) : 0);
                if (!key.equals(fingerprint)) {
                    fingerprint=key;
                    pending=UUID.randomUUID().toString();
                }
                spec.put("nonce",pending);
                String payload = drop ? Base64.encodeToString(artwork,Base64.NO_WRAP) : null;
                host.showDialog(new AlertDialog.Builder(a).setTitle(submit+"?").setMessage(description)
                        .setNegativeButton(flyText("Cancel","Отмена"),null)
                        .setPositiveButton(submit,(confirm,index)->send(drop,spec.toString(),payload)).create());
            } catch (Exception invalid) {
                alert(flyText("Check name (1–60) and numbers (1–1,000,000).","Проверьте название (1–60) и числа (1–1 000 000)."));
            }
        }).create());
    }

    private void send(boolean drop,String spec,String payload) {
        if (sending || !valid()) return;
        sending = true;
        FlyActions.send(account,drop?"studio.drop":"studio.stars",spec,0,payload,result->{
            sending=false;
            if (result==null || !result.optBoolean("ok")) {
                alert(flyText("Unconfirmed. Check history before retrying.","Нет подтверждения. Перед повтором проверьте историю."));
                return;
            }
            fingerprint=null;
            artwork=null;
            thumbnail=null;
            if (drop) StarsController.getInstance(account).loadStarGifts();
            else StarsController.getInstance(account).invalidateBalance();
            alert(drop ? flyText("Published · #","Опубликовано · #")+result.optString("gift") : flyText("Stars credited","Звёзды начислены"));
        });
    }
}
