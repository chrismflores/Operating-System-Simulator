import java.util.Random;

/**
 * RandomDevice - a device that hands out random bytes (like Linux's /dev/random).
 *
 * Each Open() gets its own java.util.Random, stored in one of 10 slots; the slot
 * number is the id. Open("100") seeds it with 100, so the same seed always gives
 * the same bytes. Open("") or Open(null) uses a random seed.
 */
public class RandomDevice implements Device {
    private final Random[] randoms = new Random[10];

    @Override
    public int Open(String s) {
        for (int i = 0; i < randoms.length; i++) {
            if (randoms[i] == null) {
                if (s != null && !s.isBlank()) {
                    randoms[i] = new Random(Integer.parseInt(s.trim()));
                } else {
                    randoms[i] = new Random();
                }
                return i;
            }
        }
        return -1; // all 10 slots in use
    }

    @Override
    public void Close(int id) {
        get(id);
        randoms[id] = null;
    }

    @Override
    public byte[] Read(int id, int size) {
        byte[] data = new byte[size];
        get(id).nextBytes(data);
        return data;
    }

    /** "Seeking" a random device just skips that many random bytes. */
    @Override
    public void Seek(int id, int to) {
        Read(id, to);
    }

    /** Writing to a random device makes no sense, so nothing is written. */
    @Override
    public int Write(int id, byte[] data) {
        return 0;
    }

    private Random get(int id) {
        if (id < 0 || id >= randoms.length || randoms[id] == null) {
            throw new IllegalArgumentException("RandomDevice: id " + id + " is not open");
        }
        return randoms[id];
    }
}
