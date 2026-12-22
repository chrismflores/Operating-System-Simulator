/**
 * Piggy - test program for swapping (virtual memory bigger than physical memory).
 *
 * Allocates the most a process can have (100 pages = 100 * 1024 bytes) and writes
 * its own pattern to every byte. Main runs 20 of these: 2000 pages wanted, but
 * only 1024 exist, so the kernel has to swap pages out to the swap file.
 * Each Piggy then sleeps (so the others run and steal its pages) and checks
 * every byte. Pages that were swapped out must come back with the right data.
 */
public class Piggy extends UserlandProcess {
    private static final int SIZE = 100 * 1024;

    @Override
    public void main() {
        int pid = OS.GetPid();
        String tag = "[Piggy pid " + pid + "] ";

        int address = OS.AllocateMemory(SIZE);
        if (address == -1) {
            System.out.println(tag + "FAIL: AllocateMemory(" + SIZE + ") returned -1");
            return;
        }

        for (int i = 0; i < SIZE; i++) {
            Write(address + i, pattern(pid, i));
            if (i % 1024 == 0) {
                cooperate(); // once per page, so the Piggies take turns
            }
        }
        System.out.println(tag + "Wrote 100 pages");

        OS.Sleep(500); // let the other Piggies run and push our pages out to disk

        int wrong = 0;
        for (int i = 0; i < SIZE; i++) {
            if (Read(address + i) != pattern(pid, i)) {
                wrong++;
            }
            if (i % 1024 == 0) {
                cooperate();
            }
        }
        System.out.println(tag + "Read back all 100 pages, " + wrong + " wrong bytes: " + MemoryTest.pass(wrong == 0));
    }

    /** A value that depends on both the process and the address. */
    private static byte pattern(int pid, int i) {
        return (byte) (pid * 31 + i / 1024 + i);
    }
}
