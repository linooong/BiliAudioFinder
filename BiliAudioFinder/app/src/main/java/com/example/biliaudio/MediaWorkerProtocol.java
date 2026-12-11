package com.example.biliaudio;
/** Messenger message codes for private remote media process. */
public final class MediaWorkerProtocol {
 private MediaWorkerProtocol() {}
 public static final int RUN=1, HEARTBEAT=2, FINISHED=3, FAILED=4, ABORT=5, STARTED=6;
 public static final String INPUT="input", OUTPUT="output", MODE="mode", JOB="job", GENERATION="generation", ERROR="error", PID="pid";
}
