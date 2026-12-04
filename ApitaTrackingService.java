
package com.apita.alerta;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.telephony.SmsManager;

import org.json.JSONArray;

import java.util.ArrayList;

public class ApitaTrackingService extends Service implements LocationListener {

    public static final String ACTION_START =
            "com.apita.alerta.START";

    public static final String ACTION_STOP =
            "com.apita.alerta.STOP";

    private static final String CHANNEL =
            "apita_tracking_channel";

    private static final int NOTIFICATION_ID = 4101;

    private LocationManager lm;
    private PowerManager.WakeLock wakeLock;
    private SharedPreferences prefs;

    private double destLat;
    private double destLng;

    private long arrivalAt = 0;

    private final ArrayList<String> contacts =
            new ArrayList<>();

    private boolean tracking = false;

    @Override
    public void onCreate() {
        super.onCreate();

        prefs = getSharedPreferences(
                "apita_tracking",
                MODE_PRIVATE
        );

        lm = (LocationManager)
                getSystemService(LOCATION_SERVICE);

        createChannel();
    }

    private void createChannel() {

        if (Build.VERSION.SDK_INT >= 26) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL,
                            "APITA ALERTA",
                            NotificationManager.IMPORTANCE_LOW
                    );

            channel.setDescription(
                    "Monitorização de segurança das viagens"
            );

            channel.setShowBadge(false);

            NotificationManager manager =
                    (NotificationManager)
                            getSystemService(NOTIFICATION_SERVICE);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification notification(String message) {

        Notification.Builder builder;

        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }

        return builder
                .setContentTitle("APITA ALERTA")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void updateNotification(String message) {

        NotificationManager manager =
                (NotificationManager)
                        getSystemService(NOTIFICATION_SERVICE);

        manager.notify(
                NOTIFICATION_ID,
                notification(message)
        );
    }

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId
    ) {

        if (intent != null &&
                ACTION_STOP.equals(intent.getAction())) {

            stopSafely();

            return START_NOT_STICKY;
        }

        try {

            // Iniciar primeiro como serviço em primeiro plano.
            startForeground(
                    NOTIFICATION_ID,
                    notification("A preparar monitorização GPS...")
            );

            if (intent != null &&
                    ACTION_START.equals(intent.getAction())) {

                if (!loadNewTrip(intent)) {
                    stopSafely();
                    return START_NOT_STICKY;
                }

            } else {

                // Recuperar os dados se o Android reiniciar o serviço.
                if (!restoreTrip()) {
                    stopSafely();
                    return START_NOT_STICKY;
                }
            }

            if (!hasLocationPermission()) {

                prefs.edit()
                        .putString("state", "permission_error")
                        .apply();

                stopSafely();

                return START_NOT_STICKY;
            }

            startLocationMonitoring();

            acquireWakeLock();

            tracking = true;

            updateNotification(
                    "Monitorização de viagem ativa"
            );

            return START_STICKY;

        } catch (Exception e) {

            prefs.edit()
                    .putString("state", "service_error")
                    .apply();

            stopSafely();

            return START_NOT_STICKY;
        }
    }

    private boolean loadNewTrip(Intent intent) {

        destLat = intent.getDoubleExtra(
                "destinationLat",
                0
        );

        destLng = intent.getDoubleExtra(
                "destinationLng",
                0
        );

        if (!validCoordinates(destLat, destLng)) {
            return false;
        }

        contacts.clear();

        try {

            String json = intent.getStringExtra("contacts");

            JSONArray array = new JSONArray(
                    json == null ? "[]" : json
            );

            for (int i = 0; i < array.length(); i++) {

                String number = array.getString(i).trim();

                if (!number.isEmpty()) {
                    contacts.add(number);
                }
            }

        } catch (Exception ignored) {
        }

        arrivalAt = 0;

        prefs.edit()
                .putString("state", "monitoring")
                .putLong("arrivalAt", 0)
                .putString(
                        "contacts",
                        new JSONArray(contacts).toString()
                )
                .putString(
                        "lastLocation",
                        ""
                )
                .putString(
                        "dest",
                        destLat + "," + destLng
                )
                .apply();

        return true;
    }

    private boolean restoreTrip() {

        String state = prefs.getString("state", "stopped");

        if (!"monitoring".equals(state) &&
                !"arrival_countdown".equals(state)) {

            return false;
        }

        try {

            String[] destination = prefs
                    .getString("dest", "")
                    .split(",");

            if (destination.length != 2) {
                return false;
            }

            destLat = Double.parseDouble(destination[0]);
            destLng = Double.parseDouble(destination[1]);

            if (!validCoordinates(destLat, destLng)) {
                return false;
            }

            contacts.clear();

            JSONArray array = new JSONArray(
                    prefs.getString("contacts", "[]")
            );

            for (int i = 0; i < array.length(); i++) {
                contacts.add(array.getString(i));
            }

            arrivalAt = prefs.getLong("arrivalAt", 0);

            return true;

        } catch (Exception e) {

            return false;
        }
    }

    private boolean validCoordinates(
            double latitude,
            double longitude
    ) {

        return Double.isFinite(latitude)
                && Double.isFinite(longitude)
                && latitude >= -90
                && latitude <= 90
                && longitude >= -180
                && longitude <= 180
                && !(latitude == 0 && longitude == 0);
    }

    private boolean hasLocationPermission() {

        if (Build.VERSION.SDK_INT >= 23) {

            return checkSelfPermission(
                    android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
                    ||
                    checkSelfPermission(
                            android.Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED;
        }

        return true;
    }

    private boolean hasSmsPermission() {

        if (Build.VERSION.SDK_INT >= 23) {

            return checkSelfPermission(
                    android.Manifest.permission.SEND_SMS
            ) == PackageManager.PERMISSION_GRANTED;
        }

        return true;
    }

    private void startLocationMonitoring() {

        if (lm == null) {
            throw new IllegalStateException(
                    "GPS indisponível"
            );
        }

        if (!hasLocationPermission()) {
            throw new SecurityException(
                    "Permissão GPS recusada"
            );
        }

        try {

            lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    3000,
                    5,
                    this
            );

        } catch (SecurityException e) {

            throw e;

        } catch (Exception e) {

            throw new IllegalStateException(
                    "Não foi possível iniciar o GPS"
            );
        }
    }

    private void acquireWakeLock() {

        try {

            PowerManager pm = (PowerManager)
                    getSystemService(POWER_SERVICE);

            if (pm == null) {
                return;
            }

            if (wakeLock == null) {

                wakeLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "ApitaAlerta:Tracking"
                );

                wakeLock.setReferenceCounted(false);
            }

            if (!wakeLock.isHeld()) {

                wakeLock.acquire(
                        12 * 60 * 60 * 1000L
                );
            }

        } catch (Exception ignored) {
        }
    }

    @Override
    public void onLocationChanged(Location location) {

        if (!tracking || location == null) {
            return;
        }

        double latitude = location.getLatitude();
        double longitude = location.getLongitude();

        if (!validCoordinates(latitude, longitude)) {
            return;
        }

        long now = System.currentTimeMillis();

        prefs.edit()
                .putString(
                        "lastLocation",
                        latitude + "," +
                        longitude + "," +
                        now
                )
                .apply();

        // Renovar o WakeLock caso esteja próximo de expirar.
        if (wakeLock == null || !wakeLock.isHeld()) {
            acquireWakeLock();
        }

        float[] distance = new float[1];

        Location.distanceBetween(
                latitude,
                longitude,
                destLat,
                destLng,
                distance
        );

        float accuracy = location.hasAccuracy()
                ? location.getAccuracy()
                : Float.MAX_VALUE;

        // Detetar chegada ao destino.
        if (arrivalAt == 0 &&
                distance[0] <= 35 &&
                accuracy <= 40) {

            arrivalAt = now;

            prefs.edit()
                    .putLong("arrivalAt", arrivalAt)
                    .putString(
                            "state",
                            "arrival_countdown"
                    )
                    .apply();

            updateNotification(
                    "Chegada detetada: tens 5 minutos para terminar"
            );

            return;
        }

        // Cancelar a contagem se o motorista sair da zona
        // de chegada antes de terminar a monitorização.
        if (arrivalAt > 0 &&
                distance[0] > 100) {

            arrivalAt = 0;

            prefs.edit()
                    .putLong("arrivalAt", 0)
                    .putString("state", "monitoring")
                    .apply();

            updateNotification(
                    "Viagem em movimento: monitorização ativa"
            );

            return;
        }

        // Enviar alerta após 5 minutos.
        if (arrivalAt > 0 &&
                now - arrivalAt >= 300000L) {

            sendEmergencySms();
        }
    }

    private void sendEmergencySms() {

        // Impedir alertas duplicados.
        String state = prefs.getString("state", "");

        if ("alert_sent".equals(state) ||
                "alert_sending".equals(state) ||
                "sms_error".equals(state)) {

            stopSelf();
            return;
        }

        if (!hasSmsPermission()) {

            prefs.edit()
                    .putString("state", "sms_permission_error")
                    .apply();

            stopSafely();

            return;
        }

        if (contacts.isEmpty()) {

            prefs.edit()
                    .putString("state", "sms_error")
                    .apply();

            stopSafely();

            return;
        }

        // Guardar antes do envio para evitar repetição.
        prefs.edit()
                .putString("state", "alert_sending")
                .apply();

        String lastLocation = prefs.getString(
                "lastLocation",
                ""
        );

        String[] position = lastLocation.split(",");

        String mapLink = "Localização indisponível";

        if (position.length >= 2) {

            mapLink =
                    "https://maps.google.com/?q=" +
                    position[0] + "," +
                    position[1];
        }

        String message =
                "ALERTA APITA: o motorista não terminou " +
                "a monitorização 5 minutos após a chegada. " +
                "Última localização: " + mapLink;

        try {

            SmsManager smsManager;

            if (Build.VERSION.SDK_INT >= 23) {
                smsManager = getSystemService(SmsManager.class);
            } else {
                smsManager = SmsManager.getDefault();
            }

            if (smsManager == null) {
                throw new IllegalStateException(
                        "SMS indisponível"
                );
            }

            ArrayList<String> parts =
                    smsManager.divideMessage(message);

            for (String number : contacts) {

                if (!number.trim().isEmpty()) {

                    smsManager.sendMultipartTextMessage(
                            number,
                            null,
                            parts,
                            null,
                            null
                    );
                }
            }

            prefs.edit()
                    .putString("state", "alert_sent")
                    .apply();

            updateNotification(
                    "Alerta de emergência enviado"
            );

        } catch (Exception e) {

            prefs.edit()
                    .putString("state", "sms_error")
                    .apply();
        }

        stopSelf();
    }

    private void stopSafely() {

        tracking = false;

        arrivalAt = 0;

        prefs.edit()
                .putString("state", "stopped")
                .putLong("arrivalAt", 0)
                .apply();

        stopSelf();
    }

    @Override
    public void onDestroy() {

        tracking = false;

        try {

            if (lm != null) {
                lm.removeUpdates(this);
            }

        } catch (Exception ignored) {
        }

        try {

            if (wakeLock != null &&
                    wakeLock.isHeld()) {

                wakeLock.release();
            }

        } catch (Exception ignored) {
        }

        stopForeground(true);

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onStatusChanged(
            String provider,
            int status,
            Bundle extras
    ) {
    }

    @Override
    public void onProviderEnabled(String provider) {
        updateNotification(
                "GPS ativo: monitorização em funcionamento"
        );
    }

    @Override
    public void onProviderDisabled(String provider) {
        updateNotification(
                "Atenção: GPS desativado no telemóvel"
        );
    }
}
