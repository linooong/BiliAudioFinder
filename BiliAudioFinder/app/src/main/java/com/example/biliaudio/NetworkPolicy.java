package com.example.biliaudio;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.net.URI;
/** Connectivity and URL policy for authorized generic downloads. */
public final class NetworkPolicy {
 public enum Mode { ANY, WIFI_ONLY, CELLULAR_ONLY }
 private NetworkPolicy(){}
 public static boolean allowed(Context context,Mode mode){
  ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
  if(cm==null)return false;Network n=cm.getActiveNetwork();if(n==null)return false;
  NetworkCapabilities caps=cm.getNetworkCapabilities(n);
  if(caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))return false;
  if(mode==Mode.WIFI_ONLY)return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
  if(mode==Mode.CELLULAR_ONLY)return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
  return true;
 }
 public static boolean validHttps(String value){
  try{URI u=new URI(value);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&!u.getHost().isEmpty()&&u.getUserInfo()==null;}
  catch(Exception ex){return false;}
 }
}
