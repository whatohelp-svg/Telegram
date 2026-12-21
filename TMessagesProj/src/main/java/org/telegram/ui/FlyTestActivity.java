package org.telegram.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.ui.FlyTestRoom.*;

public final class FlyTestActivity extends BaseFragment {
    private final boolean santa;
    private FlyTestRoom room;
    private LinearLayout root;
    private Context context;
    private final Runnable remind = () -> {
        if (root != null && getParentActivity()!=null) render();
    };

    static boolean previewTrades;
    private final boolean exchange;
    FlyTestActivity(boolean santa) { this(santa,false); }
    FlyTestActivity(boolean santa, boolean exchange) { this.santa=santa; this.exchange=exchange; }
    private void preview(boolean active){
        if(santa || exchange || context==null)return;
        previewTrades=active;
        context.getSharedPreferences(FlySnow.PREFS, Context.MODE_PRIVATE).edit().putBoolean("preview_open",active).apply();
    }

    @Override public View createView(Context context) {
        this.context=context;
        room=new FlyTestRoom(context);
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setTitle(santa ? "Тайный Санта" : exchange ? "Обмен GRAM" : "Трейды");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id){if(id==-1) finishFragment();}
        });
        ScrollView view=new ScrollView(context);
        view.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        root=new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14),dp(14),dp(14),dp(42));
        view.addView(root);
        fragmentView=view;
        render();
        return view;
    }

    @Override public void onResume(){super.onResume();preview(true);if(root!=null)render();}
    @Override public void onPause(){preview(false);AndroidUtilities.cancelRunOnUIThread(remind);super.onPause();}
    @Override public void onFragmentDestroy(){
        AndroidUtilities.cancelRunOnUIThread(remind);root=null;context=null;super.onFragmentDestroy();
    }
    private TextView text(String label,int size,int color,boolean bold) {
        TextView t=new TextView(context);
        t.setText(label);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(AndroidUtilities.bold());
        t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(15),dp(11),dp(15),dp(11));
        return t;
    }
    private void row(String title,Runnable click){
        int color=getThemedColor(click==null?Theme.key_windowBackgroundWhiteBlackText:Theme.key_windowBackgroundWhiteBlueText4);
        TextView t=text(title,16,color,click!=null);
        t.setBackground(Theme.createRoundRectDrawable(dp(14),getThemedColor(Theme.key_windowBackgroundWhite)));
        t.setMinHeight(dp(52));
        if(click!=null)t.setOnClickListener(v->click.run());
        root.addView(t,LayoutHelper.createLinear(-1,-2,0,0,0,7));
    }
    private void caption(String t) {
        root.addView(text(t,14,getThemedColor(Theme.key_windowBackgroundWhiteGrayText2),false),-1,-2);
    }
    private void change(State s,FlyTestRoom.Change run) {
        if(root==null)return;
        try{room.update(s.revision,run);}
        catch(IllegalStateException e){Toast.makeText(context,"Условия изменились. Проверьте ещё раз.",Toast.LENGTH_SHORT).show();}
        render();
    }
    private void confirm(String title,String copy,String button,Runnable done){
        showDialog(new AlertDialog.Builder(context).setTitle(title).setMessage(copy)
                .setNegativeButton("Назад",null).setPositiveButton(button,(d,w)->done.run()).create());
    }
    private void render() {
        AndroidUtilities.cancelRunOnUIThread(remind);
        root.removeAllViews();
        State s=room.get();
        boolean blue=!santa;
        TextView summary=text(blue ? NAME[s.me]+"   ·   "+s.balance[s.me]+" GRAM" :
                "🎄   "+(s.drawn==0 ? "Записались "+Integer.bitCount(s.joined)+" из 3":"Жеребьёвка прошла"),19,0xffffffff,true);
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                blue?new int[]{0xff246af1,0xff1243a3}:new int[]{0xff128979,0xff0c545b});
        bg.setCornerRadius(dp(18));summary.setBackground(bg);summary.setMinHeight(dp(79));
        root.addView(summary,-1,-2);
        caption("Тест на этом устройстве · Выберите игрока");
        LinearLayout roles=new LinearLayout(context);
        for(int i=0;i<3;i++){
            final int who=i;
            TextView t=text(NAME[i],15,i==s.me?0xffffffff:getThemedColor(Theme.key_windowBackgroundWhiteBlackText),true);
            t.setGravity(Gravity.CENTER);t.setMinHeight(dp(46));t.setPadding(0,0,0,0);
            t.setBackground(Theme.createRoundRectDrawable(dp(20),i==s.me?(blue?0xff2563ce:0xff0b7669):getThemedColor(Theme.key_windowBackgroundWhite)));
            t.setSelected(i==s.me);
            t.setOnClickListener(v->change(s,n->n.me=who));
            roles.addView(t,LayoutHelper.createLinear(0,-2,1f,2,0,2,0));
        }
        root.addView(roles,LayoutHelper.createLinear(-1,-2,0,0,0,12));
        if(santa) showSanta(s);
        else if(exchange){
            caption("Тестовый баланс · "+s.stars[s.me]+" RiseStars");
            if(s.sender>=0)caption("Сначала завершите или отмените сделку.");
            else for(boolean reverse : new boolean[]{false,true}){
                String offer=reverse?"100 RiseStars → 1 GRAM":"1 GRAM → 100 RiseStars";
                row(offer,(reverse?s.stars[s.me]>=100:s.balance[s.me]>0)?
                    ()->confirm("Обмен GRAM",offer+"\nКомиссия 0 GRAM","Обменять",()->change(s,n->n.exchange(reverse))):null);
            }
            caption("Учебный обмен. Средства хранятся только на этом устройстве.");
        } else showTrades(s);
    }
    private void showSanta(State s){
        if(s.drawn==0){
            row(s.enrolled(s.me)?"Выйти из розыгрыша":"Записаться",()->change(s,State::join));
            if(s.me==0&&Integer.bitCount(s.joined)>=2){
                row("Провести жеребьёвку",()->confirm("Провести жеребьёвку?","После жеребьёвки состав участников зафиксируется.","Распределить",()->change(s,n->n.draw(System.currentTimeMillis()))));
            }
            String joined="";
            for(int i=0;i<3;i++)if(s.enrolled(i))joined+=(joined.isEmpty()?"":", ")+NAME[i];
            row("Участники · "+(joined.isEmpty()?"Пока никого":joined),null);
            row("Бюджет · "+s.budget+" GRAM",s.me==0&&s.joined==0?()->{
                int[] options={1,5,10,25};
                showDialog(new AlertDialog.Builder(context).setTitle("Бюджет подарка")
                        .setItems(new String[]{"1 GRAM","5 GRAM","10 GRAM","25 GRAM"},(d,w)->change(s,n->n.setBudget(options[w]))).create());
            }:null);
            caption("Запишите хотя бы двоих, переключаясь между игроками. Жеребьёвку проводит Аня. Бюджет не списывается.");
        }else{
            if(s.pairs[s.me]>=0){
                long left=s.drawn+REMIND_MS-System.currentTimeMillis();
                caption("Личные сообщения · "+NAME[s.me]);
                row("🎁  Ваш получатель — "+NAME[s.pairs[s.me]]+"\nБюджет до "+s.budget+" GRAM",null);
                row(left>0?"Напоминание появится через минуту после жеребьёвки.":"🔔  Не забудьте подготовить подарок. Получатель — "+NAME[s.pairs[s.me]]+".",null);
                if(left>0)AndroidUtilities.runOnUIThread(remind,Math.min(left+100,REMIND_MS));
            }else row("Вы не участвовали в этой жеребьёвке.",null);
            if(s.me==0)row("Новый розыгрыш",()->confirm("Начать заново?","Пары этого тестового розыгрыша будут удалены.","Начать",()->change(s,State::resetSanta)));
        }
    }
    private void showTrades(State s){
        if(s.sender<0)row("Предложить обмен",()->choosePlayer(s));
        else if(s.party()){
            row(s.terms(),null);
            if(!s.signed()){
                row("Подтвердить обмен",()->confirm("Условия сделки",s.terms()+"\n\nСписание только после двух подтверждений. Комиссия 0 GRAM.","Подтверждаю",()->change(s,State::approve)));
            }else caption("Ожидается подтверждение · "+NAME[s.me==s.sender?s.receiver:s.sender]);
            row("Отменить сделку",()->change(s,State::decline));
        }else caption("Пока идёт другая тестовая сделка. В этой комнате доступна одна сделка за раз.");
        caption("Мои подарки");
        String gifts="";
        for(int i=0;i<ART.length;i++)if(s.owner[i]==s.me)gifts+=(gifts.isEmpty()?"":"\n")+ART[i];
        row(gifts,null);
        if(!s.receipt.isEmpty()){caption("Последний обмен · завершён");row(s.receipt,null);}
        caption("Тестовые GRAM и подарки хранятся только на этом устройстве. Для проверки подтвердите одну сделку за обоих игроков.");
    }
    private void choosePlayer(State s){
        int a=(s.me+1)%3,b=(s.me+2)%3;
        showDialog(new AlertDialog.Builder(context).setTitle("С кем обменяться?")
                .setItems(new String[]{NAME[a],NAME[b]},(d,w)->chooseGift(s,w==0?a:b,-1)).create());
    }
    private void chooseGift(State s,int other,int give){
        ArrayList<Integer> options=new ArrayList<>();
        for(int i=0;i<ART.length;i++) if(s.owner[i]==(give<0?s.me:other))options.add(i);
        String[] labels=new String[options.size()];
        for(int i=0;i<labels.length;i++)labels[i]=ART[options.get(i)];
        showDialog(new AlertDialog.Builder(context).setTitle(give<0?"Вы отдаёте":"Вы получаете")
                .setItems(labels,(d,w)->{
                    if(give<0)chooseGift(s,other,options.get(w));
                    else chooseAmount(s,other,give,options.get(w));
                }).create());
    }
    private void chooseAmount(State s,int other,int give,int take){
        ArrayList<String> options=new ArrayList<>();
        options.add("Без доплаты");
        for(int n:new int[]{1,5,10,25,50,100})if(n<=s.balance[s.me])options.add(n+" GRAM");
        showDialog(new AlertDialog.Builder(context).setTitle("Ваша доплата")
                .setItems(options.toArray(new String[0]),(d,w)->{
                    int gram=w==0?0:Integer.parseInt(options.get(w).split(" ")[0]);
                    change(s,n->n.offer(other,give,take,gram));
                }).create());
    }
}
