package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class CameraContextSpeechTest {
    @Test public void freshContextCanSpeak() {
        assertTrue(CameraContextSpeech.eligible("Person near doorway.",10000,11000,"",0));
    }
    @Test public void observedNetworkLatencyIsAcceptedButBounded() {
        assertTrue(CameraContextSpeech.eligible("Door and shelves.",1000,14600,"",0));
        assertFalse(CameraContextSpeech.eligible("Door and shelves.",1000,16001,"",0));
    }
    @Test public void delayedAndFutureResponsesAreDiscarded() {
        assertFalse(CameraContextSpeech.eligible("Chair ahead.",1000,17000,"",0));
        assertFalse(CameraContextSpeech.eligible("Chair ahead.",11000,10000,"",0));
    }
    @Test public void unchangedContextAndBusyCadenceAreSuppressed() {
        assertFalse(CameraContextSpeech.eligible(" CHAIR AHEAD. ",20000,21000,"Chair ahead.",1000));
        assertFalse(CameraContextSpeech.eligible("Person ahead.",20000,21000,"Chair ahead.",19000));
    }
    @Test public void silenceAndExcessiveResponsesAreNotSpoken() {
        assertFalse(CameraContextSpeech.eligible("SKIP.",10000,11000,"",0));
        assertFalse(CameraContextSpeech.eligible(" ",10000,11000,"",0));
        assertFalse(CameraContextSpeech.eligible(new String(new char[301]).replace('\0','a'),10000,11000,"",0));
    }
}
