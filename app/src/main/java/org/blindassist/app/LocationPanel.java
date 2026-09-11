package org.blindassist.app;

import android.Manifest;
import android.app.Dialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import org.blindassist.app.ui.*;
import java.util.Locale;
import java.util.function.Consumer;

/** Foreground location display and locally saved Home; never calls or sends SMS. */
public final class LocationPanel implements AutoCloseable {
    private final AppCompatActivity activity;
    private final AppPreferences preferences;
    private final Consumer<String> speak;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Dialog dialog;
    private final LocationMapView map;
    private final TextView status,home;
    private final ActivityResultLauncher<String[]> permissions;
    private LocationManager manager;
    private LocationListener listener;
    private boolean saveCurrent,permissionPending;
    public LocationPanel(AppCompatActivity activity,AppPreferences preferences,Consumer<String> speak) {
        this.activity=activity;this.preferences=preferences;this.speak=speak;
        View content=activity.getLayoutInflater().inflate(R.layout.panel_location,null);
        content.setBackground(new AuroraDrawable());
        map=content.findViewById(R.id.locationMap);status=content.findViewById(R.id.currentLocation);home=content.findViewById(R.id.savedHomeLocation);
        dialog=new Dialog(activity);dialog.setContentView(content);
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        dialog.setOnDismissListener(d -> cancel());
        content.findViewById(R.id.locationClose).setOnClickListener(v -> dismiss());
        content.findViewById(R.id.setHomeLocation).setOnClickListener(v -> {
            if(!map.hasCentre()) { announce("Wait for a location fix before selecting Home.");return; }
            map.selectHome((lat,lon) -> save(lat,lon));
            announce("Tap the map to set Home Location. You can also say set home location to save your current GPS location.");
        });
        permissions=activity.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            permissionPending=false;
            if(dialog.isShowing()) { if(granted())fetch();else announce("Location permission was not granted. Allow location in Android App Settings, then open Location again."); }
        });
    }
    private boolean granted() { return ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED; }
    public void open(boolean saveCurrent) {
        this.saveCurrent=saveCurrent;showHome();dialog.show();
        if(dialog.getWindow()!=null) { dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);dialog.getWindow().setGravity(Gravity.BOTTOM); }
        if(granted())fetch();
        else if(!permissionPending) { permissionPending=true;permissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION}); }
    }
    @SuppressWarnings("MissingPermission") private void fetch() {
        cancel();announce("Finding your current location.");
        manager=(LocationManager)activity.getSystemService(Context.LOCATION_SERVICE);
        if(manager==null) { announce("Location service unavailable.");return; }
        listener=new LocationListener() {
            @Override public void onLocationChanged(Location location) {
                if(listener!=this || !dialog.isShowing())return;
                long age=SystemClock.elapsedRealtimeNanos()-location.getElapsedRealtimeNanos();
                if(age<0 || age>30_000_000_000L || !location.hasAccuracy() || !Float.isFinite(location.getAccuracy()))return;
                cancel();map.current(location.getLatitude(),location.getLongitude());
                String text="Current location: "+coordinates(location.getLatitude(),location.getLongitude())+". Reported accuracy about "+Math.round(location.getAccuracy())+" metres.";
                announce(text);
                if(saveCurrent) { saveCurrent=false;save(location.getLatitude(),location.getLongitude()); }
            }
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
            @Override public void onStatusChanged(String provider,int state,Bundle extras) {}
        };
        try {
            boolean requested=false;
            for(String provider:new String[]{LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER})if(manager.isProviderEnabled(provider)) { manager.requestLocationUpdates(provider,1000,0,listener,Looper.getMainLooper());requested=true; }
            if(!requested) { cancel();announce("Turn on phone location services and open Location again.");return; }
            main.postDelayed(() -> { cancel();announce("Could not obtain a fresh location. Open Location to retry."); },30000);
        } catch(SecurityException|IllegalArgumentException error) { cancel();announce("Location unavailable. Check location permission and try again."); }
    }
    private static String coordinates(double latitude,double longitude) { return String.format(Locale.US,"latitude %.6f, longitude %.6f",latitude,longitude); }
    private void save(double latitude,double longitude) { preferences.homeLocation(latitude,longitude);showHome();speak.accept("Home Location saved. "+coordinates(latitude,longitude)); }
    private void showHome() { double[] saved=preferences.homeLocation();home.setText(saved==null?"Home Location not set.":"Home: "+coordinates(saved[0],saved[1]));if(saved!=null)map.home(saved[0],saved[1]); }
    private void announce(String message) { status.setText(message);speak.accept(message); }
    public void cancel() { main.removeCallbacksAndMessages(null);if(manager!=null && listener!=null)manager.removeUpdates(listener);listener=null; }
    public void dismiss() { dialog.dismiss(); }
    @Override public void close() { cancel();dialog.dismiss();map.close(); }
}
