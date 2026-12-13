package dev.pengdeng.locationlab;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/** app_process entry point. Root access is used only to stream Feishu external logs and private apm6 logs. */
public final class RootLogExport {
    private int entries;
    private long total;
    private final DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
    public static void main(String[] args){
        try{
            if(android.os.Process.myUid()!=0||args.length!=1||!args[0].matches("[0-9]{1,5}"))throw new IOException();
            int user=Integer.parseInt(args[0]);
            RootLogExport exporter=new RootLogExport();exporter.out.writeInt(RootLogProtocol.MAGIC);
            boolean external=exporter.root(FeishuLogPaths.external(user),"external");
            boolean internal=exporter.root(FeishuLogPaths.internal(user),"internal/apm6");
            exporter.state("external",external);exporter.state("internal/apm6",internal);
            exporter.out.writeByte(0);exporter.out.flush();
        }catch(Throwable error){System.err.println("Root log export incomplete");System.exit(1);}
    }
    private void state(String path,boolean readable)throws IOException{out.writeByte(2);out.writeUTF(path);out.writeBoolean(readable);}
    private boolean root(String[] candidates,String label)throws IOException {
        for(String candidate:candidates){File root=new File(candidate).getCanonicalFile();if(!root.isDirectory())continue;
            walk(root,root.getPath(),label,0);return true;}return false;
    }
    private void walk(File dir,String root,String label,int depth)throws IOException {
        if(depth>32||++entries>10000)throw new IOException();
        File[] children=dir.listFiles();if(children==null)throw new IOException();
        for(File child:children){
            if(!child.getAbsolutePath().equals(child.getCanonicalPath()))continue;
            String path=child.getCanonicalPath();if(!path.startsWith(root+File.separator))throw new IOException();
            if(child.isDirectory())walk(child,root,label,depth+1);
            else{
                if(++entries>10000)throw new IOException();
                if(!child.isFile()||!AttendanceLogDecoder.supported(child.getName()))continue;
                long size=child.length();total+=size;
                if(size>RootLogProtocol.MAX_FILE||total>64L*1024*1024)throw new IOException();
                // Preserve source root, parent scope and file format on the wire.
                String relative=label+"/"+path.substring(root.length()+1);
                out.writeByte(1);out.writeUTF(relative);out.writeInt((int)size);
                try(FileInputStream in=new FileInputStream(child)){
                    byte[] buffer=new byte[8192];long left=size;
                    while(left>0){int n=in.read(buffer,0,(int)Math.min(left,buffer.length));if(n<0)throw new IOException();out.write(buffer,0,n);left-=n;}
                    if(in.read()!=-1)throw new IOException();
                }
            }
        }
    }
}

