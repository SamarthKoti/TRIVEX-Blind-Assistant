package org.blindassist.core;
import java.util.function.Function;
public final class SemanticCommandRouter {
    private SemanticCommandRouter() {}
    public static final class Result {
        public final String command; public final IntentResult semantic;
        Result(String command,IntentResult semantic){this.command=command;this.semantic=semantic;}
    }
    public static Result resolve(String text,Function<String,IntentResult> classifier) {
        if(AssistantCommand.parse(text).kind!=AssistantCommand.Kind.NONE)return new Result(text,null);
        IntentResult result=classifier.apply(text);
        return new Result(result.confident?SemanticIntentPolicy.command(result.intent):"",result);
    }
}
