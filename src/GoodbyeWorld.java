/**
 * GoodbyeWorld - simple test program (from Project 1).
 *
 * Prints "Goodbye World" forever, calling cooperate() so the OS can switch to
 * other processes. Main creates it at Background priority.
 */
public class GoodbyeWorld extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            System.out.println("Goodbye World");
            cooperate();
            try {
                Thread.sleep(50); // sleep for 50 ms
            } catch (Exception e) { }
        }
    }
}
