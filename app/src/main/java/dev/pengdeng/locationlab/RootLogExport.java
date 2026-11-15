package dev.pengdeng.locationlab;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Locale;

/** app_process entry point. Root access is used only to stream Feishu external TXT logs. */
public final class RootLogExport {
    private int entries;
    private long total;
    private final DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
    public static void main(String[] args){
        try{
            if(android.os.Process.myUid()!=0||args.length!=1||!args[0].matches("[0-9]{1,5}"))throw new IOException();
            File root=new File("/data/media/"+args[0]+"/Android/data/com.ss.android.lark");
            if(!root.isDirectory())root=new File("/storage/emulated/"+args[0]+"/Android/data/com.ss.android.lark");
            RootLogExport exporter=new RootLogExport();exporter.out.writeInt(RootLogProtocol.MAGIC);
            exporter.walk(root,root.getCanonicalPath(),0);
            exporter.out.writeByte(0);exporter.out.flush();
        }catch(Throwable error){System.err.println("Root log export incomplete");System.exit(1);}
    }
    private void walk(File dir,String root,int depth)throws IOException {
        if(depth>32||++entries>10000)throw new IOException();
        File[] children=dir.listFiles();if(children==null)throw new IOException();
        for(File child:children){
            if(!child.getAbsolutePath().equals(child.getCanonicalPath()))continue;
            String path=child.getCanonicalPath();if(!path.startsWith(root+File.separator))throw new IOException();
            if(child.isDirectory())walk(child,root,depth+1);
            else{
                if(++entries>10000)throw new IOException();
                if(!child.isFile()||!child.getName().toLowerCase(Locale.ROOT).endsWith(".txt"))continue;
                long size=child.length();total+=size;
                if(size>RootLogProtocol.MAX_FILE||total>64L*1024*1024)throw new IOException();
                // Keep original parent scope, normalize extension only for the wire validator.
                String relative=path.substring(root.length()+1);
                relative=relative.substring(0,relative.length()-4)+".txt";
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
