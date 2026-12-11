package com.example.biliaudio;
import android.content.Context;
import java.io.*;
/** Restrict IPC paths to private app files and generation-specific staging. */
public final class MediaPathPolicy {
 public static void validate(Context context,File input,File output,String mode)throws IOException{
  if(!"mp3".equals(mode)&&!"m4a".equals(mode))throw new IOException("Invalid mode");
  File root=context.getFilesDir().getCanonicalFile();
  File in=input.getCanonicalFile(),out=output.getCanonicalFile();
  String prefix=root.getPath()+File.separator;
  if(!in.getPath().startsWith(prefix)||!in.isFile())throw new IOException("Input must be a private existing file");
  if(!out.getPath().startsWith(prefix)||!out.getPath().contains(File.separator+".staging"+File.separator))throw new IOException("Output must be private staging");
  if(!out.getName().contains(".generation-"))throw new IOException("Missing fencing generation in output name");
  if(out.exists())throw new IOException("Staging output already exists");
 }
}
