package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class LocationCommandTest {
    @Test public void exactCommandsPreserveSos() {
        assertEquals(AssistantCommand.Kind.OPEN_LOCATION,AssistantCommand.parse("open location").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.parse("open location").kind));
        assertEquals(AssistantCommand.Kind.SHOW_LOCATION,AssistantCommand.parse("current location").kind);
        assertEquals(AssistantCommand.Kind.SHOW_LOCATION,AssistantCommand.parse(" LOCATION ").kind);
        assertEquals(AssistantCommand.Kind.SET_HOME_LOCATION,AssistantCommand.parse("set home location").kind);
        assertEquals(AssistantCommand.Kind.LOCATION,AssistantCommand.parse("sos location").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not set home location").kind);
    }
    @Test public void mapRoundTrip() {
        for(double lat:new double[]{-80,0,15.3647,80})assertEquals(lat,MapCoordinates.latitude(MapCoordinates.y(lat)),.000001);
        for(double lon:new double[]{-179,0,75.124,179})assertEquals(lon,MapCoordinates.longitude(MapCoordinates.x(lon)),.000001);
    }
    @Test public void dateLineAndPoles() {
        assertEquals(.002,MapCoordinates.wrappedDelta(.001,.999),.000001);
        assertTrue(Double.isFinite(MapCoordinates.y(90)));
        assertEquals(-180,MapCoordinates.longitude(1),.000001);
    }
}
