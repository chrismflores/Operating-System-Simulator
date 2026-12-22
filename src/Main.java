/**
 * Main - entry point. Boots the OS and starts a set of processes.
 *
 * Pick what to run with a command-line argument (java Main swap), or by changing
 * DEFAULT below:
 *   "demo"     - guided tour of every subsystem; ends by itself (the default)
 *   "swap"     - virtual memory, swap file, 20 Piggies
 *   "memory"   - paging, TLB, allocate/free, killing bad accesses
 *   "messages" - message passing with Ping and Pong
 *   "devices"  - random device, file system, VFS, cleanup on exit
 *   "priority" - priorities, demotion and Sleep() (runs forever)
 * Every mode except "demo" keeps running after its tests finish, like a real OS
 * waiting for work. Stop it yourself (Ctrl+C, or Stop in your IDE).
 */
public class Main {
    private static final String DEFAULT = "demo";

    public static void main(String[] args) {
        String mode = args.length > 0 ? args[0] : DEFAULT;
        switch (mode) {
            case "demo" -> OS.Startup(new DemoInit());
            case "swap" -> {
                OS.Startup(new MemoryTest());          // read/write tests, now under memory pressure
                for (int i = 0; i < 20; i++) {
                    OS.CreateProcess(new Piggy());
                }
            }
            case "memory" -> {
                OS.Startup(new MemoryTest());
                OS.CreateProcess(new MemoryIsolationTest((byte) 11));
                OS.CreateProcess(new MemoryIsolationTest((byte) 22));
                OS.CreateProcess(new MemoryViolationTest("unmapped"));
                OS.CreateProcess(new MemoryViolationTest("afterFree"));
            }
            case "messages" -> {
                OS.Startup(new Ping());
                OS.CreateProcess(new Pong());
            }
            case "devices" -> {
                OS.Startup(new RandomDeviceTest());
                OS.CreateProcess(new FileDeviceTest("test1.dat", "Hello from process one"));
                OS.CreateProcess(new FileDeviceTest("test2.dat", "Process two was here"));
                OS.CreateProcess(new DeviceCleanupTest());
                OS.CreateProcess(new DeviceLimitTest());
            }
            case "priority" -> {
                OS.Startup(new HelloWorld());                               // Interactive (default)
                OS.CreateProcess(new GoodbyeWorld(), Priority.Background);
                OS.CreateProcess(new CpuBoundProcess(), Priority.RealTime);  // should get demoted
                OS.CreateProcess(new RealTimeSleeper(), Priority.RealTime);  // should stay real-time
            }
            default -> System.out.println("Unknown mode \"" + mode
                    + "\". Use one of: demo, swap, memory, messages, devices, priority");
        }
    }
}
