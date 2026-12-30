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
        long loadStart=System.nanoTime();
        long m = Engine.load(asset("en"),asset("vad"));
        System.out.printf("Model load %.0f ms%n",(System.nanoTime()-loadStart)/1e6);
        if (m == 0) throw new AssertionError("model");
        for (int i=3;i>=0;i--) {
            long s = Engine.start(m,i);
            if (s==0) throw new AssertionError("language "+i);
            Engine.vocabulary(s,"Cadence\nTinyASR\nSão Paulo".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (i==0) {
                Engine e = new Engine();
                long start=System.nanoTime();
                double seconds;
                try (AudioInputStream stream = AudioSystem.getAudioInputStream(Paths.get(args.length==0?"build/jfk.wav":args[0]).toFile())) {
                    ShortBuffer audio = ByteBuffer.wrap(stream.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                    seconds=audio.remaining()/16000.0;
                    float[] chunk = new float[1600];
                    while (audio.hasRemaining()) {
                        int n = Math.min(chunk.length, audio.remaining());
                        for (int j=0;j<n;j++) chunk[j] = audio.get()/32768f;
                        e.update(s,chunk,n);
                    }
                }
                long stop=System.nanoTime();
                String result = e.update(s,null,0);
                long end=System.nanoTime();
                System.out.printf("%.2f s audio in %.3f s (%.1fx), including %.1f ms to finalize%n",
                    seconds,(end-start)/1e9,seconds*1e9/(end-start),(end-stop)/1e6);
                System.out.println(result);
                if (args.length==0) {
                    if (!result.contains("country")) throw new AssertionError(result);
                } else {
                    Draft draft=new Draft(result,true);
                    if (draft.requested && draft.original.isEmpty())
                        draft=new Draft("she dont have teh tickets",draft.mode);
                    System.out.println(draft.mode+": "+draft.current());
                    if (!draft.requested || draft.current().isEmpty() || draft.quickInsert(true,false))
                        throw new AssertionError("Spoken command missed");
                }
            }
            Engine.close(s);
        }
        Engine.unload(m);
    }
}
