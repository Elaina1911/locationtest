package dev.pengdeng.locationlab;

import android.os.Bundle;

final class ReplayBundle {
    private ReplayBundle() {}
    static void attach(Bundle config,String json) {
        if(json==null||json.isEmpty())return;
        try{
            SnapshotReplay replay=new SnapshotReplay(json);
            if(Double.compare(replay.fallback.lat,config.getDouble("lat"))!=0||Double.compare(replay.fallback.lon,config.getDouble("lon"))!=0
                    ||Float.compare(replay.fallback.accuracy,config.getFloat("accuracy"))!=0)return;
            Bundle sources=new Bundle();
            for(String name:ReplayPolicy.PROVIDERS){ReplayPolicy.Target target=replay.sources.get(name);if(target==null)continue;
                Bundle point=new Bundle();point.putDouble("lat",target.lat);point.putDouble("lon",target.lon);point.putFloat("accuracy",target.accuracy);
                double[] gcj=CoordinateTransform.toGcj(target.lat,target.lon);point.putDouble("gcjLat",gcj[0]);point.putDouble("gcjLon",gcj[1]);sources.putBundle(name,point);
            }
            config.putBundle("sourceFixes",sources);config.putBoolean("replayAll",true);
        }catch(Exception invalid){/* Corrupt snapshots do not override valid single-position configuration. */}
    }
    static Bundle point(Bundle config,String provider) {
        if(config==null)return null;
        Bundle sources=config.getBundle("sourceFixes");String key=ReplayPolicy.sourceKey(provider,sources==null?null:sources.keySet());
        Bundle point=key==null?null:sources.getBundle(key);
        return point!=null&&SessionPolicy.coordinatesValid(point.getDouble("lat"),point.getDouble("lon"),point.getFloat("accuracy"))?point:config;
    }
}
