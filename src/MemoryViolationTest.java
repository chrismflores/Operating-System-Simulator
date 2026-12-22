/**
 * MemoryViolationTest - test program for killing a process that touches memory
 * it doesn't own.
 *
 * Two modes:
 *  "unmapped"  - reads an address it never allocated (it also has a device open,
 *                which the kernel should close when it kills the process)
 *  "afterFree" - reads memory after freeing it (its mapping was in the TLB, so
 *                this checks that FreeMemory removes it from the TLB)
 * Either way the kernel should print a SEGMENTATION FAULT and kill the process.
 * The "FAIL" line after the bad access should never print.
 */
public class MemoryViolationTest extends UserlandProcess {
    private final String mode;
    private final String tag;

    public MemoryViolationTest(String mode) {
        this.mode = mode;
        this.tag = "[MemoryViolationTest " + mode + "] ";
    }

    @Override
    public void main() {
        int address = OS.AllocateMemory(1024);
        Write(address, (byte) 42);

        if (mode.equals("unmapped")) {
            OS.Open("random");
            System.out.println(tag + "Reading address 50000, which was never allocated...");
            Read(50000);
        } else {
            System.out.println(tag + "Read " + Read(address) + " from my page; freeing it, then reading again...");
            OS.FreeMemory(address, 1024);
            Read(address);
        }

        System.out.println(tag + "FAIL: still running after a bad memory access");
    }
}
