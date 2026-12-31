package sim
import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.*
import android.os.*
import android.util.Log
class Tela : Activity() { override fun onCreate(b: Bundle?) { super.onCreate(b); window.decorView; if (intent.getBooleanExtra("cheia", false)) window.insetsController?.hide(android.view.WindowInsets.Type.systemBars()); window.decorView.setBackgroundColor(0xFF5B6FB5.toInt()) } }
class R1 : BroadcastReceiver() {
    companion object { var ms: MediaSession? = null; var toca = true; var pos = 61_000L; var n = 0; var curtiu = false }
    override fun onReceive(c: Context, i: Intent) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("a", "a", 4)); nm.createNotificationChannel(NotificationChannel("b", "b", 2))
        fun pi(s: String, m: Int = PendingIntent.FLAG_IMMUTABLE) = PendingIntent.getBroadcast(c, s.hashCode(), Intent(c, R1::class.java).putExtra("t", s), m or PendingIntent.FLAG_UPDATE_CURRENT)
        fun nb(ch: String) = Notification.Builder(c, ch).setSmallIcon(android.R.drawable.ic_menu_compass).setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, Tela::class.java), PendingIntent.FLAG_IMMUTABLE))
        val t = i.getStringExtra("t"); Log.i("SIM", "recebi $t " + RemoteInput.getResultsFromIntent(i)?.getCharSequence("r"))
        val p = android.app.Person.Builder().setName("Mariana Alves").build()
        when (t) {
            "musica" -> { val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 300f, 300f, 0xFFFF7A3D.toInt(), 0xFFD6249F.toInt(), Shader.TileMode.CLAMP) })
                ms = MediaSession(c.applicationContext, "s").apply { setCallback(object : MediaSession.Callback() { override fun onPause() { toca = false; est() }; override fun onPlay() { toca = true; est() }; override fun onSeekTo(x: Long) { pos = x; Log.i("SIM", "seek $x"); est() }; override fun onCustomAction(a: String, x: Bundle?) { curtiu = !curtiu; Log.i("SIM", "acao $a"); est() }; override fun onSkipToNext() { Log.i("SIM", "next") } })
                    setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Noite de verão na praia").putString(MediaMetadata.METADATA_KEY_ARTIST, "Banda Aurora").putLong(MediaMetadata.METADATA_KEY_DURATION, 214_000).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b).build()); isActive = true }; est() }
            // Próxima faixa como os players fazem: pausa de passagem, nome novo sem capa e a capa logo depois (v = atraso dela em ms).
            "troca" -> ms?.let { s -> val h = Handler(Looper.getMainLooper()); n++; toca = false; est(); pos = 0
                fun dados(capa: Boolean) = MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Faixa $n").putString(MediaMetadata.METADATA_KEY_ARTIST, "Banda Aurora").putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000L + n * 5000)
                    .apply { if (capa) putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888).also { it.eraseColor(Color.HSVToColor(floatArrayOf(n * 67f % 360, .8f, .9f))) }) }.build()
                h.postDelayed({ s.setMetadata(dados(false)); toca = true; est() }, 90); h.postDelayed({ s.setMetadata(dados(true)) }, 90L + i.getIntExtra("v", 150)) }
            // Som em outro aparelho, com volume próprio.
            "remota" -> ms?.setPlaybackToRemote(object : android.media.VolumeProvider(VOLUME_CONTROL_ABSOLUTE, 20, 8) { override fun onSetVolumeTo(v: Int) { Log.i("SIM", "volume $v"); currentVolume = v } })
            "fimmusica" -> { ms?.release(); ms = null }
            "msg" -> { val ri = RemoteInput.Builder("r").setLabel("Responder").build()
                nm.notify(1, nb("a").setContentTitle("Mariana Alves").setContentText("Oi! Você chega a que horas hoje? Estou pensando em pedir uma pizza " + SystemClock.elapsedRealtime() % 100).addAction(Notification.Action.Builder(null as Icon?, "Responder", pi("resposta", PendingIntent.FLAG_MUTABLE)).addRemoteInput(ri).build()).addAction(Notification.Action.Builder(null as Icon?, "Marcar como lida", pi("lida")).build()).build()) }
            "chamada" -> nm.notify(2, nb("a").setFullScreenIntent(pi("x"), true).setOngoing(true).setCategory(Notification.CATEGORY_CALL).setContentText("Chamada recebida").setStyle(Notification.CallStyle.forIncomingCall(p, pi("recusar"), pi("atender"))).build())
            "atender" -> nm.notify(2, nb("a").setFullScreenIntent(pi("x"), true).setOngoing(true).setCategory(Notification.CATEGORY_CALL).setUsesChronometer(true).setWhen(System.currentTimeMillis() - 65_000).setStyle(Notification.CallStyle.forOngoingCall(p, pi("recusar"))).build())
            "recusar" -> nm.cancel(2)
            "entrega" -> nm.notify(3, nb("b").setOngoing(true).setContentTitle("Pedido a caminho").setContentText("Chega às 19:42").setProgress(100, i.getIntExtra("v", 40), false).build())
            "treino" -> nm.notify(4, nb("b").setOngoing(true).setCategory("stopwatch").setContentTitle("Corrida").setContentText("3,2 km").setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - 754_000).build())
            // Pedido ao vivo: a = etapa (0 a 3); 3 vira notificação comum, como fazem os apps.
            "vivo" -> { val a = i.getIntExtra("v", 0); val m = 35 - a * 13
                nm.notify(5, nb("b").setOngoing(a < 3).setContentTitle(listOf("Pedido confirmado", "Preparando seu pedido", "Pedido a caminho", "Pedido entregue")[a]).setContentText(listOf("Aguardando a loja", "Está quase pronto", "O entregador saiu da loja", "Bom apetite!")[a])
                    .addExtras(Bundle().apply { if (a < 3) { putInt("android.ongoingActivityNoti.style", 1); putString("android.ongoingActivityNoti.chipExpandedText", "Chega em $m min") } }).build()) }
            "rota" -> { val b = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888); val n = i.getIntExtra("v", 290)
                Canvas(b).drawPath(Path().apply { moveTo(120f, 145f); lineTo(120f, 75f); lineTo(60f, 75f); lineTo(60f, 105f); lineTo(15f, 60f); lineTo(60f, 15f); lineTo(60f, 45f); lineTo(150f, 45f); lineTo(150f, 145f); close() }, Paint().apply { color = 0xFF202124.toInt(); isAntiAlias = true })
                nm.notify(6, nb("b").setOngoing(true).setCategory("navigation").setLargeIcon(b).setContentTitle("$n m · Vire à esquerda na Av. Brasil").setSubText("Chegada às 19:58 · 12 min").addAction(Notification.Action.Builder(null as Icon?, "Sair da navegação", pi("fimrota")).build()).build()) }
            // O formato real do Google Maps no S25: metros no título, rua no texto, canal silencioso, mais os extras da Now Bar.
            "maps" -> { val v = i.getIntExtra("v", 290); val rua = i.getStringExtra("r") ?: "Av. Paranapanema"
                nm.createNotificationChannel(NotificationChannel("9_foreground_9", "Navegação", NotificationManager.IMPORTANCE_LOW))
                nm.notify(16, Notification.Builder(c, "9_foreground_9").setSmallIcon(android.R.drawable.ic_menu_directions).setOngoing(true).setOnlyAlertOnce(true).setLocalOnly(true).setCategory("navigation").setContentTitle(if (v >= 1000) "${v / 1000},${v % 1000 / 100} km" else "$v m").setContentText(rua)
                    .setSubText("9 min · 2,1 km · Chegada: 19:58").addAction(Notification.Action.Builder(null as Icon?, "Sair da navegação", null).build())
                    .addExtras(Bundle().apply { val k = "android.ongoingActivityNoti"; putInt("$k.style", 1); putString("$k.primaryInfo", "$v m"); putString("$k.secondaryInfo", rua); putString("$k.nowbarPrimaryInfo", "$v m") }).build()) }
            "fimmaps" -> nm.cancel(16)
            "fimrota" -> nm.cancel(6)
            "fimvivo" -> nm.cancel(5)
            "baixa" -> nm.notify(7, nb("b").setOngoing(true).setCategory("progress").setContentTitle("Baixando filme.mp4").setContentText("${i.getIntExtra("v", 10)}%").setProgress(100, i.getIntExtra("v", 10), false).build())
            // Trilha oficial do Android 16 com quatro trechos de cor, dois pontos e o carrinho; antes dele, a mesma ideia nos extras da Samsung.
            "segmentos" -> { val v = i.getIntExtra("v", 45); val cores = listOf(0xFF30D158, 0xFFFFD60A, 0xFFFF453A, 0xFF0A84FF).map { it.toInt() }
                val b = nb("b").setOngoing(true).setContentTitle("Voo LA 3412").setContentText("Portão 12 · pousa às 19:42").setColor(0xFF7C4DFF.toInt())
                    .setPublicVersion(nb("b").setContentTitle("Voo em andamento").setContentText("Pousa às 19:42").build())
                if (Build.VERSION.SDK_INT >= 36) b.setShortCriticalText("$v%").addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) }).setStyle(Notification.ProgressStyle().setProgress(v)
                    .setProgressSegments(cores.map { Notification.ProgressStyle.Segment(25).setColor(it) }).setProgressPoints(listOf(Notification.ProgressStyle.Point(50).setColor(cores[2]), Notification.ProgressStyle.Point(75).setColor(cores[3])))
                    .setProgressTrackerIcon(Icon.createWithResource(c, android.R.drawable.ic_menu_send)).setProgressStartIcon(Icon.createWithResource(c, android.R.drawable.ic_menu_mylocation)).setProgressEndIcon(Icon.createWithResource(c, android.R.drawable.ic_menu_myplaces)))
                else b.addExtras(Bundle().apply { val k = "android.ongoingActivityNoti"; putString("$k.style", "1"); putInt("$k.progress", v); putInt("$k.progressMax", 100)
                    putParcelableArray("$k.progressSegments", Array(4) { n -> Bundle().apply { putFloat("$k.progressSegments.segmentStart", n * .25f); putInt("$k.progressSegments.segmentColor", cores[n]) } }) })
                nm.notify(8, b.build()) }
            // MetricStyle do Android 17, escrito à mão porque o SDK 36 não o conhece. v = qual medida vai na pílula (0 distância, 1 tempo, 2 ritmo, -1 nenhuma).
            "metrica" -> { fun m(nome: String, f: Bundle.() -> Unit) = Bundle().apply { putString("label", nome); putBundle("value", Bundle().apply(f)) }
                nm.notify(9, nb("b").setOngoing(true).setContentTitle("Corrida ao ar livre").addExtras(Bundle().apply { putInt("android.metrics.criticalIndex", i.getIntExtra("v", 0)); putParcelableArrayList("android.metrics", arrayListOf(
                    m("Distância") { putInt("_type", 5); putFloat("value", 5.2f); putString("unit", "km"); putInt("maxDigits", 1) }, m("Duração") { putInt("_type", 1); putLong("zeroTime", System.currentTimeMillis() - 754_000) }, m("Ritmo") { putInt("_type", 6); putString("value", "5:12"); putString("unit", "/km") })) }).build()) }
            "alarme" -> nm.notify(10, nb("a").setOngoing(true).setCategory(Notification.CATEGORY_ALARM).setFullScreenIntent(pi("x"), true).setContentTitle("Alarme").setContentText("07:00 · Acordar")
                .addAction(Notification.Action.Builder(null as Icon?, "Soneca", pi("fimalarme")).build()).addAction(Notification.Action.Builder(null as Icon?, "Parar", pi("fimalarme")).build()).build())
            "fimalarme" -> nm.cancel(10)
            // v = 1: pausada. Escreve o tempo no texto, como fazem os gravadores sem cronômetro.
            "gravacao" -> { val pausa = i.getIntExtra("v", 0) == 1; nm.notify(11, nb("b").setOngoing(true).setContentTitle(if (pausa) "Gravação pausada" else "Gravando").setContentText("Voz 001 · 01:15")
                .addAction(Notification.Action.Builder(null as Icon?, if (pausa) "Retomar" else "Pausar", pi("x")).build()).addAction(Notification.Action.Builder(null as Icon?, "Parar", pi("fimgravacao")).build()).build()) }
            "fimgravacao" -> nm.cancel(11)
            "telegram" -> nm.notify(12, nb("b").setOngoing(true).setShowWhen(false).setContentTitle("Ongoing Telegram call").setContentText("Mariana Alves").addAction(Notification.Action.Builder(null as Icon?, "End call", pi("fimtelegram")).build()).build())
            "fimtelegram" -> nm.cancel(12)
            // Cada etapa com outro número e sem "ongoing": 0 confirmado, 1 preparo, 2 a caminho, 3 entregue, 4 cancelado, 5 propaganda.
            "pedido" -> { val a = i.getIntExtra("v", 0).coerceIn(0, 5); nm.notify(20 + a, nb("a").setAutoCancel(true).setContentTitle(listOf("Pedido confirmado", "O restaurante está preparando seu pedido", "Seu pedido saiu para entrega", "Pedido entregue", "Pedido cancelado", "Bateu a fome?")[a])
                .setContentText(listOf("Já avisamos a loja", "Fica pronto em 15 min", "Chega em 8 min", "Bom apetite!", "O valor será devolvido", "Cupom de R$ 20 no seu pedido")[a]).build()) }
            "rajada" -> repeat(6) { n -> nm.notify(30, nb("a").setContentTitle("Grupo da família").setContentText("Mensagem ${n + 1} · ${SystemClock.elapsedRealtime()}").build()); SystemClock.sleep(250) }
            "fimvivos" -> { nm.cancel(8); nm.cancel(9); (20..25).forEach(nm::cancel); nm.cancel(30) }
            "fimentrega" -> { nm.cancel(3); nm.cancel(7) }
        }
    }
    private fun est() { ms?.setPlaybackState(PlaybackState.Builder().setState(if (toca) 3 else 2, pos, if (toca) 1f else 0f).setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_NEXT).addCustomAction("curtir", if (curtiu) "Descurtir" else "Curtir", if (curtiu) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off).build()) }
}
