package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

/** Local uncertain-space messages yield to speech; confirmed obstacles do not. */
public class CameraWarningSpeechPolicyTest {
    @Test public void uncertainPathCannotCutOffActiveGeminiNarration() {
        assertFalse(CameraWarningSpeechPolicy.maySpeakNow(NavigationGuidance.UNCLEAR, true));
    }
    @Test public void uncertainPathIsStillAnnouncedWhenSpeakerIsIdle() {
        assertTrue(CameraWarningSpeechPolicy.maySpeakNow(NavigationGuidance.UNCLEAR, false));
    }
    @Test public void confirmedObstacleCanStillInterruptActiveNarration() {
        assertTrue(CameraWarningSpeechPolicy.maySpeakNow("Obstacle ahead. Stop and rescan.", true));
    }
    @Test public void otherNonroutineSafetyWarningsStayHighPriority() {
        assertTrue(CameraWarningSpeechPolicy.maySpeakNow(
                "Obstacle ahead. Stop. More open space is on your left.", true));
    }
    @Test public void emptyAndNullWarningsAreNeverSpoken() {
        assertFalse(CameraWarningSpeechPolicy.maySpeakNow(null, false));
        assertFalse(CameraWarningSpeechPolicy.maySpeakNow("", true));
        assertFalse(CameraWarningSpeechPolicy.maySpeakNow("  ", false));
    }
}
