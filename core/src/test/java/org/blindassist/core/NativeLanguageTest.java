package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class NativeLanguageTest {
    @Test public void selectedLanguageRejectsEnglishAndOtherLanguages() {
        for(String language:new String[]{"hi","kn","mr","te"}) {
            assertEquals("",CommandRegistry.nativeCanonical("open camera",language));
            assertEquals(35,CommandGuide.entries(language).size());
            for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet())
                assertEquals(entry.getValue(),CommandRegistry.nativeCanonical(entry.getKey()+"।",language));
            assertFalse(CommandGuide.spoken(language).contains("Say "));
            assertFalse(CommandGuide.spoken(language).contains("Change spoken output"));
        }
        assertEquals("",CommandRegistry.nativeCanonical("कैमरा खोलो","kn"));
        assertEquals("back to home",CommandRegistry.nativeCanonical("ಹೋಮ್‌ಗೆ ಹೋಗು","kn"));
        assertEquals("back to home",CommandRegistry.nativeCanonical("ಹೋಮ್ಗೆ ಹೋಗು","kn"));
    }
    @Test public void nativeDigitsShareExistingValidation() {
        assertEquals("+919876543210",CommandRegistry.nativeDigits("प्लस नौ एक नौ आठ सात छह पांच चार तीन दो एक शून्य","hi"));
        assertEquals("+919876543210",CommandRegistry.nativeDigits("+९१९८७६५४३२१०","mr"));
        assertEquals("",AssistantCommand.normalizePhone(CommandRegistry.nativeDigits("कृपया फोन करें","hi")));
    }
    @Test public void speechChangesLanguageButDoesNotTranslateDocumentsOrNames() {
        assertEquals("Snapshot captured.",SpokenText.localize("en","Snapshot captured."));
        for(String language:new String[]{"hi","kn","mr","te"}) {
            assertNotEquals("Snapshot captured.",SpokenText.localize(language,"Snapshot captured."));
            String address=SpokenText.localize(language,"Your home address is Hubballi. Latitude 15.000000, Longitude 75.000000.");
            assertTrue(address.contains("Hubballi"));assertTrue(address.contains("15.000000"));assertFalse(address.contains("Latitude"));
        }
    }
}
