/**
 * DeviceCleanupTest - test program for closing devices when a process ends.
 *
 * Opens two devices and ends WITHOUT closing them. The kernel should print that
 * it closed 2 devices for this process. DeviceLimitTest runs afterwards and only
 * passes if these slots were freed.
 */
public class DeviceCleanupTest extends UserlandProcess {
    private static final String TAG = "[DeviceCleanupTest] ";

    @Override
    public void main() {
        int random = OS.Open("random");
        int file = OS.Open("file cleanup.dat");
        System.out.println(TAG + "Opened random id=" + random + ", file id=" + file
                + ". Ending without closing them...");
    }
}
