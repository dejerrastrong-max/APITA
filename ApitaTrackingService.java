package com.apita.alerta;

import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import android.telephony.SmsManager;
import android.Manifest;
import android.content.pm.PackageManager;
import androidx.core.app.NotificationCompat;
import java.util.*;
import org.json.JSONArray;

public class ApitaTrackingService extends Service implements LocationListener {
    public static final String ACTION_START = "com.apita.alerta.START";
    public static final String ACTION_STOP = "com.apita.alerta.STOP";
    private static final String CHANNEL_ID = "apita_security_channel";
    private static final int NOTIFICATION_ID = 7712;
    private LocationManager locationManager;
    private android.os.PowerManager.WakeLock wakeLock;
    private Handler handler;
    private SharedPreferences prefs;
    private double destLat, destLon;
    private int arrivalRadius = 35, nearReadings = 0;
    private String destName = "Destino";
    private ArrayList<String> contacts = new ArrayList<>();
    private boolean active = false, alertSent = false;
    private long arrivalAt = 0L;

    @Override public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        prefs = getSharedPreferences("apita_tracking", MODE_PRIVATE);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        createNotificationChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopMonitoringByDriver(); return START_NOT_STICKY;
        }
        if (intent != null && ACTION_START.equals(intent.getAction())) {
            destLat = intent.getDoubleExtra("destinationLat", Double.NaN);
            destLon = intent.getDoubleExtra("destinationLon", Double.NaN);
            destName = intent.getStringExtra("destinationName");
            arrivalRadius = intent.getIntExtra("arrivalRadiusMeters", 35);
            contacts.clear();
            try {
                JSONArray a = new JSONArray(intent.getStringExtra("contacts"));
                for (int i=0;i<a.length();i++) {
                    String n=a.optString(i,"").replaceAll("[^0-9+]", "");
                    if (n.matches("\\+?[0-9]{7,15}") && !contacts.contains(n)) contacts.add(n);
                }
            } catch (Exception ignored) {}
            if (Double.isNaN(destLat) || Double.isNaN(destLon) || contacts.isEmpty()) {
                stopSelf(); return START_NOT_STICKY;
            }
            prefs.edit().putString("contacts", new JSONArray(contacts).toString())
                .putString("destinationName", destName)
                .putLong("destinationLatBits", Double.doubleToLongBits(destLat))
                .putLong("destinationLonBits", Double.doubleToLongBits(destLon))
                .putInt("arrivalRadiusMeters", arrivalRadius)
                .putLong("arrivalAt", 0L)
                .putString("state", "monitoring").putString("message", "Viagem em monitorização.").apply();
            active=true; alertSent=false; arrivalAt=0L; nearReadings=0;
            startForeground(NOTIFICATION_ID, buildNotification("A acompanhar a viagem"));
            acquireWakeLock();
            beginLocationUpdates();
        } else {
            // Recupera os dados persistidos se o Android recriar o serviço.
            destLat = Double.longBitsToDouble(prefs.getLong("destinationLatBits", Double.doubleToLongBits(Double.NaN)));
            destLon = Double.longBitsToDouble(prefs.getLong("destinationLonBits", Double.doubleToLongBits(Double.NaN)));
            destName = prefs.getString("destinationName", "Destino");
            arrivalRadius = prefs.getInt("arrivalRadiusMeters", 35);
            arrivalAt = prefs.getLong("arrivalAt", 0L);
            contacts.clear();
            try {
                JSONArray saved = new JSONArray(prefs.getString("contacts", "[]"));
                for (int i=0;i<saved.length();i++) contacts.add(saved.optString(i, ""));
            } catch (Exception ignored) {}
            String savedState = prefs.getString("state", "stopped");
            if (intent == null && ("monitoring".equals(savedState) || "arrival_countdown".equals(savedState))
                && !Double.isNaN(destLat) && !Double.isNaN(destLon) && !contacts.isEmpty()) {
                active = true;
                alertSent = false;
                startForeground(NOTIFICATION_ID, buildNotification("A retomar monitorização da viagem"));
                acquireWakeLock();
                beginLocationUpdates();
                if (arrivalAt > 0L) handler.post(countdownCheck);
            } else if (active) {
                startForeground(NOTIFICATION_ID, buildNotification("A acompanhar a viagem"));
                acquireWakeLock();
                beginLocationUpdates();
            }
        }
        return START_STICKY;
    }

    private void beginLocationUpdates() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            updateState("stopped", "Permissão de localização em falta."); stopSelf(); return;
        }
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 2f, this, Looper.getMainLooper());
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 5f, this, Looper.getMainLooper());
        } catch (SecurityException e) { updateState("stopped", "Permissão GPS recusada."); stopSelf(); }
    }

    @Override public void onLocationChanged(Location location) {
        if (!active || alertSent || arrivalAt > 0) return;
        if (location.hasAccuracy() && location.getAccuracy() > 40f) { updateNotification("GPS com precisão baixa; a monitorizar"); return; }
        float[] results = new float[1];
        Location.distanceBetween(location.getLatitude(), location.getLongitude(), destLat, destLon, results);
        if (results[0] <= arrivalRadius) nearReadings++; else nearReadings=0;
        if (nearReadings >= 3) startArrivalCountdown();
    }

    private void startArrivalCountdown() {
        arrivalAt=System.currentTimeMillis();
        acquireWakeLock();
        prefs.edit().putLong("arrivalAt", arrivalAt).putString("state","arrival_countdown")
            .putString("message","Chegada detetada. Tens 5 minutos para terminar a monitorização.").apply();
        updateNotification("Chegada detetada — período de segurança de 5 minutos");
        handler.postDelayed(countdownCheck, 1000L);
    }

    private final Runnable countdownCheck = new Runnable() {
        @Override public void run() {
            if (!active || arrivalAt == 0L || alertSent) return;
            long remaining = 300L - ((System.currentTimeMillis()-arrivalAt)/1000L);
            if (remaining <= 0) sendAutomaticAlerts();
            else {
                updateNotification("Alerta de segurança em " + (remaining/60) + " min " + (remaining%60) + " s");
                handler.postDelayed(this, 1000L);
            }
        }
    };

    private void sendAutomaticAlerts() {
        if (alertSent || !active) return;
        alertSent=true;
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            updateState("alert_sent", "Os 5 minutos terminaram, mas a permissão SMS não está concedida. Nenhum SMS foi enviado.");
            finishService(); return;
        }
        Location last = null;
        try {
            if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                last=locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last==null && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)
                last=locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        } catch (SecurityException ignored) {}
        String message="🚨 APITA ALERTA — EMERGÊNCIA!\nO motorista chegou ao destino, mas não terminou a monitorização no período de segurança. Verifica se está bem.";
        if(last!=null) message += "\nÚltima localização: https://www.google.com/maps?q="+last.getLatitude()+","+last.getLongitude();
        else message += "\nNão foi possível obter a última localização GPS.";
        int sent=0;
        try {
            SmsManager sms = SmsManager.getDefault();
            ArrayList<String> parts = sms.divideMessage(message);
            for(String number:contacts) {
                try {
                    if(parts.size()==1) sms.sendTextMessage(number,null,message,null,null);
                    else sms.sendMultipartTextMessage(number,null,parts,null,null);
                    sent++;
                } catch (Exception ignored) {}
            }
        } catch (Exception e) { updateState("alert_sent", "Falha no envio SMS: "+e.getMessage()); finishService(); return; }
        updateState("alert_sent", "Período de 5 minutos terminado. Pedido de SMS submetido para "+sent+" de "+contacts.size()+" contacto(s). A entrega depende da rede móvel.");
        updateNotification("Alerta de emergência submetido");
        finishService();
    }

    private void stopMonitoringByDriver() {
        active=false; handler.removeCallbacksAndMessages(null);
        try { locationManager.removeUpdates(this); } catch (Exception ignored) {}
        updateState("stopped","Monitorização terminada pelo motorista. Alerta automático cancelado.");
        releaseWakeLock();
        stopForeground(true); stopSelf();
    }

    private void finishService() {
        active=false; handler.removeCallbacksAndMessages(null);
        try { locationManager.removeUpdates(this); } catch (Exception ignored) {}
        releaseWakeLock();
        stopForeground(false); stopSelf();
    }

    private void acquireWakeLock() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)getSystemService(POWER_SERVICE);
            if (pm != null && (wakeLock == null || !wakeLock.isHeld())) {
                wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "ApitaAlerta:TripMonitor");
                wakeLock.acquire(10 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) {}
    }
    private void releaseWakeLock() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) {}
        wakeLock = null;
    }

    private void updateState(String state,String message) {
        prefs.edit().putString("state",state).putString("message",message).apply();
    }
    private Notification buildNotification(String text) {
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent pi = open==null?null:PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this,CHANNEL_ID).setContentTitle("APITA ALERTA")
            .setContentText(text).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW).setContentIntent(pi).build();
    }
    private void updateNotification(String text) {
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID,buildNotification(text));
    }
    private void createNotificationChannel() {
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) {
            NotificationChannel c=new NotificationChannel(CHANNEL_ID,"Proteção de viagem",NotificationManager.IMPORTANCE_LOW);
            c.setDescription("Notificação persistente da monitorização APITA ALERTA");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
    }
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { locationManager.removeUpdates(this); } catch (Exception ignored) {}
        releaseWakeLock();
        super.onDestroy();
    }
    @Override public android.os.IBinder onBind(Intent intent) { return null; }
}