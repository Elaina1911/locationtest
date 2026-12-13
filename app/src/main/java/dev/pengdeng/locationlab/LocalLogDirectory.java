package dev.pengdeng.locationlab;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Read-only bounded traversal. No permission workaround, shell, deletion or network. */
final class LocalLogDirectory {
    private int visited;
    private final LocalRiskLogReader reader=new LocalRiskLogReader();
    private void visit(int depth)throws IOException {
        if(depth>32||++visited>10000)throw new IOException("目录过大，请只选择打卡日志目录");
        if(Thread.currentThread().isInterrupted())throw new IOException("读取已取消");
    }
    LocalRiskLogReader.Analysis read(ContentResolver resolver,Uri tree)throws IOException {
        walk(resolver,tree,DocumentsContract.getTreeDocumentId(tree),0);
        return reader.analyze();
    }
    private void walk(ContentResolver resolver,Uri tree,String id,int depth)throws IOException {
        visit(depth);
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        List<String[]> entries=new ArrayList<>();
        try(Cursor cursor=resolver.query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(cursor==null)throw new IOException("目录无法读取");
            while(cursor.moveToNext()){
                if(entries.size()+visited>=10000)throw new IOException("目录过大，请只选择打卡日志目录");
                entries.add(new String[]{cursor.getString(0),cursor.getString(1),cursor.getString(2)});
            }
        }
        for(String[] e:entries){
            if(DocumentsContract.Document.MIME_TYPE_DIR.equals(e[1]))walk(resolver,tree,e[0],depth+1);
            else {visit(depth+1);if(e[2]!=null&&AttendanceLogDecoder.supported(e[2])){
                try(InputStream in=resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,e[0]))){
                    if(in==null)throw new IOException("日志无法读取");reader.addText(in,id+"|file="+e[2]);
                }
            }}
        }
    }
    LocalRiskLogReader.Analysis readFeishu()throws IOException {
        File root=new File(android.os.Environment.getExternalStorageDirectory(),"Android/data/com.ss.android.lark");
        boolean found=false;
        if(root.isDirectory()&&root.canRead()){root=root.getCanonicalFile();files(root,root.getPath(),0);found=true;reader.sourceStatus("external","目录可读");}else reader.sourceStatus("external","目录不存在或无权限");
        boolean privateRead=false;
        int user=android.os.Process.myUid()/100000;
        for(String candidate:FeishuLogPaths.internal(user)){File privateRoot=new File(candidate).getCanonicalFile();
            if(privateRoot.isDirectory()&&privateRoot.canRead()){files(privateRoot,privateRoot.getPath(),0);found=true;privateRead=true;break;}}
        reader.sourceStatus("internal/apm6",privateRead?"目录可读":"目录不存在或无权限");
        if(!found)throw new IOException("未能读取外部日志或私有APM日志");return reader.analyze();
    }
    private void files(File directory,String root,int depth)throws IOException {
        visit(depth);String path=directory.getCanonicalPath();
        if(!path.equals(root)&&!path.startsWith(root+File.separator))throw new IOException("目录范围不符");
        File[] children=directory.listFiles();
        if(children==null)throw new IOException("飞书目录不可读取");
        for(File child:children){
            // Do not follow symlinks or paths leaving this selected tree.
            if(!child.getAbsolutePath().equals(child.getCanonicalPath()))continue;
            if(child.isDirectory())files(child,root,depth+1);
            else {visit(depth+1);if(AttendanceLogDecoder.supported(child.getName()))
                try(InputStream in=new FileInputStream(child)){reader.addText(in,path+"|file="+child.getName());}}
        }
    }
}

