/**
 * MemoryIsolationTest - test program for process memory being separate.
 *
 * Main runs two of these. Both allocate a page at virtual address 0 and fill it
 * with their own value, then sleep so the other one runs. When they wake, each
 * should still see only its own value. This also checks that the TLB is cleared
 * on a task switch; otherwise one process could read the other's page.
 */
public class MemoryIsolationTest extends UserlandProcess {
    private final byte value;
    private final String tag;

    public MemoryIsolationTest(byte value) {
        this.value = value;
        this.tag = "[MemoryIsolationTest " + value + "] ";
    }

    @Override
    public void main() {
        int address = OS.AllocateMemory(1024);
        for (int i = 0; i < 1024; i++) {
            Write(address + i, value);
        }
        System.out.println(tag + "Filled virtual address " + address + "-" + (address + 1023) + " with " + value);

        OS.Sleep(100); // let the other process run (and write its own value)

        boolean ok = true;
        for (int i = 0; i < 1024; i++) {
            if (Read(address + i) != value) {
                ok = false;
                break;
            }
        }
        System.out.println(tag + "Still reads " + value + " after the other process ran: " + MemoryTest.pass(ok));
        OS.FreeMemory(address, 1024);
    }
}
