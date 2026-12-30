package org.telegram.ui.Components;

import static org.telegram.ui.Components.FlyText.flyText;

import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.widget.SeekBar;
import org.telegram.messenger.*;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.audioinfo.AudioInfo;
import org.telegram.messenger.R;
import java.util.ArrayList;
import java.util.Locale;
import static org.telegram.messenger.AndroidUtilities.dp;

final class FlyPlayer extends FrameLayout {
    private static final int WHITE=Color.WHITE, MUTED=0xadffffff, GLASS=0x26ffffff;
    private static final int QUEUE=0, ART=1, LYRICS=2;
    private final AudioPlayerAlert host;
    private final MediaController media = MediaController.getInstance();
    private final SharedPreferences prefs;
    private final FrameLayout pages, coverPage;
    private final LinearLayout column, lyrics;
    private final ScrollView words;
    private final TextView heading, position, title, artist, elapsed, remaining, speed, like, quotes;
    private final ImageView play, shuffle, repeat, queueButton;
    private final BackupImageView art, small;
    private final SeekBar seek;
    private final EditText search;
    private final ListView list;
    private final Tracks adapter = new Tracks();
    private final ArrayList<MessageObject> tracks = new ArrayList<>();
    private final LinearLayout dock;
    private final ArrayList<FlyLyrics.Line> lines = new ArrayList<>();
    private MessageObject current;
    private Bitmap bitmap, thumbnail;
    private int page=-1, active=-1, lyricRequest, seconds=-1, songCount=-1;
    private boolean dragging, paused;
    private View overlay;
    private int coverColor;
    static SharedPreferences preferences(Context c) {
        return c.getSharedPreferences("fly_music_ui",Context.MODE_PRIVATE);
    }
    static GradientDrawable round(int color,int r) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        if (Color.alpha(color)<255 && color!=0) g.setStroke(1,0x34ffffff);
        return g;
    }
    private LinearLayout stack(boolean vertical) {
        LinearLayout v=new LinearLayout(getContext());
        v.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    private static LinearLayout.LayoutParams weight(int w,int h) {
        return new LinearLayout.LayoutParams(w,h,1f);
    }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(getContext());
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(AndroidUtilities.bold());
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        return t;
    }
    private TextView trackText(int size,int color,boolean bold) {
        TextView t=text("",size,color,bold);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        return t;
    }
    private ImageView icon(int res,String label,int color,int bg,Runnable action) {
        ImageView i=new ImageView(getContext());
        i.setImageResource(res);
        i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        i.setContentDescription(label);
        i.setColorFilter(color);
        i.setBackground(round(bg,50));
        if(action != null) {
            i.setOnClickListener(v -> action.run());
            ScaleStateListAnimator.apply(i, .075f, 1.2f);
        }
        return i;
    }
    private View skip(boolean next) {
        ImageView b=icon(0,next?flyText("Next", "Следующий"):flyText("Previous", "Предыдущий"),WHITE,GLASS,
                next ? media::playNextMessage : media::playPreviousMessage);
        b.setImageDrawable(new Drawable() {
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path=new Path();
            public void draw(Canvas c) {
                c.save(); c.translate(getBounds().exactCenterX(),getBounds().exactCenterY());
                if(!next)c.scale(-1,1);
                p.setColor(WHITE);
                path.rewind(); path.moveTo(-dp(6),-dp(8)); path.lineTo(dp(5),0);path.lineTo(-dp(6),dp(8));path.close();
                c.drawPath(path,p);
                c.drawRoundRect(dp(4),-dp(8),dp(7),dp(8),dp(1),dp(1),p);c.restore();
            }
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
            public void setAlpha(int a){p.setAlpha(a);}
            public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);}
        });
        return b;
    }
    FlyPlayer(Context context, AudioPlayerAlert host,boolean profile) {
        super(context);
        this.host=host;
        prefs=preferences(context);
        setClickable(true);
        column=stack(true);
        column.setPadding(dp(18),AndroidUtilities.statusBarHeight+dp(5),dp(18),dp(12));
        addView(column,-1,-1);
        LinearLayout top=stack(false);
        ImageView down=icon(R.drawable.ic_ab_back,flyText("Minimize", "Свернуть"),WHITE,GLASS,host::dismiss);
        down.setRotation(-90);
        top.addView(down,dp(40),dp(40));
        LinearLayout labels=stack(true);
        heading=text("",15,WHITE,true);
        position=text("",13,MUTED,false);
        labels.addView(heading); labels.addView(position);
        top.addView(labels,weight(0,-1));
        top.addView(icon(R.drawable.ic_ab_other,flyText("Menu", "Меню"),WHITE,GLASS,this::menu),dp(40),dp(40));
        column.addView(top,-1,dp(46));
        pages=new FrameLayout(context);
        column.addView(pages,weight(-1,0));
        LinearLayout queue=stack(true);
        queue.setPadding(dp(6),dp(6),dp(6),dp(8));
        search=new EditText(context);
        search.setHint(flyText("Search queue", "Поиск в очереди"));
        search.setTextSize(16);
        search.setTextColor(WHITE);search.setHintTextColor(MUTED);
        search.setSingleLine();
        search.setBackground(round(0x21ffffff,24));
        search.setPadding(dp(12),0,dp(12),0);
        Drawable lens=context.getDrawable(R.drawable.msg_search).mutate();
        lens.setTint(MUTED);
        lens.setBounds(0,0,dp(22),dp(22));
        search.setCompoundDrawables(lens,null,null,null);
        search.setCompoundDrawablePadding(dp(8));
        search.setOnFocusChangeListener((v,focus)->requestLayout());
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){filter();}
        });
        queue.addView(search,-1,dp(40));
        list=new ListView(context);
        list.setPadding(0,dp(8),0,0);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,i,id)->{
            MessageObject m=tracks.get(i);
            if(m==current) toggle();
            else media.findMessageInPlaylistAndPlay(m);
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView v,int state){}
            public void onScroll(AbsListView v,int first,int count,int total){
                MessagesController.SavedMusicList source=media.currentSavedMusicList;
                if(source!=null && total>0 && first+count>=total && search.length()==0 && !source.loading && !source.endReached)
                    source.load();
            }
        });
        queue.addView(list,weight(-1,0));
        pages.addView(queue,-1,-1);
        coverPage=new FrameLayout(context);
        art=new BackupImageView(context);
        art.setRoundRadius(dp(18));
        art.setBackground(round(GLASS,18));
        coverPage.addView(art,new FrameLayout.LayoutParams(dp(200),dp(200),Gravity.CENTER));
        pages.addView(coverPage,-1,-1);
        words=new ScrollView(context);
        words.setClipToPadding(false);
        words.setVerticalScrollBarEnabled(false);
        lyrics=stack(true);
        lyrics.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        words.addView(lyrics,-1,-2);
        words.setFillViewport(true);
        pages.addView(words,-1,-1);
        dock=stack(true);
        column.addView(dock,-1,-2);
        LinearLayout info=stack(false);
        info.setPadding(dp(6),0,dp(2),0);
        small=new BackupImageView(context);
        small.setRoundRadius(dp(10));
        small.setBackground(round(GLASS,10));
        small.setOnClickListener(v->page(ART));
        info.addView(small,dp(52),dp(52));
        LinearLayout meta=stack(true);
        meta.setPadding(dp(12),0,dp(8),0);
        title=trackText(20,WHITE,true);
        title.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        title.setMarqueeRepeatLimit(-1);
        title.setSelected(true);
        artist=trackText(16,MUTED,false);
        meta.addView(title,-1,dp(29)); meta.addView(artist,-1,dp(24));
        info.addView(meta,weight(0,-1));
        like=text("♥",25,0xffff345d,true);
        like.setBackground(round(0xcc08080b,24));
        like.setOnClickListener(v->host.toggleSaved());
        info.addView(like,dp(42),dp(42));
        dock.addView(info,-1,dp(66));
        seek=new SeekBar(context);
        seek.setMax(10000);
        seek.setPadding(dp(7),0,dp(7),0);
        seek.setSplitTrack(false);
        GradientDrawable thumb=round(WHITE,3);
        thumb.setSize(dp(5),dp(16));
        seek.setThumb(thumb);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                if(user && current!=null) times((int)(n*current.getDuration()/10000));
            }
            public void onStopTrackingTouch(SeekBar b){
                dragging=false;
                if(current!=null) media.seekToProgress(current,b.getProgress()/10000f);
            }
        });
        dock.addView(seek,-1,dp(32));
        LinearLayout times=stack(false);
        times.setPadding(dp(6),0,dp(6),0);
        elapsed=text("",12,MUTED,false);remaining=text("",12,MUTED,false);
        elapsed.setTypeface(Typeface.MONOSPACE);remaining.setTypeface(Typeface.MONOSPACE);
        times.addView(elapsed);times.addView(new View(context),weight(0,1));times.addView(remaining);
        dock.addView(times,-1,dp(19));
        LinearLayout keys=stack(false);
        shuffle=icon(R.drawable.player_new_shuffle,flyText("Shuffle", "Перемешать"),WHITE,0,()->{
            media.setPlaybackOrderType(SharedConfig.shuffleMusic?0:2); updateKeys();
        });
        keys.addView(shuffle,weight(0,dp(50)));
        keys.addView(skip(false),dp(51),dp(51));
        play=icon(R.drawable.ic_play,flyText("Play", "Играть"),0xff171719,WHITE,this::toggle);
        play.setScaleType(ImageView.ScaleType.FIT_CENTER);
        play.setPadding(dp(13),dp(13),dp(13),dp(13));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(dp(88),dp(60));
        pp.setMargins(dp(12),0,dp(12),0);
        keys.addView(play,pp);
        keys.addView(skip(true),dp(51),dp(51));
        repeat=icon(R.drawable.player_new_repeatall,flyText("Repeat", "Повтор"),WHITE,0,()->{
            SharedConfig.setRepeatMode((SharedConfig.repeatMode+1)%3); updateKeys();
        });
        keys.addView(repeat,weight(0,dp(50)));
        dock.addView(keys,-1,dp(90));
        LinearLayout foot=stack(false);
        foot.setPadding(dp(4),0,dp(4),0);
        speed=text("",14,WHITE,true);
        speed.setBackground(round(GLASS,20));
        speed.setOnClickListener(v->speeds());
        foot.addView(speed,dp(60),dp(36));
        foot.addView(new View(context),weight(0,1));
        quotes=text("❞",26,WHITE,true);
        quotes.setContentDescription(flyText("Lyrics", "Текст песни"));
        quotes.setOnClickListener(v->page(page==LYRICS?ART:LYRICS));
        foot.addView(quotes,dp(42),dp(42));
        foot.addView(new View(context),dp(10),1);
        queueButton=icon(R.drawable.msg_reorder,flyText("Queue", "Очередь"),WHITE,0,()->page(page==QUEUE?ART:QUEUE));
        foot.addView(queueButton,dp(42),dp(42));
        dock.addView(foot,-1,dp(64));
        setBackgroundColor(0xff24252b);
        page(profile?QUEUE:ART);
        update(true);
    }
    @Override protected void onMeasure(int w,int h) {
        int height=MeasureSpec.getSize(h);
        dock.setVisibility(height<dp(410) && search.hasFocus()?GONE:VISIBLE);
        super.onMeasure(w,h);
        int edge=Math.max(1,Math.min(pages.getMeasuredWidth()-dp(12),pages.getMeasuredHeight()-dp(18)));
        LayoutParams lp=(LayoutParams)art.getLayoutParams();
        if(lp.width!=edge){
            lp.width=lp.height=edge;
            art.measure(MeasureSpec.makeMeasureSpec(edge,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(edge,MeasureSpec.EXACTLY));
        }
    }
    private void page(int target) {
        if(page==QUEUE && search.hasFocus()){ AndroidUtilities.hideKeyboard(search); search.clearFocus(); }
        int previous = page;
        page=target;
        for(int i=0;i<3;i++){
            View v=pages.getChildAt(i);
            v.setVisibility(i==page?VISIBLE:GONE);
            if(i==page && previous!=page) FlySegments.reveal(v, page > previous);
        }
        small.setVisibility(page==ART?GONE:VISIBLE);
        quotes.setBackground(round(page==LYRICS?GLASS:0,22));
        queueButton.setBackground(round(page==QUEUE?GLASS:0,22));
        if(page==LYRICS)loadLyrics();
    }
    private void filter(){
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        tracks.clear();
        for(MessageObject m:media.getPlaylist()){
            if(query.isEmpty() || (m.getMusicTitle()+" "+m.getMusicAuthor()).toLowerCase(Locale.ROOT).contains(query))
                tracks.add(m);
        }
        adapter.notifyDataSetChanged();
    }
    private void cover(BackupImageView v,MessageObject m,Bitmap b){
        if(b!=null && !b.isRecycled()){v.setImageBitmap(b);return;}
        Drawable fallback=getContext().getDrawable(R.drawable.ic_play).mutate();
        fallback.setTint(0x55ffffff);
        ImageLocation thumb=host.getArtworkThumbImageLocation(m);
        if(thumb==null)v.setImageDrawable(fallback);
        else v.setImage(thumb,v==art?"500_500":"80_80",fallback,m);
    }
    final class Tracks extends BaseAdapter {
        public int getCount(){return tracks.size();}
        public MessageObject getItem(int i){return tracks.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            LinearLayout row=(LinearLayout)old;
            if(row==null){
                row=stack(false);
                row.setMinimumHeight(dp(58));
                FrameLayout box=new FrameLayout(getContext());
                BackupImageView image=new BackupImageView(getContext());
                image.setRoundRadius(dp(8));
                image.setBackground(round(0x33a8dcff,8));
                box.addView(image,-1,-1);
                box.addView(icon(R.drawable.ic_pause,flyText("Pause", "Пауза"),WHITE,0x88000000,null),-1,-1);
                row.addView(box,dp(44),dp(44));
                LinearLayout details=stack(true);
                details.setPadding(dp(12),0,0,0);
                details.addView(trackText(15,WHITE,true),-1,dp(22));
                details.addView(trackText(13,MUTED,false),-1,dp(19));
                row.addView(details,weight(0,dp(56)));
            }
            FrameLayout box=(FrameLayout)row.getChildAt(0);
            LinearLayout details=(LinearLayout)row.getChildAt(1);
            MessageObject m=getItem(i);
            cover((BackupImageView)box.getChildAt(0),m,m==current?bitmap:null);
            box.getChildAt(1).setVisibility(m==current&&!paused?VISIBLE:GONE);
            ((TextView)details.getChildAt(0)).setText(m.getMusicTitle());
            ((TextView)details.getChildAt(1)).setText(m.getMusicAuthor());
            return row;
        }
    }
    private void toggle(){
        if(current==null)return;
        if(media.isMessagePaused())media.playMessage(current);else media.pauseMessage(current);
    }
    private static String time(int t){return String.format(Locale.ROOT,"%d:%02d",t/60,t%60);}
    private void times(int t){
        if(t==seconds)return;
        seconds=t;elapsed.setText(time(t));remaining.setText("−"+time(Math.max(0,(int)current.getDuration()-t)));
    }
    static int palette(Bitmap b){
        if(b==null||b.isRecycled()||android.os.Build.VERSION.SDK_INT>=26 && b.getConfig()==Bitmap.Config.HARDWARE)return 0xff625961;
        double r=0,g=0,blue=0,n=0;
        for(int i=0;i<9;i++)for(int j=0;j<9;j++){
            int c=b.getPixel((b.getWidth()-1)*i/8,(b.getHeight()-1)*j/8);
            int hi=Math.max(Color.red(c),Math.max(Color.green(c),Color.blue(c)));
            int lo=Math.min(Color.red(c),Math.min(Color.green(c),Color.blue(c)));
            double weight=1+(hi-lo)/22.;
            r+=Color.red(c)*weight;g+=Color.green(c)*weight;blue+=Color.blue(c)*weight;n+=weight;
        }
        float[] hsv=new float[3];
        Color.RGBToHSV((int)(r/n),(int)(g/n),(int)(blue/n),hsv);
        hsv[1]=Math.min(.76f,hsv[1]*1.15f);
        hsv[2]=.39f+.29f*hsv[2];
        return Color.HSVToColor(hsv);
    }
    private int shownColor;
    private android.animation.ValueAnimator colorTransition;
    private void tint(){
        int target = prefs.getBoolean("cover",true)?coverColor:0xff323746;
        if (colorTransition != null) colorTransition.cancel();
        if (!isShown() || shownColor == 0 || shownColor == target) {
            paintCover(target);
            return;
        }
        colorTransition = android.animation.ValueAnimator.ofArgb(shownColor, target);
        colorTransition.setDuration(430);
        colorTransition.addUpdateListener(a -> paintCover((int)a.getAnimatedValue()));
        colorTransition.start();
    }
    private void paintCover(int c){
        shownColor = c;
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{c,
            androidx.core.graphics.ColorUtils.blendARGB(c,0xff100f12,.68f)}));
        int progress=androidx.core.graphics.ColorUtils.blendARGB(c,WHITE,.48f);
        seek.setProgressTintList(ColorStateList.valueOf(progress));
        seek.setThumbTintList(ColorStateList.valueOf(progress));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x48ffffff));
    }
    void update(boolean force){
        MessageObject m=media.getPlayingMessageObject();
        if(m==null || !m.isMusic())return;
        boolean changed=current!=m;
        current=m;
        if(changed){seconds=-1;dragging=false;if(overlay instanceof FrameLayout && !(overlay instanceof ScrollView))closeOverlay();}
        boolean stopped=media.isMessagePaused();
        AudioInfo info=media.getAudioInfo();
        Bitmap b=info==null?null:info.getCover();
        if(changed)thumbnail=null;
        if(b==null && !changed && thumbnail==null){
            thumbnail=art.getImageReceiver().getBitmap();
            if(thumbnail!=null){coverColor=palette(thumbnail);tint();}
        }
        if(changed||force||bitmap!=b||paused!=stopped||songCount!=media.getPlaylist().size()){
            songCount=media.getPlaylist().size();
            paused=stopped;
            bitmap=b;
            cover(art,m,b);cover(small,m,b);
            coverColor=palette(b==null?thumbnail:b);
            tint();
            title.setText(m.getMusicTitle()); artist.setText(m.getMusicAuthor());
            MessagesController.SavedMusicList source=media.currentSavedMusicList;
            heading.setText(source==null?flyText("Now Playing", "Сейчас играет"):host.isMyList()?flyText("Your Playlist", "Ваш плейлист"):flyText("Playlist", "Плейлист"));
            int index=media.getPlaylist().indexOf(m);
            position.setText(index<0?"":flyText("Track ", "Трек ")+(index+1)+flyText(" of ", " из ")+songCount);
            play.setImageResource(paused?R.drawable.ic_play:R.drawable.ic_pause);
            play.setContentDescription(paused?flyText("Play", "Играть"):flyText("Pause", "Пауза"));
            filter();updateKeys();
            if(changed && page==LYRICS)loadLyrics();
        }
        if(!dragging){
            seek.setProgress((int)(10000*m.audioProgress));
            times(m.audioProgressSec);
            if(page==LYRICS) highlight();
        }
    }
    private void updateKeys(){
        shuffle.setAlpha(SharedConfig.shuffleMusic?1f:.46f);
        repeat.setImageResource(SharedConfig.repeatMode==2?R.drawable.player_new_repeatone:R.drawable.player_new_repeatall);
        repeat.setAlpha(SharedConfig.repeatMode==0?.46f:1f);
        speed.setText(speedLabel(media.getPlaybackSpeed(true)));
        boolean liked=host.saved();
        like.setText(liked?"♥":"♡");
        like.setTextColor(liked?0xffff315a:WHITE);
        like.setContentDescription(liked?flyText("Remove from Profile", "Убрать из профиля"):flyText("Add to Profile", "Добавить в профиль"));
        like.setVisibility(host.protectedAudio()?GONE:VISIBLE);
    }
    private String speedLabel(float s){return (s==(int)s?Integer.toString((int)s):Float.toString(s))+"x";}
    private void speeds(){
        ItemOptions m=ItemOptions.makeOptions(this, speed);
        for(float s:new float[]{.5f,.75f,1f,1.25f,1.5f,1.75f,2f})
            m.addChecked(media.getPlaybackSpeed(true)==s, speedLabel(s), ()->{media.setPlaybackSpeed(true,s);updateKeys();});
        m.show();
    }
    private boolean closeOverlay(){
        if(overlay==null)return false;
        removeView(overlay);overlay=null;return true;
    }
    boolean back(){
        if(closeOverlay())return true;
        if(search.hasFocus()){search.clearFocus();AndroidUtilities.hideKeyboard(search);return true;}
        return false;
    }
    private void option(LinearLayout menu,int icon,String label,boolean red,Runnable task){
        TextView t=text(label,15,red?0xffff595c:WHITE,false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        Drawable d=getContext().getDrawable(icon).mutate(); d.setTint(t.getCurrentTextColor());
        d.setBounds(0,0,dp(23),dp(23));
        t.setCompoundDrawables(d,null,null,null);t.setCompoundDrawablePadding(dp(13));
        t.setPadding(dp(18),0,dp(10),0);
        t.setOnClickListener(v->{closeOverlay();task.run();});
        menu.addView(t,-1,dp(46));
    }
    private void menu(){
        FrameLayout mask=new FrameLayout(getContext());
        mask.setOnClickListener(v->closeOverlay());
        LinearLayout box=stack(true);
        box.setPadding(0,dp(8),0,dp(8));
        box.setBackground(FlyGlass.menu(this, androidx.core.graphics.ColorUtils.blendARGB(coverColor,0xff222226,.64f), 32));
        box.setClipToOutline(true);
        box.setElevation(dp(16));
        if(!host.protectedAudio()){
            option(box,R.drawable.msg_forward,flyText("Forward", "Переслать"),false,()->host.onSubItemClick(1));
            option(box,R.drawable.msg_shareout,flyText("Share", "Поделиться"),false,()->host.onSubItemClick(2));
            option(box,R.drawable.msg_download,flyText("Save to Music", "Сохранить в Музыку"),false,()->host.onSubItemClick(5));
            boolean saved=host.saved();
            option(box,saved?R.drawable.msg_delete:R.drawable.msg_add,saved?flyText("Remove from Profile", "Убрать из профиля"):flyText("Add to Profile", "Добавить в профиль"),saved,host::toggleSaved);
            View line=new View(getContext());line.setBackgroundColor(GLASS);
            LinearLayout.LayoutParams div=new LinearLayout.LayoutParams(-1,1);div.setMargins(dp(22),dp(6),dp(22),dp(6));box.addView(line,div);
        }
        option(box,R.drawable.msg_settings,flyText("Player Settings", "Настройки плеера"),false,this::settings);
        LayoutParams lp=new LayoutParams(Math.min(getWidth()-dp(28),dp(252)),-2,Gravity.END|Gravity.TOP);
        lp.rightMargin=dp(14);lp.topMargin=AndroidUtilities.statusBarHeight+dp(6);
        mask.addView(box,lp);
        addView(overlay=mask,-1,-1);
        box.setPivotX(lp.width);box.setPivotY(0);box.setScaleX(.78f);box.setScaleY(.78f);
        box.setAlpha(.12f);
        box.animate().scaleX(1).scaleY(1).alpha(1).setDuration(315)
                .setInterpolator(new android.view.animation.PathInterpolator(.2f,.84f,.3f,1.08f)).start();
    }
    private LinearLayout section(LinearLayout root,String name){
        TextView label=text(name,14,MUTED,true);
        label.setGravity(Gravity.START);
        label.setPadding(dp(12),dp(22),0,dp(9));root.addView(label,-1,-2);
        LinearLayout card=stack(true);
        card.setBackground(round(0xff26262c,20));root.addView(card,-1,-2);
        return card;
    }
    private void setting(LinearLayout parent,String key,String title,String subtitle,boolean def){
        LinearLayout row=stack(false);
        row.setPadding(dp(16),dp(13),dp(18),dp(13));
        LinearLayout desc=stack(true);
        TextView t=text(title,16,WHITE,false);
        t.setGravity(Gravity.START);desc.addView(t,-1,-2);
        TextView sub=text(subtitle,13,MUTED,false);sub.setGravity(Gravity.START);
        sub.setPadding(0,dp(4),dp(14),0);desc.addView(sub,-1,-2);
        row.addView(desc,weight(0,-2));
        FrameLayout toggle=new FrameLayout(getContext());
        View knob=new View(getContext());knob.setBackground(round(WHITE,14));
        LayoutParams lp=new LayoutParams(dp(33),dp(22),Gravity.CENTER_VERTICAL);lp.leftMargin=dp(3);
        toggle.addView(knob,lp);
        row.addView(toggle,dp(54),dp(27));
        Runnable bind=()->{
            boolean on=prefs.getBoolean(key,def);
            toggle.setBackground(round(on?0xff229efa:0xffdb4d51,18));
            if (!knob.isLaidOut()) knob.setTranslationX(on ? dp(15) : 0);
            else {
                knob.setScaleX(1.17f);
                knob.setScaleY(.92f);
                knob.animate().translationX(on ? dp(15) : 0).scaleX(1).scaleY(1)
                        .setDuration(295).setInterpolator(new android.view.animation.OvershootInterpolator(1.25f)).start();
            }
            row.setContentDescription(title+(on?flyText(", on", ", включено"):flyText(", off", ", выключено")));
        };
        bind.run();
        row.setOnClickListener(v->{
            prefs.edit().putBoolean(key,!prefs.getBoolean(key,def)).apply();
            bind.run(); tint();
            if(key.equals("online")&&page==LYRICS)loadLyrics();
            if(key.equals("mini"))NotificationCenter.getInstance(current.currentAccount)
                    .postNotificationName(NotificationCenter.messagePlayingPlayStateChanged,current.getId());
        });
        parent.addView(row,-1,-2);
    }
    private void settings(){
        ScrollView scroll=new ScrollView(getContext());
        scroll.setBackgroundColor(0xff131318);scroll.setClickable(true);
        LinearLayout root=stack(true);
        root.setPadding(dp(12),AndroidUtilities.statusBarHeight,dp(12),dp(24));
        LinearLayout bar=stack(false);
        bar.addView(icon(R.drawable.ic_ab_back,flyText("Back", "Назад"),WHITE,0,this::closeOverlay),dp(44),dp(48));
        TextView heading=text(flyText("Player Settings", "Настройки плеера"),20,WHITE,true);
        heading.setGravity(Gravity.CENTER_VERTICAL);heading.setPadding(dp(12),0,0,0);
        bar.addView(heading,weight(0,-1));root.addView(bar,-1,dp(56));
        LinearLayout look=section(root,flyText("Appearance", "Внешний вид"));
        setting(look,"cover",flyText("Use Cover Colors in Player", "Цвета обложки в плеере"),flyText("Match the background and progress bar to the album cover.", "Фон и полоса прогресса берут цвета обложки трека."),true);
        setting(look,"mini",flyText("Use Cover Colors in Mini Player", "Цвета обложки в мини-плеере"),flyText("Match the player above chats to the album cover.", "Панель плеера над чатами окрашивается в цвета обложки."),true);
        setting(section(root,flyText("Lyrics", "Текст песни")),"online",flyText("Online Lyrics", "Текст из сети"),flyText("If the file has no lyrics, look them up on LRCLIB. The track title, artist, album and duration will be sent to LRCLIB.", "Если в файле нет текста, искать его в LRCLIB. Туда уходят название, исполнитель, альбом и длительность трека."),false);
        setting(section(root,flyText("Player", "Плеер")),"stock",flyText("Telegram Player", "Плеер Telegram"),flyText("Use the standard Telegram player next time.", "При следующем открытии использовать стандартный плеер Telegram."),false);
        scroll.addView(root);
        addView(overlay=scroll,-1,-1);
    }
    private void loadLyrics(){
        final int id=++lyricRequest;
        lines.clear();lyrics.removeAllViews();active=-1;
        if(current==null)return;
        lyrics.addView(text(flyText("Loading…", "Загрузка…"),16,MUTED,false),-1,-2);
        AudioInfo info=media.getAudioInfo();
        FlyLyrics.load(current.getMusicTitle(false),current.getMusicAuthor(false),info==null?null:info.getAlbum(),
                (int)current.getDuration(),info==null?null:info.getLyrics(),prefs.getBoolean("online",false),result->{
            if(id!=lyricRequest || !isAttachedToWindow())return;
            lyrics.removeAllViews();words.scrollTo(0,0);lines.addAll(result);
            if(lines.isEmpty()){
                lyrics.addView(text(flyText("Lyrics not found", "Текст не найден"),19,WHITE,true),-1,dp(42));
                TextView hint=text(prefs.getBoolean("online",false)?flyText("No lyrics found in the file or online.", "Текст недоступен в файле и в сети."):flyText("You can enable online search in Player Settings.", "Поиск в сети можно включить в настройках плеера."),14,MUTED,false);
                hint.setOnClickListener(v->settings());lyrics.addView(hint,-1,-2);
            }
            for(FlyLyrics.Line l:lines){
                TextView row=text(l.text,22,l.ms<0?WHITE:0x76ffffff,true);
                row.setGravity(Gravity.START);row.setPadding(dp(6),dp(10),dp(6),dp(10));
                if(l.ms>=0)row.setOnClickListener(v->media.seekToProgressMs(current,l.ms));
                lyrics.addView(row,-1,-2);
            }
            words.post(this::highlight);
        });
    }
    private void highlight(){
        if(current==null||lines.isEmpty()||lines.get(0).ms<0)return;
        int ms=(int)(current.audioProgress*current.getDuration()*1000);
        int i=FlyLyrics.at(lines,ms);
        if(i==active)return;
        if(active>=0)((TextView)lyrics.getChildAt(active)).setTextColor(0x76ffffff);
        active=i;
        if(i<0)return;
        TextView row=(TextView)lyrics.getChildAt(i);
        row.setTextColor(WHITE);
        row.setPivotX(0);
        row.setScaleX(.96f);
        row.setScaleY(.96f);
        row.animate().scaleX(1).scaleY(1).setDuration(280).setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT).start();
        words.smoothScrollTo(0,Math.max(0,row.getTop()-words.getHeight()/3));
    }
    @Override protected void onDetachedFromWindow(){
        lyricRequest++;
        if (colorTransition != null) colorTransition.cancel();
        super.onDetachedFromWindow();
    }
}
