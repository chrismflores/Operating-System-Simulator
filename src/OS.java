import java.util.ArrayList;
import java.util.concurrent.Semaphore;

/**
 * OS - the bridge between userland and kerneland (our "soft interrupt").
 *
 * Userland code calls the static methods here. Each one leaves a note for the
 * kernel in the shared data area (currentCall, parameters), wakes the kernel,
 * and then waits. The kernel puts its answer in returnValue.
 */
public class OS {
    private static Kernel kernel;

    // ---- Shared data area between OS and Kernel ----
    enum CallType {
        CreateProcess, SwitchProcess, Sleep,
        Open, Close, Read, Write, Seek,
        GetPid, GetPidByName, SendMessage, WaitForMessage,
        GetMapping, AllocateMemory, FreeMemory,
        Shutdown
    }

    static CallType currentCall;
    static final ArrayList<Object> parameters = new ArrayList<>();
    static Object returnValue;

    /** True if the current call came from the running userland process. */
    static boolean callerIsProcess;

    /** Only one kernel call can be in progress at a time. */
    private static final Semaphore callLock = new Semaphore(1);
    /** Signals a non-userland caller (e.g. main at startup) that the kernel is finished. */
    private static final Semaphore kernelDone = new Semaphore(0);

    public static void Startup(UserlandProcess init) {
        System.out.println("==============================================");
        System.out.println("  Booting Up... Operating System Simulator");
        System.out.println("==============================================");
        kernel = new Kernel();
        System.out.println("[Boot] Starting init process: " + init.getClass().getSimpleName());
        CreateProcess(init);
        System.out.println("[Boot] Starting idle process");
        CreateProcess(new IdleProcess(), Priority.Background);
        System.out.println("[Boot] Boot complete");
        System.out.println("----------------------------------------------");
    }

    /** Stops the whole OS: the kernel closes the swap file and the program exits. */
    public static void Shutdown() {
        callLock.acquireUninterruptibly();
        parameters.clear();
        currentCall = CallType.Shutdown;
        switchToKernel();
    }

    /** Creates a process with the default priority (Interactive). Returns its pid. */
    public static int CreateProcess(UserlandProcess up) {
        return CreateProcess(up, Priority.Interactive);
    }

    public static int CreateProcess(UserlandProcess up, Priority priority) {
        callLock.acquireUninterruptibly();
        parameters.clear();                       // 1) reset the parameters
        parameters.add(up);                       // 2) add the new parameters
        parameters.add(priority);
        currentCall = CallType.CreateProcess;     // 3) set the currentCall
        return (int) switchToKernel();            // 4) switch to the kernel, 5) cast and return
    }

    public static void switchProcess() {
        callLock.acquireUninterruptibly();
        parameters.clear();
        currentCall = CallType.SwitchProcess;
        switchToKernel();
    }

    /** Puts the calling process to sleep for at least the given number of milliseconds. */
    public static void Sleep(int milliseconds) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(milliseconds);
        currentCall = CallType.Sleep;
        switchToKernel();
    }

    // ---- Devices ----
    // The id userland gets back is an index into its own device table, not a
    // kernel/VFS id: kernel references never cross into userland.

    /** Opens a device, e.g. "random 100" or "file data.dat". Returns an id, or -1 on failure. */
    public static int Open(String s) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(s);
        currentCall = CallType.Open;
        return (int) switchToKernel();
    }

    public static void Close(int id) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(id);
        currentCall = CallType.Close;
        switchToKernel();
    }

    public static byte[] Read(int id, int size) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(id);
        parameters.add(size);
        currentCall = CallType.Read;
        return (byte[]) switchToKernel();
    }

    public static void Seek(int id, int to) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(id);
        parameters.add(to);
        currentCall = CallType.Seek;
        switchToKernel();
    }

    /** Returns the number of bytes written. */
    public static int Write(int id, byte[] data) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(id);
        parameters.add(data);
        currentCall = CallType.Write;
        return (int) switchToKernel();
    }

    // ---- Process info ----

    /** Returns the calling process' pid. */
    public static int GetPid() {
        callLock.acquireUninterruptibly();
        parameters.clear();
        currentCall = CallType.GetPid;
        return (int) switchToKernel();
    }

    /** Returns the pid of a process with this class name, or -1 if there is none. */
    public static int GetPidByName(String name) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(name);
        currentCall = CallType.GetPidByName;
        return (int) switchToKernel();
    }

    // ---- Messages ----

    /** Sends a message. The kernel delivers a copy and fills in the sender's pid. */
    public static void SendMessage(KernelMessage km) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(km);
        currentCall = CallType.SendMessage;
        switchToKernel();
    }

    /** Returns the next message for this process, waiting (not running) until one arrives. */
    public static KernelMessage WaitForMessage() {
        KernelMessage message = null;
        // If there was no message, the kernel parked us and returned null. When a
        // message arrives we are woken up, so we ask again and this time get it.
        while (message == null) {
            callLock.acquireUninterruptibly();
            parameters.clear();
            currentCall = CallType.WaitForMessage;
            message = (KernelMessage) switchToKernel();
        }
        return message;
    }

    // ---- Memory ----

    private static final int PAGE_SIZE = UserlandProcess.PAGE_SIZE;

    /**
     * TLB miss: asks the kernel to put the mapping for this virtual page into the
     * TLB. If the page isn't ours, the kernel kills us and this never returns.
     */
    public static void GetMapping(int virtualPageNumber) {
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(virtualPageNumber);
        currentCall = CallType.GetMapping;
        switchToKernel();
    }

    /** Allocates size bytes (a multiple of 1024). Returns the start virtual address, or -1. */
    public static int AllocateMemory(int size) {
        if (size <= 0 || size % PAGE_SIZE != 0) {
            return -1;
        }
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(size);
        currentCall = CallType.AllocateMemory;
        return (int) switchToKernel();
    }

    /** Frees size bytes starting at virtual address pointer (both multiples of 1024). */
    public static boolean FreeMemory(int pointer, int size) {
        if (pointer < 0 || size <= 0 || pointer % PAGE_SIZE != 0 || size % PAGE_SIZE != 0) {
            return false;
        }
        callLock.acquireUninterruptibly();
        parameters.clear();
        parameters.add(pointer);
        parameters.add(size);
        currentCall = CallType.FreeMemory;
        return (boolean) switchToKernel();
    }

    /**
     * Starts the kernel and stops the caller until the kernel is done.
     *
     * The spec says to stop the currently running process. That is only right when
     * the caller IS that process. At startup, main() calls in from a thread that is
     * not a userland process, and stopping the running process from that thread would
     * steal its permit. In that case the caller just waits for the kernel to finish.
     */
    private static Object switchToKernel() {
        PCB running = kernel.getScheduler().getCurrentlyRunning();
        boolean isProcess = running != null && running.isCurrentThread();
        callerIsProcess = isProcess;

        kernel.start();

        if (isProcess) {
            // A process that has ended doesn't wait: its thread just finishes.
            if (running.isDone()) {
                return null;
            }
            // The kernel releases callLock and starts whichever process runs next.
            // If that's us, we wake up right away; otherwise we wait our turn.
            running.stop();
            // Read our own result from our PCB, not the shared returnValue: other
            // processes may have made calls while we were waiting to run again.
            return running.getReturnValue();
        }

        // Not a userland process (main thread at startup): wait for the kernel.
        kernelDone.acquireUninterruptibly();
        Object result = returnValue;
        callLock.release();
        return result;
    }

    /** Called by the kernel when it has finished handling the current call. */
    static void kernelCallFinished() {
        if (callerIsProcess) {
            callLock.release();
        } else {
            kernelDone.release();
        }
    }
}
