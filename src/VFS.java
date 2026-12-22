/**
 * VFS (Virtual File System) - routes device calls to the right device.
 *
 * The first word of the Open() string names the device; the rest goes to that
 * device's Open():
 *   "random 100"    -> RandomDevice.Open("100")
 *   "file data.dat" -> FakeFileSystem.Open("data.dat")
 *
 * Each VFS id maps to a (device, device id) pair using two parallel arrays.
 * Read/Write/Seek just look up the pair and pass the call through.
 */
public class VFS implements Device {
    private final Device[] devices = new Device[10];
    private final int[] deviceIds = new int[10];

    private final RandomDevice randomDevice = new RandomDevice();
    private final FakeFileSystem fileSystem = new FakeFileSystem();

    /** Lets the kernel use the file system directly (for the swap file). */
    FakeFileSystem getFileSystem() {
        return fileSystem;
    }

    @Override
    public int Open(String s) {
        if (s == null || s.isBlank()) {
            return -1;
        }
        String[] parts = s.trim().split("\\s+", 2);
        String name = parts[0];
        String rest = parts.length > 1 ? parts[1] : "";

        Device device = switch (name) {
            case "random" -> randomDevice;
            case "file" -> fileSystem;
            default -> null;
        };
        if (device == null) {
            return -1; // unknown device
        }

        // Find a free VFS slot first, so we never open a device we can't track.
        int slot = -1;
        for (int i = 0; i < devices.length; i++) {
            if (devices[i] == null) {
                slot = i;
                break;
            }
        }
        if (slot == -1) {
            return -1;
        }

        int id = device.Open(rest);
        if (id == -1) {
            return -1;
        }
        devices[slot] = device;
        deviceIds[slot] = id;
        return slot;
    }

    @Override
    public void Close(int id) {
        Device device = get(id);
        try {
            device.Close(deviceIds[id]);
        } finally {
            devices[id] = null; // free the VFS slot even if the device complained
        }
    }

    @Override
    public byte[] Read(int id, int size) {
        return get(id).Read(deviceIds[id], size);
    }

    @Override
    public void Seek(int id, int to) {
        get(id).Seek(deviceIds[id], to);
    }

    @Override
    public int Write(int id, byte[] data) {
        return get(id).Write(deviceIds[id], data);
    }

    private Device get(int id) {
        if (id < 0 || id >= devices.length || devices[id] == null) {
            throw new IllegalArgumentException("VFS: id " + id + " is not open");
        }
        return devices[id];
    }
}
