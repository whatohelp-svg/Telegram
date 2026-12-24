package org.telegram.ui;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BackDrawable;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Gifts.GiftSheet;
import java.math.BigDecimal;
import java.util.Date;
import static org.telegram.messenger.AndroidUtilities.dp;

public final class FlyWinterLiveActivity extends BaseFragment {
    private final boolean santa;
    private long actor;
    private ScrollView scroll;
    private LinearLayout body;
    private boolean busy, payments;
    private int generation;
    private String room="", event="", peer="", partner="", give="", take="", giveLabel="", takeLabel="", amount="";
    private Runnable back;

    FlyWinterLiveActivity(boolean santa){this.santa=santa;}
    private boolean alive(){return body!=null && !isFinished && actor>0 && actor==FlyGramAdminTransport.currentUser(currentAccount);}
    @Override public View createView(Context context){
        actor=FlyGramAdminTransport.currentUser(currentAccount);
        actionBar.setBackButtonDrawable(new BackDrawable(false));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick(){
            @Override public void onItemClick(int id){if(id==-1 && onBackPressed(true))finishFragment();}
        });
        scroll=new ScrollView(context);
        scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(12),dp(12),dp(40));
        scroll.addView(body);
        fragmentView=scroll;
        home();
        return scroll;
    }
    @Override public void onFragmentDestroy(){generation++;body=null;super.onFragmentDestroy();}
    @Override public boolean onBackPressed(boolean invoked){
        if(back==null)return super.onBackPressed(invoked);
        if(invoked && !busy)back.run();
        return false;
    }
    private void page(String title,Runnable previous){
        generation++;
        actionBar.setTitle(title);
        body.removeAllViews();
        back=previous;
        scroll.scrollTo(0,0);
    }
    private void row(String label,Runnable tap){
        TextView view=new TextView(getContext());
        view.setText(label);view.setTextSize(tap==null?15:16);
        view.setTextColor(getThemedColor(tap==null?Theme.key_windowBackgroundWhiteBlackText:Theme.key_windowBackgroundWhiteBlueText4));
        view.setGravity(Gravity.CENTER_VERTICAL);view.setMinHeight(dp(52));
        view.setPadding(dp(16),dp(13),dp(16),dp(13));
        view.setBackground(Theme.createRoundRectDrawable(dp(16),getThemedColor(Theme.key_windowBackgroundWhite)));
        if(tap!=null){
            view.setTypeface(AndroidUtilities.bold());
            view.setOnClickListener(v->{if(alive()&&!busy)tap.run();});
        }
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(6);body.addView(view,params);
    }
    private EditText input(String hint,int type){
        EditText field=new EditText(getContext());
        field.setHint(hint);field.setSingleLine();field.setInputType(type);
        field.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText2));
        field.setPadding(dp(16),dp(14),dp(16),dp(14));
        field.setTextSize(17);field.setSaveEnabled(false);
        body.addView(field,-1,-2);
        return field;
    }
    private void dialog(String title,String message,String action,Runnable run){
        AlertDialog.Builder builder=new AlertDialog.Builder(getContext()).setTitle(title).setMessage(message);
        if(run!=null)builder.setNegativeButton("Назад",null);
        int expected=generation;
        showDialog(builder.setPositiveButton(action,(d,i)->{if(alive()&&!busy&&expected==generation&&run!=null)run.run();}).create());
    }
    private void error(String message){dialog("FlyGram",message,"OK",null);}
    private String args(Object... pairs){
        JSONObject data=new JSONObject();
        try{for(int i=0;i<pairs.length;i+=2)data.put((String)pairs[i],pairs[i+1]);}
        catch(Exception invalid){throw new IllegalArgumentException(invalid);}
        return data.toString();
    }
    private void load(String op,String target,FlyActions.Result done){request(op,target,0,null,done);}
    private void request(String op,String target,int version,String proof,FlyActions.Result done){
        if(!alive()||busy)return;
        busy=true;
        int expected=generation;
        actionBar.setSubtitle("Загрузка…");
        FlyActions.send(currentAccount,"winter."+op,target,version,proof,data->{
            if(!alive())return;
            busy=false;actionBar.setSubtitle(null);
            if(expected!=generation)return;
            if(data==null){
                if("trade".equals(op)){
                    page("Условия изменились",this::home);
                    row("Не удалось проверить предложение. Возможно, подарок уже передан или выставлен на продажу.",null);
                    row("Обновить",()->review(target));
                    row("Отменить предложение",()->dialog("Отменить предложение?","Закрыть эту сделку без передачи активов?","Закрыть",()->respond("reject",target,1,null)));
                    return;
                }
                if(body.getChildCount()==0)row("Обновить",this::home);
                error("Сервер не подтвердил действие. Обновите список и проверьте условия перед повтором.");
                return;
            }
            done.accept(data);
        });
    }
    private void home(){list("");}
    private void list(String cursor){
        page(santa?"Тайный Санта":"Трейды",cursor.isEmpty()?null:this::home);
        load(santa?"groups":"list",cursor,data->{
            payments=data.optBoolean("payments");
            if(santa)row("Выберите супергруппу. Организовать жеребьёвку может администратор. Участие добровольное.",null);
            else row("Создать предложение",this::choosePerson);
            row("Обновить",this::home);
            JSONArray items=data.optJSONArray("items");
            if(items==null||items.length()==0)row(santa?"Нет доступных групп":"Предложений пока нет",null);
            for(int i=0;items!=null && i<items.length();i++){
                JSONObject item=items.optJSONObject(i);
                String id=item.optString("id"),state=item.optString("state");
                row(item.optString("label")+("drawn".equals(state)?"  ·  Итоги":"open".equals(state)?"  ·  Запись":""),()->{
                    if(santa){room=id;event="";event("event",0);}
                    else review(id);
                });
            }
            if(data.has("next"))row("Далее",()->list(data.optString("next")));
        });
    }
    private void event(String op,int budget){
        load(op,args("Room",room,"Event",event,"Budget",budget),data->{
            page("Тайный Санта",this::home);
            event=data.optString("id");
            row(data.optString("title"),null);
            boolean admin=data.optBoolean("admin");
            if(event.isEmpty()){
                if(!admin){row("Запись ещё не открыта.",null);row("Обновить",()->event("event",0));return;}
                row("Игра длится 7 дней. Бюджет служит ориентиром, звёзды не списываются. После записи минимум трёх игроков запустите жеребьёвку.",null);
                EditText price=input("Бюджет в звёздах",InputType.TYPE_CLASS_NUMBER);
                price.setText("50");
                row("Открыть запись",()->{
                    try{int n=Integer.parseInt(price.getText().toString());if(n<=0||n>1000000)throw new NumberFormatException();event("start",n);}
                    catch(Exception e){price.setError("От 1 до 1 000 000");}
                });return;
            }
            int count=data.optInt("count");
            row("Участников: "+count+"   ·   Бюджет: "+data.optInt("budget")+" ⭐\nДо "+java.text.DateFormat.getDateTimeInstance(2,3).format(new Date(data.optLong("ends")*1000)),null);
            row("Обновить",()->event("event",0));
            if("open".equals(data.optString("state"))){
                boolean joined=data.optBoolean("joined");
                row(joined?"Выйти из игры":"Участвовать",()->event(joined?"leave":"join",0));
                if(admin&&count>=3)row("Провести жеребьёвку",()->dialog("Жеребьёвка","Запись закроется. Каждый участник увидит только своего получателя.","Начать",()->event("draw",0)));
                else row("После жеребьёвки вернитесь сюда за именем получателя.",null);
            }else if(data.has("recipient")){
                row("Узнать, кому дарить",()->dialog("Ваш получатель",data.optString("label")+"\n\nПокупка отдельно. Включите скрытие имени при отправке подарка.","Выбрать подарок",()->gift(data)));
            }else row("Жеребьёвка завершена.",null);
            if(admin)row("Закрыть игру",()->dialog("Закрыть игру?","Участники больше не смогут посмотреть назначения.","Закрыть",()->event("close",0)));
        });
    }
    private void gift(JSONObject data){
        long id=data.optLong("recipient");
        if(id<=0 || id==actor)return;
        if(getMessagesController().getUser(id)==null){
            String name=data.optString("username");
            if(name.isEmpty()){error("Сначала откройте профиль получателя в группе.");return;}
            getMessagesController().getUserNameResolver().resolve(name,found->{
                if(!alive())return;
                if(found!=null&&found==id&&getMessagesController().getUser(id)!=null)gift(data);
                else error("Сначала откройте профиль получателя в группе.");
            });return;
        }
        showDialog(new GiftSheet(getContext(),currentAccount,id,null,null));
    }
    private void choosePerson(){
        page("С кем обменяться",this::home);
        EditText username=input("@имя пользователя",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        row("Найти",()->{
            String name=FlyUsernameInput.stripPrefix(username.getText().toString().trim(),getMessagesController().linkPrefix);
            if(!name.matches("[a-zA-Z0-9_]{1,32}")){username.setError("Введите @имя");return;}
            int expected=generation;
            getMessagesController().getUserNameResolver().resolve(name,id->{
                if(!alive()||expected!=generation)return;
                TLRPC.User user=id==null?null:getMessagesController().getUser(id);
                if(user==null||user.id==actor||user.bot||UserObject.isDeleted(user)||UserObject.isService(user.id)){
                    error("Выберите другого игрока FlyGram.");return;
                }
                peer=Long.toString(user.id);partner=UserObject.getUserName(user)+"  ·  ID "+peer;
                give=take=amount=giveLabel=takeLabel="";
                AndroidUtilities.hideKeyboard(username);compose();
            });
        });
    }
    private void compose(){
        page("Новый трейд",this::choosePerson);
        row(partner,null);
        row("Отдаю   ·   "+(give.isEmpty()?"Выбрать подарок":giveLabel),()->inventory(false,""));
        row("Получаю   ·   "+(take.isEmpty()?"Выбрать подарок":takeLabel),()->inventory(true,""));
        EditText field=null;
        if(payments){
            row("Доплата в GRAM. Плюс — платите вы, минус — другой игрок. Ноль — без доплаты.",null);
            field=input("0 GRAM",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
            field.setText(amount);
            field.addTextChangedListener(new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int a,int b,int c){}
                public void onTextChanged(CharSequence s,int a,int b,int c){amount=s.toString();}
                public void afterTextChanged(android.text.Editable s){}
            });
        }else row("Сервер разрешает только обмен подарками.",null);
        row("Проверить условия",()->{
            long nano;
            try{nano=new BigDecimal(amount.isEmpty()?"0":amount.replace(',','.')).movePointRight(9).longValueExact();}
            catch(Exception e){error("Введите сумму с точностью до 9 знаков.");return;}
            if((give.isEmpty()&&take.isEmpty())||(give.isEmpty()&&nano<=0)||(take.isEmpty()&&nano>=0)){
                error("Обе стороны должны что-то отдать. Нужен хотя бы один подарок.");return;
            }
            AndroidUtilities.hideKeyboard(body);
            String payload=args("Peer",peer,"Give",give,"Take",take,"Amount",nano);
            dialog("Отправить предложение?",partner+"\nОтдаю: "+(give.isEmpty()?"—":giveLabel)+"\nПолучаю: "+(take.isEmpty()?"—":takeLabel)+"\nGRAM: "+(amount.isEmpty()?"0":amount)+"\n\nПосле отправки обе стороны отдельно подтверждают сделку.","Отправить",()->load("offer",payload,data->details(data.optString("id"),data)));
        });
    }
    private void inventory(boolean other,String cursor){
        load("inventory",args("Peer",peer,"Take",other?"peer":"me","Cursor",cursor),data->{
            page(other?"Подарки игрока":"Мои подарки",this::compose);
            row("Только доступные для передачи коллекционные подарки. Комиссию платит отправитель.",null);
            row("Без подарка",()->{if(other)take=takeLabel="";else give=giveLabel="";compose();});
            JSONArray list=data.optJSONArray("items");
            if(list==null||list.length()==0)row("Нет доступных подарков",null);
            for(int i=0;list!=null&&i<list.length();i++){
                JSONObject item=list.optJSONObject(i);
                String label=item.optString("label")+"   ·   "+item.optLong("fee")+" ⭐";
                row(label,()->{if(other){take=item.optString("id");takeLabel=label;}else{give=item.optString("id");giveLabel=label;}compose();});
            }
            if(data.has("next"))row("Далее",()->inventory(other,data.optString("next")));
        });
    }
    private void review(String id){load("trade",id,data->details(id,data));}
    private void details(String id,JSONObject data){
        page("Условия трейда",this::home);
        String terms=data.optString("summary");
        row(terms,null);
        int version=data.optInt("version");
        if(data.optBoolean("confirm"))row("Подтвердить обмен",()->dialog("Подтвердить сделку?",terms,"Подтвердить",()->{
            if(data.optBoolean("payment"))authorize(id,version);
            else respond("approve",id,version,null);
        }));
        if(data.optBoolean("open")){
            row("Отклонить",()->dialog("Отклонить трейд?","Предложение закроется без передачи активов.","Отклонить",()->respond("reject",id,version,null)));
            row("Обновить",()->review(id));
        }
        row("Все сделки",this::home);
    }
    private void respond(String op,String id,int version,String proof){
        request(op,id,version,proof,data->{
            org.telegram.ui.Wallet.GramWallet.getInstance(currentAccount).invalidateState();
            org.telegram.ui.Stars.StarsController stars=org.telegram.ui.Stars.StarsController.getInstance(currentAccount);
            stars.invalidateProfileGifts(actor);
            stars.invalidateBalance();
            review(id);
        });
    }
    private void authorize(String id,int version){
        TwoStepVerificationActivity page=new TwoStepVerificationActivity();
        page.setCurrentAccount(currentAccount);
        int expected=generation;
        page.setDelegate(0,password->{
            if(!alive()||expected!=generation)return;
            TL_account.getTmpPassword req=new TL_account.getTmpPassword();
            req.password=password;req.period=60;
            getConnectionsManager().sendRequest(req,(response,err)->AndroidUtilities.runOnUIThread(()->{
                if(!alive()||expected!=generation||page.getParentActivity()==null)return;
                page.finishFragment();
                if(!(response instanceof TL_account.tmpPassword)){error("Подтверждение пароля не получено.");return;}
                byte[] proof=((TL_account.tmpPassword)response).tmp_password;
                String token=android.util.Base64.encodeToString(proof,android.util.Base64.NO_WRAP);
                java.util.Arrays.fill(proof,(byte)0);
                respond("approve",id,version,token);
            }));
        });
        page.preload(()->{if(alive()&&generation==expected)presentFragment(page);});
    }
}
