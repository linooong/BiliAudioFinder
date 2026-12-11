package com.example.biliaudio;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.database.Cursor;
import android.widget.*;
import android.view.View;
import android.net.Uri;
import java.util.regex.*;
import java.net.*;
import java.io.*;
import org.json.JSONObject;
import java.util.*;
import java.io.File;

public final class MainActivity extends Activity {
 private EditText input; private TextView status,info; private LinearLayout list,candidates;
 private DownloadDatabaseHelper store; private UnifiedDownloads downloads;
 private MpdBatchDownloader mpdJob;
 private NetworkPolicy.Mode networkMode=NetworkPolicy.Mode.ANY;
 private NetworkChangeWatcher networkWatcher;
 private String currentBv=""; private long currentCid=0;
 private Handler handler=new Handler(Looper.getMainLooper()); private boolean running=true;
 private static final Pattern BV=Pattern.compile("BV[0-9A-Za-z]{10}");
 @Override public void onCreate(Bundle state){super.onCreate(state);
  store=new DownloadDatabaseHelper(this);downloads=new UnifiedDownloads(this,store);WorkRetryScheduler.install(this);networkMode=DownloadPreferences.mode(this);networkWatcher=new NetworkChangeWatcher(this);
  new Thread(()->{try{LegacyTaskMigration.importOnce(this,store);}catch(Exception ignored){}}).start();
  LinearLayout root=new LinearLayout(this);root.setPadding(14,14,14,14);root.setOrientation(LinearLayout.VERTICAL);setContentView(root);
  TextView title=new TextView(this);title.setText("B站音频助手 · 下载安全版");title.setTextSize(22);root.addView(title);
  input=new EditText(this);input.setSingleLine(true);input.setHint("BV号、公开音频 HTTPS 链接、MPD 或 M3U8");root.addView(input);
  Spinner networkSelector=new Spinner(this);
  String[] networkLabels={"所有网络","仅 Wi-Fi","仅移动网络"};
  ArrayAdapter<String> networkAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,networkLabels);
  networkAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
  networkSelector.setAdapter(networkAdapter);networkSelector.setSelection(networkMode==NetworkPolicy.Mode.WIFI_ONLY?1:networkMode==NetworkPolicy.Mode.CELLULAR_ONLY?2:0);root.addView(networkSelector);
  networkSelector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){networkMode=position==1?NetworkPolicy.Mode.WIFI_ONLY:position==2?NetworkPolicy.Mode.CELLULAR_ONLY:NetworkPolicy.Mode.ANY;DownloadPreferences.mode(MainActivity.this,networkMode);}
   @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
  });
  Button proxyButton=new Button(this);proxyButton.setText("设置 HTTP/SOCKS 代理");root.addView(proxyButton);
  proxyButton.setOnClickListener(v->{
   EditText host=new EditText(this);host.setHint("代理主机（留空表示关闭）");
   EditText port=new EditText(this);port.setHint("端口，例如 8080");port.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
   Spinner type=new Spinner(this);type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,new String[]{"HTTP","SOCKS"}));
   LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.addView(type);form.addView(host);form.addView(port);
   new android.app.AlertDialog.Builder(this).setTitle("网络代理").setView(form).setNegativeButton("取消",null)
    .setNeutralButton("关闭代理",(d,w)->ProxySettings.save(this,ProxySettings.Type.NONE,"",0))
    .setPositiveButton("保存",(d,w)->{try{ProxySettings.save(this,type.getSelectedItemPosition()==0?ProxySettings.Type.HTTP:ProxySettings.Type.SOCKS,host.getText().toString().trim(),Integer.parseInt(port.getText().toString()));info.setText("代理配置已保存；新建连接生效");}catch(Exception e){info.setText("代理设置无效："+e.getMessage());}}).show();
  });
  Button metadata=new Button(this);metadata.setText("获取公开视频信息");root.addView(metadata);
  Button dash=new Button(this);dash.setText("查询公开 DASH 音轨");root.addView(dash);
  Button assemble=new Button(this);assemble.setText("组装本地 init.mp4 + seg_001.m4s...");root.addView(assemble);
  Button remux=new Button(this);remux.setText("将最近下载的 MP4/M4S 转封装为 M4A");root.addView(remux);
  Button mpd=new Button(this);mpd.setText("下载静态 MPD 分段（粘贴 HTTPS MPD 地址）");root.addView(mpd);
  Button mp3=new Button(this);mp3.setText("本地音频转 MP3（需要 ARM64 LAME）");root.addView(mp3);
  Button startBg=new Button(this);startBg.setText("启动后台下载服务");root.addView(startBg);
  Button stopBg=new Button(this);stopBg.setText("停止后台下载服务");root.addView(stopBg);
  startBg.setOnClickListener(v->{Intent service=new Intent(this,DownloadForegroundService.class);service.setAction(DownloadForegroundService.ACTION_START);if(Build.VERSION.SDK_INT>=26)startForegroundService(service);else startService(service);info.setText("后台服务启动请求已发送");});
  stopBg.setOnClickListener(v->{Intent service=new Intent(this,DownloadForegroundService.class);service.setAction(DownloadForegroundService.ACTION_STOP);startService(service);info.setText("后台服务停止请求已发送");});
  Button download=new Button(this);download.setText("下载 HTTPS 音频直链");root.addView(download);
  info=new TextView(this);info.setText("不支持绕过会员、付费或 DRM；下载前请确认有权保存。");root.addView(info);
  candidates=new LinearLayout(this);candidates.setOrientation(LinearLayout.VERTICAL);root.addView(candidates);
  status=new TextView(this);root.addView(status);
  ScrollView scroll=new ScrollView(this);list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  metadata.setOnClickListener(v->lookup());mpd.setOnClickListener(v->downloadMpd());mp3.setOnClickListener(v->convertMp3());
  dash.setOnClickListener(v->queryDash());assemble.setOnClickListener(v->assembleLocal());remux.setOnClickListener(v->remuxLocal());
  download.setOnClickListener(v->{String url=input.getText().toString().trim();try{URI u=new URI(url);if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null)throw new Exception();if(!NetworkPolicy.allowed(this,networkMode)){info.setText("当前网络不符合所选下载条件");return;}
    GenericMediaLinks.Type type=GenericMediaLinks.classify(url);
    if(type==GenericMediaLinks.Type.DASH_MPD){downloadMpd();return;}
    if(type==GenericMediaLinks.Type.HLS_M3U8){
     File target=new File(downloads.directory(),"hls_"+System.currentTimeMillis()+".ts");
     info.setText("正在下载未加密 HLS VOD 分片...");
     new Thread(()->{try{HlsAudioDownloader.download(this,url,target,(done,total)->runOnUiThread(()->info.setText("HLS 分片 "+done+"/"+total)));runOnUiThread(()->info.setText("HLS TS 已保存："+target.getName()));}catch(Exception ex){runOnUiThread(()->info.setText("HLS 下载失败："+ex.getMessage()));}}).start();return;
    }
    if(type!=GenericMediaLinks.Type.AUDIO){info.setText("请粘贴可直接访问的音频文件或 MPD 地址");return;}
    downloads.enqueue(url);WorkRetryScheduler.wake(this);refresh();}catch(Exception e){Toast.makeText(this,"请输入合法 HTTPS 音频直链",Toast.LENGTH_LONG).show();}});
  handler.post(new Runnable(){@Override public void run(){if(!running)return;refresh();handler.postDelayed(this,1800);}});
 }
 private void lookup(){Matcher m=BV.matcher(input.getText().toString());if(!m.find()){info.setText("未找到 BV 号");return;}String bv=m.group();info.setText("正在查询 "+bv);
  new Thread(()->{String message;HttpURLConnection c=null;try{c=(HttpURLConnection)new URL("https://api.bilibili.com/x/web-interface/view?bvid="+bv).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(10000);if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){bytes.write(buf,0,n);if(bytes.size()>2000000)throw new IOException("响应过大");}}JSONObject response=new JSONObject(bytes.toString("UTF-8"));if(response.optInt("code",-1)!=0)throw new IOException(response.optString("message"));JSONObject data=response.getJSONObject("data");message=data.optString("title")+"\n封面："+data.optString("pic");long cid=data.optLong("cid");runOnUiThread(()->{currentBv=bv;currentCid=cid;});}catch(Exception e){message="获取失败："+e.getMessage();}finally{if(c!=null)c.disconnect();}String finalMessage=message;runOnUiThread(()->info.setText(finalMessage));}).start();
 }
 private JSONObject getJson(String url)throws Exception{HttpURLConnection c=ProxySettings.connect(this,url);c.setConnectTimeout(10000);c.setReadTimeout(15000);try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){out.write(b,0,n);if(out.size()>2000000)throw new IOException("响应过大");}}return new JSONObject(out.toString("UTF-8"));}finally{c.disconnect();}}
 private void queryDash(){if(currentBv.isEmpty()||currentCid==0){info.setText("请先解析 BV 号");return;}String bv=currentBv;long cid=currentCid;info.setText("查询公开音轨中...");candidates.removeAllViews();new Thread(()->{try{JSONObject json=getJson("https://api.bilibili.com/x/player/playurl?bvid="+bv+"&cid="+cid+"&qn=16&fnval=16");List<DashAudio.Track> tracks=DashAudio.parsePublicAudio(json);runOnUiThread(()->{if(tracks.isEmpty()){info.setText("公开接口未返回音轨，可能需要授权");return;}info.setText("发现 "+tracks.size()+" 个候选音轨；仅下载有权保存的资源");for(DashAudio.Track t:tracks){Button b=new Button(this);b.setText("下载音轨 "+t.id+" ("+t.codecs+")");b.setOnClickListener(v->{downloads.enqueue(t.url);refresh();});candidates.addView(b);}});}catch(Exception e){runOnUiThread(()->info.setText("查询失败："+e.getMessage()));}}).start();}
 private void assembleLocal(){File dir=downloads.directory(),init=new File(dir,"init.mp4");File[] all=dir.listFiles();List<File> parts=new ArrayList<>();if(all!=null)for(File f:all)if(f.getName().matches("seg_[0-9]{3,}\\.m4s"))parts.add(f);parts.sort(Comparator.comparing(File::getName));if(!init.isFile()||parts.isEmpty()){info.setText("需要在应用 Music 目录放置 init.mp4 和 seg_001.m4s 等片段");return;}File output=new File(dir,"assembled_"+System.currentTimeMillis()+".mp4");new Thread(()->{try{FragmentedMp4.assemble(init,parts,output);runOnUiThread(()->info.setText("组装完成："+output.getName()));}catch(Exception e){runOnUiThread(()->info.setText("组装失败："+e.getMessage()));}}).start();}
 private void remuxLocal(){File[] files=downloads.directory().listFiles();File selected=null;if(files!=null)for(File f:files)if(f.isFile()&&f.getName().endsWith(".part")==false&&(selected==null||f.lastModified()>selected.lastModified())){try{if(AudioFileTypes.mp4Like(f))selected=f;}catch(Exception ignored){}}if(selected==null){info.setText("未找到本地 MP4/M4S 文件");return;}File inputFile=selected,output=new File(downloads.directory(),selected.getName()+".m4a");new Thread(()->{try{DashAudio.remuxToM4a(inputFile,output);runOnUiThread(()->info.setText("M4A 已生成："+output.getName()));}catch(Exception e){runOnUiThread(()->info.setText("转封装失败："+e.getMessage()));}}).start();}
 private void downloadMpd(){String url=input.getText().toString().trim();if(!url.startsWith("https://")){info.setText("请输入 HTTPS MPD 地址");return;}if(mpdJob!=null){info.setText("已有分段下载任务，请稍候");return;}mpdJob=new MpdBatchDownloader(this);MpdBatchDownloader job=mpdJob;new Thread(()->{try{JSONObject unused=null;HttpURLConnection c=ProxySettings.connect(this,url);c.setConnectTimeout(12000);c.setReadTimeout(15000);ByteArrayOutputStream bytes=new ByteArrayOutputStream();try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());try(InputStream in=c.getInputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){bytes.write(buf,0,n);if(bytes.size()>2000000)throw new IOException("MPD too large");}}}finally{c.disconnect();}MpdTimeline.Plan plan=MpdTimeline.parse(bytes.toString("UTF-8"),url,1000);File dir=new File(downloads.directory(),"mpd_"+System.currentTimeMillis());job.download(plan,dir,(done,total,size,message)->runOnUiThread(()->info.setText("DASH "+done+"/"+total+"，"+size+" bytes："+message)));File out=new File(dir,"assembled.mp4");List<File> parts=new ArrayList<>();for(int i=1;i<=plan.media.size();i++)parts.add(new File(dir,String.format(Locale.ROOT,"seg_%05d.m4s",i)));FragmentedMp4.assemble(new File(dir,"init.mp4"),parts,out);OutputVerifier.verify(out,Math.max(1,plan.expectedDurationUs-1000000L),plan.expectedDurationUs+1000000L,null);runOnUiThread(()->info.setText("分段组装完成："+out.getAbsolutePath()));}catch(Exception e){runOnUiThread(()->info.setText("MPD 下载失败："+e.getMessage()));}finally{runOnUiThread(()->mpdJob=null);}}).start();}
 private void convertMp3(){if(!Mp3Encoder.isAvailable()){info.setText("当前构建未包含 ARM64 LAME 原生库");return;}File[] files=downloads.directory().listFiles();File selected=null;if(files!=null)for(File f:files)if(f.isFile()&&!f.getName().endsWith(".part")&&(selected==null||f.lastModified()>selected.lastModified()))selected=f;if(selected==null){info.setText("无本地音频文件");return;}File inputFile=selected,output=new File(downloads.directory(),selected.getName()+".mp3");new Thread(()->{try{Mp3Transcoder.convert(inputFile,output);runOnUiThread(()->info.setText("MP3 转换完成："+output.getName()));}catch(Exception e){runOnUiThread(()->info.setText("MP3 转换失败："+e.getMessage()));}}).start();}
 private void refresh(){if(!running)return;list.removeAllViews();try(Cursor c=downloads.all()){int count=0;while(c.moveToNext()){count++;String id=c.getString(c.getColumnIndexOrThrow("task_id"));String state=c.getString(c.getColumnIndexOrThrow("status"));String name=c.getString(c.getColumnIndexOrThrow("title"));long done=c.getLong(c.getColumnIndexOrThrow("downloaded_bytes"));int totalIndex=c.getColumnIndexOrThrow("expected_bytes");long total=c.isNull(totalIndex)?-1:c.getLong(totalIndex);TextView row=new TextView(this);row.setText(name+"  "+state+"  "+done+"/"+(total<0?"?":total));list.addView(row);LinearLayout buttons=new LinearLayout(this);if("DOWNLOADING".equals(state)||"QUEUED".equals(state)){Button b=new Button(this);b.setText("暂停");b.setOnClickListener(v->downloads.pause(id));buttons.addView(b);}if("PAUSED".equals(state)||"FAILED".equals(state)){Button b=new Button(this);b.setText("继续");b.setOnClickListener(v->downloads.resume(id));buttons.addView(b);}if(!"COMPLETED".equals(state)&&!"CANCELLED".equals(state)){Button b=new Button(this);b.setText("取消");b.setOnClickListener(v->downloads.cancel(id));buttons.addView(b);}list.addView(buttons);}status.setText("任务数："+count);}catch(Exception e){status.setText("读取任务失败："+e.getMessage());}}
 @Override protected void onDestroy(){running=false;handler.removeCallbacksAndMessages(null);networkWatcher.close();store.close();super.onDestroy();}
}
