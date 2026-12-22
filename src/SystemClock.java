import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * SystemClock - demo process: a well-behaved real-time service.
 *
 * Prints the time a few times, sleeping between ticks with OS.Sleep(). Because
 * it gives up the CPU before its quantum ends, it is never demoted.
 */
public class SystemClock extends UserlandProcess {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    @Override
    public void main() {
        for (int tick = 1; tick <= 6; tick++) {
            System.out.println("[SystemClock] tick " + tick + " at " + LocalTime.now().format(FORMAT));
            OS.Sleep(400);
        }
        System.out.println("[SystemClock] Done. I slept between ticks, so I stayed RealTime.");
    }
}
