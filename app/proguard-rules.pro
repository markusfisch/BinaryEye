-dontwarn com.google.**
-dontwarn android.support.v7.**
-dontwarn android.support.v8.**

-keep class android.support.v7.widget.SearchView { *; }

-keep class de.tsenger.vdstools.** { *; }

# Bouncy Castle finds these by name. They're required to verify seals,
# and to read and write files with keys and certificates.
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.EC$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.ec.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.RSA$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.rsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.SHA* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.X509 { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.X509$* { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.x509.** { *; }
-keep class org.bouncycastle.jcajce.provider.keystore.** { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.AES$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.DESede { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.DESede$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.RC2 { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.RC2$* { *; }
-keep class org.bouncycastle.jcajce.provider.symmetric.PBE* { *; }
