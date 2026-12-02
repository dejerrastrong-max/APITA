package com.apita.alerta;

import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import android.telephony.SmsManager;
import java.util.*;
import org.json.*;

public class ApitaTrackingService extends Service implements LocationListener {
 public static final String ACTION_START="com.apita.alerta.START", ACTION_STOP="com.apita.alerta.STOP";
 private static final String CHANNEL="apita_tracking_channel";
 private LocationManager lm; private double destLat,destLng; private long arrivalAt=0;
 private final ArrayList<String> contacts=new ArrayList<>(); private PowerManager.WakeLock wakeLock;
 private android.content.SharedPreferences prefs;
 @Override public void onCreate(){super.onCreate();prefs=getSharedPreferences("apita_tracking",0);lm=(LocationManager)getSystemService(LOCATION_SERVICE);createChannel();}
 private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"APITA ALERTA",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
 private Notification notification(String text){return new Notification.Builder(this,CHANNEL).setContentTitle("APITA ALERTA").setContentText(text).setSmallIcon(android.R.drawable.ic_dialog_info).setOngoing(true).build();}
 @Override public int onStartCommand(Intent intent,int flags,int id){
   if(intent!=null&&ACTION_STOP.equals(intent.getAction())){stopSafely();return START_NOT_STICKY;}
   if(intent!=null&&ACTION_START.equals(intent.getAction())){
     destLat=intent.getDoubleExtra("destinationLat",0);destLng=intent.getDoubleExtra("destinationLng",0);
     contacts.clear();try{JSONArray a=new JSONArray(intent.getStringExtra("contacts"));for(int n=0;n<a.length();n++)contacts.add(a.getString(n));}catch(Exception ignored){}
     prefs.edit().putString("state","monitoring").putLong("arrivalAt",0).putString("contacts",new JSONArray(contacts).toString()).putString("lastLocation","").putString("dest",destLat+","+destLng).apply();
     arrivalAt=0;
   } else if(intent==null){String[] d=prefs.getString("dest","0,0").split(",");try{destLat=Double.parseDouble(d[0]);destLng=Double.parseDouble(d[1]);JSONArray a=new JSONArray(prefs.getString("contacts","[]"));for(int n=0;n<a.length();n++)contacts.add(a.getString(n));arrivalAt=prefs.getLong("arrivalAt",0);}catch(Exception ignored){}}
   startForeground(4101,notification("Monitorização de viagem ativa"));
   acquireWakeLock();
   try{lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,3000,5,this);}catch(SecurityException e){stopSafely();}
   return START_STICKY;
 }
 private void acquireWakeLock(){try{PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);wakeLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ApitaAlerta:Tracking");wakeLock.acquire(10*60*60*1000L);}catch(Exception ignored){}}
 @Override public void onLocationChanged(Location l){
   prefs.edit().putString("lastLocation",l.getLatitude()+","+l.getLongitude()+","+System.currentTimeMillis()).apply();
   float[] out=new float[1];Location.distanceBetween(l.getLatitude(),l.getLongitude(),destLat,destLng,out);
   if(arrivalAt==0 && out[0]<=35 && l.getAccuracy()<=40){
     arrivalAt=System.currentTimeMillis();prefs.edit().putLong("arrivalAt",arrivalAt).putString("state","arrival_countdown").apply();
     ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(4101,notification("Chegada detetada: tens 5 minutos para terminar"));
   }
   if(arrivalAt>0 && System.currentTimeMillis()-arrivalAt>=300000){sendEmergencySms();stopSelf();}
 }
 private void sendEmergencySms(){
   String loc=prefs.getString("lastLocation","");String[] p=loc.split(",");
   String link="Localização indisponível";if(p.length>=2)link="https://maps.google.com/?q="+p[0]+","+p[1];
   String body="ALERTA APITA: o motorista não terminou a monitorização 5 minutos após a chegada. Última localização: "+link;
   try{SmsManager sm=SmsManager.getDefault();ArrayList<String> parts=sm.divideMessage(body);for(String n:contacts)sm.sendMultipartTextMessage(n,null,parts,null,null);prefs.edit().putString("state","alert_sent").apply();}
   catch(Exception e){prefs.edit().putString("state","sms_error").apply();}
 }
 private void stopSafely(){prefs.edit().putString("state","stopped").putLong("arrivalAt",0).apply();stopSelf();}
 @Override public void onDestroy(){try{lm.removeUpdates(this);}catch(Exception ignored){}if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
 @SuppressWarnings("deprecation") @Override public void onStatusChanged(String p,int s,Bundle b){}
 @Override public void onProviderEnabled(String p){}
 @Override public void onProviderDisabled(String p){}
}
