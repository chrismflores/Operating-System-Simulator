import java.util.LinkedList;

/**
 * PCB (Process Control Block) - the kernel's record of one process.
 *
 * Holds the pid and name, the UserlandProcess it controls, the priority, the
 * timeout count used for demotion, the wake time while sleeping, the table of
 * devices the process has open, its page table, and its queue of incoming messages.
 * Kernel-only: userland only ever sees its own UserlandProcess.
 */
public class PCB {
    private static int nextPid = 1;

    public final int pid;
    private final String name;
    private final UserlandProcess ulp;
    private Priority priority;
    private int timeoutsInARow = 0;
    private long wakeTime;

    PCB(UserlandProcess up) {
        this(up, Priority.Interactive);
    }

    PCB(UserlandProcess up, Priority priority) {
        this.ulp = up;
        this.name = up.getClass().getSimpleName();
        this.priority = priority;
        this.pid = nextPid++;
        up.startThread(); // thread blocks in run() until the scheduler starts it
    }

    /** Stops the userland process and waits until it's really stopped. */
    void stop() {
        ulp.stop();
        while (!ulp.isStopped()) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException ignored) { }
        }
    }

    boolean isDone() {
        return ulp.isDone();
    }

    /** Lets the userland process run. */
    void run() {
        ulp.start();
    }

    void requestStop() {
        ulp.requestStop();
    }

    boolean isCurrentThread() {
        return ulp.isCurrentThread();
    }

    String getName() {
        return name;
    }

    Priority getPriority() {
        return priority;
    }

    // ---- Demotion tracking ----

    /** Records that the process used its whole quantum. Returns the new count. */
    int recordTimeout() {
        return ++timeoutsInARow;
    }

    int getTimeouts() {
        return timeoutsInARow;
    }

    /** The process gave up the CPU early (e.g. Sleep), so the streak resets. */
    void resetTimeouts() {
        timeoutsInARow = 0;
    }

    /** Lowers the priority one level. Returns false if it was already Background. */
    boolean demote() {
        timeoutsInARow = 0;
        switch (priority) {
            case RealTime -> priority = Priority.Interactive;
            case Interactive -> priority = Priority.Background;
            case Background -> { return false; }
        }
        return true;
    }

    // ---- Open devices ----
    // Index = the id userland sees; value = the VFS id (or -1 if the slot is free).

    static final int MAX_DEVICES = 10;
    private final int[] deviceIds = new int[MAX_DEVICES];
    {
        java.util.Arrays.fill(deviceIds, -1);
    }

    /** Returns a free slot in this process' device table, or -1 if all are in use. */
    int findFreeDeviceSlot() {
        for (int i = 0; i < deviceIds.length; i++) {
            if (deviceIds[i] == -1) {
                return i;
            }
        }
        return -1;
    }

    boolean hasDevice(int slot) {
        return slot >= 0 && slot < deviceIds.length && deviceIds[slot] != -1;
    }

    /** Converts a userland device id into the VFS id. */
    int getDeviceId(int slot) {
        if (!hasDevice(slot)) {
            throw new IllegalArgumentException("device id " + slot + " is not open in pid " + pid);
        }
        return deviceIds[slot];
    }

    void setDeviceId(int slot, int vfsId) {
        deviceIds[slot] = vfsId;
    }

    // ---- Memory (page table) ----
    // Index = virtual page number. null = not allocated; otherwise the mapping
    // says where the page's data is (in memory, on disk, or nowhere yet).

    static final int MAX_PAGES = 100;
    private final VirtualToPhysicalMapping[] pageTable = new VirtualToPhysicalMapping[MAX_PAGES];

    /** Returns the mapping for a virtual page, or null if it isn't allocated. */
    VirtualToPhysicalMapping getMapping(int virtualPage) {
        if (virtualPage < 0 || virtualPage >= MAX_PAGES) {
            return null;
        }
        return pageTable[virtualPage];
    }

    void setMapping(int virtualPage, VirtualToPhysicalMapping mapping) {
        pageTable[virtualPage] = mapping;
    }

    /** Returns a virtual page that currently has a physical page, or -1 if none do. */
    int findPageInMemory() {
        for (int page = 0; page < MAX_PAGES; page++) {
            if (pageTable[page] != null && pageTable[page].physicalPageNumber != -1) {
                return page;
            }
        }
        return -1;
    }

    /**
     * Finds the first run of `count` unallocated virtual pages in a row (FreeMemory
     * can leave holes, so the first free page isn't always enough).
     * Returns the first page of the run, or -1 if there's no big enough gap.
     */
    int findFreeVirtualPages(int count) {
        int runStart = 0;
        int runLength = 0;
        for (int page = 0; page < MAX_PAGES; page++) {
            if (pageTable[page] == null) {
                if (runLength == 0) {
                    runStart = page;
                }
                runLength++;
                if (runLength == count) {
                    return runStart;
                }
            } else {
                runLength = 0;
            }
        }
        return -1;
    }

    // ---- Messages ----

    private final LinkedList<KernelMessage> messages = new LinkedList<>();

    void addMessage(KernelMessage message) {
        messages.add(message);
    }

    boolean hasMessage() {
        return !messages.isEmpty();
    }

    /** Removes and returns the oldest message. */
    KernelMessage takeMessage() {
        return messages.poll();
    }

    // ---- Return value of this process' last kernel call ----
    // Kept per process, so it can't be overwritten by other processes' calls
    // while this process waits for its turn to run again.

    private volatile Object returnValue;

    void setReturnValue(Object value) {
        returnValue = value;
    }

    Object getReturnValue() {
        return returnValue;
    }

    // ---- Sleeping ----

    long getWakeTime() {
        return wakeTime;
    }

    void setWakeTime(long wakeTime) {
        this.wakeTime = wakeTime;
    }
}
