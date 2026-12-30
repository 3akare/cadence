package local.cadence;

import java.util.concurrent.ArrayBlockingQueue;

// One microphone producer and one decoder. Never block the microphone on
// inference. A full queue fails the take instead of silently losing words.
final class AudioPipe {
    private static final float[] END=new float[0];
    private final ArrayBlockingQueue<float[]> queue=new ArrayBlockingQueue<>(101);
    volatile boolean stopped,cancelled,failed;

    boolean offer(float[] samples) {
        if (cancelled) return false;
        if (queue.remainingCapacity()<=1) {
            failed=true;
            return false;
        }
        return queue.offer(samples);
    }
    void finish() { queue.add(END); }
    void cancel() { cancelled=true; }
    float[] read() throws InterruptedException {
        float[] samples=queue.take();
        return samples==END?null:samples;
    }
}
