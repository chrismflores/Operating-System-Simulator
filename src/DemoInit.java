/**
 * DemoInit - the "init" process for the guided demo (the default when you run Main).
 *
 * Like init on a real OS, it is the first process and starts the others. It runs
 * one stage per subsystem, starts that stage's processes, waits until they have
 * all ended, then moves on. At the end it prints a summary and shuts the OS down.
 *
 *   1. Process scheduling - priorities, Sleep(), demotion
 *   2. Devices            - random device and file system through the VFS
 *   3. Messages           - two processes talking through the kernel
 *   4. Memory             - paging, and a process killed for a bad access
 *   5. Virtual memory     - more memory than the machine has, using the swap file
 */
public class DemoInit extends UserlandProcess {
    @Override
    public void main() {
        OS.Sleep(100); // let the boot messages finish printing
        long startTime = System.currentTimeMillis();
        System.out.println("[init] I am init (pid " + OS.GetPid() + "). Starting the demo.");

        stage(1, "Process scheduling",
                "SystemClock is real-time and sleeps between ticks, so it keeps its priority.",
                "PrimeCalculator is real-time but never sleeps, so the scheduler demotes it.");
        OS.CreateProcess(new SystemClock(), Priority.RealTime);
        OS.CreateProcess(new PrimeCalculator(), Priority.RealTime);
        waitFor("SystemClock", "PrimeCalculator");

        stage(2, "Devices",
                "Processes open devices by name through the VFS: \"random <seed>\" or \"file <name>\".",
                "Each process gets its own small device ids; the kernel maps them to the real devices.");
        OS.CreateProcess(new RandomDeviceTest());
        OS.CreateProcess(new FileDeviceTest("demo.dat", "Saved through the fake file system"));
        waitFor("RandomDeviceTest", "FileDeviceTest");

        stage(3, "Messages",
                "Ping and Pong find each other by name and pass messages through the kernel.",
                "A process waiting for a message doesn't run at all until one arrives.");
        OS.CreateProcess(new Ping());
        OS.CreateProcess(new Pong());
        waitFor("Ping", "Pong");

        stage(4, "Memory",
                "MemoryTest allocates, writes, reads back and frees memory, one 1 KB page at a time.",
                "MemoryViolationTest reads memory it never allocated, so the kernel kills it.");
        OS.CreateProcess(new MemoryTest());
        OS.CreateProcess(new MemoryViolationTest("unmapped"));
        waitFor("MemoryTest", "MemoryViolationTest");

        stage(5, "Virtual memory and swapping",
                "12 Piggy processes each use 100 pages: 1200 pages wanted, only 1024 exist.",
                "The kernel writes pages out to the swap file and reads them back when needed.");
        for (int i = 0; i < 12; i++) {
            OS.CreateProcess(new Piggy());
        }
        waitFor("Piggy");

        double seconds = (System.currentTimeMillis() - startTime) / 1000.0;
        System.out.println();
        System.out.println("==============================================");
        System.out.printf("  Demo complete: 5 stages in %.1f seconds%n", seconds);
        System.out.println("  Look for PASS on each test line above.");
        System.out.println("==============================================");
        OS.Shutdown();
    }

    private static void stage(int number, String title, String... lines) {
        System.out.println();
        System.out.println("=== Stage " + number + ": " + title + " ===");
        for (String line : lines) {
            System.out.println("    " + line);
        }
    }

    /** Sleeps until no process with any of these names exists anymore. */
    private static void waitFor(String... names) {
        for (String name : names) {
            while (OS.GetPidByName(name) != -1) {
                OS.Sleep(100);
            }
        }
        System.out.println("[init] Stage finished, all its processes have ended.");
    }
}
