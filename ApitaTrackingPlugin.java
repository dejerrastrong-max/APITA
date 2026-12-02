package com.apita.alerta;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.content.ContextCompat;
import com.getcapacitor.*;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(name = "ApitaTracking", permissions = {
 @Permission(alias = "location", strings = {Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}),
 @Permission(alias = "sms", strings = {Manifest.permission.SEND_SMS})
})
public class ApitaTrackingPlugin extends Plugin {
 @PluginMethod public void requestPermissions(PluginCall call) {
   requestAllPermissions(call, "permissionsResult");
 }
 @PermissionCallback private void permissionsResult(PluginCall call) {
   JSObject r = new JSObject();
   r.put("location", getPermissionState("location") == PermissionState.GRANTED);
   r.put("sms", getPermissionState("sms") == PermissionState.GRANTED);
   call.resolve(r);
 }
 @PluginMethod public void start(PluginCall call) {
   if (ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
       ContextCompat.checkSelfPermission(getContext(), Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
     call.reject("Permissão de localização não concedida."); return;
   }
   Intent i = new Intent(getContext(), ApitaTrackingService.class);
   i.setAction(ApitaTrackingService.ACTION_START);
   i.putExtra("destinationLat", call.getDouble("destinationLat", 0.0));
   i.putExtra("destinationLng", call.getDouble("destinationLng", 0.0));
   i.putExtra("contacts", call.getArray("contacts", new JSArray()).toString());
   if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getContext().startForegroundService(i); else getContext().startService(i);
   call.resolve();
 }
 @PluginMethod public void stop(PluginCall call) {
   Intent i=new Intent(getContext(),ApitaTrackingService.class); i.setAction(ApitaTrackingService.ACTION_STOP);
   getContext().startService(i); call.resolve();
 }
 @PluginMethod public void getStatus(PluginCall call) {
   android.content.SharedPreferences p=getContext().getSharedPreferences("apita_tracking",0);
   JSObject r=new JSObject(); r.put("state",p.getString("state","stopped")); call.resolve(r);
 }
}
