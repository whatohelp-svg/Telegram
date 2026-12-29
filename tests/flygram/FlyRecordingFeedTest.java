package org.telegram.messenger;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class FlyRecordingFeedTest {
    static ByteBuffer pcm(int... samples) {
        ByteBuffer b=ByteBuffer.allocateDirect(samples.length*2).order(ByteOrder.nativeOrder());
        for (int n:samples) b.putShort((short)n);
        b.flip();
        return b;
    }
    static void check(boolean success) { if (!success) throw new AssertionError(); }

    public static void main(String[] args) throws Exception {
        FlyRecordingFeed f=new FlyRecordingFeed(1,41);
        ByteBuffer input=pcm(-8,-4,0,9);
        FlyRecordingFeed.offer(0,41,input,8,48000);
        FlyRecordingFeed.offer(1,42,input,8,48000);
        FlyRecordingFeed.offer(1,41,input,8,48000);
        check(input.position()==0 && input.limit()==8 && input.getShort(6)==9);
        byte[] first=f.take();
        check(first.length==2 && first[0]==-4 && first[1]==-1);
        FlyRecordingFeed.offer(1,41,pcm(0,3),4,48000);
        check(f.take()[0]==4);
        FlyRecordingFeed next=new FlyRecordingFeed(2,51);
        check(f.take()==null);
        f.close();
        FlyRecordingFeed.offer(2,51,input,8,48000);
        check(next.take()[0]==-4);
        for (int i=0;i<100;i++) FlyRecordingFeed.offer(2,51,input,8,48000);
        check(next.take()==null);
        next.close();
    }
}
