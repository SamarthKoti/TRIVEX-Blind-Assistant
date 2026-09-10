package org.blindassist.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.telephony.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import java.util.*;
import java.util.function.Consumer;

/** Foreground, explicitly requested SOS. No background tracking or implicit transmission. */
public final class SosController implements AutoCloseable {
    private final Context activity;
    private Runnable completed=() -> {};
    private String emergencyRecipient="";
    private final AppPreferences preferences;
    private final Consumer<String> report;
    private final Handler main=new Handler(Looper.getMainLooper());
    private ActivityResultLauncher<String[]> permissions;
    private LocationManager manager;
    private LocationListener listener;
    private String pending="";
    private boolean closed;
    private final String sentAction;
    private final BroadcastReceiver sent=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            if(!closed)finish(getResultCode()==Activity.RESULT_OK ? "Location SMS sent. Delivery is not confirmed." : "Location SMS failed. Check your SIM and mobile service.");
        }
    };
    public SosController(AppCompatActivity activity,AppPreferences preferences,Consumer<String> report) {
        this((Context)activity,preferences,report);
        permissions=activity.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            String action=pending;pending="";
            if(action.equals("emergency")) { beginEmergency();return; }
            if(action.equals("call") && granted(Manifest.permission.CALL_PHONE))call();
            else if(action.equals("location") && granted(Manifest.permission.SEND_SMS) && locationGranted())locate();
            else report.accept("SOS permission was not granted. Nothing was sent.");
        });
    }
    SosController(Context context,AppPreferences preferences,Consumer<String> report) {
        this.activity=context;this.preferences=preferences;this.report=report;
        sentAction=context.getPackageName()+".SOS_SENT."+UUID.randomUUID();
        ContextCompat.registerReceiver(context,sent,new IntentFilter(sentAction),ContextCompat.RECEIVER_NOT_EXPORTED);
    }
    public void requestEmergency() {
        if(closed || !pending.isEmpty())return;
        emergencyRecipient=preferences.contact();
        if(emergencyRecipient.isEmpty()) { report.accept("Save an emergency contact in SOS first.");return; }
        cancel();
        ArrayList<String> missing=new ArrayList<>();
        for(String p:new String[]{Manifest.permission.CALL_PHONE,Manifest.permission.SEND_SMS})if(!granted(p))missing.add(p);
        if(!locationGranted()) { missing.add(Manifest.permission.ACCESS_FINE_LOCATION);missing.add(Manifest.permission.ACCESS_COARSE_LOCATION); }
        if(missing.isEmpty())beginEmergency();
        else { pending="emergency";permissions.launch(missing.toArray(new String[0])); }
    }
    private void beginEmergency() {
        final String recipient=emergencyRecipient;
        if(closed || recipient.isEmpty())return;
        boolean canCall=granted(Manifest.permission.CALL_PHONE);
        if(!locationGranted() || !granted(Manifest.permission.SEND_SMS)) {
            report.accept("Location or SMS permission was not granted. No SMS was sent.");
            if(canCall)call(recipient);
            return;
        }
        ResultReceiver receiver=new ResultReceiver(main) {
            private boolean callStarted;
            @Override protected void onReceiveResult(int code,Bundle data) {
                if(code==1) { if(!callStarted && !closed && granted(Manifest.permission.CALL_PHONE)) { callStarted=true;call(recipient); } }
                else if(!closed && data!=null)report.accept(data.getString("message",""));
            }
        };
        try { ContextCompat.startForegroundService(activity,new Intent(activity,EmergencyLocationService.class)
                .putExtra("recipient",recipient).putExtra("receiver",receiver)); }
        catch(RuntimeException error) { report.accept("Emergency location could not start. No SMS was sent.");if(canCall)call(recipient); }
        if(!canCall)report.accept("Phone permission was not granted. The location SMS will still be attempted.");
    }
    private void finish(String message) { report.accept(message);completed.run(); }
    void locateForEmergency(String recipient,Runnable completed) { this.completed=completed;locate(recipient); }
    private boolean granted(String permission) { return ContextCompat.checkSelfPermission(activity,permission)==PackageManager.PERMISSION_GRANTED; }
    private boolean locationGranted() { return granted(Manifest.permission.ACCESS_FINE_LOCATION)||granted(Manifest.permission.ACCESS_COARSE_LOCATION); }
    public void request(boolean location) {
        if(closed)return;
        if(preferences.contact().isEmpty()) { report.accept("Save an emergency contact in SOS first.");return; }
        cancel();
        if(location) {
            if(!locationGranted() || !granted(Manifest.permission.SEND_SMS)) {
                pending="location";
                ArrayList<String> missing=new ArrayList<>();
                for(String permission:new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.SEND_SMS})
                    if(!granted(permission))missing.add(permission);
                // Precise requests on Android 12+ must include coarse location together.
                if(Build.VERSION.SDK_INT>=31 && missing.contains(Manifest.permission.ACCESS_FINE_LOCATION) && !missing.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
                    missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
                permissions.launch(missing.toArray(new String[0]));
            } else locate();
        } else if(!granted(Manifest.permission.CALL_PHONE)) { pending="call";permissions.launch(new String[]{Manifest.permission.CALL_PHONE}); }
        else call();
    }
    private void call() { call(preferences.contact()); }
    private void call(String recipient) {
        try { activity.startActivity(new Intent(Intent.ACTION_CALL,Uri.fromParts("tel",recipient,null))); }
        catch(SecurityException|ActivityNotFoundException error) { report.accept("Could not start the call. Check phone permissions and calling service."); }
    }
    @SuppressWarnings("MissingPermission")
    private void locate() {
        locate(preferences.contact());
    }
    @SuppressWarnings("MissingPermission")
    private void locate(final String recipient) {
        manager=(LocationManager)activity.getSystemService(Context.LOCATION_SERVICE);
        if(manager==null) { finish("Location service unavailable.");return; }
        report.accept("Finding your location. Say cancel to stop.");
        listener=new LocationListener() {
            @Override public void onLocationChanged(Location value) {
                if(listener!=this || closed)return;
                long age=SystemClock.elapsedRealtimeNanos()-value.getElapsedRealtimeNanos();
                if(age<0 || age>30_000_000_000L || !value.hasAccuracy() || !Float.isFinite(value.getAccuracy()))return;
                cancel();
                String coordinates=String.format(Locale.US,"%.6f,%.6f",value.getLatitude(),value.getLongitude());
                report.accept("Your location is "+coordinates+". Reported accuracy is about "+Math.round(value.getAccuracy())+" metres. Sending it to your saved contact.");
                send(recipient,"TRIVEX SOS: https://maps.google.com/?q="+coordinates+" Accuracy ~"+Math.round(value.getAccuracy())+" m. "+new java.text.SimpleDateFormat("HH:mm z",Locale.US).format(new Date()));
            }
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
            @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
        };
        try {
            boolean requested=false;
            for(String provider:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER}) {
                if(manager.isProviderEnabled(provider)) { manager.requestLocationUpdates(provider,1000,0,listener,Looper.getMainLooper());requested=true; }
            }
            if(!requested) { cancel();finish("Turn on phone location services and try SOS location again.");return; }
            main.postDelayed(() -> { cancel();finish("Could not obtain a fresh location. No SMS was sent. Try outdoors or use SOS call."); },30000);
        } catch(SecurityException|IllegalArgumentException error) { cancel();finish("Location unavailable. No SMS was sent."); }
    }
    @SuppressWarnings("deprecation")
    private void send(String recipient,String text) {
        try {
            int subscription=SubscriptionManager.getDefaultSmsSubscriptionId();
            if(subscription < 0) { finish("Choose a default SMS SIM in Android settings. No SMS sent.");return; }
            SmsManager sms=SmsManager.getSmsManagerForSubscriptionId(subscription);
            ArrayList<String> parts=sms.divideMessage(text);
            ArrayList<PendingIntent> callbacks=new ArrayList<>();
            for(int i=0;i<parts.size();i++)callbacks.add(PendingIntent.getBroadcast(activity,i,new Intent(sentAction).setPackage(activity.getPackageName()),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
            if(parts.size()!=1) { finish("Location message is too long. No SMS sent.");return; }
            sms.sendTextMessage(recipient,null,text,callbacks.get(0),null);
        } catch(SecurityException|IllegalArgumentException|UnsupportedOperationException error) { finish("Could not send location SMS. Check your SIM and SMS permissions."); }
    }
    public void cancel() {
        main.removeCallbacksAndMessages(null);
        if(manager!=null && listener!=null)manager.removeUpdates(listener);
        listener=null;
    }
    @Override public void close() { closed=true;cancel();activity.unregisterReceiver(sent); }
}
