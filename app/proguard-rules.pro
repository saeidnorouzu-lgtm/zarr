# Targeted R8 / ProGuard Rules for ZarNegar Release Optimization (PERF-09)
# Relies on library AAR consumer rules (Room, WorkManager, Lifecycle, Compose, OkHttp, CameraX, ML Kit)
# and avoids blanket -dontwarn ** or -keep class com.example.** { *; } so R8 and Resource Shrinking
# can safely strip unused classes, R$* references, and dead code.

# 1. Stacktrace Debugging Info (keeps line numbers while hiding local filenames)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 2. Room Database & Migrations (name-stable for generated AppDatabase_Impl lookup)
-keep class * extends androidx.room.RoomDatabase {
    void <init>();
}
-keep class * extends androidx.room.migration.Migration {
    void migrate(...);
}

# 3. Persisted Enums (names stored in Room / SharedPreferences / JSON backups and parsed via valueOf)
-keepclassmembers enum com.example.data.model.GoldType {
    <fields>;
    public static com.example.data.model.GoldType[] values();
    public static com.example.data.model.GoldType valueOf(java.lang.String);
}
-keepclassmembers enum com.example.data.model.CoinType {
    <fields>;
    public static com.example.data.model.CoinType[] values();
    public static com.example.data.model.CoinType valueOf(java.lang.String);
}
-keepclassmembers enum com.example.data.model.PriceStatus {
    <fields>;
    public static com.example.data.model.PriceStatus[] values();
    public static com.example.data.model.PriceStatus valueOf(java.lang.String);
}

# 4. WorkManager CoroutineWorkers (class names persisted in WorkManager SQLite WorkSpec)
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# 5. ViewModels (allow obfuscation while keeping factory-invoked constructors)
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.ViewModel {
    <init>();
}
-keepclassmembers,allowobfuscation class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}

# 6. Strip verbose Log.d / Log.v in Release if side-effect free (keep Log.w / Log.e / Log.i for diagnostics)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
