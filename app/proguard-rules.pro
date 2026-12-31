-dontwarn com.google.**
-dontwarn android.support.v7.**
-dontwarn android.support.v8.**

-keep class android.support.v7.widget.SearchView { *; }

-keep class de.tsenger.vdstools.** { *; }

# Bouncy Castle finds these by name. They're required to verify seals.
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.ec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.rsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA* { *; }
