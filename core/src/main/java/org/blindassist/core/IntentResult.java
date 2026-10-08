package org.blindassist.core;
public final class IntentResult {
    public final AssistantCommand.Kind intent;
    public final double bestScore,secondBestScore;
    public final boolean confident,available;
    public IntentResult(AssistantCommand.Kind kind,double best,double second,boolean confident,boolean available) {
        this.intent=kind;bestScore=best;secondBestScore=second;this.confident=confident;this.available=available;
    }
    public static IntentResult none(boolean available){return new IntentResult(AssistantCommand.Kind.NONE,0,0,false,available);}
}
