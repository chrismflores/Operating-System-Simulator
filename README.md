# Operating System Simulator

A simulated operating system written in Java. It doesn't run on bare hardware.
It runs inside the JVM, but it does the main jobs a real OS does:

- **Process scheduling**: priority queues, time slices (quanta), sleeping, and demoting processes that hog the CPU
- **System calls**: a userland/kernel boundary that programs cross only through the `OS` class
- **Devices**: a Virtual File System (VFS) in front of a random-number device and a file system
- **Inter-process communication**: processes sending messages to each other through the kernel
- **Memory management**: paging, a TLB, per-process page tables, and killing processes that touch memory they don't own
- **Virtual memory**: lazy allocation and a swap file, so programs can use more memory than the machine has

## Background

I started this as a school project for an operating systems course and never finished it.
When I stopped working on it, it was about 75% done and had bugs. Later I came back to it and
completed it, using AI as a coding partner along with what I know about how operating systems
work. I fixed the bugs, built the remaining parts, and added the tests and the guided demo, so
anyone can download it and watch each part of the OS work.

## Quick start

You need **Java 17 or newer**. No other libraries are required.

```bash
git clone https://github.com/chrismflores/Operating-System-Simulator.git
cd Operating-System-Simulator
javac -d out src/*.java
java -cp out Main
```

This runs the **guided demo**. It boots the OS, walks through every subsystem, prints
`PASS`/`FAIL` for each check and shuts down by itself in about 10 seconds.

In IntelliJ IDEA, open the folder and run `Main`.

### Other modes

Pass a mode name as an argument (`java -cp out Main swap`), or change `DEFAULT` in `Main.java`:

| Mode       | What it shows                                                                  | Ends by itself? |
|------------|--------------------------------------------------------------------------------|-----------------|
| `demo`     | Guided tour of every subsystem (default)                                      | Yes             |
| `priority` | Priorities, demotion, `Sleep()`; Hello/Goodbye World loop forever              | No              |
| `devices`  | Random device, files, VFS, device limits, cleanup when a process ends          | No (goes idle)  |
| `messages` | Ping and Pong passing messages                                                 | No (goes idle)  |
| `memory`   | Allocate/free, holes, memory isolation, segmentation faults                   | No (goes idle)  |
| `swap`     | 20 processes using 2000 pages of memory on a 1024-page machine                 | No (goes idle)  |

"Goes idle" means the tests finish and the output stops, but the program keeps running. Only the
idle process is left, just like a real OS waiting for work. Stop it with Ctrl+C or your IDE's
Stop button.

## Sample output (demo)

```
==============================================
  Booting Up... Operating System Simulator
==============================================
[Boot] Kernel loaded
[Boot] Scheduler ready: RealTime / Interactive / Background queues
[Boot] Hardware timer started: 250 ms quantum
[Boot] Physical memory: 1024 pages x 1024 bytes = 1 MB, TLB with 2 entries
[Boot] Devices ready through the VFS: random, file
[Boot] Swap file opened: swapfile.dat
[Boot] Kernel thread started
[Boot] Starting init process: DemoInit
[Boot] Starting idle process
[Boot] Boot complete
----------------------------------------------
[init] I am init (pid 1). Starting the demo.

=== Stage 1: Process scheduling ===
[SystemClock] tick 1 at 19:33:30.087
[Scheduler] *** DEMOTED: PrimeCalculator (pid 4) RealTime -> Interactive ***
...
=== Stage 3: Messages ===
I am PING (pid 7), pong = 8
I am PONG (pid 8), ping = 7
  PONG: from: 7 to: 8 what: 0 data: "ping #0"
  PING: from: 8 to: 7 what: 0 data: "pong #0"
...
=== Stage 4: Memory ===
[MemoryTest] Write then read 2048 bytes (2 pages): PASS
[Kernel] SEGMENTATION FAULT: MemoryViolationTest (pid 10) accessed virtual page 48, which it doesn't own. Killing it.
...
=== Stage 5: Virtual memory and swapping ===
[Piggy pid 11] Read back all 100 pages, 0 wrong bytes: PASS
...
  Demo complete: 5 stages in 10.4 seconds
[Kernel] Shutting down...
[Kernel] Memory: 1024 of 1024 physical pages free, 199 swapped out / 198 swapped in so far
[Kernel] Swap file closed. Goodbye!
```

The order of some lines changes from run to run. That's expected, because the scheduler picks
processes at random.

---

## How it works

### Userland and kernel

A real CPU has a normal mode for programs and a privileged mode for the OS. Programs switch
to the OS with a *soft interrupt*. This simulator copies that split:

```
        USERLAND                          KERNELAND
+--------------------+          +--------------------------------+
| UserlandProcess    |          | Kernel (its own thread)        |
|  (HelloWorld,      | OS.xxx() |   +-- Scheduler                |
|   Ping, Piggy...)  | -------> |   +-- VFS --+-- RandomDevice   |
|                    |          |   |         +-- FakeFileSystem |
|                    | <------- |   +-- Memory + swap file       |
+--------------------+  result  +--------------------------------+
```

- Each **process** is a Java thread, but it may only run while it holds a permit on its own
  semaphore. That gives the kernel full control over who runs.
- Programs never call the `Kernel` directly. Every request goes through a static method in
  **`OS`**, which acts as the soft interrupt.

### How a system call works

1. The program calls something like `OS.Open("file data.dat")`.
2. `OS` "leaves a note" in a shared area: which call it is (`currentCall`) and its parameters.
3. `OS` wakes the kernel thread and stops the calling process.
4. The kernel reads the note, does the work, and stores the result.
5. The kernel starts whichever process should run next. That might be the caller, or someone
   else if the call was `Sleep()` or the caller's time was up.

### Scheduling

- **Cooperative multitasking:** a hardware timer (`java.util.Timer`) fires every 250 ms
  and marks the running process's quantum as used up. The process gives up the CPU the next
  time it calls `cooperate()`.
- **Three priority queues:** RealTime, Interactive and Background. The next process is picked
  at random, weighted by priority: with real-time processes present, 60% real-time, 30%
  interactive, 10% background. Otherwise 75% interactive, 25% background. Low-priority work
  still gets some CPU time, so nothing starves.
- **Demotion:** a process that uses its full quantum more than 5 times in a row drops one
  level (RealTime → Interactive → Background). Calling `Sleep()` resets the count.
- **Sleeping:** sleeping processes wait in a priority queue sorted by wake-up time, so each task
  switch only checks the front of the queue.
- **Process Control Block (`PCB`):** the kernel's record of each process. It holds the pid,
  priority, open devices, page table, message queue and so on. Userland never sees it.

### Devices

Every device implements the same `Device` interface: `Open`, `Close`, `Read`, `Write`, `Seek`.

- The **VFS** looks at the first word of the open string to pick the device:
  `"random 100"` opens the random device with seed 100, and `"file data.dat"` opens a file.
- There are three layers of ids. A process gets a small index into *its own* device table, the
  kernel maps that to a VFS id, and the VFS maps that to a device and that device's own id.
  No kernel ids or references ever cross into userland.
- When a process ends, the kernel closes every device it left open.

### Messages

- `SendMessage` gives the target process a **copy** of the message. The sender and receiver
  never share memory, and the kernel fills in the sender's pid itself so a process can't lie
  about who it is.
- `WaitForMessage` takes the process off the CPU entirely until a message arrives. It doesn't
  check over and over in a loop.

### Memory and paging

- **Physical memory:** 1 MB (1024 pages of 1 KB), stored in a static array that stands for RAM.
- **Each process** sees its own contiguous virtual address space of up to 100 pages.
- **Translation:** a 2-entry **TLB** holds recent virtual-to-physical translations.
  - On a TLB miss, the program calls `OS.GetMapping()`, which acts like a hardware page fault.
  - The TLB is cleared on every task switch and when memory is freed.
- **Segmentation faults:** touching an address the process never allocated, or already freed,
  gets the process **killed**. The kernel prints `SEGMENTATION FAULT` and frees everything
  the process was using.

### Virtual memory and swapping

- **Lazy allocation:** `AllocateMemory` only *promises* pages. A physical page is handed out the
  first time the page is actually used.
- **Swapping out:** when physical memory is full, the kernel picks a random process, writes one
  of its pages to **`swapfile.dat`**, and takes that physical page.
- **Swapping in:** when the original owner touches that page again, the kernel loads it back from
  the swap file, swapping out another page first if it has to.
- The `swap` test runs 20 processes that each fill 100 pages (2000 pages on a 1024-page
  machine), and checks that every byte comes back correct.

---

## Project structure

All source files are in `src/`.

| Area | Files |
|------|-------|
| Boundary and kernel | `OS`, `Kernel`, `Scheduler`, `PCB`, `Priority`, `UserlandProcess`, `IdleProcess` |
| Devices | `Device`, `VFS`, `RandomDevice`, `FakeFileSystem` |
| Messages | `KernelMessage` |
| Memory | `VirtualToPhysicalMapping` (plus memory code in `Kernel`, `PCB`, `UserlandProcess`) |
| Demo | `DemoInit`, `SystemClock`, `PrimeCalculator` |
| Tests | `HelloWorld`, `GoodbyeWorld`, `CpuBoundProcess`, `RealTimeSleeper`, `RandomDeviceTest`, `FileDeviceTest`, `DeviceCleanupTest`, `DeviceLimitTest`, `Ping`, `Pong`, `MemoryTest`, `MemoryIsolationTest`, `MemoryViolationTest`, `Piggy` |
| Entry point | `Main` |

Every class starts with a comment explaining what it's for.

## Design notes and simplifications

These are simplifications on purpose, to keep the simulator small enough to read:

- **Cooperative, not preemptive.** A process that never calls `cooperate()` (or another `OS`
  call) never gives up the CPU. Some early operating systems, like classic Mac OS, worked this way.
- **Small fixed tables.** 10 devices per process, 10 open VFS entries in total, 100 virtual
  pages per process, 1024 physical pages. Kernels mostly use fixed-size tables, not
  dynamic allocation.
- **Pages are picked at random for swapping.** Real operating systems use smarter policies, such as
  LRU or the clock algorithm. Swap file pages are also never reused.
- **Thread safety at the boundary.** Kernel calls go through one at a time, and each process's
  result is stored in its own PCB. A process that was switched out can't pick up another
  process's result.

Running the tests creates `swapfile.dat` and some small test files (`*.dat`) in the working
folder. They're ignored by git and safe to delete.
