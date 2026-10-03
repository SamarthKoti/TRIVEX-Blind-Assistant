package org.blindassist.core;
import java.util.*;

/** Fixed recognized-text aliases. Does not imply multilingual acoustic-model support. */
public final class CommandRegistry {
    private CommandRegistry() {}
    private static final String[] LANGUAGES={"hi","kn","mr","te"};
    private static final Map<String,Map<String,String>> COMMANDS=new LinkedHashMap<>();
    static {
        for(String language:LANGUAGES)COMMANDS.put(language,new LinkedHashMap<>());
        add("open camera","कैमरा खोलो","ಕ್ಯಾಮೆರಾ ತೆರೆ","कॅमेरा उघडा","కెమెరా తెరువు");
        add("pause camera","कैमरा बंद करो","ಕ್ಯಾಮೆರಾ ನಿಲ್ಲಿಸು","कॅमेरा बंद करा","కెమెరా ఆపు");
        add("open reading mode","रीडिंग मोड खोलो","ಓದುವ ಮೋಡ್ ತೆರೆ","रीडिंग मोड उघडा","రీడింగ్ మోడ్ తెరువు");
        add("start reading","पढ़ना शुरू करो","ಓದಲು ಶುರು ಮಾಡು","वाचायला सुरू करा","చదవడం ప్రారంభించు");
        add("stop reading","पढ़ना बंद करो","ಓದುವುದು ನಿಲ್ಲಿಸು","वाचन थांबवा","చదవడం ఆపు");
        add("take snapshot","फोटो लो","ಫೋಟೋ ತೆಗೆ","फोटो घ्या","ఫోటో తీసుకో");
        add("describe surroundings","आसपास बताओ","ಸುತ್ತಮುತ್ತ ಹೇಳು","आजूबाजूला काय आहे सांगा","చుట్టూ ఏముందో చెప్పు");
        add("back to home","होम पर जाओ","ಹೋಮ್‌ಗೆ ಹೋಗು","होमवर जा","హోమ్‌కి వెళ్లు");
        add("open settings","सेटिंग्स खोलो","ಸೆಟ್ಟಿಂಗ್ಸ್ ತೆರೆ","सेटिंग्स उघडा","సెట్టింగ్స్ తెరువు");
        add("i got it","समझ गया","ಅರ್ಥ ಆಯಿತು","समजलं","అర్థమైంది");
        add("trivex features","ट्रिवेक्स फीचर्स","ಟ್ರಿವೆಕ್ಸ್ ವೈಶಿಷ್ಟ್ಯಗಳು","ट्रिवेक्स फीचर्स","ట్రివెక్స్ ఫీచర్లు");
        add("how to use","कैसे इस्तेमाल करें","ಹೇಗೆ ಬಳಸಬೇಕು","कसे वापरायचे","ఎలా వాడాలి");
        add("disable voice activation","वॉइस बंद करो","ವಾಯ್ಸ್ ಆಫ್","व्हॉइस बंद करा","వాయిస్ ఆఫ్");
        add("stop speaking","बोलना बंद करो","ಮಾತು ನಿಲ್ಲಿಸು","बोलणे थांबवा","మాట్లాడటం ఆపు");
        add("open location","लोकेशन खोलो","ಲೊಕೇಶನ್ ತೆರೆ","लोकेशन उघडा","లొకేషన్ తెరువు");
        add("current location","मेरी लोकेशन बताओ","ನನ್ನ ಲೊಕೇಶನ್ ಹೇಳು","माझे लोकेशन सांगा","నా లొకేషన్ చెప్పు");
        add("set home location","होम लोकेशन सेव करो","ಹೋಮ್ ಲೊಕೇಶನ್ ಸೇವ್ ಮಾಡು","होम लोकेशन सेव्ह करा","హోమ్ లొకేషన్ సేవ్ చేయి");
        add("my home address","मेरे घर का पता बताओ","ನನ್ನ ಮನೆ ವಿಳಾಸ ಹೇಳು","माझा घरचा पत्ता सांगा","నా ఇంటి అడ్రస్ చెప్పు");
        add("open s o s","एस ओ एस खोलो","ಎಸ್ ಓ ಎಸ್ ತೆರೆ","एस ओ एस उघडा","ఎస్ ఓ ఎస్ తెరువు");
        add("emergency","इमरजेंसी","ಎಮರ್ಜೆನ್ಸಿ","इमर्जन्सी","ఎమర్జెన్సీ");
        add("emergency call","इमरजेंसी कॉल","ಎಮರ್ಜೆನ್ಸಿ ಕಾಲ್","इमर्जन्सी कॉल","ఎమర్జెన్సీ కాల్");
        add("emergency location","इमरजेंसी लोकेशन","ಎಮರ್ಜೆನ್ಸಿ ಲೊಕೇಶನ್","इमर्जन्सी लोकेशन","ఎమర్జెన్సీ లొకేషన్");
        add("cancel","कैंसल करो","ಕ್ಯಾನ್ಸಲ್","कॅन्सल करा","క్యాన్సల్");
        add("cancel s o s","एस ओ एस कैंसल करो","ಎಸ್ ಓ ಎಸ್ ಕ್ಯಾನ್ಸಲ್","एस ओ एस कॅन्सल करा","ఎస్ ఓ ఎస్ క్యాన్సల్");
        add("add phone number","फोन नंबर जोड़ो","ಫೋನ್ ನಂಬರ್ ಸೇರಿಸು","फोन नंबर जोडा","ఫోన్ నంబర్ జోడించు");
        add("change phone number","फोन नंबर बदलो","ಫೋನ್ ನಂಬರ್ ಬದಲಿಸು","फोन नंबर बदला","ఫోన్ నంబర్ మార్చు");
        add("save contact","कॉन्टैक्ट सेव करो","ಕಾಂಟ್ಯಾಕ್ಟ್ ಸೇವ್ ಮಾಡು","कॉन्टॅक्ट सेव्ह करा","కాంటాక్ట్ సేవ్ చేయి");
        add("set emergency number","इमरजेंसी नंबर सेट करो","ಎಮರ್ಜೆನ್ಸಿ ನಂಬರ್ ಸೆಟ್ ಮಾಡು","इमर्जन्सी नंबर सेट करा","ఎమర్జెన్సీ నంబర్ సెట్ చేయి");
        add("mute alerts","अलर्ट बंद करो","ಅಲರ್ಟ್ ಆಫ್","अलर्ट बंद करा","అలర్ట్స్ ఆఫ్");
        add("enable automatic alerts","अलर्ट चालू करो","ಅಲರ್ಟ್ ಆನ್","अलर्ट सुरू करा","అలర్ట్స్ ఆన్");
        add("change language to english","भाषा इंग्लिश करो","ಭಾಷೆ ಇಂಗ್ಲಿಷ್ ಮಾಡು","भाषा इंग्रजी करा","భాష ఇంగ్లీష్ చేయి");
        add("change language to hindi","भाषा हिंदी करो","ಭಾಷೆ ಹಿಂದಿ ಮಾಡು","भाषा हिंदी करा","భాష హిందీ చేయి");
        add("change language to kannada","भाषा कन्नड़ करो","ಭಾಷೆ ಕನ್ನಡ ಮಾಡು","भाषा कन्नड करा","భాష కన్నడ చేయి");
        add("change language to marathi","भाषा मराठी करो","ಭಾಷೆ ಮರಾಠಿ ಮಾಡು","भाषा मराठी करा","భాష మరాఠీ చేయి");
        add("change language to telugu","भाषा तेलुगु करो","ಭಾಷೆ ತೆಲುಗು ಮಾಡು","भाषा तेलुगू करा","భాష తెలుగు చేయి");
        add("speed up","स्पीड बढ़ाओ","ಸ್ಪೀಡ್ ಹೆಚ್ಚಿಸು","स्पीड वाढवा","స్పీడ్ పెంచు");
        add("slow down","स्पीड कम करो","ಸ್ಪೀಡ್ ಕಡಿಮೆ ಮಾಡು","स्पीड कमी करा","స్పీడ్ తగ్గించు");
    }
    private static void add(String english,String... translations) {
        for(int i=0;i<LANGUAGES.length;i++)COMMANDS.get(LANGUAGES[i]).put(translations[i],english);
    }
    public static Map<String,String> phrases(String language) {
        Map<String,String> entries=COMMANDS.get(language);
        return entries==null?Collections.emptyMap():Collections.unmodifiableMap(entries);
    }
    public static String nativeCanonical(String text,String language) {
        if(text==null)return "";
        String normalized=normalize(text);
        if(normalized.equalsIgnoreCase("back to home"))return "back to home";
        for(Map.Entry<String,String> entry:phrases(language).entrySet()) {
            String phrase=normalize(entry.getKey());
            if(normalized.equals(phrase))return entry.getValue();
            if(entry.getValue().equals("set emergency number") && normalized.startsWith(phrase+" "))
                return entry.getValue()+" "+nativeDigits(normalized.substring(phrase.length()+1),language);
        }
        return "";
    }
    public static String normalize(String text) {
        String value=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFC).replace("\u200c","").replace("\u200d","");
        return value.replaceAll("[\\p{P}]+$","").trim().replaceAll("\\s+"," ");
    }
    public static String nativeDigits(String text,String language) {
        String[] codes={"hi","kn","mr","te"};
        String[] words={"शून्य एक दो तीन चार पांच छह सात आठ नौ प्लस","ಸೊನ್ನೆ ಒಂದು ಎರಡು ಮೂರು ನಾಲ್ಕು ಐದು ಆರು ಏಳು ಎಂಟು ಒಂಬತ್ತು ಪ್ಲಸ್","शून्य एक दोन तीन चार पाच सहा सात आठ नऊ प्लस","సున్నా ఒకటి రెండు మూడు నాలుగు ఐదు ఆరు ఏడు ఎనిమిది తొమ్మిది ప్లస్"};
        int index=Arrays.asList(codes).indexOf(language);
        if(index<0)return text;
        String value=text.replace("पाँच","पांच").replace("छः","छह").replace("शुन्य","शून्य").replace("ಸೊನ್ನೆ","ಸೊನ್ನೆ");
        String[] names=words[index].split(" ");StringBuilder result=new StringBuilder();
        for(String part:value.trim().split("\\s+")) {
            int digit=Arrays.asList(names).indexOf(part);
            if(digit>=0)result.append(digit==10?"+":Integer.toString(digit));
            else for(char c:part.toCharArray()) { int n=Character.digit(c,10);result.append(n>=0?(char)('0'+n):c); }
        }
        return result.toString();
    }
    public static String canonical(String text) {
        for(Map<String,String> entries:COMMANDS.values()) {
            String exact=entries.get(text);
            if(exact!=null)return exact;
            for(Map.Entry<String,String> entry:entries.entrySet())
                if(entry.getValue().equals("set emergency number") && text.startsWith(entry.getKey()+" "))
                    return entry.getValue()+text.substring(entry.getKey().length());
        }
        return text;
    }
}
