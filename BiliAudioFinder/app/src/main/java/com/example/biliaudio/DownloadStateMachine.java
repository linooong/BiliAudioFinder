package com.example.biliaudio;

import java.util.*;
/** Central validation for persisted task and segment transitions. */
public final class DownloadStateMachine {
 private static final Map<String,Set<String>> TASK=new HashMap<>();
 private static final Map<String,Set<String>> SEGMENT=new HashMap<>();
 private static void add(Map<String,Set<String>> map,String from,String... to){map.put(from,Collections.unmodifiableSet(new HashSet<>(Arrays.asList(to))));}
 static {
  add(TASK,"CREATED","RESOLVING","QUEUED","CANCELLED");
  add(TASK,"RESOLVING","QUEUED","RETRY_WAIT","FAILED","PAUSING","CANCELLED","RECOVERING");
  add(TASK,"QUEUED","DOWNLOADING","PAUSED","CANCELLED","RECOVERING","FAILED");
  add(TASK,"DOWNLOADING","PAUSING","RETRY_WAIT","VERIFYING","FAILED","CANCELLED","RECOVERING");
  add(TASK,"PAUSING","PAUSED","CANCELLED","RECOVERING");
  add(TASK,"PAUSED","QUEUED","CANCELLED","RECOVERING");
  add(TASK,"RETRY_WAIT","QUEUED","PAUSED","FAILED","CANCELLED","RECOVERING");
  add(TASK,"VERIFYING","MERGING","CONVERTING","COMPLETED","FAILED","RECOVERING","CANCELLED");
  add(TASK,"MERGING","CONVERTING","COMPLETED","FAILED","RECOVERING","CANCELLED");
  add(TASK,"CONVERTING","COMPLETED","FAILED","RECOVERING","CANCELLED");
  add(TASK,"RECOVERING","QUEUED","PAUSED","VERIFYING","MERGING","CONVERTING","COMPLETED","FAILED","CANCELLED");
  add(TASK,"FAILED","QUEUED","RECOVERING","CANCELLED");
  add(TASK,"COMPLETED");add(TASK,"CANCELLED");
  add(SEGMENT,"PENDING","DOWNLOADING","PAUSED","CANCELLED");
  add(SEGMENT,"DOWNLOADING","DOWNLOADED","PAUSED","RETRY_WAIT","FAILED","CANCELLED");
  add(SEGMENT,"DOWNLOADED","VERIFIED","PENDING","FAILED","CANCELLED");
  add(SEGMENT,"VERIFIED","PENDING");
  add(SEGMENT,"PAUSED","PENDING","DOWNLOADING","CANCELLED");
  add(SEGMENT,"RETRY_WAIT","PENDING","DOWNLOADING","FAILED","PAUSED","CANCELLED");
  add(SEGMENT,"FAILED","PENDING","CANCELLED");add(SEGMENT,"CANCELLED");
 }
 private DownloadStateMachine(){}
 public static boolean canTask(String from,String to){return TASK.containsKey(from)&&TASK.get(from).contains(to);}
 public static boolean canSegment(String from,String to){return SEGMENT.containsKey(from)&&SEGMENT.get(from).contains(to);}
 public static void requireTask(String from,String to){if(!canTask(from,to))throw new IllegalStateException("Invalid task transition: "+from+" -> "+to);}
 public static void requireSegment(String from,String to){if(!canSegment(from,to))throw new IllegalStateException("Invalid segment transition: "+from+" -> "+to);}
}
