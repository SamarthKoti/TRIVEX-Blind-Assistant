package org.blindassist.core;

/** One-shot call side effects. Android provides the outputs; tests never place real calls. */
public final class ContactCallActions {
    private ContactCallActions() {}
    public interface Output {
        void clearPending();
        void dial(String selectedNumber);
        void requestPhonePermission();
        void speakCancellation(String text);
    }
    public static boolean confirm(ContactDirectory.Match selected,ContactConfirmation window,long token,
                                  long now,boolean microphoneReady,boolean phonePermission,Output output) {
        if(selected==null || !selected.found() || selected.needsNumberChoice() || selected.name.isEmpty()
            || !selected.number.matches("\\+?[0-9]{7,15}") || !window.current(token)
            || !window.canConfirm(now) || !microphoneReady)return false;
        String number=selected.number;
        window.clear(); // Consume before external callbacks: a repeated final cannot dial twice.
        output.clearPending();
        if(phonePermission)output.dial(number);
        else output.requestPhonePermission(); // No number retained for the permission result.
        return true;
    }
    /** Shared by every spoken cancellation and the dialog Cancel button. */
    public static void cancel(ContactConfirmation window,Output output) {
        window.clear();
        output.clearPending();
        output.speakCancellation(ContactConfirmation.CANCELLED);
    }
    public static String permissionFeedback(boolean granted) {
        return granted?"Phone permission granted. Please request the call again and confirm."
            :"Phone permission denied. No call was made. Allow Phone permission in settings, then request the call again.";
    }
}
