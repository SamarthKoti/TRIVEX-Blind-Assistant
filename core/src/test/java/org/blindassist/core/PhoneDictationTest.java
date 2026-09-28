package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhoneDictationTest {
    @Test public void barePrefixesEnterInputModeWithoutSaving(){
        assertEquals(AssistantCommand.Kind.ADD_PHONE_NUMBER,AssistantCommand.parse("add phone number").kind);
        assertEquals(AssistantCommand.Kind.CHANGE_PHONE_NUMBER,AssistantCommand.parse("change phone number").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.ADD_PHONE_NUMBER));
    }
    @Test public void collectsPrefixCountryCodeAndSeparateDigitGroups(){
        PhoneDictation p=new PhoneDictation();
        assertTrue(p.accept("add phone number",0));
        assertTrue(p.accept("plus nine one",1000));
        assertTrue(p.accept("eight two one seven",2000));
        assertTrue(p.accept("eight one six six four one",3000));
        assertEquals("+918217816641",AssistantCommand.parse(p.command()).value);
    }
    @Test public void fullNumericAndSpokenCommandsWork(){
        PhoneDictation p=new PhoneDictation();
        p.accept("change phone number +91 9876543210",0);
        assertEquals("+919876543210",AssistantCommand.parse(p.command()).value);
        p.accept("add phone number nine eight seven six five four three two one oh",1);
        assertEquals("9876543210",AssistantCommand.parse(p.command()).value);
    }
    @Test public void unrelatedCommandsAndExpiredEntriesCannotAppend(){
        PhoneDictation p=new PhoneDictation();
        assertFalse(p.accept("one two three",0));p.accept("add phone number",1);
        assertFalse(p.accept("save contact",2));assertEquals("",p.command());
        p.accept("add phone number",3);assertFalse(p.accept("9876543210",31000));
    }
    @Test public void silenceAndPromptNoiseDoNotDiscardPendingNumber(){
        PhoneDictation p=new PhoneDictation();p.accept("add phone number",0);
        assertFalse(p.accept("",100));assertTrue(p.active());
        assertFalse(p.accept("[unk]",200));assertTrue(p.active());
        assertFalse(p.accept("phone number including country code",300));assertTrue(p.active());
        assertTrue(p.accept("plus nine one nine eight seven six five four three two one zero",5000));
        assertEquals("+919876543210",AssistantCommand.parse(p.command()).value);
    }
}
