package dev.pengdeng.locationlab;

/** One explicit, expiring request. Only an explicit view payload is held in memory until expiry or cancellation. */
final class VectorLogJob {
    private String job="",state="MISSING",report="";
    private long until;
    synchronized String start(long now){job=java.util.UUID.randomUUID().toString();state="WAITING";report="";until=now+90000;return job;}
    private void expire(long now){if(!job.isEmpty()&&now>=until){state="EXPIRED";report="";}}
    synchronized String claim(long now){expire(now);if(!state.equals("WAITING"))return "";state="READING";return job;}
    synchronized void finish(String token,boolean ok,String value,long now){
        expire(now);if(!job.equals(token)||!state.equals("READING"))return;
        if(value==null||value.length()>160000)ok=false;
        state=ok?"DONE":"FAILED";report=ok?value:"";
    }
    synchronized String state(String token,long now){expire(now);return !job.isEmpty()&&job.equals(token)?state:"MISSING";}
    synchronized String report(String token,long now){return state(token,now).equals("DONE")?report:"";}
    synchronized void cancel(String token){if(job.equals(token)){job="";state="MISSING";report="";}}
}
