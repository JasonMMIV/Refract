package refract;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

/** Bridge to refract_native: guest dynamic linker, native method binding, logging, paths. */
public final class Runtime {
    private Runtime() {}

    public static final String PACKAGE = System.getProperty("refract.package", "");
    public static final String ACTIVITY = System.getProperty("refract.activity", "");
    public static final String LABEL = System.getProperty("refract.label", PACKAGE);
    public static final String APK = System.getProperty("refract.apk", "");
    public static final String NATIVE_LIBRARY_DIR = System.getProperty("refract.nativeLibraryDir", "");
    public static final String DATA_DIR = System.getProperty("refract.dataDir", "");
    public static final String EXTERNAL_DIR = System.getProperty("refract.externalDir", "");
    public static final int VERSION_CODE = Integer.getInteger("refract.versionCode", 1);
    public static final String VERSION_NAME = System.getProperty("refract.versionName", "1.0");

    static native long dlopen(String path);
    static native long dlsym(long handle, String name);
    static native String dlerror();
    static native int callJniOnLoad(long fn);
    static native String[] javaExports(String path);
    static native boolean bind(Class<?> c, String name, String sig, long fn);
    public static native void log(int priority, String tag, String msg);
    /** Host path for a guest path (for java.io); returns the input if unmapped. */
    public static native String hostPath(String guestPath);
    public static native String guestPath(String hostPath);

    /**
     * hostPath() for paths handed to java.io. The VFS generates /proc files for guest syscalls, but
     * java.io only sees host files: those guest paths stay unmapped, so File.exists() looks on the
     * host and readers such as Unreal's memory reporter (GameActivity) find nothing. Materialize
     * the /proc entries Java code reads in a host temp folder and return their host paths.
     */
    public static String hostPathForIo(String guestPath) {
        if (guestPath != null) {
            // java.io.File.separator is '\\' on the Windows host, so app code joining guest paths
            // with it produces mixed paths ("/storage/emulated/0\\Android\\obb\\...") that the VFS,
            // which splits only on '/', cannot mount-match.
            if ((guestPath.startsWith("/") || (guestPath.startsWith("\\") && !guestPath.startsWith("\\\\")))
                    && guestPath.indexOf('\\') >= 0)
                guestPath = guestPath.replace('\\', '/');
            if (guestPath.startsWith("/proc/")) {
                String host = procHostFile(guestPath);
                if (host != null) return host;
            }
        }
        return hostPath(guestPath);
    }

    private static synchronized String procHostFile(String guest) {
        String rel = null;
        if (guest.startsWith("/proc/self/")) rel = guest.substring(11);
        else if (guest.startsWith("/proc/thread-self/")) rel = guest.substring(18);
        else if (guest.equals("/proc/version")) rel = "version";
        else if (guest.equals("/proc/cpuinfo")) rel = "cpuinfo";
        else {
            int slash = guest.indexOf('/', 6);
            if (slash > 0) {
                boolean digits = slash > 6;
                for (int i = 6; i < slash && digits; i++) digits = Character.isDigit(guest.charAt(i));
                if (digits) rel = guest.substring(slash + 1);
            }
        }
        String name, content;
        if ("status".equals(rel)) {
            name = "status";
            content = "Name:\tapp_process64\nState:\tR (running)\nTgid:\t1000\nPid:\t1000\nPPid:\t1\n"
                    + "VmPeak: 4000000 kB\nVmSize: 4000000 kB\nVmHWM: 500000 kB\nVmRSS: 500000 kB\n"
                    + "VmData: 1000000 kB\nVmSwap: 0 kB\nThreads:\t16\n";
        } else if ("smaps_rollup".equals(rel)) {
            name = "smaps_rollup";
            content = "Pss: 500000 kB\nSwapPss: 0 kB\n";
        } else if ("cpuinfo".equals(rel)) {
            name = "cpuinfo";
            content = "processor\t: 0\nBogoMIPS\t: 38.40\nFeatures\t: fp asimd evtstrm aes pmull sha1 sha2 crc32 asimddp\n"
                    + "CPU implementer\t: 0x51\nCPU architecture: 8\nCPU variant\t: 0x7\nCPU part\t: 0x803\n"
                    + "CPU revision\t: 12\n\nHardware\t: Qualcomm Technologies, Inc KONA\n";
        } else if ("version".equals(rel)) {
            name = "version";
            content = "Linux version 4.19.191-refract (refract@native) #1 SMP PREEMPT\n";
        } else {
            return null;
        }
        java.io.File dir = new java.io.File(System.getProperty("java.io.tmpdir", "."), "refract-proc");
        java.io.File file = new java.io.File(dir, name);
        try {
            dir.mkdirs();
            java.nio.file.Path tmp = java.nio.file.Files.createTempFile(dir.toPath(), name, ".tmp");
            try {
                java.nio.file.Files.write(tmp, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                java.nio.file.Files.move(tmp, file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                java.nio.file.Files.deleteIfExists(tmp);
            }
            return file.getPath();
        } catch (Throwable t) {
            return file.isFile() ? file.getPath() : null;
        }
    }

    private static final Set<String> loaded = new HashSet<>();

    public static void loadLibrary(String name) {
        load(NATIVE_LIBRARY_DIR + "/lib" + name + ".so");
    }

    public static void runtimeLoadLibrary(java.lang.Runtime r, String name) {
        loadLibrary(name);
    }

    public static void runtimeLoad(java.lang.Runtime r, String path) {
        load(path);
    }

    /**
     * ProcessBuilder.start called from native code (jni_bridge.cpp). Android's logcat does not exist on the PC:
     * Iron Man VR's startup runs it and stops at the IOException, so it gets a process that prints nothing and
     * exits 0, as if the log were empty. Other commands start normally.
     */
    public static Process startProcess(ProcessBuilder pb) throws java.io.IOException {
        java.util.List<String> cmd = pb.command();
        String tool = cmd.isEmpty() ? "" : cmd.get(0);
        if (tool.equals("logcat") || tool.equals("/system/bin/logcat")) return new EmptyProcess();
        return pb.start();
    }

    static final class EmptyProcess extends Process {
        @Override public java.io.OutputStream getOutputStream() { return new java.io.ByteArrayOutputStream(); }
        @Override public java.io.InputStream getInputStream() { return new java.io.ByteArrayInputStream(new byte[0]); }
        @Override public java.io.InputStream getErrorStream() { return new java.io.ByteArrayInputStream(new byte[0]); }
        @Override public int waitFor() { return 0; }
        @Override public int exitValue() { return 0; }
        @Override public void destroy() {}
    }

    public static synchronized void load(String path) {
        if (path.length() > 1 && path.charAt(1) == ':') path = guestPath(path);
        if (loaded.contains(path)) return;
        long handle = dlopen(path);
        if (handle == 0) {
            String err = dlerror();
            log(6, "refract", "dlopen failed: " + err);
            throw new UnsatisfiedLinkError(err);
        }
        loaded.add(path);
        bindExports(path, handle);
        long onLoad = dlsym(handle, "JNI_OnLoad");
        if (onLoad != 0) {
            int version = callJniOnLoad(onLoad);
            if (version < 0) throw new UnsatisfiedLinkError("JNI_OnLoad failed in " + path);
        }
    }

    /** Binds exported Java_* functions (natives not registered through RegisterNatives). */
    static void bindExports(String path, long handle) {
        ClassLoader loader = Runtime.class.getClassLoader();
        for (String sym : javaExports(path)) {
            String[] decoded = demangle(sym.substring(5));
            if (decoded == null) continue;
            Class<?> c;
            try {
                c = Class.forName(decoded[0], false, loader);
            } catch (Throwable t) {
                continue;
            }
            long fn = dlsym(handle, sym);
            if (fn == 0) continue;
            for (Method m : c.getDeclaredMethods()) {
                if (!Modifier.isNative(m.getModifiers()) || !m.getName().equals(decoded[1])) continue;
                String desc = descriptor(m);
                if (decoded[2] != null && !desc.startsWith("(" + decoded[2] + ")")) continue;
                bind(c, m.getName(), desc, fn);
            }
        }
    }

    /** "com_foo_Bar_baz__I" -> {"com.foo.Bar", "baz", "I"} (JNI name mangling). */
    static String[] demangle(String s) {
        StringBuilder cur = new StringBuilder();
        java.util.List<String> parts = new java.util.ArrayList<>();
        String sig = null;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != '_') {
                cur.append(ch);
                continue;
            }
            if (i + 1 < s.length()) {
                char n = s.charAt(i + 1);
                if (n == '1') { cur.append('_'); i++; continue; }
                if (n == '2') { cur.append(';'); i++; continue; }
                if (n == '3') { cur.append('['); i++; continue; }
                if (n == '0' && i + 5 < s.length()) {
                    cur.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                    i += 5;
                    continue;
                }
                if (n == '_') {
                    parts.add(cur.toString());
                    String rest = s.substring(i + 2);
                    sig = rest.replace("_2", ";").replace("_3", "[").replace("_1", "\u0001").replace('_', '/')
                            .replace('\u0001', '_');
                    cur = null;
                    break;
                }
            }
            parts.add(cur.toString());
            cur = new StringBuilder();
        }
        if (cur != null) parts.add(cur.toString());
        if (parts.size() < 2) return null;
        String method = parts.remove(parts.size() - 1);
        return new String[] {String.join(".", parts), method, sig};
    }

    public static String descriptor(Method m) {
        StringBuilder sb = new StringBuilder("(");
        for (Class<?> p : m.getParameterTypes()) sb.append(typeDescriptor(p));
        return sb.append(')').append(typeDescriptor(m.getReturnType())).toString();
    }

    static String typeDescriptor(Class<?> c) {
        if (c == void.class) return "V";
        if (c == boolean.class) return "Z";
        if (c == byte.class) return "B";
        if (c == char.class) return "C";
        if (c == short.class) return "S";
        if (c == int.class) return "I";
        if (c == long.class) return "J";
        if (c == float.class) return "F";
        if (c == double.class) return "D";
        if (c.isArray()) return c.getName().replace('.', '/');
        return "L" + c.getName().replace('.', '/') + ";";
    }
}
