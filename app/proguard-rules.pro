# WorkManager instantiates this class outside normal call sites in release builds.
-keep class com.angel.savedrop.data.MediaDownloadWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve youtubedl-android and Jackson reflection mappers (VideoInfo, VideoFormat, etc.)
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
# Commons Compress creates these fields reflectively while unpacking Python and FFmpeg.
-keep,allowobfuscation class * implements org.apache.commons.compress.archivers.zip.ZipExtraField {
    public <init>();
}
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.* <fields>;
    @com.fasterxml.jackson.annotation.* <methods>;
}
-dontwarn com.fasterxml.jackson.**
-dontwarn java.beans.**
-dontwarn javax.xml.**
-dontwarn org.w3c.dom.**
