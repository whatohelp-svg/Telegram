package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Private synthetic snapshot for the separate test APK. No account, wallet or network references. */
final class FlyTestRoom {
    static final String[] NAME = {"Аня", "Миша", "Саша"};
    static final String[] ART = {"🧸 Мишка #18", "🎄 Ёлка #22", "🎁 Коробка #31",
            "🎩 Шляпа #49", "🧤 Варежки #57", "🦊 Лиса #61"};
    static final long REMIND_MS = 60_000L;
    static boolean available() {
        return ApplicationLoader.applicationContext.getPackageName().endsWith(".flytest15");
    }
    private final SharedPreferences store;
    FlyTestRoom(Context context) {
        if (!available()) throw new IllegalStateException();
        store = context.getSharedPreferences("flygram_test_15", Context.MODE_PRIVATE);
    }
    static final class State {
        int revision, me, joined, budget = 5;
        int[] pairs = {-1,-1,-1}, balance = {100,100,100}, owner = {0,0,1,1,2,2};
        long drawn;
        int sender = -1, receiver, give, take, amount, approvals;
        String receipt = "";
        boolean enrolled(int u) { return (joined & (1 << u)) != 0; }
        void join() {
            check(drawn == 0);
            joined ^= 1 << me;
        }
        void draw(long now) {
            check(me == 0 && drawn == 0 && Integer.bitCount(joined) >= 2);
            List<Integer> pool = new ArrayList<>();
            for (int i=0; i<3; i++) if (enrolled(i)) pool.add(i);
            Collections.shuffle(pool);
            for (int i=0; i<pool.size(); i++) pairs[pool.get(i)] = pool.get((i+1)%pool.size());
            drawn = now;
        }
        void setBudget(int value) {
            check(me==0 && joined==0 && drawn==0 && value>0 && value<=100);
            budget=value;
        }
        void resetSanta() {
            check(me==0);
            joined=0;
            drawn=0;
            pairs=new int[]{-1,-1,-1};
        }
        void offer(int to,int first,int second,int gram) {
            check(sender<0 && to!=me && gram>=0 && gram<=balance[me] &&
                    owner[first]==me && owner[second]==to);
            sender=me;receiver=to;give=first;take=second;amount=gram;approvals=0;
        }
        boolean party(){return sender>=0 && (me==sender || me==receiver);}
        boolean signed(){return (approvals & (1<<me))!=0;}
        String terms(){
            return NAME[sender]+" отдаёт\n"+ART[give]+(amount>0?" + "+amount+" GRAM":"")+
                    "\n\n"+NAME[receiver]+" отдаёт\n"+ART[take];
        }
        void approve(){
            check(party() && !signed() && owner[give]==sender && owner[take]==receiver &&
                    amount>=0 && balance[sender]>=amount);
            approvals |= 1<<me;
            if(Integer.bitCount(approvals)!=2) return;
            receipt=terms();
            balance[sender]-=amount;
            balance[receiver]+=amount;
            owner[give]=receiver;
            owner[take]=sender;
            sender=-1;
            approvals=0;
        }
        int[] stars = new int[3];
        void exchange(boolean reverse) {
            check(sender<0 && (reverse ? stars[me]>=100 : balance[me]>0));
            balance[me]+=reverse ? 1 : -1;
            stars[me]+=reverse ? -100 : 100;
        }
        void decline(){check(party());sender=-1;approvals=0;}
        private static void check(boolean valid){if(!valid) throw new IllegalStateException();}
        JSONObject encode() throws JSONException {
            return new JSONObject().put("rev",revision).put("me",me).put("entered",joined).put("draw",drawn)
                    .put("stars",new JSONArray(stars)).put("budget",budget).put("pairs",new JSONArray(pairs)).put("balance",new JSONArray(balance))
                    .put("owner",new JSONArray(owner)).put("from",sender).put("to",receiver)
                    .put("give",give).put("take",take).put("amount",amount).put("votes",approvals).put("receipt",receipt);
        }
        static State read(String raw) throws JSONException {
            State s=new State();
            if(raw==null) return s;
            JSONObject o=new JSONObject(raw);
            s.revision=o.getInt("rev");s.me=o.getInt("me");s.joined=o.getInt("entered");
            s.drawn=o.getLong("draw");s.budget=o.getInt("budget");
            for(int i=0;i<3;i++){
                if(o.has("stars"))s.stars[i]=o.getJSONArray("stars").getInt(i);
                s.pairs[i]=o.getJSONArray("pairs").getInt(i);
                s.balance[i]=o.getJSONArray("balance").getInt(i);
            }
            for(int i=0;i<6;i++)s.owner[i]=o.getJSONArray("owner").getInt(i);
            s.sender=o.getInt("from");s.receiver=o.getInt("to");s.give=o.getInt("give");
            s.take=o.getInt("take");s.amount=o.getInt("amount");s.approvals=o.getInt("votes");s.receipt=o.getString("receipt");
            return s;
        }
    }
    State get() {
        try { return State.read(store.getString("snapshot",null)); }
        catch(JSONException e) { throw new IllegalStateException(e); }
    }
    interface Change { void run(State state); }
    void update(int expected,Change change) {
        synchronized (FlyTestRoom.class) {
            State s=get();
            if(s.revision!=expected) throw new IllegalStateException();
            change.run(s);
            s.revision++;
            try {
                store.edit().putString("snapshot",s.encode().toString()).apply();
            } catch(JSONException e){ throw new IllegalStateException(e); }
        }
    }
}
