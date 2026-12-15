# VYORA ProGuard / R8 Rules
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Entry point Activity, Application & manifest components
-keep class com.example.VyoraApplication { *; }
-keep class com.example.CrashDiagnosticActivity { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.media.VyoraBootReceiver { *; }

# Startup Initializers, Providers & Firebase Component Registrars
-keep class com.google.firebase.provider.FirebaseInitProvider { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.mlkit.common.internal.MlKitInitProvider { *; }
-keep class com.google.android.gms.ads.MobileAdsInitProvider { *; }
-keep class androidx.startup.** { *; }
-keep class * implements androidx.startup.Initializer { *; }

# WorkManager workers & Room internals (instantiated via reflection)
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }
-keep class com.example.media.BackgroundNotificationWorker { *; }
-keep class com.example.media.VyoraStorageCleanupWorker { *; }
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Firestore & remote POJO models (used with DocumentSnapshot.toObject() reflection)
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.DocumentId <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.ServerTimestamp <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep class com.example.data.remote.AgoraLiveSession { *; }
-keep class com.example.data.remote.FirebaseCloudSummary { *; }
-keep class com.example.data.remote.GatewayConfigStatus { *; }
-keep class com.example.data.remote.GatewayOrderStatus { *; }
-keep class com.example.data.remote.LicensedMovieItem { *; }
-keep class com.example.data.remote.R2QuotaSummary { *; }
-keep class com.example.data.remote.StorageOperationEvent { *; }
-keep class com.example.ui.VyoraAppViewModel$VyoraCustomRoom { *; }
-keep class com.example.live.IceCandidatePayload { *; }
-keep class com.example.data.local.VideoDraft { *; }

# Keep enums used by Firestore / navigation / UI state
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Credential Manager & App Check integration entry points (credentials-1.5.0 lacks consumer rules)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

# Suppress harmless missing optional classes in transitive deps
-dontwarn com.google.firebase.appcheck.**
-dontwarn com.google.android.recaptcha.**
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**
-dontwarn com.google.android.play.core.**
-dontwarn com.google.android.gms.ads.**
-dontwarn org.webrtc.**
-dontwarn livekit.org.webrtc.**
-dontwarn io.livekit.**
-dontwarn io.getstream.webrtc.**
-dontwarn com.google.mlkit.**
-dontwarn androidx.media3.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
