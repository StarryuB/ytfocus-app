// Replica of the Watchdog down counter and WatchdogBackoff.delayMs (same formulas as Watchdog.kt) for a service that starts fine and crashes within the first minute, every time.
// Synthetic: the crash is assumed, no device. Prints the delay before each watchdog restart over 12 cycles and the restarts per hour.
public class CrashLoopSim {
  static final long INTERVAL = 60_000L, MAX = 600_000L;
  static long delay(int down) { int shift = Math.max(0, Math.min(10, down - 1)); return Math.min(MAX, INTERVAL << shift); }
  static long run(boolean armKeepsCount, StringBuilder sb) {
    int down = 0; long t = 0; int restarts = 0;
    long hour = 3_600_000L;
    while (t < hour) {
      down++;                          // alarm finds the service down (it crashed before the tick)
      long d = delay(down);            // next alarm is scheduled with this delay
      sb.append(d / 1000).append("s ");
      t += d; restarts++;              // restart succeeds, then crashes again within the minute
      if (!armKeepsCount) down = 0;    // Watchdog.arm() on a successful start: DOWN = 0  (old behaviour)
    }
    return restarts;
  }
  public static void main(String[] a) {
    StringBuilder o = new StringBuilder(), n = new StringBuilder();
    long ro = run(false, o), rn = run(true, n);
    System.out.println("old   (arm resets the count): restarts/hour=" + ro + "  delays: " + o);
    System.out.println("fixed (watchdog start keeps it): restarts/hour=" + rn + "  delays: " + n);
    System.exit(ro > 2 * rn ? 0 : 1);
  }
}
