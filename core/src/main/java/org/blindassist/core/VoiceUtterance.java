package org.blindassist.core;

/** Main-thread gate: a partial and its final result belong to one utterance. */
public final class VoiceUtterance {
    private boolean delivered;
    public boolean delivered() { return delivered; }
    public void acceptPartial() { delivered=true; }
    public boolean finish() { boolean consumed=delivered; delivered=false; return consumed; }
    public void clear() { delivered=false; }
}
