package dev.pengdeng.locationlab;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class RootLogProtocolTest {
    private static int checks;
    private static void check(boolean ok){checks++;if(!ok)throw new AssertionError("check "+checks);}
    private static byte[] export(String path,byte[] content,boolean end)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(RootLogProtocol.MAGIC);out.writeByte(1);out.writeUTF(path);out.writeInt(content.length);out.write(content);if(end)out.writeByte(0);return bytes.toByteArray();
    }
    private static void rejects(byte[] data)throws Exception{
        try{RootLogProtocol.read(new ByteArrayInputStream(data));throw new AssertionError("accepted bad export");}catch(IOException expected){checks++;}
    }
    public static void main(String[] args)throws Exception{
        byte[] record=("{\"event\":\"punch_fail\",\"timestamp\":1,\"sessionId\":\"s\",\"logId\":\"a\",\"data\":{\"punchContext\":{\"nodeKey\":\"server_clock_in\",\"serverApiCode\":20006}}}").getBytes(StandardCharsets.UTF_8);
        LocalRiskLogReader.Analysis a=RootLogProtocol.read(new ByteArrayInputStream(export("logs/a.txt",record,true)));
        check(a.records==1);check(a.punches.size()==1);check(a.punches.get(0).code==20006);
        rejects(export("logs/a.txt",record,false));
        rejects(export("../a.txt",record,true));rejects(export("/a.txt",record,true));rejects(export("a//b.txt",record,true));rejects(export("a\\b.txt",record,true));rejects(export("a.db",record,true));
        byte[] valid=export("a.txt",record,true);rejects(java.util.Arrays.copyOf(valid,valid.length+1));valid[0]=0;rejects(valid);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        out.writeInt(RootLogProtocol.MAGIC);out.writeByte(1);out.writeUTF("a.txt");out.writeInt(RootLogProtocol.MAX_FILE+1);rejects(bytes.toByteArray());
        bytes.reset();out.writeInt(RootLogProtocol.MAGIC);out.writeByte(0);check(RootLogProtocol.read(new ByteArrayInputStream(bytes.toByteArray())).records==0);
        if(args.length==1){
            bytes.reset();out.writeInt(RootLogProtocol.MAGIC);
            try(ZipInputStream zip=new ZipInputStream(Files.newInputStream(Paths.get(args[0])))){
                ZipEntry entry;while((entry=zip.getNextEntry())!=null){
                    if(!entry.isDirectory()&&entry.getName().endsWith(".txt")){
                        ByteArrayOutputStream file=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
                        while((n=zip.read(buffer))!=-1)file.write(buffer,0,n);
                        out.writeByte(1);out.writeUTF(entry.getName());out.writeInt(file.size());out.write(file.toByteArray());
                    }zip.closeEntry();
                }
            }
            out.writeByte(0);a=RootLogProtocol.read(new ByteArrayInputStream(bytes.toByteArray()));
            check(a.records==465);check(a.report.risks.size()==2);check(a.punches.size()==22);
        }
        System.out.println("RootLogProtocolTest: "+checks+" checks passed (framing and fixtures; no live su)");
    }
}
