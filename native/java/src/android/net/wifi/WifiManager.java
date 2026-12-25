package android.net.wifi;

/** No Wi-Fi hardware: locks are no-ops (Unreal's GameActivity takes a multicast lock at startup). */
public class WifiManager {
    public WifiManager() {}

    public MulticastLock createMulticastLock(String tag) { return new MulticastLock(); }

    public class MulticastLock {
        public void setReferenceCounted(boolean refCounted) {}
        public void acquire() {}
        public void release() {}
        public boolean isHeld() { return false; }
    }
}
