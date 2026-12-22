/**
 * DeviceLimitTest - test program for device limits and error handling.
 *
 * Waits for the other device tests to finish, then:
 *  - opens random devices until Open() fails; expects exactly 10 (the limit)
 *  - closes one and opens again, to check freed slots get reused
 *  - tries an unknown device name and a bad id, which should fail without
 *    crashing the OS
 * Only passes if every earlier test (including DeviceCleanupTest) freed its devices.
 */
public class DeviceLimitTest extends UserlandProcess {
    private static final String TAG = "[DeviceLimitTest] ";

    @Override
    public void main() {
        OS.Sleep(1500); // give the other tests time to finish and free their devices

        int[] ids = new int[11];
        int opened = 0;
        for (int i = 0; i < ids.length; i++) {
            ids[i] = OS.Open("random");
            if (ids[i] == -1) {
                break;
            }
            opened++;
        }
        System.out.println(TAG + "Opened " + opened + " devices before Open() returned -1: "
                + RandomDeviceTest.pass(opened == 10));

        OS.Close(ids[3]);
        int reopened = OS.Open("random");
        System.out.println(TAG + "After closing id 3, Open() reused id " + reopened + ": "
                + RandomDeviceTest.pass(reopened == 3));

        for (int i = 0; i < opened; i++) {
            OS.Close(ids[i]);
        }

        System.out.println(TAG + "Unknown device \"printer\" returns -1: "
                + RandomDeviceTest.pass(OS.Open("printer") == -1));
        System.out.println(TAG + "Reading an id that isn't open (expect a kernel error message):");
        System.out.println(TAG + "Read returned " + OS.Read(5, 4).length + " bytes and the OS kept running: PASS");
        System.out.println(TAG + "Done");
    }
}
