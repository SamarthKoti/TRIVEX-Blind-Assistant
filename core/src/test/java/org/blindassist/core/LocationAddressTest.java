package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class LocationAddressTest {
    @Test public void fieldsPrecedeCoordinates() {
        assertEquals("Area, Town, District, PIN code 580001. Latitude 15.000000, Longitude 75.000000.",LocationAddress.details(15,75,"Area","Town","District","580001"));
    }
    @Test public void missingFieldsAreSkipped() {
        assertEquals("Town. Latitude 0.000000, Longitude 0.000000.",LocationAddress.details(0,0,null,"Town","null"," "));
        assertEquals("Latitude 0.000000, Longitude 0.000000.",LocationAddress.details(0,0,"","","",""));
    }
    @Test public void commandsRemainDistinct() {
        assertEquals(AssistantCommand.Kind.SHOW_LOCATION,AssistantCommand.parse("current location").kind);
        assertEquals(AssistantCommand.Kind.SET_HOME_LOCATION,AssistantCommand.parse("set home location").kind);
        assertEquals(AssistantCommand.Kind.HOME_ADDRESS,AssistantCommand.parse("my home address").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not say my home address").kind);
        assertEquals(AssistantCommand.Kind.LOCATION,AssistantCommand.parse("sos location").kind);
    }
}
