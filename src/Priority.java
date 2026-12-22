/**
 * Priority - scheduling priority for a process.
 *
 * Userland picks one when calling OS.CreateProcess() (default: Interactive).
 * The scheduler may lower it later if the process hogs the CPU.
 */
public enum Priority {
    RealTime,
    Interactive,
    Background
}
