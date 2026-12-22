/**
 * RealTimeSleeper - test program for Sleep() and for staying real-time.
 *
 * A well-behaved real-time process: it does a little work, then calls OS.Sleep()
 * before its quantum is up. Sleeping resets its timeout count, so it should never
 * be demoted. It also exercises the scheduler's sleep/wake-up code.
 */
public class RealTimeSleeper extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            System.out.println("RealTime Sleeper (wakes every 100ms)");
            cooperate();
            OS.Sleep(100);
        }
    }
}
