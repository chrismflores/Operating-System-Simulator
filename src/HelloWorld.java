/**
 * HelloWorld - simple test program (from Project 1), used as the "init" process.
 *
 * Prints "Hello World" forever, calling cooperate() so the OS can switch to
 * other processes. Runs at Interactive priority.
 */
public class HelloWorld extends UserlandProcess {
    @Override
    public void main() {
        while (true) {
            System.out.println("Hello World");
            // Calls cooperate() to switch processes
            cooperate();
            try {
                Thread.sleep(50); // sleep for 50 ms
            } catch (Exception e) { }
        }
    }
}
