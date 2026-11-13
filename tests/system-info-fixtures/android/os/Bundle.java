package android.os;
import java.util.HashMap;
public class Bundle {
    private final HashMap<String,Object> values=new HashMap<>();
    public void putInt(String k,int v){values.put(k,v);}
    public void putLong(String k,long v){values.put(k,v);}
    public void putBoolean(String k,boolean v){values.put(k,v);}
    public void putString(String k,String v){values.put(k,v);}
    public int getInt(String k){return ((Number)values.getOrDefault(k,0)).intValue();}
    public long getLong(String k){return ((Number)values.getOrDefault(k,0L)).longValue();}
    public boolean getBoolean(String k){return Boolean.TRUE.equals(values.get(k));}
    public String getString(String k){return (String)values.get(k);}
    public String getString(String k,String fallback){return values.containsKey(k)?getString(k):fallback;}
}
