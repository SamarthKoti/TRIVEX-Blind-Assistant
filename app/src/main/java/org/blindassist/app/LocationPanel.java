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
import org.blindassist.core.LocationAddress;
import java.util.function.Consumer;

/** Foreground location display and locally saved Home; never calls or sends SMS. */
public final class LocationPanel implements AutoCloseable {
    private final AppCompatActivity activity;
    private final AppPreferences preferences;
    private final Consumer<String> speak;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Dialog dialog;
    private final LocationAddressResolver resolver;
    private final LocationMapView map;
    private final TextView status,home;
    private final ActivityResultLauncher<String[]> permissions;
    private LocationManager manager;
    private LocationListener listener;
    private boolean saveCurrent,permissionPending;
    private boolean loading;
    private long generation;
    private final java.util.List<CancellationSignal> signals=new java.util.ArrayList<>();
    public LocationPanel(AppCompatActivity activity,AppPreferences preferences,Consumer<String> speak) {
        this.activity=activity;this.preferences=preferences;this.speak=speak;
        resolver=new LocationAddressResolver(activity);
        View content=activity.getLayoutInflater().inflate(R.layout.panel_location,new FrameLayout(activity),false);
        content.setBackground(new AuroraDrawable());
        map=content.findViewById(R.id.locationMap);status=content.findViewById(R.id.currentLocation);home=content.findViewById(R.id.savedHomeLocation);
        dialog=new Dialog(activity);dialog.setContentView(content);
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        // Android posts dismissal callbacks; an older dismissal must not cancel a reopened panel.
        dialog.setOnDismissListener(d -> { if(!dialog.isShowing())cancel(); });
        content.findViewById(R.id.fetchCurrentLocation).setOnClickListener(v -> open(false));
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
    public void openScreen() { cancel();show(); }
    public void open(boolean saveCurrent) {
        // Repeated voice results must not cancel a fix/address lookup or reset its deadline.
        if(dialog.isShowing() && loading && this.saveCurrent==saveCurrent)return;
        cancel();
        this.saveCurrent=saveCurrent;show();

        if(granted())fetch();
        else if(!permissionPending) { permissionPending=true;permissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION}); }
    }
    @SuppressWarnings("MissingPermission") private void fetch() {
        stopRequest();loading=true;keepAwake(true);final long token=generation;
        final boolean settingHome=saveCurrent;
        map.selectHome(null);
        announce("Finding your current location.");
        manager=(LocationManager)activity.getSystemService(Context.LOCATION_SERVICE);
        if(manager==null) { fail("Location service unavailable.");return; }
        if(!granted()) { fail("Location permission was not granted. Allow location in Android App Settings.");return; }
        main.postDelayed(() -> { if(token==generation)fail("Unable to get your current location. Please check location services and try again."); },25000);
        listener=new LocationListener() {
            @Override public void onLocationChanged(Location location) {
                if(token!=generation || listener!=this || !dialog.isShowing() || location==null)return;
                long age=SystemClock.elapsedRealtimeNanos()-location.getElapsedRealtimeNanos();
                if(!org.blindassist.core.LocationFix.valid(age,location.getLatitude(),location.getLongitude(),location.hasAccuracy(),location.getAccuracy()))return;
                stopGps();main.removeCallbacksAndMessages(null);
                map.current(location.getLatitude(),location.getLongitude());
                final double latitude=location.getLatitude(),longitude=location.getLongitude();
                status.setText("Resolving current address…");
                resolver.resolve(latitude,longitude,fields -> {
                    if(token!=generation || !dialog.isShowing())return;
                    loading=false;saveCurrent=false;keepAwake(false);
                    String details=LocationAddress.details(latitude,longitude,fields);
                    status.setText("Your current location is "+details);
                    if(settingHome)saveResolved(latitude,longitude,fields);
                    else speak.accept("Your current location is "+details);
                });
            }
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {
                if(token==generation && manager.getProviders(true).stream().noneMatch(p -> p.equals("fused") || p.equals(LocationManager.GPS_PROVIDER) || p.equals(LocationManager.NETWORK_PROVIDER)))
                    fail("Turn on phone location services and say current location again.");
            }
            @Override public void onStatusChanged(String provider,int state,Bundle extras) {}
        };
        try {
            boolean requested=false,available=false;
            for(String provider:new String[]{"fused",LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER}) {
                if(!manager.getAllProviders().contains(provider) || !manager.isProviderEnabled(provider))continue;
                available=true;
                try {
                    final LocationListener target=listener;
                    manager.requestLocationUpdates(provider,0,0,target,Looper.getMainLooper());requested=true;
                    if(Build.VERSION.SDK_INT>=30) {
                        CancellationSignal signal=new CancellationSignal();signals.add(signal);
                        manager.getCurrentLocation(provider,signal,ContextCompat.getMainExecutor(activity),target::onLocationChanged);
                    }
                } catch(SecurityException|IllegalArgumentException ignored) { /* Coarse permission may still allow another provider. */ }
            }
            if(!requested)fail(available ? "Unable to request location. Check location permission and services." : "Turn on phone location services and say current location again.");
        } catch(SecurityException error) { fail("Location unavailable. Check location permission and try again."); }
    }
    private void show() {
        showHome();dialog.show();
        if(dialog.getWindow()!=null) { dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);dialog.getWindow().setGravity(Gravity.BOTTOM); }
    }
    private void save(double latitude,double longitude) {
        cancel();resolver.resolve(latitude,longitude,fields -> saveResolved(latitude,longitude,fields));
    }
    private void saveResolved(double latitude,double longitude,String[] fields) {
        preferences.homeLocation(latitude,longitude,fields);showHome();
        speak.accept("Home location saved. Your home address is "+LocationAddress.details(latitude,longitude,fields));
    }
    private void showHome() {
        double[] saved=preferences.homeLocation();
        home.setText(saved==null?"Home location is not set.":"Your home address is "+LocationAddress.details(saved[0],saved[1],preferences.homeAddress()));
        if(saved!=null)map.home(saved[0],saved[1]);
    }
    public void readHome() {
        cancel();show();
        double[] saved=preferences.homeLocation();
        if(saved==null) { speak.accept("Home location is not set.");return; }
        String[] fields=preferences.homeAddress();
        if(String.join("",fields).isEmpty())resolver.resolve(saved[0],saved[1],resolved -> {
            preferences.homeLocation(saved[0],saved[1],resolved);showHome();speak.accept(home.getText().toString());
        });
        else speak.accept(home.getText().toString());
    }
    private void announce(String message) { status.setText(message);speak.accept(message); }
    private void stopGps() {
        for(CancellationSignal signal:signals)signal.cancel();signals.clear();
        if(manager!=null && listener!=null)try{manager.removeUpdates(listener);}catch(SecurityException ignored){}
        listener=null;
    }
    private void stopRequest() { generation++;resolver.cancel();main.removeCallbacksAndMessages(null);stopGps(); }
    private void keepAwake(boolean enabled) {
        if(dialog.getWindow()==null)return;
        if(enabled)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private void fail(String message) { stopRequest();loading=false;saveCurrent=false;keepAwake(false);announce(message); }
    public void cancel() {
        stopRequest();
        if(loading)status.setText("Location request stopped. Say current location to retry.");
        loading=false;keepAwake(false);
    }
    public void dismiss() { dialog.dismiss(); }
    @Override public void close() { cancel();dialog.dismiss();resolver.close();map.close(); }
}
