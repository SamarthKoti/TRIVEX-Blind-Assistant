package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingStabilityTest {
    private static final String PAGE="Artificial intelligence improves modern healthcare and patient care.\nThe printed document contains several complete sentences to read.\nA careful reader follows each sentence from beginning to its ending.\nThe final paragraph provides useful information about this subject.";
    private static final String JITTER="Artificlal intelllgenee improves modern healthcare and patient care.\nThe printed docurnent contalns several complete sentences to read.\nA careful reacler foIlows each sentence from beginning to its ending.\nThe final paragraph provides useful informatlon about this subjeet.";
    @Test public void distributedGlyphErrorsDoNotRejectEveryLongLine(){
        ReadingStability s=new ReadingStability();s.accept(PAGE,0);
        assertEquals(JITTER,s.accept(JITTER,2400));assertTrue(s.verified());assertTrue(s.partial());
    }
    @Test public void goodSequenceSurvivesBlurAndRecoversWithoutRestart(){
        ReadingStability s=new ReadingStability();s.accept(PAGE,0);s.accept("",2000);
        assertEquals(JITTER,s.accept(JITTER,4500));assertTrue(s.verified());
    }
    @Test public void missingHalfPageIsNotLongLineAgreement(){
        ReadingStability s=new ReadingStability();s.accept(PAGE,0);
        s.accept(JITTER.substring(JITTER.indexOf('\n',JITTER.indexOf('\n')+1)+1),2000);assertFalse(s.verified());
    }
    @Test public void widespreadWordDisagreementStillWaits(){
        ReadingStability s=new ReadingStability();s.accept(PAGE,0);
        s.accept("Artificlal intelligenee improyes modern healthcane and patlent care.\nThe printed docurnent contalns severai complete sentenees to read.\nA carefuI reader foIlows each sentenee from beginnlng to its ending.\nThe flnal paragrapb provldes usefuI informatlon about this subjeet.",2000);
        assertFalse(s.verified());
    }
    @Test public void changedNumbersDoNotQualifyAsLineJitter() throws Exception {
        java.lang.reflect.Method m=ReadingStability.class.getDeclaredMethod("agreedWords",String.class,String.class);m.setAccessible(true);
        assertEquals(false,m.invoke(null,PAGE+" Dose 1.5 mg.",PAGE+" Dose 15 mg."));
    }
    @Test public void unrelatedLongPageDoesNotVerify(){
        ReadingStability s=new ReadingStability();s.accept(PAGE,0);
        s.accept("The mountain trail passes a river and a forest of trees.\nVisitors can enjoy a beautiful view across the green valley.\nBring drinking water and a warm jacket for the evening.\nTravel information is available at the entrance to the park.",2000);assertFalse(s.verified());
    }
    @Test public void longPageMinorOcrVariationKeepsEntireObservedText(){
        String a="This is the first complete line on the document.\nArtificial intelligence improves modern healthcare and helps people understand information in books.\nThis is the final complete line on the document.";
        String b=a.replace("information","informatlon");
        ReadingStability s=new ReadingStability();s.accept(a);assertEquals(b,s.accept(b));assertTrue(s.verified());assertTrue(s.partial());
        s.clear();s.accept(a);s.accept(a.substring(50));assertFalse(s.verified());
    }
    @Test public void punctuationJitterPreservesOriginalWordsAndPunctuation(){
        ReadingStability s=new ReadingStability();s.accept("Read this page.\nThen continue!");
        String next="Read this page,\nThen continue.";
        assertEquals(next,s.accept(next));assertTrue(s.verified());assertFalse(s.partial());
    }
    @Test public void missingWordsAreNotPunctuationJitter(){
        ReadingStability s=new ReadingStability();s.accept("Take two tablets daily.");
        s.accept("Take tablets daily.");assertFalse(s.verified());
    }
    @Test public void numericPunctuationIsMeaningful(){
        ReadingStability s=new ReadingStability();s.accept("Dose 1.5 mg.");
        s.accept("Dose 15 mg.");assertFalse(s.verified());
    }
    @Test public void allScriptsRecoverAfterBriefUnreadableFrame(){
        for(String text:new String[]{"Read this page","यह एक पुस्तक है","ಇದು ಒಂದು ಪುಸ್ತಕ","हे एक पुस्तक आहे","ఇది ఒక పుస్తకం"}){
            ReadingStability s=new ReadingStability();s.accept(text,100);s.accept("",200);
            assertEquals(text,s.accept(text,300));assertTrue(s.verified());assertFalse(s.partial());
        }
    }
    @Test public void briefBadFrameDoesNotEraseUsableCandidate(){
        ReadingStability s=new ReadingStability();s.accept("Readable full line",100);
        s.accept("",200);assertFalse(s.verified());
        assertEquals("Readable full line",s.accept("Readable full line",300));assertTrue(s.verified());assertFalse(s.partial());
    }
    @Test public void staleAndRepeatedBadFramesCannotVerify(){
        ReadingStability s=new ReadingStability();s.accept("Old page",100);
        s.accept("Old page",13000);assertFalse(s.verified());
        for(int i=0;i<4;i++)s.accept("",13100+i);
        s.accept("Old page",14000);assertFalse(s.verified());
    }
    @Test public void oneUncertainLineDoesNotBlockWholePage() {
        ReadingStability s=new ReadingStability();
        s.accept("First complete readable line\nSecond complete readable line\nuncertain one\nLast complete readable line");
        assertEquals("First complete readable line\nSecond complete readable line\nuncertain two\nLast complete readable line",s.accept("First complete readable line\nSecond complete readable line\nuncertain two\nLast complete readable line"));
        assertTrue(s.verified());assertTrue(s.partial());
    }
    @Test public void unrelatedPagesDoNotMerge() {
        ReadingStability s=new ReadingStability();s.accept("A heading\nFirst document line\nA footer");
        assertEquals("",s.accept("A heading\nDifferent document line\nA footer"));assertFalse(s.verified());
    }
    @Test public void slightMovementDoesNotMixFrames() {
        ReadingStability s=new ReadingStability();
        assertEquals("",s.accept("First line\nLast line"));
        assertEquals("First line\nLast line",s.accept("First line\nLast line"));
        assertEquals("First line\nLast line",s.accept("Last line"));
        assertEquals("First line\nLast line",s.accept("New page"));
        assertEquals("New page",s.accept("New page"));
    }
    @Test public void duplicateFramesKeepExactlyOneDocument() {
        ReadingStability s=new ReadingStability();s.accept("One\nTwo");
        for(int i=0;i<20;i++)assertEquals("One\nTwo",s.accept("One\nTwo"));
    }
    @Test public void whitespaceJitterAndReset() {
        ReadingStability s=new ReadingStability();s.accept("One  two");
        assertEquals("One two",s.accept("One two"));s.clear();
        assertEquals("",s.accept("One two"));
        assertEquals("One two",s.accept("One two"));
    }
}
