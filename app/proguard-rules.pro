# Worday — R8 kuralları
# Room, Hilt, WorkManager, Retrofit, OkHttp ve Coroutines kendi consumer kurallarını AAR içinde getirir.

# ---------- Okunabilir stack trace (mapping.txt ile çözülür)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ---------- Generic imzalar ve anotasyonlar (Retrofit/Gson için gerekli)
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault

# ---------- Gson: Gemini istek/yanıt modelleri yansıma (reflection) ile doldurulur
-keep class com.wordayapp.worday.network.model.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# ---------- Retrofit: suspend fonksiyonlar ve servis arayüzü
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep interface com.wordayapp.worday.network.api.** { *; }

# ---------- Enum'lar Room TypeConverter / mapper'da valueOf ile çözülür
-keepclassmembers enum com.wordayapp.worday.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---------- Release'de verbose/debug/info logları tamamen kaldırılır
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ---------- OkHttp opsiyonel TLS sağlayıcıları
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
