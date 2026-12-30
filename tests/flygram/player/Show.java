package org.flygram.fixture;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import java.util.ArrayList;

public class Show extends Activity {
    FlyPlayer player;
    public void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        setContentView(player=new FlyPlayer(this,new AudioPlayerAlert(),true));
    }
    @Override public void onBackPressed(){if(!player.back())super.onBackPressed();}
}
class AndroidUtilities {
    static int dp(float x){return Math.round(2*x);}
    static int statusBarHeight=dp(48);
    static Typeface bold(){return Typeface.DEFAULT_BOLD;}
    static void hideKeyboard(View v){}
}
class BackupImageView extends ImageView {
    BackupImageView(Context c){super(c);}
    void setRoundRadius(int r){setClipToOutline(true);}
    BackupImageView getImageReceiver(){return this;}
    Bitmap getBitmap(){return null;}
    void setImage(ImageLocation im,String key,Drawable d,Object m){setImageDrawable(d);}
}
class ImageLocation {}
class AudioPlayerAlert {
    void dismiss(){}
    void toggleSaved(){}
    boolean saved(){return true;}
    boolean isMyList(){return true;}
    boolean protectedAudio(){return false;}
    ImageLocation getArtworkThumbImageLocation(MessageObject m){return null;}
    void onSubItemClick(int id){}
}
class MessageObject {
    String title,artist;
    int currentAccount=0,audioProgressSec=18;
    float audioProgress=.12f;
    String getMusicTitle(boolean... opt){return title;}
    String getMusicAuthor(boolean... opt){return artist;}
    boolean isMusic(){return true;}
    int getDuration(){return 150;}
    int getId(){return 1;}
    MessageObject(String t,String a){title=t;artist=a;}
}
class SharedConfig {static boolean shuffleMusic; static int repeatMode; static void setRepeatMode(int n){}}
class MessagesController { static class SavedMusicList {boolean loading,endReached=true;void load(){}} }
class MediaController {
    static MediaController getInstance(){return new MediaController();}
    MessagesController.SavedMusicList currentSavedMusicList=new MessagesController.SavedMusicList();
    ArrayList<MessageObject> queue=new ArrayList<>();
    AudioInfo info=new AudioInfo();
    MediaController(){queue.add(new MessageObject("Север","FlyGram"));queue.add(new MessageObject("Вечер","Студия"));queue.add(new MessageObject("Горизонт","Альбом"));}
    MessageObject getPlayingMessageObject(){return queue.get(1);}
    ArrayList<MessageObject> getPlaylist(){return queue;}
    AudioInfo getAudioInfo(){return info;}
    void playNextMessage(){}void playPreviousMessage(){}
    void playMessage(MessageObject m){}void pauseMessage(MessageObject m){}
    void findMessageInPlaylistAndPlay(MessageObject m){}
    void seekToProgress(MessageObject m,float f){}void seekToProgressMs(MessageObject m,int n){}
    void setPlaybackOrderType(int type){}
    boolean isMessagePaused(){return false;}
    float getPlaybackSpeed(boolean music){return 1f;}
    void setPlaybackSpeed(boolean music,float speed){}
}
class AudioInfo {
    final Bitmap image=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888);
    AudioInfo(){
        Canvas c=new Canvas(image);Paint p=new Paint(1);
        c.drawColor(0xff7e2534);p.setColor(0xffe2a988);c.drawCircle(235,220,108,p);
        p.setColor(0xff3b0f28);c.drawCircle(270,492,252,p);
    }
    Bitmap getCover(){return image;}
    String getAlbum(){return null;}
    String getLyrics(){return null;}
}
class NotificationCenter {
    static NotificationCenter getInstance(int a){return new NotificationCenter();}
    static int messagePlayingPlayStateChanged;
    void postNotificationName(int a,int b){}
}
class Colors {
    static int blendARGB(int a,int b,float t){
        return Color.rgb((int)(Color.red(a)*(1-t)+Color.red(b)*t),(int)(Color.green(a)*(1-t)+Color.green(b)*t),(int)(Color.blue(a)*(1-t)+Color.blue(b)*t));
    }
}
class FlyLyrics {
    static class Line {int ms;String text;}
    static int at(ArrayList<Line> lines,int ms){return -1;}
    interface Callback {void show(ArrayList<Line> lines);}
    static void load(String t,String a,String b,int d,String l,boolean net,Callback cb){cb.show(new ArrayList<>());}
}
