import dev.pengdeng.locationlab.AttendanceTracePolicy;

public final class AttendanceTracePolicyTest {
    private static int checks;
    private static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    public static void main(String[] args){
        check("CONFIG".equals(AttendanceTracePolicy.route("https://example.test"+AttendanceTracePolicy.CONFIG_PATH+"?token=not-exported")));
        check("PUNCH".equals(AttendanceTracePolicy.route("https://other.test"+AttendanceTracePolicy.PUNCH_PATH)));
        check(AttendanceTracePolicy.route("https://example.test/other")==null);
        check(AttendanceTracePolicy.route("https://example.test"+AttendanceTracePolicy.PUNCH_PATH+"/extra")==null);
        check(AttendanceTracePolicy.route("file://host"+AttendanceTracePolicy.PUNCH_PATH)==null);
        check(AttendanceTracePolicy.route(null)==null);
        check(AttendanceTracePolicy.route("not a URI")==null);
        check("TRUE".equals(AttendanceTracePolicy.flag(true)));
        check("FALSE".equals(AttendanceTracePolicy.flag(false)));
        check("MISSING".equals(AttendanceTracePolicy.flag(null)));
        check("INVALID".equals(AttendanceTracePolicy.flag("true")));
        check("CONFLICT".equals(AttendanceTracePolicy.flagCode("CONFLICT")));
        check("UNKNOWN".equals(AttendanceTracePolicy.flagCode("secret=value")));
        check("0".equals(AttendanceTracePolicy.number(0)));
        check("UNKNOWN".equals(AttendanceTracePolicy.number("0")));
        check("UNKNOWN".equals(AttendanceTracePolicy.number(1.5)));
        check("UNKNOWN".equals(AttendanceTracePolicy.number(Double.NaN)));
        check("UNKNOWN".equals(AttendanceTracePolicy.number(Long.MAX_VALUE)));
        check("BUDDY_PUNCH".equals(AttendanceTracePolicy.enumCode("BUDDY_PUNCH")));
        for(String secret:new String[]{"12345678901","a".repeat(64),"a".repeat(32),"a".repeat(16),"user@example.test","has spaces","api/token","x\nvalue"})check("UNKNOWN".equals(AttendanceTracePolicy.enumCode(secret)));
        AttendanceTracePolicy.Buffer b=new AttendanceTracePolicy.Buffer();
        b.add(1,2,"REQUEST","PUNCH","0","MISSING","TRUE","UNKNOWN","UNKNOWN","TRUE","TRUE","FALSE");
        b.add(1,3,"RESPONSE","PUNCH","0","MISSING","UNKNOWN","FALSE","BUDDY_PUNCH","FALSE","FALSE","UNKNOWN");
        String out=b.export();check(out.contains("req=1"));check(out.contains("succeed=FALSE fail=BUDDY_PUNCH"));
        check(out.equals(AttendanceTracePolicy.cleanExport(out)));
        b.add(1,4,"RESPONSE","PUNCH","0","token","token","token","user@example.test","token","token","token");
        check(!b.export().contains("token")&&!b.export().contains("user@"));
        b.add(1,5,"secret","PUNCH","0","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN");check(b.count()==3);
        b.add(-1,5,"REQUEST","PUNCH","0","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN","UNKNOWN");check(b.count()==3);
        for(int i=0;i<50;i++)b.add(i,i,"CONFIG_READ","CONFIG","UNKNOWN","MISSING","TRUE","MISSING","UNKNOWN","FALSE","FALSE","UNKNOWN");
        check(b.count()==53);check(b.export().split("\n").length==24);check(b.export().length()<8192);
        check(AttendanceTracePolicy.cleanExport("authorization=secret\n"+b.export()).equals(b.export()));
        check(AttendanceTracePolicy.cleanExport(b.export().replace("fail=UNKNOWN","fail=user@example.test")).isEmpty());
        check(AttendanceTracePolicy.cleanExport("x".repeat(8193)).isEmpty());
        check(AttendanceTracePolicy.cleanExport(null).isEmpty());
        System.out.println("AttendanceTracePolicyTest: "+checks+" checks passed (bounded and redacted read-only diagnostics)");
    }
}
