package dev.pengdeng.locationlab;

import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs inside the scoped Feishu process; does not read logs without a control-app request. */
final class VectorLogBridge {
    private static final AtomicBoolean reading=new AtomicBoolean();
    static void poll(Context context){
        if(!"com.ss.android.lark".equals(Application.getProcessName())||!reading.compareAndSet(false,true))return;
        try{
            Bundle request=context.getContentResolver().call(ControlProvider.URI,"logClaim","com.ss.android.lark",null);
            String job=request==null?"":request.getString("job","");
            if(job.isEmpty()){reading.set(false);return;}
            new Thread(()->{
                Bundle result=new Bundle();result.putString("job",job);
                try{
                    LocalRiskLogReader.Analysis analysis=new LocalLogDirectory().readFeishu();
                    result.putString("report",AttendancePayload.encode(analysis));result.putBoolean("ok",true);
                }catch(Throwable e){result.putBoolean("ok",false);}
                try{context.getContentResolver().call(ControlProvider.URI,"logComplete","com.ss.android.lark",result);}
                catch(Throwable ignored){}finally{reading.set(false);}
            },"LocationLab-vector-logs").start();
        }catch(Throwable ignored){reading.set(false);}
    }
}
