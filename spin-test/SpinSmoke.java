package tests.spin;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.HashSet;

public class SpinSmoke extends Instrumentation {
    Context activity;
    FrameLayout panel;
    View cell;
    Object message;
    Object media;
    Drawable drawable;
    Throwable failure;
    Class<?> cls(String name) throws Exception { return getTargetContext().getClassLoader().loadClass(name); }
    Object tl(String type) throws Exception { return cls("org.telegram.tgnet.TLRPC$"+type).newInstance(); }
    void field(Object obj,String name,Object value) throws Exception { obj.getClass().getField(name).set(obj,value); }
    String emoji;
    void bind(int value, boolean fresh) throws Exception {
        if(cell!=null) panel.removeView(cell);
        Object m=tl("TL_message"),peer=tl("TL_peerUser");
        field(peer,"user_id",12345L); field(m,"peer_id",peer); field(m,"from_id",peer);
        field(m,"id",101+value); field(m,"message",""); field(m,"date",1700000000);
        media=tl("TL_messageMediaDice"); field(media,"emoticon",emoji); field(media,"value",value); field(m,"media",media);
        Class<?> mo=cls("org.telegram.messenger.MessageObject");
        message=mo.getConstructor(int.class,cls("org.telegram.tgnet.TLRPC$Message"),boolean.class,boolean.class).newInstance(0,m,true,false);
        field(message,"wasUnread",fresh);
        cell=(View)cls("org.telegram.ui.Cells.ChatMessageCell").getConstructor(Context.class,int.class).newInstance(activity,0);
        panel.addView(cell);
        java.lang.reflect.Method bind=cell.getClass().getDeclaredMethod("setMessageContent",mo,cls("org.telegram.messenger.MessageObject$GroupedMessages"),boolean.class,boolean.class,boolean.class,boolean.class); bind.setAccessible(true); bind.invoke(cell,message,null,false,false,true,false);
        cell.measure(View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.EXACTLY),0); cell.layout(0,0,800,cell.getMeasuredHeight());
        Object receiver=cell.getClass().getMethod("getPhotoImage").invoke(cell);
        drawable=(Drawable)receiver.getClass().getMethod("getDrawable").invoke(receiver);
        if(drawable==null || !drawable.getClass().getSimpleName().equals(emoji.equals("🎰") ? "SlotGameDrawable" : "GameRollDrawable")) throw new AssertionError("slot binding: "+drawable);
    }
    long frame() throws Exception {
        Bitmap b=Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888);
        drawable.setBounds(0,0,192,192); drawable.draw(new Canvas(b));
        int[] pixels=new int[192*192]; b.getPixels(pixels,0,192,0,0,192,192); b.recycle();
        java.util.zip.CRC32 crc=new java.util.zip.CRC32(); int visible=0;
        for(int p:pixels){if((p>>>24)>64)visible++;crc.update(p);crc.update(p>>8);crc.update(p>>16);crc.update(p>>24);}
        if(visible<12) throw new AssertionError("empty slot");
        return crc.getValue();
    }
    interface Step {void exec() throws Exception;}
    void mainStep(Step s) throws Throwable {runOnMainSync(()->{try{s.exec();}catch(Throwable t){failure=t;}});if(failure!=null)throw failure;}
    public void onCreate(Bundle args){super.onCreate(args);start();}
    public void onStart(){Bundle result=new Bundle();try{
        Intent intent=new Intent().setClassName(getTargetContext(),"org.telegram.ui.LaunchActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=getTargetContext();
        mainStep(()->{cls("org.telegram.messenger.ApplicationLoader").getMethod("postInitApplication").invoke(null);cls("org.telegram.ui.ActionBar.Theme").getMethod("createChatResources",Context.class,boolean.class).invoke(null,activity,false);panel=new FrameLayout(activity);});
        String[] games={"🎰","🎳","⚽","🏀","🎯","🎲"};
        int[] maxima={64,6,5,5,6,6};
        for(int n=0;n<games.length;n++){
            emoji=games[n];
            final int max=maxima[n];
            HashSet<Long> motion=new HashSet<>();
            mainStep(()->{bind(0,true);frame();field(media,"value",max);frame();});
            for(int i=0;i<52;i++){mainStep(()->motion.add(frame()));SystemClock.sleep(90);}
            mainStep(()->{
                if(motion.size()<5 || !(Boolean)drawable.getClass().getMethod("isRevealed").invoke(drawable)) throw new AssertionError("unfinished "+emoji+" "+motion.size());
                long finished=frame();
                bind(max,false);
                if(frame()!=finished)throw new AssertionError("result changed on reopen: "+emoji);
                for(int i=1;i<=max;i++){bind(i,false);frame();if(!(Boolean)drawable.getClass().getMethod("isRevealed").invoke(drawable))throw new AssertionError("history "+emoji+i);}
            });
        }
        result.putString("spin_ok","true");finish(Activity.RESULT_OK,result);
    }catch(Throwable t){result.putString("failed",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);}}
}
