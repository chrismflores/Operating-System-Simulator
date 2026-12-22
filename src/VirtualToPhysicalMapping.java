/**
 * VirtualToPhysicalMapping - one entry in a process' page table.
 *
 * Its existence means the process has allocated this virtual page. Where the
 * data actually lives:
 *   physicalPageNumber - the page in memory holding it, or -1 if not in memory
 *   diskPageNumber     - the page in the swap file holding it, or -1 if it was
 *                        never written out
 * Both -1 means the page was allocated but never used, so it is all zeros.
 */
public class VirtualToPhysicalMapping {
    public int physicalPageNumber;
    public int diskPageNumber;

    public VirtualToPhysicalMapping() {
        physicalPageNumber = -1;
        diskPageNumber = -1;
    }
}
