package local.cadence;

public class AudioPipeTest {
    public static void main(String[] args) throws Exception {
        AudioPipe delayed=new AudioPipe();
        for (int i=0;i<100;i++) assert delayed.offer(new float[]{i});
        delayed.stopped=true;
        delayed.finish();
        for (int i=0;i<100;i++) assert delayed.read()[0]==i;
        assert delayed.read()==null && !delayed.failed;

        AudioPipe overflow=new AudioPipe();
        for (int i=0;i<100;i++) assert overflow.offer(new float[]{i});
        assert !overflow.offer(new float[]{100}) && overflow.failed;
        overflow.finish();

        AudioPipe cancelled=new AudioPipe();
        cancelled.cancel();
        assert !cancelled.offer(new float[]{1});
        cancelled.finish();
        assert cancelled.read()==null;

        AudioPipe live=new AudioPipe();
        Thread mic=new Thread(()->{
            try {
                for (int i=0;i<64;i++) live.offer(new float[]{i});
            } finally { live.finish(); }
        });
        mic.start();
        for (int i=0;i<64;i++) assert live.read()[0]==i;
        assert live.read()==null;
        mic.join();
        System.out.println("Audio buffering checks passed");
    }
}
