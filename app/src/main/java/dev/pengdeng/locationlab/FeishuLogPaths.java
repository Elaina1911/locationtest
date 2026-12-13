package dev.pengdeng.locationlab;

/** Fixed read-only roots. Root's /data/data alias is used only for Android user 0. */
final class FeishuLogPaths {
    static String[] external(int user){return new String[]{"/data/media/"+user+"/Android/data/com.ss.android.lark","/storage/emulated/"+user+"/Android/data/com.ss.android.lark"};}
    static String[] internal(int user){return user==0?new String[]{"/data/user/0/com.ss.android.lark/files/apm6","/data/data/com.ss.android.lark/files/apm6"}:new String[]{"/data/user/"+user+"/com.ss.android.lark/files/apm6"};}
}
