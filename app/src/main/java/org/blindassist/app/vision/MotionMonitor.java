package org.blindassist.app.vision;
import android.content.Context;import android.hardware.*;import android.os.SystemClock;
/** Motion veto only; never derives a route or distance from inertial sensors. */
public final class MotionMonitor implements SensorEventListener,AutoCloseable {
 private final SensorManager manager;private volatile long gyroAt,accelAt;private volatile double gyro,accel;
 public MotionMonitor(Context context){manager=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);}
 public void start(){if(manager==null)return;manager.unregisterListener(this);for(int type:new int[]{Sensor.TYPE_GYROSCOPE,Sensor.TYPE_LINEAR_ACCELERATION}){Sensor sensor=manager.getDefaultSensor(type);if(sensor!=null)manager.registerListener(this,sensor,SensorManager.SENSOR_DELAY_UI);}}
 public boolean moving(){long now=SystemClock.elapsedRealtime();return now-gyroAt<500&&gyro>.35||now-accelAt<500&&accel>1.5;}
 public void onSensorChanged(SensorEvent e){double n=Math.sqrt(e.values[0]*e.values[0]+e.values[1]*e.values[1]+e.values[2]*e.values[2]);if(e.sensor.getType()==Sensor.TYPE_GYROSCOPE){gyro=n;gyroAt=SystemClock.elapsedRealtime();}else{accel=n;accelAt=SystemClock.elapsedRealtime();}}
 public void onAccuracyChanged(Sensor sensor,int accuracy){}
 public void close(){if(manager!=null)manager.unregisterListener(this);gyroAt=accelAt=0;gyro=accel=0;}
}
