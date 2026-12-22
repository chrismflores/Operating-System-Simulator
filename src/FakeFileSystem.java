import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.util.Arrays;

/**
 * FakeFileSystem - a device that reads and writes real files on disk.
 *
 * Open("data.dat") opens (or creates) that file with a RandomAccessFile, stored in
 * one of 10 slots; the slot number is the id. No directories, just a filename.
 */
public class FakeFileSystem implements Device {
    private final RandomAccessFile[] files = new RandomAccessFile[10];

    @Override
    public int Open(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("FakeFileSystem: a filename is required");
        }
        for (int i = 0; i < files.length; i++) {
            if (files[i] == null) {
                try {
                    files[i] = new RandomAccessFile(filename.trim(), "rw");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return i;
            }
        }
        return -1; // all 10 slots in use
    }

    @Override
    public void Close(int id) {
        RandomAccessFile file = get(id);
        files[id] = null;
        try {
            file.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Reads up to size bytes; returns fewer (or none) at the end of the file. */
    @Override
    public byte[] Read(int id, int size) {
        byte[] buffer = new byte[size];
        try {
            int count = get(id).read(buffer);
            return count <= 0 ? new byte[0] : Arrays.copyOf(buffer, count);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void Seek(int id, int to) {
        try {
            get(id).seek(to);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public int Write(int id, byte[] data) {
        try {
            get(id).write(data);
            return data.length;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private RandomAccessFile get(int id) {
        if (id < 0 || id >= files.length || files[id] == null) {
            throw new IllegalArgumentException("FakeFileSystem: id " + id + " is not open");
        }
        return files[id];
    }
}
