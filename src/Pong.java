/**
 * Pong - test program for message passing (pairs with Ping).
 *
 * Finds Ping with GetPidByName(), then waits for each message and replies with
 * the same "what". It doesn't run at all while waiting. After the last round it
 * ends, and the kernel removes it from its process list.
 */
public class Pong extends UserlandProcess {
    @Override
    public void main() {
        int ping = Ping.findPid("Ping");
        System.out.println("I am PONG (pid " + OS.GetPid() + "), ping = " + ping);

        for (int round = 0; round < Ping.ROUNDS; round++) {
            KernelMessage message = OS.WaitForMessage();
            System.out.println("  PONG: " + message);
            OS.SendMessage(new KernelMessage(ping, message.getWhat(), ("pong #" + message.getWhat()).getBytes()));
        }

        System.out.println("PONG finished, done");
    }
}
