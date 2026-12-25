package android.os;

/** No vibration hardware: a manager with one dummy Vibrator that ignores every request. */
public class VibratorManager {
    private final Vibrator vibrator = new Vibrator() {};

    public VibratorManager() {}

    public int[] getVibratorIds() { return new int[0]; }
    public Vibrator getVibrator(int vibratorId) { return vibrator; }
    public Vibrator getDefaultVibrator() { return vibrator; }
}
