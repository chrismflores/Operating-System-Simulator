/**
 * CpuBoundProcess - test program for priority demotion.
 *
 * A "CPU-bound" process always wants the CPU: it never calls OS.Sleep(), so it
 * runs until its quantum expires every time. Created as RealTime, it should be
 * demoted after more than 5 timeouts in a row: RealTime -> Interactive -> Background.
 */
public class CpuBoundProcess extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            System.out.println("CPU Bound (never sleeps)");
            cooperate();
            try {
                Thread.sleep(50);
            } catch (Exception e) { }
        }
    }
}
