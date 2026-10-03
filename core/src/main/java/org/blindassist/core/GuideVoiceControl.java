package org.blindassist.core;
/** Guide acknowledgement may follow residual narration in one recognition result. */
public final class GuideVoiceControl {
    private GuideVoiceControl() {}
    public static String command(String text,String language) {
        if(text==null)return "";
        String normalized=CommandRegistry.normalize(text).toLowerCase(java.util.Locale.ROOT);
        String phrase="i got it";
        if(!"en".equals(language)) {
            phrase="";
            for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet())
                if(entry.getValue().equals("i got it")){phrase=CommandRegistry.normalize(entry.getKey());break;}
        }
        if(phrase.isEmpty())return "";
        if(normalized.equals(phrase)||normalized.endsWith(" "+phrase)) {
            if(normalized.endsWith("not "+phrase)||normalized.endsWith("never "+phrase))return "";
            return "i got it";
        }
        return "";
    }
}
