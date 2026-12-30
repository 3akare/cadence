package local.cadence;

import java.nio.*;
import java.nio.file.*;
import javax.sound.sampled.*;

public class Smoke {
    static ByteBuffer asset(String file) throws Exception {
        byte[] bytes = Files.readAllBytes(Paths.get("build/assets/" + file));
        return ByteBuffer.allocateDirect(bytes.length).put(bytes).flip();
    }
    public static void main(String[] args) throws Exception {
        if (!Engine.allowed(1) || Engine.allowed(129)) throw new AssertionError();
        long m = Engine.load(asset("en"),asset("vad"));
        if (m == 0) throw new AssertionError("model");
        for (int i=3;i>=0;i--) {
            long s = Engine.start(m,i);
            if (s==0) throw new AssertionError("language "+i);
            if (i==0) {
                Engine e = new Engine();
                try (AudioInputStream stream = AudioSystem.getAudioInputStream(Paths.get("build/jfk.wav").toFile())) {
                    ShortBuffer audio = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                    float[] chunk = new float[1600];
                    while (audio.hasRemaining()) {
                        int n = Math.min(chunk.length, audio.remaining());
                        for (int j=0;j<n;j++) chunk[j] = audio.get()/32768f;
                        e.update(s,chunk,n);
                    }
                }
                String result = e.update(s,null,0);
                System.out.println(result);
                if (!result.contains("country")) throw new AssertionError(result);
            }
            Engine.close(s);
        }
        Engine.unload(m);
    }
}
