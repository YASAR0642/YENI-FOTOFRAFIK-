package com.ktd.analyzer.data;
/** Shared LIVE model and Crow status snapshot; magnetic strength is not physical distance. */
public final class CrowLiveModel {
 private CrowLiveModel(){}
 public static float depth(float z,float ref){float d=Math.abs(z-ref);return Float.isFinite(d)&&d>=15f?80f/d:Float.NaN;}
 public static SensorFrame parse(String line){
  if(line==null||!line.startsWith("KTD_LIVE,"))return null;
  String[] p=line.split(",",-1);if(p.length!=6)return null;
  try {float z=Float.parseFloat(p[1]),r=Float.parseFloat(p[2]);int k=Integer.parseInt(p[3]),b=Integer.parseInt(p[4]),a=Integer.parseInt(p[5]);
   if(!Float.isFinite(z)||!Float.isFinite(r)||z<0||z>1023||r<0||r>1023||k< -1||k>2||b<0||b>1||a<0||a>100)return null;
   SensorFrame f=new SensorFrame(z);f.crowLive=true;f.crowReference=r;f.crowClass=k;f.crowBlue=b==1;f.crowAmplitude=a*.01f;return f;
  }catch(NumberFormatException e){return null;}
 }
 public static String label(SensorFrame f){return f.crowClass==2?(f.crowBlue?"BOŞLUK + DEĞERSİZ":"DEĞERSİZ"):f.crowClass==1?(f.crowBlue?"BOŞLUK + DEĞERLİ":"DEĞERLİ"):f.crowBlue?"BOŞLUK":"DOĞAL ZEMİN";}
}
