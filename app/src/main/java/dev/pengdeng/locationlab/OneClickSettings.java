package dev.pengdeng.locationlab;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;

/** One local transaction; acknowledgements remain independent for each adapter. */
final class OneClickSettings {
    private OneClickSettings() {}
    static String apply(Context context,double lat,double lon,float accuracy,String replay,String id,String name) throws Exception {
        if(!SessionPolicy.coordinatesValid(lat,lon,accuracy))throw new IllegalArgumentException("请先选择有效的定位快照或坐标");
        if(replay==null)replay="";
        if(!replay.isEmpty()) {
            SnapshotReplay parsed=new SnapshotReplay(replay);
            if(Double.compare(parsed.fallback.lat,lat)!=0||Double.compare(parsed.fallback.lon,lon)!=0
                    ||Float.compare(parsed.fallback.accuracy,accuracy)!=0)throw new IllegalArgumentException("快照与当前坐标不一致，请重新选择");
            replay=parsed.json();
        }
        DeviceProfile profile;
        try(java.io.InputStream in=context.getAssets().open("one-click-device-profile.json");
                java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()) {
            byte[] bytes=new byte[2048];int count;
            while((count=in.read(bytes))!=-1){if(out.size()+count>DeviceProfile.MAX_BYTES)throw new IllegalArgumentException("内置档案过大");out.write(bytes,0,count);}
            profile=new DeviceProfile(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
        }
        if(!profile.metadata().containsKey("device_model"))throw new IllegalArgumentException("内置档案缺少有效型号");
        Bundle status=context.getContentResolver().call(ControlProvider.URI,"status",null,null);
        long now=SystemClock.elapsedRealtime(),wall=System.currentTimeMillis();
        long age=status==null?-1:now-status.getLong("heartbeat",-100000);
        if(status==null||age<0||age>=8000||status.getInt("backendVersion")<12
                ||!("OBSERVE".equals(status.getString("state"))||"ARMED".equals(status.getString("state"))))
            throw new IllegalArgumentException("模块尚未就绪，请检查 Vector 作用域并重启");
        if(!SessionPolicy.active(true,lat,lon,accuracy,wall,now,SessionPolicy.MAX_LEASE_MS,
                status.getLong("hookStartWall"),status.getLong("hookStart"),wall,now))
            throw new IllegalArgumentException("系统刚重启或时间有变化，请稍后重新开启");
        String revision=java.util.UUID.randomUUID().toString();
        SharedPreferences prefs=context.getSharedPreferences(ControlProvider.PREFS,0);
        boolean saved=prefs.edit().putString(DeviceProfile.PREF,profile.report.toString()).putBoolean("deviceProfileSeeded",true)
                .putLong("lat",Double.doubleToRawLongBits(lat)).putLong("lon",Double.doubleToRawLongBits(lon)).putFloat("accuracy",accuracy)
                .putString("snapshotReplay",replay).putString("activeSnapshotId",id==null?"":id).putString("activeLocationName",name==null?"已保存位置":name)
                .putBoolean("enabled",true).putBoolean("appCompat",true).putLong("duration",SessionPolicy.MAX_LEASE_MS)
                .putLong("wall",wall).putLong("elapsed",now).putString("locationRevision",revision)
                .putBoolean("deviceEnabled",true).putLong("deviceWall",wall).putLong("deviceElapsed",now).putString("deviceRevision",revision)
                .putString("miniappDeviceId",MiniappIdPreset.ID).putBoolean("miniappIdEnabled",true)
                .putLong("miniappIdWall",wall).putLong("miniappIdElapsed",now).putString("miniappIdRevision",revision)
                .putBoolean("androidIdEnabled",false).putString("androidIdRevision",revision)
                .putString("oneClickRevision",revision).commit();
        if(!saved)throw new IllegalStateException("组合设置写入失败，尚未确认保存，请检查各项状态");
        return revision;
    }
    static String applySaved(Context context) throws Exception {
        SharedPreferences p=context.getSharedPreferences(ControlProvider.PREFS,0);
        if(!p.contains("lat")||!p.contains("lon"))throw new IllegalArgumentException("档案没有坐标，请先在定位页选择位置");
        return apply(context,Double.longBitsToDouble(p.getLong("lat",0)),Double.longBitsToDouble(p.getLong("lon",0)),
                p.getFloat("accuracy",10),p.getString("snapshotReplay",""),p.getString("activeSnapshotId",""),p.getString("activeLocationName","已保存位置"));
    }
    static boolean stop(Context context) {
        String revision=java.util.UUID.randomUUID().toString();
        return context.getSharedPreferences(ControlProvider.PREFS,0).edit()
                .putBoolean("enabled",false).putBoolean("deviceEnabled",false).putBoolean("miniappIdEnabled",false).putBoolean("androidIdEnabled",false)
                .putString("locationRevision",revision).putString("deviceRevision",revision).putString("miniappIdRevision",revision).putString("androidIdRevision",revision)
                .putString("oneClickRevision",revision).commit();
    }
}
