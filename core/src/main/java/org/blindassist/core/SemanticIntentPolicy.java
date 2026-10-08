package org.blindassist.core;
/** Fail closed: embeddings never gain access to critical command kinds. */
public final class SemanticIntentPolicy {
    private SemanticIntentPolicy() {}
    public static String command(AssistantCommand.Kind kind) {
        switch(kind) {
            case CAMERA:return "open camera";
            case READING:return "open reading mode";
            case SHOW_LOCATION:return "current location";
            case SETTINGS:return "open settings";
            case GUIDE:return "how to use";
            case BACK_HOME:return "back to home";
            default:return "";
        }
    }
    public static IntentResult decide(AssistantCommand.Kind kind,double best,double second,double minimum,double margin) {
        boolean ok=!command(kind).isEmpty()&&Double.isFinite(best)&&Double.isFinite(second)&&best>=minimum&&best-second>=margin;
        return new IntentResult(ok?kind:AssistantCommand.Kind.NONE,best,second,ok,true);
    }
    public static boolean validText(String text) {
        return text!=null&&!text.trim().isEmpty()&&text.length()<=512&&!text.contains("[unk]");
    }
}
