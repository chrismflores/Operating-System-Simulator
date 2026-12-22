/**
 * IdleProcess - runs when nothing else needs the CPU.
 *
 * Created by OS.Startup() at Background priority. It never calls OS.Sleep(), so
 * there is always at least one process ready to run.
 */
public class IdleProcess extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            cooperate();
            try {
                Thread.sleep(50);
            } catch (Exception e) { }
        }
    }
}
