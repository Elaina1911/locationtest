package dev.pengdeng.locationlab;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounded diagnostic records: no arbitrary messages, URLs, bodies or identifiers. */
public final class AttendanceTracePolicy {
    private AttendanceTracePolicy() {}
    public static final String CONFIG_PATH="/attendance/v2/clock_in/get_top_speed_clock_in_config";
    public static final String PUNCH_PATH="/attendance/v2/clock_in/top_speed_clock_in";
    private static final String FLAGS="TRUE|FALSE|MISSING|INVALID|CONFLICT|UNKNOWN|LIMIT";
    private static final String PHASES="REQUEST|RESPONSE|ERROR|DELIVERED|CALLBACK_THROW|SEND_THROW|CONFIG_READ|PARSE_ERROR";
    private static final Pattern LINE=Pattern.compile("n=[0-9]{1,19} req=[0-9]{1,19} at=[0-9]{1,19} phase=(?:"+PHASES+") route=(?:CONFIG|PUNCH) code=(?:-?[0-9]{1,10}|UNKNOWN) buddy=(?:"+FLAGS+") needRisk=(?:"+FLAGS+") succeed=(?:"+FLAGS+") fail=([A-Za-z][A-Za-z0-9_]{0,63}) device=(?:"+FLAGS+") risk=(?:"+FLAGS+") matchAtSend=(?:"+FLAGS+")");
    public static String route(String url) {
        if(url==null||url.length()>8192)return null;
        try {
            URI uri=new URI(url);
            if(!("https".equals(uri.getScheme())||"http".equals(uri.getScheme())))return null;
            return CONFIG_PATH.equals(uri.getPath())?"CONFIG":PUNCH_PATH.equals(uri.getPath())?"PUNCH":null;
        }catch(Exception invalid){return null;}
    }
    public static String flag(Object value) { return value==null?"MISSING":value instanceof Boolean?((Boolean)value?"TRUE":"FALSE"):"INVALID"; }
    public static String flagCode(String value) { return value!=null&&value.matches(FLAGS)?value:"UNKNOWN"; }
    public static String number(Object value) {
        if(!(value instanceof Number))return "UNKNOWN";
        double d=((Number)value).doubleValue();
        return Double.isFinite(d)&&d==Math.rint(d)&&d>=Integer.MIN_VALUE&&d<=Integer.MAX_VALUE?Integer.toString((int)d):"UNKNOWN";
    }
    public static String enumCode(Object value) {
        if(!(value instanceof String))return "UNKNOWN";
        String s=(String)value;
        if(!s.matches("[A-Za-z][A-Za-z0-9_]{0,63}")||s.matches("[a-fA-F0-9]{16}|[a-fA-F0-9]{32}|[a-fA-F0-9]{64}"))return "UNKNOWN";
        return s;
    }
    public static String cleanExport(String raw) {
        if(raw==null||raw.length()>8192)return "";
        StringBuilder out=new StringBuilder();int count=0;
        for(String line:raw.split("\\n")) {
            Matcher m=LINE.matcher(line);
            if(!m.matches()||!enumCode(m.group(1)).equals(m.group(1)))continue;
            if(count++==24)break;
            out.append(line).append('\n');
        }
        return out.toString();
    }
    public static final class Buffer {
        private final ArrayDeque<String> lines=new ArrayDeque<>();
        private long events;
        public synchronized void add(long request,long at,String phase,String route,String code,String buddy,String needRisk,
                String succeed,String fail,String device,String risk,String match) {
            if(request<0||at<0||phase==null||!phase.matches(PHASES)||!("CONFIG".equals(route)||"PUNCH".equals(route)))return;
            String numeric="UNKNOWN";
            try{numeric=number(Integer.valueOf(code));}catch(Exception ignored){}
            String line="n="+(++events)+" req="+request+" at="+at+" phase="+phase+" route="+route+" code="+numeric
                    +" buddy="+flagCode(buddy)+" needRisk="+flagCode(needRisk)+" succeed="+flagCode(succeed)+" fail="+enumCode(fail)
                    +" device="+flagCode(device)+" risk="+flagCode(risk)+" matchAtSend="+flagCode(match);
            if(lines.size()==24)lines.removeFirst();lines.addLast(line);
        }
        public synchronized long count(){return events;}
        public synchronized String export(){StringBuilder out=new StringBuilder();for(String l:lines)out.append(l).append('\n');return out.toString();}
    }
}
