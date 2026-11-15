package dev.pengdeng.locationlab;

public final class VectorLogJobTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        VectorLogJob job=new VectorLogJob();check(job.claim(0).isEmpty());
        String a=job.start(1);check(!a.isEmpty());check(job.state(a,2).equals("WAITING"));
        check(job.claim(3).equals(a));check(job.claim(4).isEmpty());
        job.finish("other",true,"bad",5);check(job.state(a,6).equals("READING"));
        job.finish(a,true,"redacted",7);check(job.state(a,8).equals("DONE"));check(job.report(a,8).equals("redacted"));
        job.finish(a,true,"replaced",9);check(job.report(a,10).equals("redacted"));
        String b=job.start(11);check(!b.equals(a));check(job.state(a,12).equals("MISSING"));check(job.report(b,12).isEmpty());
        job.finish(b,true,"unclaimed",13);check(job.state(b,14).equals("WAITING"));
        job.claim(15);job.cancel(b);job.finish(b,true,"late",16);check(job.state(b,17).equals("MISSING"));
        String c=job.start(20);job.claim(21);job.finish(c,true,"late",90020);check(job.state(c,90020).equals("EXPIRED"));check(job.report(c,90021).isEmpty());
        String d=job.start(100000);job.claim(100001);job.finish(d,true,new String(new char[160001]),100002);check(job.state(d,100003).equals("FAILED"));
        String e=job.start(100010);job.claim(100011);job.finish(e,false,"raw error",100012);check(job.report(e,100013).isEmpty());
        System.out.println("VectorLogJobTest: "+checks+" checks passed (job lifecycle; no live Vector)");
    }
}
