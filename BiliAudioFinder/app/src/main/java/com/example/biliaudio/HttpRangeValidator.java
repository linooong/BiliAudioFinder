package com.example.biliaudio;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure Java HTTP resume decision engine. No Android dependencies. */
public final class HttpRangeValidator {
    private static final Pattern PARTIAL = Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+|\\*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern UNSATISFIED = Pattern.compile("bytes \\*/(\\d+)", Pattern.CASE_INSENSITIVE);
    public enum Action { APPEND, RESTART, COMPLETE, FAIL }
    public static final class Decision {
        public final Action action;
        public final long total;
        public final String reason;
        Decision(Action a, long t, String r) { action=a; total=t; reason=r; }
    }
    private static Decision result(Action a,long t,String r) { return new Decision(a,t,r); }
    public static boolean strongEtag(String etag) {
        return etag != null && !etag.trim().isEmpty() && !etag.trim().toLowerCase(Locale.ROOT).startsWith("w/");
    }
    public static String ifRange(String etag, String lastModified) {
        if (strongEtag(etag)) return etag;
        return lastModified != null && !lastModified.trim().isEmpty() ? lastModified : null;
    }
    private static long number(String s) { try { return Long.parseLong(s); } catch (Exception e) { return -1; } }
    /** Called after receiving headers, before writing ANY response bytes to disk. */
    public static Decision decide(long localBytes, long previousTotal, String oldEtag, String oldModified,
                                  int code, String contentRange, long contentLength,
                                  String newEtag, String newModified) {
        if (localBytes < 0) return result(Action.FAIL,-1,"本地文件长度非法");
        if (code == 416) {
            Matcher m = UNSATISFIED.matcher(contentRange == null ? "" : contentRange.trim());
            if (!m.matches()) return result(Action.FAIL,-1,"416 缺少有效 Content-Range");
            long total = number(m.group(1));
            if (total >= 0 && localBytes == total && (previousTotal < 0 || previousTotal == total)
                && ifRange(oldEtag,oldModified) != null
                && validatorsAgree(oldEtag,oldModified,newEtag,newModified))
                return result(Action.COMPLETE,total,"本地长度与服务器一致；仍建议验证文件格式或哈希");
            return result(Action.FAIL,total,"416：本地大小与服务器不一致，需重新下载");
        }
        if (code == 200) {
            if (contentLength < -1) return result(Action.FAIL,-1,"非法 Content-Length");
            return result(Action.RESTART,contentLength,"服务器返回 200：必须从零覆盖临时文件");
        }
        if (code != 206) return result(Action.FAIL,-1,"HTTP " + code);
        Matcher m = PARTIAL.matcher(contentRange == null ? "" : contentRange.trim());
        if (!m.matches()) return result(Action.FAIL,-1,"206 缺少有效 Content-Range");
        long start=number(m.group(1)),end=number(m.group(2));
        long total="*".equals(m.group(3)) ? -1 : number(m.group(3));
        if (start != localBytes || end < start || (total >= 0 && end >= total))
            return result(Action.FAIL,total,"206 范围与本地偏移不一致");
        if (contentLength >= 0 && end-start+1 != contentLength)
            return result(Action.FAIL,total,"Content-Length 与 Content-Range 不一致");
        if (previousTotal >= 0 && total >= 0 && previousTotal != total)
            return result(Action.FAIL,total,"文件总长度发生变化");
        if (!validatorsAgree(oldEtag,oldModified,newEtag,newModified))
            return result(Action.FAIL,total,"ETag 或 Last-Modified 发生变化");
        if (localBytes > 0 && ifRange(oldEtag,oldModified) == null)
            return result(Action.FAIL,total,"缺少可靠的续传校验标识；请重新下载");
        return result(Action.APPEND,total,"已验证续传偏移及资源标识");
    }
    private static boolean validatorsAgree(String oldEtag,String oldModified,String newEtag,String newModified) {
        if (strongEtag(oldEtag) && (newEtag == null || !oldEtag.equals(newEtag))) return false;
        if (!strongEtag(oldEtag) && oldModified != null && (newModified == null || !oldModified.equals(newModified))) return false;
        return true;
    }
}
