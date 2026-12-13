package dev.pengdeng.locationlab;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/** Bounded framed root-helper output; partial exports are never accepted. */
final class RootLogProtocol {
    static final int MAGIC=0x4c4c5231, MAX_FILE=8*1024*1024;
    static LocalRiskLogReader.Analysis read(InputStream source)throws IOException {
        DataInputStream in=new DataInputStream(source);
        if(in.readInt()!=MAGIC)throw new IOException("Root 日志协议无效");
        LocalRiskLogReader reader=new LocalRiskLogReader();
        long total=0;int count=0;Set<String> paths=new HashSet<>();
        for(;;){
            int tag=in.readUnsignedByte();
            if(tag==0){if(in.read()!=-1)throw new IOException("Root 日志尾部无效");return reader.analyze();}
            if(tag==2){String root=in.readUTF();if(!root.equals("external")&&!root.equals("internal/apm6"))throw new IOException("Root 来源无效");reader.sourceStatus(root,in.readBoolean()?"目录可读；文件统计见明细":"目录不存在或无权限");if(++count>10000)throw new IOException("Root 来源超限");continue;}
            if(tag!=1||++count>10000)throw new IOException("Root 日志条目超限或无效");
            String path=in.readUTF();
            if(path.isEmpty()||path.startsWith("/")||path.indexOf('\\')>=0||path.indexOf('\0')>=0
                    ||!AttendanceLogDecoder.supported(path)||!paths.add(path))throw new IOException("Root 日志路径无效");
            for(String part:path.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))throw new IOException("Root 日志路径无效");
            int size=in.readInt();total+=size;
            if(size<0||size>MAX_FILE||total>64L*1024*1024)throw new IOException("Root 日志大小超限");
            byte[] bytes=new byte[size];in.readFully(bytes);
            int slash=path.lastIndexOf('/');
            reader.addText(new java.io.ByteArrayInputStream(bytes),(slash<0?"text":path.substring(0,slash))+"|file="+path);
        }
    }
}

