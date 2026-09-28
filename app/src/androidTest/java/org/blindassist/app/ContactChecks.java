package org.blindassist.app;

import android.app.Instrumentation;
import android.content.*;
import android.os.Bundle;
import android.widget.EditText;
import java.lang.reflect.*;

/** Scoped SOS command checks; never calls or sends SMS and restores the saved contact. */
final class ContactChecks {
    private final Instrumentation test;
    ContactChecks(Instrumentation test){this.test=test;}
    private void require(boolean value){if(!value)throw new AssertionError("Contact check failed");}
    void run(){
        SharedPreferences data=test.getTargetContext().getSharedPreferences("accessibility",Context.MODE_PRIVATE);
        boolean existed=data.contains("emergencyPhone");String original=data.getString("emergencyPhone","");
        Bundle result=new Bundle();Throwable[] failure={null};
        try {
            MainActivity activity=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            test.runOnMainSync(()->{
                try {
                    Method command=MainActivity.class.getDeclaredMethod("handleCommand",String.class);command.setAccessible(true);
                    Field field=MainActivity.class.getDeclaredField("contactInput");field.setAccessible(true);
                    EditText input=(EditText)field.get(activity);
                    AppPreferences prefs=new AppPreferences(activity);
                    command.invoke(activity,"open s o s");
                    command.invoke(activity,"add phone number plus nine one nine eight seven six five four three two one zero");
                    require(input.getText().toString().equals("+919876543210"));require(prefs.contact().equals(original));
                    command.invoke(activity,"save contact");require(new AppPreferences(activity).contact().equals("+919876543210"));
                    command.invoke(activity,"change phone number plus nine one eight two one seven eight one six six four one");
                    require(input.getText().toString().equals("+918217816641"));require(prefs.contact().equals("+919876543210"));
                    command.invoke(activity,"save contact");require(new AppPreferences(activity).contact().equals("+918217816641"));
                    command.invoke(activity,"add phone number one cat two");require(input.getText().toString().equals("+918217816641"));
                    input.setText("123");command.invoke(activity,"save contact");require(prefs.contact().equals("+918217816641"));
                    input.setText(original);
                } catch(Throwable error){failure[0]=error;}
            });
            if(failure[0]!=null)throw new AssertionError(failure[0]);
            result.putString("stream","PASS: add/change field only, explicit save, persistence reload, invalid edit and invalid save. Original contact restored.\n");
        } catch(Throwable error){failure[0]=error;result.putString("stream","FAIL: "+error.getClass().getSimpleName());}
        finally {SharedPreferences.Editor edit=data.edit();if(existed)edit.putString("emergencyPhone",original);else edit.remove("emergencyPhone");edit.commit();}
        test.finish(failure[0]==null?-1:0,result);
    }
}
