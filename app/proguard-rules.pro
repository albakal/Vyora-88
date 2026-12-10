# VYORA ProGuard / R8 Rules
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Entry point Activity & manifest components
-keep class com.example.MainActivity { *; }
-keep class com.example.media.VyoraBootReceiver { *; }

# WorkManager workers (instantiated via reflection)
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

# Keep small App Check integration entry points (Google Play Services, Ads, MLKit,
# Credentials, reCAPTCHA, Play Core, and WebRTC already ship official consumer proguard.txt rules)
-keep class com.google.firebase.appcheck.** { *; }

# Suppress harmless missing optional classes in transitive deps
-dontwarn com.google.firebase.appcheck.**
-dontwarn com.google.android.recaptcha.**
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**
-dontwarn com.google.android.play.core.**
-dontwarn com.google.android.gms.ads.**
-dontwarn org.webrtc.**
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
