package org.telegram.ui.Stars;

public final class GiftBatchWindowTest {
    public static void main(String[] args) {
        int[] n = new int[3];
        GiftBatchWindow w = new GiftBatchWindow(100, () -> n[0]++, (count,error) -> {
            if (count != 100 || error != null) throw new AssertionError();
            n[1]++;
        });
        w.pump();
        if(n[0]!=6)throw new AssertionError("initial window");
        for(int i=1;i<=100;i++){
            if(!w.allow(i))throw new AssertionError("form");
            w.receipt(null);
            if(n[0] > i+6 || n[0]>100)throw new AssertionError("overflow");
        }
        if(n[1]!=1 || n[0]!=100)throw new AssertionError("completion");
        GiftBatchWindow failed = new GiftBatchWindow(25, () -> n[0]++, (count,error)->{
            if(count!=2 || !"price".equals(error)) throw new AssertionError("lost receipts");
            n[2]++;
        });
        failed.pump();
        if(!failed.allow(71) || failed.allow(71) || failed.allow(0))throw new AssertionError("duplicate");
        failed.receipt("price");
        if(failed.allow(99))throw new AssertionError("charged after error");
        for(int i=0;i<3;i++)failed.receipt("stopped");
        if(n[2]!=0)throw new AssertionError("early completion");
        failed.receipt(null);failed.receipt(null);
        if(n[2]!=1 || n[0]!=106)throw new AssertionError("continued after error");
    }
}
