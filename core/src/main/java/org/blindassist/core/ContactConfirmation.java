package org.blindassist.core;

/** Main-thread state: only a completed announcement and ready microphone arm a call. */
public final class ContactConfirmation {
    public static final long LISTEN_MS = 8000;
    public static final String CANCELLED = "Call has been cancelled, no call was made.";
    public static final String EXPIRED = "Call request expired. No call was made.";
    private boolean pending, announced;
    private long deadline;
    private long generation;
    public long token() { return generation; }
    public boolean current(long token) { return pending && generation==token; }

    public void begin() { clear(); pending = true; }
    public void announcementDone() { if (pending) announced = true; }
    public boolean arm(long now, boolean microphoneReady) {
        if (!pending || !announced || !microphoneReady || deadline != 0) return false;
        deadline = now + LISTEN_MS;
        return true;
    }
    public boolean canConfirm(long now) { return pending && deadline != 0 && now < deadline; }
    public boolean expired(long now) { return pending && deadline != 0 && now >= deadline; }
    public void clear() { generation++; pending = false; announced = false; deadline = 0; }
}
