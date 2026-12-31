// App de teste: finge ser player, telefone, entrega e mensageiro. Não vai para o celular.
// As regras que valem por pacote se testam com outro nome: -PsimId=com.teste.clock (alarme, medida do relógio), com.sec.android.app.voicenote (gravação),
// org.telegram.messenger (telegram), br.com.brainweb.ifood (pedido). Só no emulador, onde o app verdadeiro não existe.
plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android { namespace = "sim"; compileSdk = 36; defaultConfig { applicationId = (findProperty("simId") ?: "com.teste.sim").toString(); minSdk = 31; targetSdk = 36 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }; kotlinOptions { jvmTarget = "17" } }
