package com.apita.alerta;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;
import org.json.JSONArray;

@CapacitorPlugin(
    name = "ApitaTracking",
    permissions = {
        @Permission(alias = "location", strings = {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}),
        @Permission(alias = "sms", strings = {Manifest.permission.SEND_SMS}),
        @Permission(alias = "notifications", strings = {Manifest.permission.POST_NOTIFICATIONS})
    }
)
public class ApitaTrackingPlugin extends Plugin {
    @PluginMethod
    public void requestPermissions(PluginCall call) {
        requestAllPermissions(call, "permissionsCallback");
    }

    @PermissionCallback
    private void permissionsCallback(PluginCall call) {
        JSObject result = new JSObject();
        result.put("location", getPermissionState("location") == PermissionState.GRANTED);
        result.put("sms", getPermissionState("sms") == PermissionState.GRANTED);
        result.put("notifications", getPermissionState("notifications") == PermissionState.GRANTED);
        call.resolve(result);
    }

    @PluginMethod
    public void start(PluginCall call) {
        if (getPermissionState("location") != PermissionState.GRANTED) {
            call.reject("Permissão de localização não concedida."); return;
        }
        if (getPermissionState("sms") != PermissionState.GRANTED) {
            call.reject("Permissão de envio de SMS não concedida."); return;
        }
        double lat = call.getDouble("destinationLat", Double.NaN);
        double lon = call.getDouble("destinationLon", Double.NaN);
        String name = call.getString("destinationName", "Destino");
        int radius = call.getInt("arrivalRadiusMeters", 35);
        JSArray jsContacts = call.getArray("contacts");
        if (Double.isNaN(lat) || Double.isNaN(lon) || jsContacts == null || jsContacts.length() == 0) {
            call.reject("Destino e contactos são obrigatórios."); return;
        }
        JSONArray contacts = new JSONArray();
        try {
            for (int i = 0; i < jsContacts.length(); i++) contacts.put(jsContacts.getString(i));
        } catch (Exception e) { call.reject("Lista de contactos inválida.", e); return; }
        Intent intent = new Intent(getContext(), ApitaTrackingService.class);
        intent.setAction(ApitaTrackingService.ACTION_START);
        intent.putExtra("destinationLat", lat);
        intent.putExtra("destinationLon", lon);
        intent.putExtra("destinationName", name);
        intent.putExtra("arrivalRadiusMeters", radius);
        intent.putExtra("contacts", contacts.toString());
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getContext().startForegroundService(intent);
            else getContext().startService(intent);
            call.resolve();
        } catch (Exception e) { call.reject("Não foi possível iniciar o serviço Android: " + e.getMessage(), e); }
    }

    @PluginMethod
    public void stop(PluginCall call) {
        Intent intent = new Intent(getContext(), ApitaTrackingService.class);
        intent.setAction(ApitaTrackingService.ACTION_STOP);
        getContext().startService(intent);
        call.resolve();
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        android.content.SharedPreferences p = getContext().getSharedPreferences("apita_tracking", 0);
        JSObject ret = new JSObject();
        String state = p.getString("state", "stopped");
        ret.put("state", state);
        ret.put("message", p.getString("message", "Serviço Android parado."));
        long arrival = p.getLong("arrivalAt", 0L);
        if ("arrival_countdown".equals(state) && arrival > 0) {
            long remaining = Math.max(0, 300 - ((System.currentTimeMillis() - arrival) / 1000));
            ret.put("remainingSeconds", remaining);
        } else ret.put("remainingSeconds", 0);
        call.resolve(ret);
    }
}