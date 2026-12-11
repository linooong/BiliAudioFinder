package com.example.biliaudio;
import android.content.Context;
import android.content.SharedPreferences;
/** Persist network policy for UI and WorkManager. */
public final class DownloadPreferences {
 private static final String FILE="download_network_settings";
 public static NetworkPolicy.Mode mode(Context c){
  String value=c.getSharedPreferences(FILE,Context.MODE_PRIVATE).getString("mode","ANY");
  try{return NetworkPolicy.Mode.valueOf(value);}catch(Exception e){return NetworkPolicy.Mode.ANY;}
 }
 public static void mode(Context c,NetworkPolicy.Mode m){c.getSharedPreferences(FILE,Context.MODE_PRIVATE).edit().putString("mode",m.name()).apply();}
}
