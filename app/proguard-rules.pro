# WorkManager instantiates this class outside normal call sites in release builds.
-keep class com.angel.savedrop.data.MediaDownloadWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
