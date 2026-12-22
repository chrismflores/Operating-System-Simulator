import java.util.concurrent.Semaphore;

/**
 * UserlandProcess - base class for every "program" that runs in userland.
 *
 * Each process has its own Java thread, but that thread only runs while it holds
 * a permit on the semaphore. The kernel hands out the permit (start()) and the
 * process gives it back (stop()) when it calls into the OS.
 *
 * It also holds the simulated memory hardware: physical memory, the TLB, and
 * Read()/Write(), which translate virtual addresses to physical ones.
 */
public abstract class UserlandProcess implements Runnable {
    private final Thread thread;
    private final Semaphore semaphore = new Semaphore(0);
    private volatile boolean quantumExpired = false;

    public UserlandProcess() {
        thread = new Thread(this, getClass().getSimpleName());
    }

    /** Called by the timer "interrupt": this process' quantum has run out. */
    public void requestStop() {
        quantumExpired = true;
    }

    /** The main() of our "program". */
    public abstract void main();

    /** True when the process is not allowed to run (no permit available). */
    public boolean isStopped() {
        return semaphore.availablePermits() == 0;
    }

    /** Set when main() returns, just before we tell the OS we're finished. */
    private volatile boolean finished = false;

    /** True once main() has returned (or the Java thread has finished). */
    public boolean isDone() {
        return finished || !thread.isAlive();
    }

    /** Lets this process run. */
    public void start() {
        semaphore.release();
    }

    /** Blocks this process until the kernel starts it again. */
    public void stop() {
        semaphore.acquireUninterruptibly();
    }

    @Override
    public void run() {
        // Wait until the scheduler picks us for the first time.
        semaphore.acquireUninterruptibly();
        try {
            main();
        } finally {
            // Tell the OS we're finished, so it closes our devices and runs
            // someone else. Without this, the OS would never get control back.
            finished = true;
            OS.switchProcess();
        }
    }

    /** Gives the OS a chance to switch to another process if our quantum is up. */
    public void cooperate() {
        if (quantumExpired) {
            quantumExpired = false;
            OS.switchProcess();
        }
    }

    // ---- Simulated memory hardware ----
    // These are static because they stand for hardware: there is one physical
    // memory and one TLB, shared by whichever process is running.

    static final int PAGE_SIZE = 1024;

    /** Physical memory: 1024 pages of 1KB = 1MB. */
    static final byte[] memory = new byte[PAGE_SIZE * 1024];

    /** TLB: 2 entries of {virtual page, physical page}; -1 means the entry is empty. */
    static final int[][] tlb = { {-1, -1}, {-1, -1} };

    /** Reads one byte at a virtual address. */
    public byte Read(int address) {
        return memory[toPhysicalAddress(address)];
    }

    /** Writes one byte at a virtual address. */
    public void Write(int address, byte value) {
        memory[toPhysicalAddress(address)] = value;
    }

    /**
     * Virtual address -> physical address, using the TLB. On a TLB miss, asks the
     * OS to load the mapping (like a hardware page fault) and tries again. If the
     * address isn't mapped, the kernel kills this process and GetMapping() never returns.
     */
    private int toPhysicalAddress(int address) {
        int virtualPage = Math.floorDiv(address, PAGE_SIZE);
        int offset = Math.floorMod(address, PAGE_SIZE);
        while (true) {
            for (int[] entry : tlb) {
                if (entry[0] == virtualPage && entry[1] != -1) {
                    return entry[1] * PAGE_SIZE + offset;
                }
            }
            OS.GetMapping(virtualPage);
        }
    }

    /** Kernel only: empties the TLB (done on every task switch). */
    static void clearTlb() {
        for (int[] entry : tlb) {
            entry[0] = -1;
            entry[1] = -1;
        }
    }

    /** Kernel only: removes a virtual page from the TLB (done when it's freed). */
    static void removeFromTlb(int virtualPage) {
        for (int[] entry : tlb) {
            if (entry[0] == virtualPage) {
                entry[0] = -1;
                entry[1] = -1;
            }
        }
    }

    // ---- Used only by kerneland (package-private) ----

    /** Starts the Java thread; it immediately blocks in run() until scheduled. */
    void startThread() {
        thread.start();
    }

    /** True if the code calling this is running on this process' thread. */
    boolean isCurrentThread() {
        return Thread.currentThread() == thread;
    }
}
