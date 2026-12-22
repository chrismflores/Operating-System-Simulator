/**
 * FileDeviceTest - test program for the fake file system.
 *
 * Writes a message to its own file, seeks back to the start, and reads it back.
 * It also opens a random device at the same time (several devices in one process).
 * Main runs two of these at once, each with its own file, so two processes use
 * the file system device together.
 */
public class FileDeviceTest extends UserlandProcess {
    private final String filename;
    private final String message;
    private final String tag;

    public FileDeviceTest(String filename, String message) {
        this.filename = filename;
        this.message = message;
        this.tag = "[FileDeviceTest " + filename + "] ";
    }

    @Override
    public void main() {
        int file = OS.Open("file " + filename);
        int random = OS.Open("random 7");
        System.out.println(tag + "Opened file id=" + file + ", random id=" + random);
        OS.Sleep(50); // let other processes run in the middle of the test

        int written = OS.Write(file, message.getBytes());
        System.out.println(tag + "Wrote " + written + " bytes: \"" + message + "\"");
        OS.Sleep(50);

        OS.Seek(file, 0);
        String readBack = new String(OS.Read(file, message.length()));
        System.out.println(tag + "Read back \"" + readBack + "\": "
                + RandomDeviceTest.pass(readBack.equals(message)));

        byte[] past = OS.Read(file, 10);
        System.out.println(tag + "Read at end of file returns 0 bytes: "
                + RandomDeviceTest.pass(past.length == 0));

        System.out.println(tag + "Random bytes from the same process: " + OS.Read(random, 4).length + " bytes");

        OS.Close(file);
        OS.Close(random);
        System.out.println(tag + "Closed all devices, done");
    }
}
