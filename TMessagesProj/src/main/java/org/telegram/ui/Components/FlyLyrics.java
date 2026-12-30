package org.telegram.ui.Components;

import java.util.*;
import java.util.regex.*;
import java.net.*;
import java.io.*;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import java.util.concurrent.*;

final class FlyLyrics {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t=new Thread(r,"FlyLyrics");
        t.setDaemon(true);
        return t;
    });
    static final class Line {
        final int ms;
        final String text;
        Line(int ms,String text){this.ms=ms;this.text=text;}
    }
    private static final Pattern stamp=Pattern.compile("\\[(\\d{1,3}):([0-5]\\d)(?:[.:](\\d{1,3}))?\\]");
    static ArrayList<Line> parse(String raw){
        ArrayList<Line> timed=new ArrayList<>(), plain=new ArrayList<>();
        if(raw==null||raw.length()>100000)return plain;
        for(String part:raw.split("\\r?\\n")){
            if(plain.size()>=600||timed.size()>=600)break;
            String s=part.trim();
            if(s.isEmpty()||s.matches("\\[[a-zA-Z]+:.*\\]"))continue;
            Matcher m=stamp.matcher(s);
            String text=m.replaceAll("").trim();
            if(text.isEmpty())continue;
            plain.add(new Line(-1,text));
            m.reset();
            while(m.find()&&timed.size()<600){
                String f=m.group(3);
                int ms=(Integer.parseInt(m.group(1))*60+Integer.parseInt(m.group(2)))*1000;
                if(f!=null)ms+=Integer.parseInt((f+"000").substring(0,3));
                timed.add(new Line(ms,text));
            }
        }
        if(timed.isEmpty())return plain;
        Collections.sort(timed,(a,b)->Integer.compare(a.ms,b.ms));
        return timed;
    }
    static int at(List<Line> lines,int ms){
        int a=0,b=lines.size();
        while(a<b){
            int mid=(a+b)>>>1;
            if(lines.get(mid).ms<=ms)a=mid+1;else b=mid;
        }
        return a-1;
    }
    interface Callback {void show(ArrayList<Line> result);}
    static void load(String track,String artist,String album,int seconds,String embedded,boolean online,Callback cb){
        worker.execute(()->{
            ArrayList<Line> lines=parse(embedded);
            if(lines.isEmpty()&&online&&track!=null&&artist!=null){
                HttpURLConnection conn=null;
                try{
                    String query="track_name="+URLEncoder.encode(track,"UTF-8")+"&artist_name="+URLEncoder.encode(artist,"UTF-8")
                            +"&duration="+seconds+(album==null?"":"&album_name="+URLEncoder.encode(album,"UTF-8"));
                    conn=(HttpURLConnection)new URL("https://lrclib.net/api/get?"+query).openConnection();
                    conn.setInstanceFollowRedirects(false);
                    conn.setRequestProperty("User-Agent","FlyGram Android/15.0");
                    conn.setConnectTimeout(3500);conn.setReadTimeout(4000);
                    if(conn.getResponseCode()==200)try(InputStream in=conn.getInputStream()){
                        ByteArrayOutputStream out=new ByteArrayOutputStream();
                        byte[] buf=new byte[4096];int n;
                        while((n=in.read(buf))!=-1){if(out.size()+n>256000)throw new IOException();out.write(buf,0,n);}
                        JSONObject json=new JSONObject(out.toString("UTF-8"));
                        if(!json.isNull("syncedLyrics"))lines.addAll(parse(json.optString("syncedLyrics")));
                        if(lines.isEmpty()&&!json.isNull("plainLyrics"))lines.addAll(parse(json.optString("plainLyrics")));
                    }
                }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}
            }
            AndroidUtilities.runOnUIThread(()->cb.show(lines));
        });
    }
}
