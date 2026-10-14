package org.blindassist.app.call;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.ContactsContract;
import org.blindassist.core.ContactCallPolicy;
import org.blindassist.core.ContactDirectory;
import org.blindassist.core.ContactDirectory.Match;
import org.blindassist.core.ContactDirectory.Phone;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads Android Contacts only after READ_CONTACTS is granted. No network or persistent copies. */
public final class ContactPhonebook {
    private ContactPhonebook() {}

    public static boolean permitted(Context context) {
        return context.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;
    }

    private static List<Phone> read(Context context) {
        if(!permitted(context))return Collections.emptyList();
        ArrayList<Phone> entries=new ArrayList<>();
        String[] columns={ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE};
        try(Cursor cursor=context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,columns,null,null,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" COLLATE NOCASE ASC")) {
            if(cursor==null)return entries;
            while(cursor.moveToNext()) {
                String name=ContactCallPolicy.name(cursor.getString(1));
                String number=cursor.getString(2);
                if(name.isEmpty() || number==null)continue;
                String digits=number.replaceAll("[^0-9+]", "");
                int digitCount=digits.replaceAll("[^0-9]", "").length();
                if(digitCount<7 || digitCount>15 || !digits.matches("\\+?[0-9]+"))continue;
                entries.add(new Phone(cursor.getLong(0),name,number,typeLabel(cursor.getInt(3))));
            }
        } catch(SecurityException | IllegalArgumentException ignored) {
            return Collections.emptyList();
        }
        return entries;
    }

    /** Bounded Vosk grammar so a large phonebook cannot displace core accessibility commands. */
    public static List<String> recognitionPhrases(Context context) {
        List<Phone> entries=read(context);
        LinkedHashSet<String> full=new LinkedHashSet<>();
        Map<String,Set<Long>> firstOwners=new HashMap<>();
        for(Phone p:entries) {
            full.add(p.spokenName);
            String first=p.spokenName.split(" ")[0];
            firstOwners.computeIfAbsent(first,k->new HashSet<>()).add(p.id);
        }
        ArrayList<String> phrases=new ArrayList<>();
        for(String name:full) {
            if(phrases.size()>=140)break;
            phrases.add("call "+name);
        }
        for(Map.Entry<String,Set<Long>> item:firstOwners.entrySet()) {
            if(phrases.size()>=180)break;
            String first=item.getKey();
            if(item.getValue().size()==1 && !full.contains(first))phrases.add("call "+first);
        }
        return phrases;
    }

    public static Match findRecognized(Context context,List<String> hypotheses) {
        return ContactDirectory.findRecognized(read(context),hypotheses);
    }
    public static Match find(Context context,String spokenName) {
        return ContactDirectory.find(read(context),spokenName);
    }

    private static String typeLabel(int type) {
        switch(type) {
            case ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE:
            case ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE: return "Mobile";
            case ContactsContract.CommonDataKinds.Phone.TYPE_HOME: return "Home";
            case ContactsContract.CommonDataKinds.Phone.TYPE_WORK: return "Work";
            default: return "Other";
        }
    }
}
