import java.util.Arrays;

/**
 * Ping - test program for message passing (pairs with Pong).
 *
 * Finds Pong with GetPidByName(), sends it a message, waits for the reply, then
 * sends the next one with "what" one higher, for ROUNDS rounds. Then it ends.
 *
 * Right after each send it overwrites its own data array. Pong should still see
 * the original text, which proves the kernel delivered a copy.
 */
public class Ping extends UserlandProcess {
    static final int ROUNDS = 10;

    @Override
    public void main() {
        int pong = findPid("Pong");
        System.out.println("I am PING (pid " + OS.GetPid() + "), pong = " + pong);

        for (int what = 0; what < ROUNDS; what++) {
            byte[] data = ("ping #" + what).getBytes();
            OS.SendMessage(new KernelMessage(pong, what, data));
            Arrays.fill(data, (byte) 'X'); // must not change the message Pong receives

            KernelMessage reply = OS.WaitForMessage();
            System.out.println("  PING: " + reply);
        }

        System.out.println("PING finished " + ROUNDS + " rounds, done");
    }

    /** Waits until a process with that name exists (it may not be created yet). */
    static int findPid(String name) {
        int pid;
        while ((pid = OS.GetPidByName(name)) == -1) {
            OS.Sleep(10);
        }
        return pid;
    }
}
