# A tela de ajustes guarda o estado com o nome destas classes: se ele mudasse a cada versão, reabrir o app depois de atualizar poderia falhar.
-keepnames class * implements android.os.Parcelable
-keepnames class com.khauan.ilha.Tela
-keepnames class androidx.compose.runtime.ParcelableSnapshotMutable*

# A tela Saúde da ilha mostra em que ponto do código foi o último erro: sem os nomes, ele não diria nada.
-keepattributes SourceFile,LineNumberTable
-keepnames class com.khauan.ilha.** { *; }
