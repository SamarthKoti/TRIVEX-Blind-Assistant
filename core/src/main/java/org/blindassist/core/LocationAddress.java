package org.blindassist.core;
import java.util.*;

/** Readable address fields followed by the measured coordinates. */
public final class LocationAddress {
    private LocationAddress() {}
    public static String clean(String value) { return value==null || value.trim().equalsIgnoreCase("null") ? "" : value.trim(); }
    public static String details(double latitude,double longitude,String... fields) {
        List<String> parts=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<fields.length;i++) {
            String value=clean(fields[i]);
            if(!value.isEmpty() && seen.add(value.toLowerCase(Locale.ROOT)))parts.add(i==3?"PIN code "+value:value);
        }
        String address=parts.isEmpty()?"":String.join(", ",parts)+". ";
        return address+String.format(Locale.US,"Latitude %.6f, Longitude %.6f.",latitude,longitude);
    }
}
