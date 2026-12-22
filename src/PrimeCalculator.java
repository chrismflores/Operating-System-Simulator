/**
 * PrimeCalculator - demo process: a CPU-hungry job that claims to be real-time.
 *
 * Searches for prime numbers for about 3 seconds without ever sleeping, so it
 * uses its whole quantum every time. Watch for the scheduler's DEMOTED lines.
 */
public class PrimeCalculator extends UserlandProcess {
    @Override
    public void main() {
        long end = System.currentTimeMillis() + 3000;
        int number = 2;
        int primes = 0;
        while (System.currentTimeMillis() < end) {
            if (isPrime(number)) {
                primes++;
            }
            number++;
            cooperate();
        }
        System.out.println("[PrimeCalculator] Found " + primes + " primes below " + number
                + ". I never slept, so I got demoted.");
    }

    private static boolean isPrime(int n) {
        for (int d = 2; (long) d * d <= n; d++) {
            if (n % d == 0) {
                return false;
            }
        }
        return true;
    }
}
