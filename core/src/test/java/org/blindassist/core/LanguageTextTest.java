package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class LanguageTextTest {
 @Test public void allLanguagesCoverCocoClasses() { assertTrue(LanguageText.validCatalog()); }
 @Test public void selectedLanguageChangesOutput() { for(String code:new String[]{"hi","kn","mr","te"})assertNotEquals(LanguageText.object("en","person",Direction.LEFT),LanguageText.object(code,"person",Direction.LEFT)); }
 @Test public void unknownObjectDoesNotInventAClass() { assertEquals("object · ahead.",LanguageText.object("en","unknown",Direction.CENTER)); }
}
