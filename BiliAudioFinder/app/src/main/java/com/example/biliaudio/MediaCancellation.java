package com.example.biliaudio;
import java.io.InterruptedIOException;
/** Cooperative cancellation gate checked during media sample processing and before publishing output. */
public interface MediaCancellation {
 void checkpoint() throws InterruptedIOException;
 MediaCancellation NONE = () -> {};
}
