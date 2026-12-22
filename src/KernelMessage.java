import java.util.Arrays;

/**
 * KernelMessage - a message passed from one process to another through the kernel.
 *
 * "what" says what the message is for (the receiver can switch on it), and "data"
 * is whatever bytes the two processes agree on. The kernel fills in senderPid
 * itself, so a process can't lie about who sent a message.
 *
 * The kernel delivers a COPY (see the copy constructor), so the sender and the
 * receiver never share the same object or byte array.
 */
public class KernelMessage {
    private int senderPid = -1;
    private final int targetPid;
    private final int what;
    private final byte[] data;

    /** Used by the sender. The kernel sets the sender pid. */
    public KernelMessage(int targetPid, int what, byte[] data) {
        this.targetPid = targetPid;
        this.what = what;
        this.data = data == null ? new byte[0] : data;
    }

    /** Copy constructor: a new message with its own copy of the data. */
    public KernelMessage(KernelMessage other) {
        this.senderPid = other.senderPid;
        this.targetPid = other.targetPid;
        this.what = other.what;
        this.data = Arrays.copyOf(other.data, other.data.length);
    }

    public int getSenderPid() {
        return senderPid;
    }

    public int getTargetPid() {
        return targetPid;
    }

    public int getWhat() {
        return what;
    }

    public byte[] getData() {
        return data;
    }

    /** Kernel only: records who really sent the message. */
    void setSenderPid(int senderPid) {
        this.senderPid = senderPid;
    }

    @Override
    public String toString() {
        String text = data.length == 0 ? "" : " data: \"" + new String(data) + "\"";
        return "from: " + senderPid + " to: " + targetPid + " what: " + what + text;
    }
}
