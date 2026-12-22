/**
 * Device - the standard set of calls every device supports.
 *
 * RandomDevice, FakeFileSystem, VFS and the Kernel all implement it, so a call can
 * be passed down the chain (Kernel -> VFS -> device) without anyone needing to know
 * what kind of device is at the bottom.
 *
 * Open() returns an id that the caller passes to every other call. Open() takes a
 * String so that any device can receive whatever settings it needs.
 */
public interface Device {
    /** Opens the device. Returns an id, or -1 on failure. */
    int Open(String s);

    /** Closes the id and frees anything it was using. */
    void Close(int id);

    /** Reads up to size bytes. */
    byte[] Read(int id, int size);

    /** Moves to the given position. */
    void Seek(int id, int to);

    /** Writes the data. Returns how many bytes were written. */
    int Write(int id, byte[] data);
}
