package org.blindassist.core;

/** Freshness and repetition policy for optional camera context speech. */
public final class CameraContextSpeech {
    private CameraContextSpeech() { }
    public static boolean eligible(String text,long capturedAt,long now,String previous,long spokenAt) {
        return text!=null && !text.trim().isEmpty() && text.length()<=300
            && observationOnly(text)
            && !text.trim().matches("(?i)SKIP[.!]?")
            && now>=capturedAt && now-capturedAt<=15000
            && (spokenAt==0 || now-spokenAt>=3000)
            && !text.trim().equalsIgnoreCase(previous.trim());
    }
    public static boolean observationOnly(String text) {
        if(text==null)return false;String lower=text.toLowerCase(java.util.Locale.ROOT);
        for(String instruction:new String[]{"safe to walk","path is clear","path is safe","continue forward","move left","move right","turn left","turn right","turn to the left","turn to the right","walk forward","go forward","बाएँ जाए","दाएँ जाए","आगे बढ़","रास्ता सुरक्षित","ಎಡಕ್ಕೆ ಹೋಗಿ","ಬಲಕ್ಕೆ ಹೋಗಿ","ಮುಂದೆ ಹೋಗಿ","ಸುರಕ್ಷಿತ ದಾರಿ","डावीकडे जा","उजवीकडे जा","पुढे चला","సురక్షితమైన దారి","ఎడమవైపు వెళ్ళ","కుడివైపు వెళ్ళ","ముందుకు నడ"})if(lower.contains(instruction))return false;
        return true;
    }
}
