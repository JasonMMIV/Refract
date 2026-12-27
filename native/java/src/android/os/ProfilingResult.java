package android.os;

/**
 * Android 15 (API 35) ProfilingResult. The guest framework jar predates the class, but AndroidX's
 * androidx.core.os.Profiling and UE's ProfilerAccessor have it in their method descriptors, so
 * they cannot load without it. This runtime has no profiler and never completes a request.
 */
public final class ProfilingResult {
    public static final int ERROR_NONE = 0;
    public static final int ERROR_FAILED_RATE_LIMIT_SYSTEM = 1;
    public static final int ERROR_FAILED_RATE_LIMIT_PROCESS = 2;
    public static final int ERROR_FAILED_PROFILING_IN_PROGRESS = 3;
    public static final int ERROR_FAILED_EXECUTING = 4;
    public static final int ERROR_FAILED_POST_PROCESSING = 5;
    public static final int ERROR_FAILED_NO_DISK_SPACE = 6;
    public static final int ERROR_FAILED_INVALID_REQUEST = 7;
    public static final int ERROR_UNKNOWN = 8;

    private final int errorCode;
    private final String errorMessage;
    private final String resultFilePath;
    private final String tag;

    public ProfilingResult() {
        this(ERROR_FAILED_INVALID_REQUEST, "Profiling is not supported", null, null);
    }

    public ProfilingResult(int errorCode, String errorMessage, String resultFilePath, String tag) {
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.resultFilePath = resultFilePath;
        this.tag = tag;
    }

    public int getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public String getResultFilePath() { return resultFilePath; }
    public String getTag() { return tag; }
    public int getTriggerType() { return 0; }
}
