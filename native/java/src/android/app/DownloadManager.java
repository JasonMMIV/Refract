package android.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;

/**
 * DownloadManager: this runtime has no download service, so queries return an empty cursor,
 * enqueue/addCompletedDownload fail (-1), and remove does nothing. Apps obtain it through
 * getSystemService(Context.DOWNLOAD_SERVICE) and walk query()'s cursor (UE's AmazeXR Downloader,
 * GameActivity's download thermal snapshot). Without the service, getInProgressDownloads threw
 * an NPE, returned a null array to native code and JNI GetArrayLength(null) crashed the JVM.
 */
public class DownloadManager {
    public static final String ACTION_DOWNLOAD_COMPLETE = "android.intent.action.DOWNLOAD_COMPLETE";
    public static final String ACTION_NOTIFICATION_CLICKED = "android.intent.action.DOWNLOAD_NOTIFICATION_CLICKED";
    public static final String ACTION_VIEW_DOWNLOADS = "android.intent.action.VIEW_DOWNLOADS";
    public static final String COLUMN_BYTES_DOWNLOADED_SO_FAR = "bytes_so_far";
    public static final String COLUMN_DESCRIPTION = "description";
    public static final String COLUMN_ID = "_id";
    public static final String COLUMN_LAST_MODIFIED_TIMESTAMP = "last_modified_timestamp";
    public static final String COLUMN_LOCAL_FILENAME = "local_filename";
    public static final String COLUMN_LOCAL_URI = "local_uri";
    public static final String COLUMN_MEDIAPROVIDER_URI = "mediaprovider_uri";
    public static final String COLUMN_MEDIA_TYPE = "media_type";
    public static final String COLUMN_REASON = "reason";
    public static final String COLUMN_STATUS = "status";
    public static final String COLUMN_TITLE = "title";
    public static final String COLUMN_TOTAL_SIZE_BYTES = "total_size";
    public static final String COLUMN_URI = "uri";
    public static final int ERROR_CANNOT_RESUME = 1008;
    public static final int ERROR_DEVICE_NOT_FOUND = 1007;
    public static final int ERROR_FILE_ALREADY_EXISTS = 1009;
    public static final int ERROR_FILE_ERROR = 1001;
    public static final int ERROR_HTTP_DATA_ERROR = 1004;
    public static final int ERROR_INSUFFICIENT_SPACE = 1006;
    public static final int ERROR_TOO_MANY_REDIRECTS = 1005;
    public static final int ERROR_UNHANDLED_HTTP_CODE = 1002;
    public static final int ERROR_UNKNOWN = 1000;
    public static final String EXTRA_DOWNLOAD_ID = "extra_download_id";
    public static final String EXTRA_NOTIFICATION_CLICK_DOWNLOAD_IDS = "extra_click_download_ids";
    public static final String INTENT_EXTRAS_SORT_BY_SIZE = "android.app.DownloadManager.extra_sortBySize";
    public static final int PAUSED_QUEUED_FOR_WIFI = 3;
    public static final int PAUSED_UNKNOWN = 4;
    public static final int PAUSED_WAITING_FOR_NETWORK = 2;
    public static final int PAUSED_WAITING_TO_RETRY = 1;
    public static final int STATUS_FAILED = 16;
    public static final int STATUS_PAUSED = 4;
    public static final int STATUS_PENDING = 1;
    public static final int STATUS_RUNNING = 2;
    public static final int STATUS_SUCCESSFUL = 8;

    private static final String[] COLUMNS = {
        COLUMN_ID, COLUMN_TITLE, COLUMN_DESCRIPTION, COLUMN_STATUS, COLUMN_TOTAL_SIZE_BYTES,
        COLUMN_BYTES_DOWNLOADED_SO_FAR, COLUMN_LAST_MODIFIED_TIMESTAMP, COLUMN_LOCAL_FILENAME,
        COLUMN_LOCAL_URI, COLUMN_MEDIAPROVIDER_URI, COLUMN_MEDIA_TYPE, COLUMN_REASON, COLUMN_URI,
    };

    public DownloadManager() {}

    public long enqueue(Request request) {
        refract.Runtime.log(5, "DownloadManager", "downloads are not supported");
        return -1;
    }

    public int remove(long... ids) { return 0; }

    public Cursor query(Query query) {
        return new refract.app.ListCursor(COLUMNS, new Object[0][]);
    }

    public ParcelFileDescriptor openDownloadedFile(long id) throws FileNotFoundException { return null; }

    public Uri getUriForDownloadedFile(long id) { return null; }

    public String getMimeTypeForDownloadedFile(long id) { return null; }

    public static Long getMaxBytesOverMobile(Context context) { return null; }

    public static Long getRecommendedMaxBytesOverMobile(Context context) { return null; }

    public long addCompletedDownload(String title, String description, boolean isMediaScannerScannable,
                                     String mimeType, String path, long length, boolean showNotification) {
        return -1;
    }

    public long addCompletedDownload(String title, String description, boolean isMediaScannerScannable,
                                     String mimeType, String path, long length, boolean showNotification,
                                     Uri uri, Uri referer) {
        return -1;
    }

    public static class Query {
        public Query() {}

        public Query setFilterById(long... ids) { return this; }

        public Query setFilterByStatus(int flags) { return this; }
    }

    public static class Request {
        public static final int NETWORK_MOBILE = 1;
        public static final int NETWORK_WIFI = 2;
        public static final int VISIBILITY_HIDDEN = 2;
        public static final int VISIBILITY_VISIBLE = 0;
        public static final int VISIBILITY_VISIBLE_NOTIFY_COMPLETED = 1;
        public static final int VISIBILITY_VISIBLE_NOTIFY_ONLY_COMPLETION = 3;

        private final Uri uri;

        public Request(Uri uri) { this.uri = uri; }

        public Request setDestinationUri(Uri uri) { return this; }

        public Request setDestinationInExternalFilesDir(Context context, String dirType, String subPath) {
            return this;
        }

        public Request setDestinationInExternalPublicDir(String dirType, String subPath) { return this; }

        public void allowScanningByMediaScanner() {}

        public Request addRequestHeader(String header, String value) { return this; }

        public Request setTitle(CharSequence title) { return this; }

        public Request setDescription(CharSequence description) { return this; }

        public Request setMimeType(String mimeType) { return this; }

        /** @deprecated replaced by setNotificationVisibility. */
        @Deprecated
        public Request setShowRunningNotification(boolean show) { return this; }

        public Request setNotificationVisibility(int visibility) { return this; }

        public Request setAllowedNetworkTypes(int flags) { return this; }

        public Request setAllowedOverRoaming(boolean allowed) { return this; }

        public Request setAllowedOverMetered(boolean allow) { return this; }

        public Request setRequiresCharging(boolean requiresCharging) { return this; }

        public Request setRequiresDeviceIdle(boolean requiresDeviceIdle) { return this; }

        public Request setVisibleInDownloadsUi(boolean isVisible) { return this; }
    }
}
