import java.util.Arrays;

/**
 * RandomDeviceTest - test program for the random device.
 *
 * Opens three random devices in one process and checks that:
 *  - the same seed gives the same bytes (two separate devices, seed 100)
 *  - Seek() skips bytes
 *  - Write() does nothing and returns 0
 * Then closes everything and ends.
 */
public class RandomDeviceTest extends UserlandProcess {
    private static final String TAG = "[RandomDeviceTest] ";

    @Override
    public void main() {
        int a = OS.Open("random 100");
        int b = OS.Open("random 100");
        int c = OS.Open("random");
        System.out.println(TAG + "Opened ids a=" + a + " b=" + b + " c=" + c + " (a and b both seed 100)");
        OS.Sleep(50); // let other processes run in the middle of the test

        byte[] fromA = OS.Read(a, 8);
        byte[] fromB = OS.Read(b, 8);
        byte[] fromC = OS.Read(c, 8);
        System.out.println(TAG + "a read " + Arrays.toString(fromA));
        System.out.println(TAG + "b read " + Arrays.toString(fromB));
        System.out.println(TAG + "c read " + Arrays.toString(fromC));
        System.out.println(TAG + "Same seed gives same bytes: " + pass(Arrays.equals(fromA, fromB)));
        OS.Sleep(50);

        // Seek a forward 4 bytes; b reads (and throws away) 4 bytes. They should match again.
        OS.Seek(a, 4);
        OS.Read(b, 4);
        boolean seekWorks = Arrays.equals(OS.Read(a, 4), OS.Read(b, 4));
        System.out.println(TAG + "Seek skips bytes: " + pass(seekWorks));

        int written = OS.Write(a, new byte[]{1, 2, 3});
        System.out.println(TAG + "Write returns 0: " + pass(written == 0));

        OS.Close(a);
        OS.Close(b);
        OS.Close(c);
        System.out.println(TAG + "Closed all devices, done");
    }

    static String pass(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }
}
