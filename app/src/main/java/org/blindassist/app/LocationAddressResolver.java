package org.blindassist.app;
import android.content.Context;
import android.location.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.blindassist.core.LocationAddress;

/** Android geocoder, with bounded UI waiting and stale-result cancellation. */
final class LocationAddressResolver implements AutoCloseable {
    private Geocoder geocoder;
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private long generation;
    private boolean closed;
    LocationAddressResolver(Context context) { this.context=context.getApplicationContext(); }
    void resolve(double latitude,double longitude,Consumer<String[]> callback) {
        geocoder=new Geocoder(context,Locale.forLanguageTag(new AppPreferences(context).language()+"-IN"));
        cancel();final long token=generation;
        final boolean[] delivered={false};
        Consumer<List<Address>> result=addresses -> main.post(() -> {
            if(closed || token!=generation || delivered[0])return;
            delivered[0]=true;main.removeCallbacksAndMessages(null);
            String[] fields={"","","",""};
            if(addresses!=null && !addresses.isEmpty()) {
                Address address=addresses.get(0);
                fields[0]=LocationAddress.clean(address.getSubLocality());
                if(fields[0].isEmpty())fields[0]=LocationAddress.clean(address.getThoroughfare());
                fields[1]=LocationAddress.clean(address.getLocality());
                fields[2]=LocationAddress.clean(address.getSubAdminArea());
                if(fields[2].isEmpty())fields[2]=LocationAddress.clean(address.getAdminArea());
                fields[3]=LocationAddress.clean(address.getPostalCode());
                if(String.join("",fields).isEmpty() && address.getMaxAddressLineIndex()>=0)
                    fields[0]=LocationAddress.clean(address.getAddressLine(0));
            }
            callback.accept(fields);
        });
        main.postDelayed(() -> result.accept(Collections.emptyList()),10000);
        if(!Geocoder.isPresent()) { result.accept(Collections.emptyList());return; }
        if(Build.VERSION.SDK_INT>=33) {
            try { geocoder.getFromLocation(latitude,longitude,1,new Geocoder.GeocodeListener() {
                @Override public void onGeocode(List<Address> addresses) { result.accept(addresses); }
                @Override public void onError(String error) { result.accept(Collections.emptyList()); }
            }); } catch(RuntimeException error) { result.accept(Collections.emptyList()); }
        } else worker.execute(() -> {
            try { result.accept(legacy(latitude,longitude)); }
            catch(Exception error) { result.accept(Collections.emptyList()); }
        });
    }
    @SuppressWarnings("deprecation") private List<Address> legacy(double lat,double lon) throws java.io.IOException { return geocoder.getFromLocation(lat,lon,1); }
    void cancel() { generation++;main.removeCallbacksAndMessages(null); }
    @Override public void close() { closed=true;cancel();worker.shutdownNow(); }
}
