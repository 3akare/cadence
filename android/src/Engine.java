package local.cadence;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

final class Engine {
    static {
        System.loadLibrary("cadence");
        System.loadLibrary("speech");
    }
    static native boolean allowed(int type);
    static native long load(ByteBuffer model, ByteBuffer vad);
    static native void unload(long model);
    static native long start(long model, int language);
    static native void vocabulary(long session,byte[] words);
    static native void close(long session);
    private static native byte[][] process(long session, float[] pcm, int count);

    private final StringBuilder committed = new StringBuilder();

    String update(long session, float[] pcm, int count) {
        byte[][] events = process(session, pcm, count);
        if (events == null) throw new IllegalStateException();
        if (pcm!=null && events[0].length==0 && events[1].length==0) return "";
        String words = new String(events[0], StandardCharsets.UTF_8);
        if (!words.isEmpty()) {
            if (committed.length() > 0) committed.append(' ');
            committed.append(words);
        }
        String partial = pcm == null ? "" : new String(events[1], StandardCharsets.UTF_8);
        return (committed + " " + partial).trim();
    }
}
