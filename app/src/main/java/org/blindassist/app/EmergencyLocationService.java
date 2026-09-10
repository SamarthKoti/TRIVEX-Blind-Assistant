package org.blindassist.app;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.*;
import org.blindassist.core.AssistantCommand;

/** One user-requested location SMS; survives the call UI, never restarts or tracks continuously. */
public final class EmergencyLocationService extends Service {
    private final Handler main=new Handler(Looper.getMainLooper());
    private SosController worker;
    private ResultReceiver receiver;
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override @SuppressWarnings("deprecation") public int onStartCommand(Intent intent,int flags,int startId) {
        if(worker!=null)return START_NOT_STICKY;
        if(intent==null) { stopSelf();return START_NOT_STICKY; }
        receiver=intent.getParcelableExtra("receiver");
        String recipient=AssistantCommand.normalizePhone(intent.getStringExtra("recipient"));
        if(recipient.isEmpty()) { stopSelf();return START_NOT_STICKY; }
        try {
            NotificationManager notifications=getSystemService(NotificationManager.class);
            notifications.createNotificationChannel(new NotificationChannel("emergency_location","Emergency location",NotificationManager.IMPORTANCE_LOW));
            Notification notification=new Notification.Builder(this,"emergency_location")
                    .setSmallIcon(R.drawable.ic_location).setContentTitle("TRIVEX SOS")
                    .setContentText("Sending your current location to your trusted contact")
                    .setOngoing(true).build();
            if(Build.VERSION.SDK_INT>=29)startForeground(410,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(410,notification);
            worker=new SosController(this,new AppPreferences(this),this::report);
            // Establish foreground location access before the Activity launches the call UI.
            if(receiver!=null)receiver.send(1,Bundle.EMPTY);
            main.postDelayed(() -> { report("Emergency location request timed out. SMS delivery is not confirmed.");stopSelf(); },45000);
            worker.locateForEmergency(recipient,this::stopSelf);
        } catch(RuntimeException error) {
            report("Emergency location could not start. No SMS was sent.");
            if(receiver!=null)receiver.send(1,Bundle.EMPTY);
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    private void report(String message) {
        Bundle data=new Bundle();data.putString("message",message);
        if(receiver!=null)receiver.send(0,data);
    }
    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if(worker!=null)worker.close();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
