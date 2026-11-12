package android.os;
import java.util.HashMap;
public class Bundle {private final HashMap<String,Object> m=new HashMap<>();
public void putInt(String k,int v){m.put(k,v);}public void putLong(String k,long v){m.put(k,v);}public void putString(String k,String v){m.put(k,v);}
public int getInt(String k){return ((Number)m.getOrDefault(k,0)).intValue();}public long getLong(String k){return ((Number)m.getOrDefault(k,0L)).longValue();}public String getString(String k){return (String)m.get(k);}}
