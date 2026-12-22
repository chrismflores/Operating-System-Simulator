/**
 * MemoryTest - test program for reading, writing, extending and freeing memory.
 *
 * Checks that:
 *  - bytes written can be read back, across page boundaries
 *  - a second allocation extends memory right after the first
 *  - FreeMemory() leaves a hole that's reused only by an allocation that fits in it
 *  - bad sizes and bad frees fail, and you can't go past 100 pages
 * Ends WITHOUT freeing its memory: the kernel should free all 7 pages for it.
 */
public class MemoryTest extends UserlandProcess {
    private static final String TAG = "[MemoryTest] ";

    @Override
    public void main() {
        // Read/write across two pages
        int a = OS.AllocateMemory(2048);
        System.out.println(TAG + "AllocateMemory(2048) -> " + a + ": " + pass(a == 0));
        fill(a, 2048, 7);
        System.out.println(TAG + "Write then read 2048 bytes (2 pages): " + pass(check(a, 2048, 7)));

        // Extend memory
        int b = OS.AllocateMemory(3072);
        System.out.println(TAG + "AllocateMemory(3072) extends memory at " + b + ": " + pass(b == 2048));
        fill(b, 3072, 13);
        System.out.println(TAG + "Write then read the new 3 pages: " + pass(check(b, 3072, 13)));
        System.out.println(TAG + "First block unchanged: " + pass(check(a, 2048, 7)));

        // Make a 1-page hole at page 1, then see who gets it
        System.out.println(TAG + "FreeMemory(1024, 1024) makes a hole: " + pass(OS.FreeMemory(1024, 1024)));
        int c = OS.AllocateMemory(2048);
        System.out.println(TAG + "AllocateMemory(2048) doesn't fit in the hole, goes to " + c + ": " + pass(c == 5120));
        int d = OS.AllocateMemory(1024);
        System.out.println(TAG + "AllocateMemory(1024) fills the hole at " + d + ": " + pass(d == 1024));
        System.out.println(TAG + "New memory starts zeroed: " + pass(Read(d) == 0 && Read(d + 1023) == 0));

        // Things that should fail
        System.out.println(TAG + "AllocateMemory(1000) (not a multiple of 1024) -> -1: "
                + pass(OS.AllocateMemory(1000) == -1));
        System.out.println(TAG + "FreeMemory(100, 1024) (not a multiple of 1024) -> false: "
                + pass(!OS.FreeMemory(100, 1024)));
        System.out.println(TAG + "FreeMemory of memory we don't have -> false: "
                + pass(!OS.FreeMemory(50 * 1024, 1024)));
        System.out.println(TAG + "AllocateMemory past the 100-page limit -> -1: "
                + pass(OS.AllocateMemory(100 * 1024) == -1));

        System.out.println(TAG + "Done, ending without freeing 7 pages");
    }

    /** Writes a pattern (based on the seed) to size bytes starting at address. */
    private void fill(int address, int size, int seed) {
        for (int i = 0; i < size; i++) {
            Write(address + i, (byte) (i * seed));
        }
    }

    /** True if the pattern written by fill() is still there. */
    private boolean check(int address, int size, int seed) {
        for (int i = 0; i < size; i++) {
            if (Read(address + i) != (byte) (i * seed)) {
                return false;
            }
        }
        return true;
    }

    static String pass(boolean ok) {
        return ok ? "PASS" : "FAIL";
    }
}
