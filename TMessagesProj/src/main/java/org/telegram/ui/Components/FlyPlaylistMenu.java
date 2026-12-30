package org.telegram.ui.Components;

import static org.telegram.ui.Components.FlyText.flyText;

import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import org.telegram.messenger.*;
import org.telegram.messenger.MediaController;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class FlyPlaylistMenu implements NotificationCenter.NotificationCenterDelegate {
    private final MessagesController.SavedMusicList songs;
    private final ProfileMusicView chip;
    private final Runnable open;
    private final LinearLayout rows;
    private final PopupWindow window;
    private final MediaController media = MediaController.getInstance();

    public FlyPlaylistMenu(ProfileMusicView chip, MessagesController.SavedMusicList songs, Runnable open) {
        this.chip = chip;
        this.songs = songs;
        this.open = open;
        View root = chip.getRootView();
        RectF anchor = new RectF();
        chip.getButtonBoundsOnScreen(anchor);
        int width = Math.min(root.getWidth() - dp(24), dp(460));
        int left = (root.getWidth() - width)/2;
        int y = Math.round(anchor.bottom);
        int height = Math.min(dp(294), root.getHeight() - y - AndroidUtilities.navigationBarHeight - dp(12));
        height = Math.min(dp(76 + Math.min(4,songs.list.size()) * 56), Math.max(dp(140),height));
        y = Math.min(y,root.getHeight()-height-AndroidUtilities.navigationBarHeight-dp(12));
        FrameLayout card = new FrameLayout(chip.getContext());
        card.setBackground(FlyPlayer.round(0xff292f39,32));
        card.setClipToOutline(true);
        Bitmap blur = null;
        // Some profiles contain hardware-only drawables which cannot render into a software canvas.
        try { blur=AndroidUtilities.makeBlurBitmap(root,12f,12); } catch(RuntimeException ignored) {}
        ImageView backdrop = new ImageView(chip.getContext());
        backdrop.setImageBitmap(blur);
        backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
        card.addView(backdrop,new FrameLayout.LayoutParams(root.getWidth(),root.getHeight()));
        backdrop.setTranslationX(-left);
        backdrop.setTranslationY(-y);
        LinearLayout panel = new LinearLayout(chip.getContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(21),dp(10),dp(21),dp(6));
        panel.setBackground(FlyPlayer.round(0xbc282c34,32));
        card.addView(panel,-1,-1);
        ScrollView scroll = new ScrollView(chip.getContext());
        rows = new LinearLayout(chip.getContext());
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        View separator = new View(chip.getContext());
        separator.setBackgroundColor(0x20ffffff);
        panel.addView(separator,-1,1);
        window = new PopupWindow(card,width,height,true);
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setOutsideTouchable(true);
        window.setElevation(dp(12));
        TextView show = line(flyText("Show Playlist", "Показать плейлист"),15,Color.WHITE);
        show.setPadding(dp(30),0,0,0);
        Drawable folder = chip.getContext().getDrawable(R.drawable.msg_folders).mutate();
        folder.setTint(Color.WHITE);
        folder.setBounds(0,0,dp(23),dp(23));
        show.setCompoundDrawables(folder,null,null,null);
        show.setCompoundDrawablePadding(dp(12));
        show.setOnClickListener(v -> choose(null));
        panel.addView(show,-1,dp(56));
        NotificationCenter nc = NotificationCenter.getInstance(songs.currentAccount);
        nc.addObserver(this,NotificationCenter.musicListLoaded);
        View.OnAttachStateChangeListener lifecycle=new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){window.dismiss();}
        };
        chip.addOnAttachStateChangeListener(lifecycle);
        window.setOnDismissListener(() -> {
            chip.removeOnAttachStateChangeListener(lifecycle);
            nc.removeObserver(this,NotificationCenter.musicListLoaded);
        });
        refresh();
        window.showAtLocation(root,Gravity.TOP|Gravity.LEFT,left,y);
        card.setPivotY(0);
        card.setScaleX(.88f);
        card.setScaleY(.65f);
        card.setAlpha(0);
        card.animate().scaleX(1).scaleY(1).alpha(1).setDuration(190).start();
    }

    private TextView line(String title, int size, int color) {
        TextView t = new TextView(chip.getContext());
        t.setText(title);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private void choose(MessageObject target) {
        if (target == null) window.dismiss();
        if (songs.list.isEmpty()) return;
        boolean show = target == null;
        if (show && (media.currentSavedMusicList != songs || media.getPlayingMessageObject() == null))
            target = songs.list.get(0);
        if (target != null && songs.list.contains(target)) {
            media.playSavedTrack(songs,target);
            chip.setMusicDocument(target.getDocument());
        }
        if (show) open.run();
        else {
            refresh();
            chip.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        }
    }

    private void refresh() {
        rows.removeAllViews();
        for (MessageObject m : songs.list) {
            LinearLayout row = new LinearLayout(chip.getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            boolean selected = media.currentSavedMusicList == songs && m == media.getPlayingMessageObject();
            TextView tick = line(selected ? "✓" : "",19,Color.WHITE);
            tick.setGravity(Gravity.CENTER);
            row.addView(tick,dp(64),-1);
            if (selected && window.isShowing()) {
                tick.setScaleX(.45f);
                tick.setScaleY(.45f);
                tick.animate().scaleX(1).scaleY(1).setDuration(240)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.5f)).start();
            }
            ScaleStateListAnimator.apply(row, .025f, 1.2f);
            LinearLayout text = new LinearLayout(chip.getContext());
            text.setOrientation(LinearLayout.VERTICAL);
            text.setGravity(Gravity.CENTER_VERTICAL);
            text.addView(line(m.getMusicTitle(),15,Color.WHITE));
            text.addView(line(m.getMusicAuthor(),13,0xafffffff));
            row.addView(text,new LinearLayout.LayoutParams(0,-1,1));
            row.setOnClickListener(v -> choose(m));
            rows.addView(row,-1,dp(56));
        }
    }
    @Override public void didReceivedNotification(int id,int account,Object... args) {
        if (args.length>0 && args[0]==songs) {
            refresh();
            if(window.isShowing()){
                int[] location=new int[2];chip.getLocationOnScreen(location);
                int room=chip.getRootView().getHeight()-location[1]-chip.getHeight()-AndroidUtilities.navigationBarHeight-dp(16);
                window.update(window.getWidth(),Math.min(Math.max(window.getHeight(),room),dp(76+56*Math.min(4,songs.list.size()))));
            }
        }
    }
}
