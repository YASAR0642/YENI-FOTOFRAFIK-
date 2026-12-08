package com.ktd.analyzer.bluetooth;

import com.ktd.analyzer.data.CsvUtil;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** CrowPanel record transfer; never emits a SensorFrame. */
public final class DeviceRecordReceiver {
    public interface Link { boolean send(String line); void saved(String name); void failed(String reason); }
    private final File dir;
    private final Link link;
    private final ScheduledExecutorService timer;
    private ScheduledFuture<?> expiry;
    private String id,name;
    private boolean hasMeta, readingMeta;
    private ByteArrayOutputStream data,meta;
    private int total=-1;
    private static final int MAX=2*1024*1024;
    public DeviceRecordReceiver(File dir, Link link, ScheduledExecutorService timer){this.dir=dir;this.link=link;this.timer=timer;}
    private static byte[] unhex(String s)throws IOException{
        if((s.length()&1)!=0)throw new IOException("Hex uzunluğu");
        byte[] b=new byte[s.length()/2];for(int i=0;i<b.length;i++){int a=Character.digit(s.charAt(i*2),16),c=Character.digit(s.charAt(i*2+1),16);if(a<0||c<0)throw new IOException("Hex verisi");b[i]=(byte)(16*a+c);}return b;
    }
    private static String hex(String s){StringBuilder b=new StringBuilder();for(byte v:s.getBytes(StandardCharsets.UTF_8))b.append(String.format(Locale.ROOT,"%02X",v&255));return b.toString();}
    private void arm(){if(expiry!=null)expiry.cancel(false);expiry=timer.schedule(()->{synchronized(this){if(id!=null)fail("Aktarım zaman aşımı");}},15,TimeUnit.SECONDS);}
    private void request()throws IOException{arm();int offset=(readingMeta?meta:data).size();if(!link.send("KTD_FILE GET "+hex(name+(readingMeta?".meta":""))+" "+offset+"\n"))throw new IOException("Bluetooth bağlantısı");}
    private void clear(){if(expiry!=null)expiry.cancel(false);expiry=null;id=null;name=null;data=null;meta=null;total=-1;}
    public synchronized void disconnect(){if(id!=null){clear();link.failed("Bağlantı kesildi");}}
    private void fail(String message){String token=id;clear();if(token!=null)link.send("KTD_FILE ACK "+token+" ERR\n");link.failed(message);}
    public synchronized boolean accept(String line){
        if(!line.startsWith("KTD_FILE,"))return false;
        try{
            String[] f=line.split(",",-1);
            if(f.length==5&&f[1].equals("OFFER")){
                if(!f[2].matches("[0-9]{1,10}"))throw new IOException("Aktarım kimliği");
                if(id!=null){link.send("KTD_FILE ACK "+f[2]+" ERR\n");return true;}
                id=f[2];name=new String(unhex(f[4]),StandardCharsets.UTF_8);
                if(!name.toLowerCase(Locale.ROOT).endsWith(".ktd3d")||name.contains("..")||name.contains("/")||name.contains("\\")||name.contains(":"))throw new IOException("Dosya adı geçersiz");
                if(!f[3].equals("0")&&!f[3].equals("1"))throw new IOException("Meta bilgisi");
                hasMeta=f[3].equals("1");readingMeta=false;data=new ByteArrayOutputStream();meta=new ByteArrayOutputStream();total=-1;request();
            }else if(id!=null&&f.length==5&&f[1].equals("DATA")){
                ByteArrayOutputStream out=readingMeta?meta:data;
                int offset=Integer.parseInt(f[2]),size=Integer.parseInt(f[3]);byte[] bytes=unhex(f[4]);
                if(size<1||size>(readingMeta?4096:MAX)||offset!=out.size()||(total!=-1&&total!=size)||bytes.length<1||bytes.length>48||offset+bytes.length>size)throw new IOException("Eksik veya sırasız dosya paketi");
                total=size;out.write(bytes);
                if(out.size()<total)request();
                else if(!readingMeta&&hasMeta){readingMeta=true;total=-1;request();}
                else {String saved=save();String token=id;clear();link.send("KTD_FILE ACK "+token+" OK\n");link.saved(saved);}
            }else if(id!=null&&f.length>=3&&f[1].equals("ERR"))fail("Cihaz: "+f[2]);
        }catch(Exception e){fail(e.getMessage()==null?"Aktarım hatası":e.getMessage());}
        return true;
    }
    private static void durable(File f,byte[] bytes)throws IOException{try(FileOutputStream out=new FileOutputStream(f)){out.write(bytes);out.getFD().sync();}}
    private String save()throws Exception{
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Kayıt klasörü açılamadı");
        byte[] original=data.toByteArray(), metadata=meta.toByteArray();
        String[] lines=new String(original,StandardCharsets.UTF_8).split("\\r?\\n");
        if(lines.length<2)throw new IOException("Boş kayıt");
        String header=lines[0].trim();int columns=header.equals("X,Y,Z,C,MV")?5:header.equals("X,Y,Z,C")?4:0;
        if(columns==0)throw new IOException("Kayıt başlığı");
        StringBuilder csv=new StringBuilder("X,Y,Z,C\n");int count=0;
        Set<String> coords=new HashSet<>();
        for(int i=1;i<lines.length;i++){
            String l=lines[i].trim();if(l.isEmpty())continue;String[] a=l.split(",",-1);if(a.length!=columns)throw new IOException("Kayıt sütunları");
            float x=Float.parseFloat(a[0]),y=Float.parseFloat(a[1]),z=Float.parseFloat(a[2]);
            if(!Float.isFinite(x)||!Float.isFinite(y)||!Float.isFinite(z)||x<0||y<0||x>99||y>99||z<0||z>1023)throw new IOException("Ölçüm aralığı");
            if(!coords.add(Math.round(x*100)+":"+Math.round(y*100)))throw new IOException("Tekrarlanan koordinat");
            float c=a[3].equalsIgnoreCase("nan")?Float.NaN:Float.parseFloat(a[3]);
            // Phone native CSV uses centimetres; raw Crow coordinates remain in the original sidecar.
            csv.append(Math.round(x*100)).append(',').append(Math.round(y*100)).append(',').append(a[2]).append(',').append(Float.isFinite(c)?a[3]:"").append('\n');
            if(++count>10000)throw new IOException("Kayıt çok büyük");
        }
        if(count==0)throw new IOException("Ölçüm bulunamadı");
        if(hasMeta){String[] m=new String(metadata,StandardCharsets.UTF_8).trim().split(",",-1);if(m.length!=9||!m[0].equals("KTD3D1"))throw new IOException("Referans dosyası geçersiz");int rows=Integer.parseInt(m[1]),cols=Integer.parseInt(m[2]),step=Integer.parseInt(m[3]);float ref=Float.parseFloat(m[6]);if(rows<1||rows>100||cols<1||cols>100||rows*cols!=count||step<0||step>6||!Float.isFinite(ref)||ref<0||ref>1023)throw new IOException("Referans/ızgara bilgisi geçersiz");}
        String base=CsvUtil.safeBaseName(name.substring(0,name.length()-6));File target=new File(dir,base+".csv");int suffix=2;
        while(target.exists()||new File(target.getPath()+".ktd3d").exists()||new File(target.getPath()+".meta").exists()){if(suffix>9999)throw new IOException("Kayıt adı dolu");target=new File(dir,base+"_"+(suffix++)+".csv");}
        File raw=new File(target.getPath()+".ktd3d"),mf=new File(target.getPath()+".meta"),tmp=File.createTempFile("crow_",".part",dir);boolean done=false;
        try{durable(raw,original);if(hasMeta)durable(mf,metadata);durable(tmp,csv.toString().getBytes(StandardCharsets.UTF_8));if(!tmp.renameTo(target))throw new IOException("Kayıt tamamlanamadı");done=true;return target.getName();}
        finally{if(!done){raw.delete();mf.delete();tmp.delete();}}
    }
}
