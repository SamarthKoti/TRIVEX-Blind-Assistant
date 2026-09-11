package org.blindassist.app;
import android.content.Context;
import android.content.SharedPreferences;
import org.blindassist.core.AssistantCommand;
import java.util.Arrays;
public final class AppPreferences {
    public static final String[] CODES={"en","hi","kn","mr","te"};
    public static final String[] NAMES={"English","हिन्दी · Hindi","ಕನ್ನಡ · Kannada","मराठी · Marathi","తెలుగు · Telugu"};
    public static final float[] RATES={.75f,1f,1.25f,1.5f,2f};
    private final SharedPreferences data;
    public AppPreferences(Context context) { data=context.getSharedPreferences("accessibility",Context.MODE_PRIVATE); }
    public String language() { String value=data.getString("language","en"); return Arrays.asList(CODES).contains(value)?value:"en"; }
    public void language(String code) { if(Arrays.asList(CODES).contains(code))data.edit().putString("language",code).apply(); }
    public float speed() { float rate=data.getFloat("speed",1f); return AssistantCommand.isRate(rate)?rate:1f; }
    public void speed(float value) { if(AssistantCommand.isRate(value))data.edit().putFloat("speed",value).apply(); }
    public double[] homeLocation() {
        if(!data.contains("homeLatitude") || !data.contains("homeLongitude"))return null;
        return new double[]{Double.longBitsToDouble(data.getLong("homeLatitude",0)),Double.longBitsToDouble(data.getLong("homeLongitude",0))};
    }
    public String[] homeAddress() { return new String[]{data.getString("homeArea",""),data.getString("homeCity",""),data.getString("homeDistrict",""),data.getString("homePostal","")}; }
    public void homeLocation(double latitude,double longitude) { homeLocation(latitude,longitude,new String[]{"","","",""}); }
    public void homeLocation(double latitude,double longitude,String[] fields) {
        if(!Double.isFinite(latitude)||!Double.isFinite(longitude)||Math.abs(latitude)>90||Math.abs(longitude)>180)return;
        data.edit().putLong("homeLatitude",Double.doubleToRawLongBits(latitude)).putLong("homeLongitude",Double.doubleToRawLongBits(longitude))
            .putString("homeArea",fields[0]).putString("homeCity",fields[1]).putString("homeDistrict",fields[2]).putString("homePostal",fields[3]).apply();
    }
    public String contact() { return data.getString("emergencyPhone",""); }
    public boolean contact(String value) { String number=AssistantCommand.normalizePhone(value); if(number.isEmpty())return false; data.edit().putString("emergencyPhone",number).apply(); return true; }
}
