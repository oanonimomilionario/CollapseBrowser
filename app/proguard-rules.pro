# Regras do R8 para o build Release.
# O app não usa reflexão nem JavascriptInterface no momento.
# Se no futuro uma ponte JS for adicionada (@JavascriptInterface), mantenha:
# -keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
-keepattributes SourceFile,LineNumberTable
