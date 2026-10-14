package org.blindassist.core;

/** Main-thread gate: a partial and its final result belong to one utterance. */
public final class VoiceUtterance {
    private boolean delivered;
    private boolean pauseEcho;
    /** Keep a rejected camera-close echo rejected even if the TTS hold expires before final. */
    public void observePauseEcho(boolean echo) { pauseEcho|=echo; }
    public boolean pauseEcho() { return pauseEcho; }
    public boolean delivered() { return delivered; }
    public void acceptPartial() { delivered=true; }
    public boolean finish() { boolean consumed=delivered; clear(); return consumed; }
    public void clear() { delivered=false;pauseEcho=false; }
}
