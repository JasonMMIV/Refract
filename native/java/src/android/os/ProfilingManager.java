package android.os;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Android 15 (API 35) ProfilingManager. The guest framework jar predates it, but AndroidX's
 * androidx.core.os.Profiling resolves the class. There is no profiler here: a request reports
 * one error result instead of profiling.
 */
public final class ProfilingManager {
    public static final int PROFILING_TYPE_JAVA_HEAP_DUMP = 1;
    public static final int PROFILING_TYPE_HEAP_PROFILE = 2;
    public static final int PROFILING_TYPE_STACK_SAMPLING = 3;
    public static final int PROFILING_TYPE_SYSTEM_TRACE = 4;

    public ProfilingManager() {}

    public void requestProfiling(int profilingType, Bundle parameters, String tag,
                                 CancellationSignal cancellationSignal, Executor executor,
                                 Consumer<ProfilingResult> listener) {
        if (listener == null)
            return;
        ProfilingResult result = new ProfilingResult(ProfilingResult.ERROR_FAILED_INVALID_REQUEST,
                "Profiling is not supported", null, tag);
        if (executor != null)
            executor.execute(() -> listener.accept(result));
        else
            listener.accept(result);
    }

    public void registerForAllProfilingResults(Executor executor, Consumer<ProfilingResult> listener) {}
    public void unregisterForAllProfilingResults(Consumer<ProfilingResult> listener) {}
}
