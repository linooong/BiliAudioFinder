package com.example.biliaudio;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Handler;
import android.os.Looper;
/** Reschedules eligible persisted work when network connectivity changes. */
public final class NetworkChangeWatcher implements AutoCloseable {
 private final ConnectivityManager manager;
 private final ConnectivityManager.NetworkCallback callback;
 public NetworkChangeWatcher(Context context){
  Context app=context.getApplicationContext();
  manager=(ConnectivityManager)app.getSystemService(Context.CONNECTIVITY_SERVICE);
  callback=new ConnectivityManager.NetworkCallback(){
   @Override public void onAvailable(Network network){if(NetworkPolicy.allowed(app,DownloadPreferences.mode(app)))WorkRetryScheduler.wake(app);}
  };
  manager.registerDefaultNetworkCallback(callback,new Handler(Looper.getMainLooper()));
 }
 @Override public void close(){manager.unregisterNetworkCallback(callback);}
}
