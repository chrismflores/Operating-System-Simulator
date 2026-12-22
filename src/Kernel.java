import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.Semaphore;

/**
 * Kernel - the privileged side of the OS (kerneland).
 *
 * Runs on its own thread and wakes up only when OS starts it. It reads the call
 * OS left in the shared data area, does the work (by calling the Scheduler or
 * the VFS), then lets the next process run. It also copies messages between
 * processes, so no two processes ever share a message object.
 *
 * It also implements Device: userland gets a small index into the calling
 * process' own device table (in its PCB), and the kernel turns that index into
 * the VFS id. VFS ids never cross into userland.
 *
 * Memory: it tracks which physical pages are in use and each process' page
 * table. AllocateMemory only promises pages; a physical page is handed out the
 * first time a page is used (GetMapping, on a TLB miss). When memory is full, a
 * random process' page is written to the swap file to make room, and read back
 * when that process needs it again. A process that touches memory it doesn't
 * own is killed.
 */
public class Kernel implements Runnable, Device {
    private final Thread thread;
    private final Semaphore semaphore = new Semaphore(0);
    private final Scheduler scheduler = new Scheduler(this);
    private final VFS vfs = new VFS();

    public Kernel() {
        System.out.println("[Boot] Kernel loaded");
        System.out.println("[Boot] Scheduler ready: RealTime / Interactive / Background queues");
        System.out.println("[Boot] Hardware timer started: 250 ms quantum");
        System.out.println("[Boot] Physical memory: " + pageInUse.length + " pages x " + PAGE_SIZE
                + " bytes = 1 MB, TLB with " + UserlandProcess.tlb.length + " entries");
        System.out.println("[Boot] Devices ready through the VFS: random, file");
        System.out.println("[Boot] Swap file opened: swapfile.dat");
        thread = new Thread(this, "Kernel");
        thread.start();
        System.out.println("[Boot] Kernel thread started");
    }

    /** Wakes the kernel to handle OS.currentCall. */
    public void start() {
        semaphore.release();
    }

    Scheduler getScheduler() {
        return scheduler;
    }

    @Override
    public void run() {
        while (true) {
            semaphore.acquireUninterruptibly(); // should I be running?

            PCB previous = scheduler.getCurrentlyRunning();
            dispatch();

            PCB next = scheduler.getCurrentlyRunning();
            boolean callerWasProcess = OS.callerIsProcess;

            // Give the result to the calling process itself. OS.returnValue is shared
            // and may be overwritten by other calls before the caller runs again.
            if (callerWasProcess && previous != null) {
                previous.setReturnValue(OS.returnValue);
            }
            OS.kernelCallFinished();

            // Let the next process run. If the caller was a userland process, it has
            // stopped itself, so always start the next one (even if it's the same
            // process). If the caller was main(), the running process never stopped,
            // so only start someone if the running process changed.
            if (next != null && (callerWasProcess || next != previous)) {
                next.run();
            }
        }
    }

    /** Calls the function that OS asked for and stores its result. */
    private void dispatch() {
        OS.returnValue = null;
        try {
            switch (OS.currentCall) {
                case CreateProcess -> OS.returnValue = CreateProcess(
                        (UserlandProcess) OS.parameters.get(0), (Priority) OS.parameters.get(1));
                case SwitchProcess -> SwitchProcess();
                case Sleep -> Sleep((int) OS.parameters.get(0));
                case Open -> OS.returnValue = Open((String) OS.parameters.get(0));
                case Close -> Close((int) OS.parameters.get(0));
                case Read -> OS.returnValue = Read((int) OS.parameters.get(0), (int) OS.parameters.get(1));
                case Write -> OS.returnValue = Write((int) OS.parameters.get(0), (byte[]) OS.parameters.get(1));
                case Seek -> Seek((int) OS.parameters.get(0), (int) OS.parameters.get(1));
                case GetPid -> OS.returnValue = GetPid();
                case GetPidByName -> OS.returnValue = GetPidByName((String) OS.parameters.get(0));
                case SendMessage -> SendMessage((KernelMessage) OS.parameters.get(0));
                case WaitForMessage -> OS.returnValue = WaitForMessage();
                case GetMapping -> GetMapping((int) OS.parameters.get(0));
                case AllocateMemory -> OS.returnValue = AllocateMemory((int) OS.parameters.get(0));
                case FreeMemory -> OS.returnValue = FreeMemory((int) OS.parameters.get(0), (int) OS.parameters.get(1));
                case Shutdown -> Shutdown();
            }
        } catch (Exception e) {
            // A bad call from userland must never crash the kernel thread.
            System.out.println("[Kernel] " + OS.currentCall + " failed: " + e.getMessage());
            OS.returnValue = switch (OS.currentCall) {
                case CreateProcess, Open, GetPid, GetPidByName, AllocateMemory -> -1;
                case FreeMemory -> false;
                case Write -> 0;
                case Read -> new byte[0];
                default -> null;
            };
        }
    }

    // ---- Process calls ----

    private int CreateProcess(UserlandProcess up, Priority priority) {
        return scheduler.CreateProcess(up, priority);
    }

    private void SwitchProcess() {
        scheduler.SwitchProcess();
    }

    private void Sleep(int milliseconds) {
        scheduler.Sleep(milliseconds);
    }

    private int GetPid() {
        return scheduler.GetPid();
    }

    private int GetPidByName(String name) {
        return scheduler.GetPidByName(name);
    }

    // ---- Messages ----

    /**
     * Copies the message (so sender and receiver don't share memory), stamps the
     * real sender pid on it, and hands it to the scheduler to deliver.
     */
    private void SendMessage(KernelMessage message) {
        KernelMessage copy = new KernelMessage(message);
        copy.setSenderPid(scheduler.getCurrentlyRunning().pid);
        scheduler.SendMessage(copy);
    }

    private KernelMessage WaitForMessage() {
        return scheduler.WaitForMessage();
    }

    // ---- Device calls (for the currently running process) ----

    @Override
    public int Open(String s) {
        PCB process = scheduler.getCurrentlyRunning();
        int slot = process.findFreeDeviceSlot();
        if (slot == -1) {
            return -1; // this process already has 10 devices open
        }
        int vfsId = vfs.Open(s);
        if (vfsId == -1) {
            return -1;
        }
        process.setDeviceId(slot, vfsId);
        return slot;
    }

    @Override
    public void Close(int id) {
        PCB process = scheduler.getCurrentlyRunning();
        int vfsId = process.getDeviceId(id);
        process.setDeviceId(id, -1);
        vfs.Close(vfsId);
    }

    @Override
    public byte[] Read(int id, int size) {
        return vfs.Read(scheduler.getCurrentlyRunning().getDeviceId(id), size);
    }

    @Override
    public void Seek(int id, int to) {
        vfs.Seek(scheduler.getCurrentlyRunning().getDeviceId(id), to);
    }

    @Override
    public int Write(int id, byte[] data) {
        return vfs.Write(scheduler.getCurrentlyRunning().getDeviceId(id), data);
    }

    // ---- Shutdown ----

    private void Shutdown() {
        System.out.println("[Kernel] Shutting down...");
        System.out.println("[Kernel] Memory: " + freePageCount() + " of " + pageInUse.length
                + " physical pages free, " + swapStats());
        swapFileSystem.Close(swapFile);
        System.out.println("[Kernel] Swap file closed. Goodbye!");
        System.exit(0);
    }

    // ---- Memory ----

    private static final int PAGE_SIZE = UserlandProcess.PAGE_SIZE;

    /** Which physical pages are in use. All start free. */
    private final boolean[] pageInUse = new boolean[UserlandProcess.memory.length / PAGE_SIZE];
    private final Random random = new Random();

    // ---- Swap file ----

    private final FakeFileSystem swapFileSystem = vfs.getFileSystem();
    private final int swapFile = swapFileSystem.Open("swapfile.dat"); // opened at startup
    /** Next unused page in the swap file. Disk pages are never reused. */
    private int nextSwapPage = 0;
    private int pagesSwappedOut = 0;
    private int pagesSwappedIn = 0;

    /**
     * TLB miss: makes sure the page is in physical memory, then puts the mapping
     * into one of the two TLB entries (chosen at random).
     *  - Not allocated: the process touched memory it doesn't own -> kill it.
     *  - No physical page yet: take a free one, or swap another page out to get
     *    one. Then load the data back from the swap file if it was written out
     *    before, or fill it with zeros if it was never used.
     */
    private void GetMapping(int virtualPage) {
        PCB process = scheduler.getCurrentlyRunning();
        VirtualToPhysicalMapping mapping = process.getMapping(virtualPage);
        if (mapping == null) {
            System.out.println("[Kernel] SEGMENTATION FAULT: " + process.getName() + " (pid " + process.pid
                    + ") accessed virtual page " + virtualPage + ", which it doesn't own. Killing it.");
            scheduler.KillCurrentProcess();
            return;
        }

        if (mapping.physicalPageNumber == -1) {
            int physicalPage = findFreePhysicalPage();
            if (physicalPage == -1) {
                physicalPage = swapOutPage();
            }
            pageInUse[physicalPage] = true;
            mapping.physicalPageNumber = physicalPage;

            if (mapping.diskPageNumber != -1) {
                readFromSwap(mapping.diskPageNumber, physicalPage);
                pagesSwappedIn++;
            } else {
                // Never used before: zeros (and no leftover data from another process).
                Arrays.fill(UserlandProcess.memory, physicalPage * PAGE_SIZE, (physicalPage + 1) * PAGE_SIZE, (byte) 0);
            }
        }

        int entry = random.nextInt(UserlandProcess.tlb.length);
        UserlandProcess.tlb[entry][0] = virtualPage;
        UserlandProcess.tlb[entry][1] = mapping.physicalPageNumber;
    }

    private int findFreePhysicalPage() {
        for (int page = 0; page < pageInUse.length; page++) {
            if (!pageInUse[page]) {
                return page;
            }
        }
        return -1;
    }

    /**
     * Memory is full: picks random processes until one has a page in memory,
     * writes that page to the swap file, and takes its physical page.
     * Returns the physical page that is now free for us to use.
     */
    private int swapOutPage() {
        while (true) {
            PCB victim = scheduler.getRandomProcess();
            int victimPage = victim.findPageInMemory();
            if (victimPage == -1) {
                continue; // this process has nothing in memory; try another
            }
            VirtualToPhysicalMapping victimMapping = victim.getMapping(victimPage);
            int physicalPage = victimMapping.physicalPageNumber;

            if (victimMapping.diskPageNumber == -1) {
                victimMapping.diskPageNumber = nextSwapPage++;
            }
            writeToSwap(victimMapping.diskPageNumber, physicalPage);
            victimMapping.physicalPageNumber = -1;
            pagesSwappedOut++;

            // If we stole from the running process itself, its TLB may still point there.
            if (victim == scheduler.getCurrentlyRunning()) {
                UserlandProcess.removeFromTlb(victimPage);
            }
            return physicalPage;
        }
    }

    private void writeToSwap(int diskPage, int physicalPage) {
        byte[] data = Arrays.copyOfRange(UserlandProcess.memory, physicalPage * PAGE_SIZE, (physicalPage + 1) * PAGE_SIZE);
        swapFileSystem.Seek(swapFile, diskPage * PAGE_SIZE);
        swapFileSystem.Write(swapFile, data);
    }

    private void readFromSwap(int diskPage, int physicalPage) {
        swapFileSystem.Seek(swapFile, diskPage * PAGE_SIZE);
        byte[] data = swapFileSystem.Read(swapFile, PAGE_SIZE);
        System.arraycopy(data, 0, UserlandProcess.memory, physicalPage * PAGE_SIZE, data.length);
    }

    String swapStats() {
        return pagesSwappedOut + " swapped out / " + pagesSwappedIn + " swapped in so far";
    }

    /**
     * Allocates size bytes (a multiple of 1024, checked by OS) in the running
     * process. The virtual pages must be contiguous. No physical memory is given
     * yet: each page gets one the first time it's used (in GetMapping).
     * Returns the starting virtual address, or -1 on failure.
     */
    private int AllocateMemory(int size) {
        PCB process = scheduler.getCurrentlyRunning();
        int pageCount = size / PAGE_SIZE;

        int firstVirtualPage = process.findFreeVirtualPages(pageCount);
        if (firstVirtualPage == -1) {
            return -1; // no gap big enough in this process' address space
        }
        for (int i = 0; i < pageCount; i++) {
            process.setMapping(firstVirtualPage + i, new VirtualToPhysicalMapping());
        }
        return firstVirtualPage * PAGE_SIZE;
    }

    /**
     * Frees size bytes starting at virtual address pointer (multiples of 1024,
     * checked by OS). Fails without changing anything if any page isn't allocated.
     */
    private boolean FreeMemory(int pointer, int size) {
        PCB process = scheduler.getCurrentlyRunning();
        int firstVirtualPage = pointer / PAGE_SIZE;
        int pageCount = size / PAGE_SIZE;

        for (int page = firstVirtualPage; page < firstVirtualPage + pageCount; page++) {
            if (process.getMapping(page) == null) {
                return false;
            }
        }
        for (int page = firstVirtualPage; page < firstVirtualPage + pageCount; page++) {
            freePage(process, page);
            UserlandProcess.removeFromTlb(page); // otherwise the TLB would still allow access
        }
        return true;
    }

    /** Frees all of a process' memory. Called when it ends. Returns the page count. */
    int freeAllMemory(PCB process) {
        int freed = 0;
        for (int page = 0; page < PCB.MAX_PAGES; page++) {
            if (process.getMapping(page) != null) {
                freePage(process, page);
                freed++;
            }
        }
        return freed;
    }

    /** Releases the physical page (if it has one) and removes the mapping. */
    private void freePage(PCB process, int virtualPage) {
        VirtualToPhysicalMapping mapping = process.getMapping(virtualPage);
        if (mapping.physicalPageNumber != -1) {
            pageInUse[mapping.physicalPageNumber] = false;
        }
        process.setMapping(virtualPage, null);
    }

    int freePageCount() {
        int free = 0;
        for (boolean used : pageInUse) {
            if (!used) {
                free++;
            }
        }
        return free;
    }

    /** Closes every device a process still has open. Called when it ends. Returns the count. */
    int closeAllDevices(PCB process) {
        int closed = 0;
        for (int i = 0; i < PCB.MAX_DEVICES; i++) {
            if (process.hasDevice(i)) {
                int vfsId = process.getDeviceId(i);
                process.setDeviceId(i, -1);
                try {
                    vfs.Close(vfsId);
                } catch (Exception e) {
                    System.out.println("[Kernel] Error closing device for pid " + process.pid + ": " + e.getMessage());
                }
                closed++;
            }
        }
        return closed;
    }
}
