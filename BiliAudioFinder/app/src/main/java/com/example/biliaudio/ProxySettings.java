package com.example.biliaudio;
import android.content.Context;
import java.net.*;
/** User-controlled proxy settings. Does not alter authentication or platform access rights. */
public final class ProxySettings {
 public enum Type { NONE, HTTP, SOCKS }
 public static void save(Context context,Type type,String host,int port){
  if(type!=Type.NONE&&(host==null||host.trim().isEmpty()||port<1||port>65535))throw new IllegalArgumentException("Invalid proxy");
  context.getSharedPreferences("proxy",Context.MODE_PRIVATE).edit().putString("type",type.name()).putString("host",host).putInt("port",port).apply();
 }
 public static Proxy get(Context context){
  android.content.SharedPreferences p=context.getSharedPreferences("proxy",Context.MODE_PRIVATE);
  Type type;try{type=Type.valueOf(p.getString("type","NONE"));}catch(Exception e){return Proxy.NO_PROXY;}
  if(type==Type.NONE)return Proxy.NO_PROXY;
  String host=p.getString("host","");int port=p.getInt("port",0);
  if(host.isEmpty()||port<1||port>65535)return Proxy.NO_PROXY;
  return new Proxy(type==Type.HTTP?Proxy.Type.HTTP:Proxy.Type.SOCKS,new InetSocketAddress(host,port));
 }
 public static HttpURLConnection connect(Context context,String url)throws Exception{
  if(!NetworkPolicy.validHttps(url))throw new IllegalArgumentException("HTTPS required");
  HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection(get(context));
  c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);return c;
 }
}
