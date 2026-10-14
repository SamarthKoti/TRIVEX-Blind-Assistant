package org.blindassist.core;
import java.util.*;

/** Exact saved-name matching; never phonetic or fuzzy substitution. */
public final class ContactDirectory {
    private ContactDirectory() {}
    /** No call is placed until the chosen number is separately confirmed by the user. */
    public static final class Choice {
        public final String number, label;
        public Choice(String number,String label) {this.number=number;this.label=label;}
        public String description() {
            return label+" ending in "+ContactCallPolicy.lastFour(number);
        }
    }
    public static final class Match {
        public final String name, number, message;
        public final List<Choice> choices;
        private Match(String name,String number,String message,List<Choice> choices) {
            this.name=name;this.number=number;this.message=message;
            this.choices=Collections.unmodifiableList(new ArrayList<>(choices));
        }
        public boolean found() {return !number.isEmpty();}
        public boolean needsNumberChoice() {return !choices.isEmpty();}
        public Match choose(int index) {
            if(index<0 || index>=choices.size())throw new IllegalArgumentException("Invalid number choice");
            return new Match(name,choices.get(index).number,"",Collections.emptyList());
        }
        static Match fail(String message) {return new Match("","",message,Collections.emptyList());}
        static Match selected(String name,String number) {return new Match(name,number,"",Collections.emptyList());}
        static Match chooseNumber(String name,List<Choice> choices) {
            return new Match(name,"","This contact has more than one number.",choices);
        }
    }

    public static final class Phone {
        public final long id;
        public final String spokenName,number;
        final String type;
        public Phone(long id,String name,String number,String type) {this.id=id;this.spokenName=ContactCallPolicy.name(name);this.number=number;this.type=type;}
    }

    /** Never pick between different contacts inferred by competing STT hypotheses. */
    public static Match findRecognized(List<Phone> entries,List<String> hypotheses) {
        Match chosen=null;
        String failure="Contact not found. Try call contact, then say the full saved name.";
        if(hypotheses==null)return Match.fail(failure);
        int checked=0;
        for(String hypothesis:hypotheses) {
            if(++checked>5)break;
            String candidate=hypothesis==null?"":hypothesis.trim().replaceFirst("(?i)^call\\s+", "");
            Match match=find(entries,candidate);
            if(match.found() || match.needsNumberChoice()) {
                if(chosen!=null && !sameRecipient(chosen,match))
                    return Match.fail("More than one contact matches what I heard. Please say the full name.");
                if(chosen==null)chosen=match;
            } else if(match.message.startsWith("More than one")) {
                return match; // Ambiguous contacts must never silently resolve via another hypothesis.
            }
        }
        return chosen!=null?chosen:Match.fail(failure);
    }

    public static Match find(List<Phone> entries,String spokenName) {
        String requested=ContactCallPolicy.name(spokenName);
        if(requested.isEmpty())return Match.fail("Please say a saved contact name.");
        LinkedHashSet<Long> owners=new LinkedHashSet<>();
        for(Phone p:entries)if(p.spokenName.equals(requested))owners.add(p.id);
        if(owners.isEmpty()) {
            for(Phone p:entries) {
                if((" "+p.spokenName+" ").contains(" "+requested+" "))owners.add(p.id);
            }
        }
        if(owners.isEmpty())return Match.fail("Contact not found. Try call contact, then say the full saved name.");
        if(owners.size()!=1)return Match.fail("More than one person matches. Please say the full saved name.");
        long id=owners.iterator().next();
        Map<String,Choice> uniqueNumbers=new java.util.LinkedHashMap<>();
        String label="";
        for(Phone p:entries)if(p.id==id) {
            if(label.isEmpty())label=p.spokenName;
            String dial=p.number.replaceAll("[^0-9+]", "");
            String key=ContactCallPolicy.numberKey(dial);
            if(key.isEmpty())continue;
            String type=p.type;
            Choice choice=new Choice(dial,type);
            // Prefer explicitly labelled mobile representation for equivalent formatted numbers.
            if(!uniqueNumbers.containsKey(key) || type.equals("Mobile"))uniqueNumbers.put(key,choice);
        }
        if(uniqueNumbers.isEmpty())return Match.fail("No callable phone number is saved for that contact.");
        if(uniqueNumbers.size()==1)return Match.selected(label,uniqueNumbers.values().iterator().next().number);
        // Every distinct number requires a choice; labels never imply user intent.
        return Match.chooseNumber(label,new ArrayList<>(uniqueNumbers.values()));
    }

    private static boolean sameRecipient(Match a,Match b) {
        if(!a.name.equals(b.name) || !a.number.equals(b.number) || a.choices.size()!=b.choices.size())return false;
        for(int i=0;i<a.choices.size();i++)
            if(!ContactCallPolicy.numberKey(a.choices.get(i).number).equals(ContactCallPolicy.numberKey(b.choices.get(i).number)))return false;
        return true;
    }
}
