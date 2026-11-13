package dev.pengdeng.locationlab;

import android.content.Context;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit foreground su request. Commands and target scope are fixed, never supplied by logs. */
final class RootLogReader {
    static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    static LocalRiskLogReader.Analysis read(Context context)throws IOException {
        String apk=context.getApplicationInfo().sourceDir;
        int user=android.os.Process.myUid()/100000;
        String command="CLASSPATH="+quote(apk)+" /system/bin/app_process /system/bin dev.pengdeng.locationlab.RootLogExport "+user;
        final Process process=new ProcessBuilder("su","-c",command).start();
        AtomicBoolean finished=new AtomicBoolean();
        final Thread caller=Thread.currentThread();
        Thread timeout=new Thread(()->{
            try{
                long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);
                while(!finished.get()&&!caller.isInterrupted()&&System.nanoTime()<end)Thread.sleep(200);
                if(!finished.get()){process.destroy();close(process);}
            }catch(InterruptedException done){/* completed */}
        },"root-log-timeout");timeout.setDaemon(true);timeout.start();
        Thread errors=new Thread(()->{
            try{byte[] discard=new byte[1024];while(process.getErrorStream().read(discard)!=-1){/* never expose shell output */}}
            catch(IOException ignored){}
        },"root-log-stderr");errors.setDaemon(true);errors.start();
        try{
            process.getOutputStream().close();
            LocalRiskLogReader.Analysis result=RootLogProtocol.read(process.getInputStream());
            if(!process.waitFor(2,TimeUnit.SECONDS)||process.exitValue()!=0)throw new IOException("Root 日志读取不完整");
            if(Thread.currentThread().isInterrupted())throw new IOException("Root 日志读取已取消");
            return result;
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Root 日志读取已取消");}
        finally{finished.set(true);timeout.interrupt();process.destroy();close(process);}
    }
    private static void close(Process process){
        try{process.getInputStream().close();}catch(IOException ignored){}
        try{process.getErrorStream().close();}catch(IOException ignored){}
    }
}
