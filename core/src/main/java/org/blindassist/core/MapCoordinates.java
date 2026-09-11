package org.blindassist.core;

/** Web Mercator coordinates shared by tile rendering and map selection. */
public final class MapCoordinates {
    private MapCoordinates() {}
    public static double x(double longitude) { return (longitude+180)/360; }
    public static double y(double latitude) {
        double sine=Math.sin(Math.toRadians(Math.max(-85.05112878,Math.min(85.05112878,latitude))));
        return .5-Math.log((1+sine)/(1-sine))/(4*Math.PI);
    }
    public static double longitude(double x) { return ((x%1+1)%1)*360-180; }
    public static double latitude(double y) { return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*Math.max(0,Math.min(1,y)))))); }
    public static double wrappedDelta(double x,double centre) { double d=x-centre;return d-Math.floor(d+.5); }
}
