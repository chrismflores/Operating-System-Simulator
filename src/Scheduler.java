import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Timer;
import java.util.TimerTask;

/**
 * Scheduler - decides which process runs next.
 *
 * Keeps a run queue for each priority plus a list of sleeping processes, picks
 * the next process at random using the priority odds, demotes processes that
 * hog the CPU, cleans up processes that end or are killed (devices and memory),
 * delivers messages (parking processes that wait for one), clears the TLB on
 * every task switch, and runs the timer that ends each quantum.
 * Only the kernel thread calls its methods.
 */
public class Scheduler {
    private final LinkedList<PCB> realTime = new LinkedList<>();
    private final LinkedList<PCB> interactive = new LinkedList<>();
    private final LinkedList<PCB> background = new LinkedList<>();

    /** Sleeping processes, earliest wake time first, so waking them is cheap. */
    private final PriorityQueue<PCB> sleeping =
            new PriorityQueue<>(Comparator.comparingLong(PCB::getWakeTime));

    private final Timer timer = new Timer("HardwareTimer", true);
    private final Clock clock = Clock.systemUTC();
    private final Random random = new Random();

    /** Every live process by pid, so we can find a message target quickly. */
    private final HashMap<Integer, PCB> processesByPid = new HashMap<>();

    /** Processes blocked in WaitForMessage(), by pid. They are on no run queue. */
    private final HashMap<Integer, PCB> waitingForMessage = new HashMap<>();

    public volatile PCB currentlyRunning;

    /** Needed so we can close a process' devices when it ends. */
    private final Kernel kernel;

    public Scheduler(Kernel kernel) {
        this.kernel = kernel;
        // Simulated hardware timer: every 250ms, the running process' quantum expires.
        timer.scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                PCB running = currentlyRunning;
                if (running != null) {
                    running.requestStop();
                }
            }
        }, 250, 250);
    }

    public PCB getCurrentlyRunning() {
        return currentlyRunning;
    }

    public int CreateProcess(UserlandProcess up) {
        return CreateProcess(up, Priority.Interactive);
    }

    public int CreateProcess(UserlandProcess up, Priority priority) {
        PCB pcb = new PCB(up, priority);
        processesByPid.put(pcb.pid, pcb);
        queueFor(priority).add(pcb);
        System.out.println("[Scheduler] Created " + describe(pcb));
        if (currentlyRunning == null) {
            SwitchProcess();
        }
        return pcb.pid;
    }

    /**
     * The running process used up its quantum (requeue it and pick another),
     * or it has ended (close its devices and drop it).
     */
    public void SwitchProcess() {
        PCB previous = currentlyRunning;
        if (previous != null && previous.isDone()) {
            endProcess(previous, "ended");
        } else if (previous != null) {
            int timeouts = previous.recordTimeout();
            // Background can't be demoted any further, so only report the others.
            if (previous.getPriority() != Priority.Background) {
                System.out.println("[Scheduler] " + describe(previous) + " used its full quantum: "
                        + timeouts + " in a row (demoted after 5)");
            }
            if (timeouts > 5) {
                demote(previous);
            }
            queueFor(previous.getPriority()).add(previous);
        }
        currentlyRunning = null;
        runNext();
    }

    /** The running process goes to sleep for at least the given number of ms. */
    public void Sleep(int milliseconds) {
        PCB sleeper = currentlyRunning;
        if (sleeper.getTimeouts() > 0) {
            System.out.println("[Scheduler] " + describe(sleeper) + " called Sleep(): streak of "
                    + sleeper.getTimeouts() + " reset to 0, stays " + sleeper.getPriority());
        }
        sleeper.resetTimeouts(); // gave up the CPU early, so it isn't hogging
        sleeper.setWakeTime(clock.millis() + milliseconds);
        sleeping.add(sleeper);
        currentlyRunning = null;
        runNext();
    }

    /**
     * Kills the running process (e.g. it touched memory it doesn't own). It is
     * cleaned up like a process that ended and is never scheduled again.
     */
    public void KillCurrentProcess() {
        endProcess(currentlyRunning, "was killed");
        currentlyRunning = null;
        runNext();
    }

    /** Picks any live process at random (used to find a page to swap out). */
    public PCB getRandomProcess() {
        ArrayList<PCB> all = new ArrayList<>(processesByPid.values());
        return all.get(random.nextInt(all.size()));
    }

    /** Frees everything a process was using and forgets about it. */
    private void endProcess(PCB process, String how) {
        int devices = kernel.closeAllDevices(process);
        int pages = kernel.freeAllMemory(process);
        processesByPid.remove(process.pid);
        waitingForMessage.remove(process.pid);
        System.out.println("[Kernel] " + process.getName() + " (pid " + process.pid + ") " + how
                + ": closed " + devices + " device(s), freed " + pages + " page(s) ("
                + kernel.freePageCount() + " of 1024 physical pages now free, "
                + kernel.swapStats() + ")");
    }

    // ---- Process info ----

    public int GetPid() {
        return currentlyRunning.pid;
    }

    /** Returns the pid of a process with this class name, or -1 if there is none. */
    public int GetPidByName(String name) {
        for (PCB pcb : processesByPid.values()) {
            if (pcb.getName().equals(name)) {
                return pcb.pid;
            }
        }
        return -1;
    }

    // ---- Messages ----

    /**
     * Puts a message (already copied by the kernel) on the target's queue. If the
     * target is waiting for a message, it goes back on its run queue.
     */
    public void SendMessage(KernelMessage message) {
        PCB target = processesByPid.get(message.getTargetPid());
        if (target == null) {
            System.out.println("[Scheduler] Message dropped, no process with pid " + message.getTargetPid());
            return;
        }
        target.addMessage(message);

        PCB waiter = waitingForMessage.remove(target.pid);
        if (waiter != null) {
            queueFor(waiter.getPriority()).add(waiter);
        }
    }

    /**
     * Returns the running process' next message. If it has none, the process is
     * taken off the CPU and parked until someone sends it one; this returns null
     * and the process asks again once it's woken up.
     */
    public KernelMessage WaitForMessage() {
        PCB process = currentlyRunning;
        if (process.hasMessage()) {
            return process.takeMessage();
        }
        process.resetTimeouts(); // gave up the CPU early, like Sleep()
        waitingForMessage.put(process.pid, process);
        currentlyRunning = null;
        runNext();
        return null;
    }

    // ---- Helpers ----

    private void runNext() {
        // Task switch: the TLB holds the old process' mappings, so empty it.
        UserlandProcess.clearTlb();
        wakeSleepers();

        // Nothing runnable but someone is asleep: wait for the first one to wake.
        // (The idle process normally prevents this.)
        if (allQueuesEmpty() && !sleeping.isEmpty()) {
            long wait = sleeping.peek().getWakeTime() - clock.millis();
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ignored) { }
            }
            wakeSleepers();
        }

        currentlyRunning = chooseQueue().poll(); // null only if there are no processes at all
    }

    /** Moves every process whose wake time has passed back onto its run queue. */
    private void wakeSleepers() {
        long now = clock.millis();
        while (!sleeping.isEmpty() && sleeping.peek().getWakeTime() <= now) {
            PCB woken = sleeping.poll();
            queueFor(woken.getPriority()).add(woken);
        }
    }

    /**
     * If any real-time processes: 6/10 real-time, 3/10 interactive, 1/10 background.
     * Otherwise, if any interactive processes: 3/4 interactive, 1/4 background.
     * Otherwise: background.
     * An empty queue falls back to the highest-priority queue that has something.
     */
    private LinkedList<PCB> chooseQueue() {
        if (!realTime.isEmpty()) {
            int roll = random.nextInt(10);
            if (roll < 6) return realTime;
            if (roll < 9) return interactive.isEmpty() ? realTime : interactive;
            return background.isEmpty() ? realTime : background;
        }
        if (!interactive.isEmpty()) {
            int roll = random.nextInt(4);
            if (roll < 3 || background.isEmpty()) return interactive;
            return background;
        }
        return background;
    }

    private void demote(PCB pcb) {
        Priority old = pcb.getPriority();
        if (pcb.demote()) {
            System.out.println("[Scheduler] *** DEMOTED: " + pcb.getName() + " (pid " + pcb.pid + ") "
                    + old + " -> " + pcb.getPriority() + " ***");
        }
    }

    /** e.g. "CpuBoundProcess (pid 4) [RealTime]" */
    private String describe(PCB pcb) {
        return pcb.getName() + " (pid " + pcb.pid + ") [" + pcb.getPriority() + "]";
    }

    private LinkedList<PCB> queueFor(Priority priority) {
        return switch (priority) {
            case RealTime -> realTime;
            case Interactive -> interactive;
            case Background -> background;
        };
    }

    private boolean allQueuesEmpty() {
        return realTime.isEmpty() && interactive.isEmpty() && background.isEmpty();
    }
}
