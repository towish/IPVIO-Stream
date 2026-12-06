package com.ipvio.stream

// T-111: quick guide in the live player (Settings > Live TV).
// Format: key¦English¦Turkish¦Bosnian¦Croatian¦Serbian¦Spanish¦French¦Italian. Dutch, Arabic, Polish, Chinese and Portuguese: own columns below.
// Drafted, not reviewed by a native speaker.
val DictT111 = """
Schnellguide¦Quick guide¦Hızlı rehber¦Brzi vodič¦Brzi vodič¦Brzi vodič¦Guía rápida¦Guide rapide¦Guida rapida
OK öffnet den Schnellguide¦OK opens the quick guide¦OK hızlı rehberi açar¦OK otvara brzi vodič¦OK otvara brzi vodič¦OK otvara brzi vodič¦OK abre la guía rápida¦OK ouvre le guide rapide¦OK apre la guida rapida
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦In the Live TV player, OK opens a band with the channels and their programs while the picture keeps playing. Off: OK shows the playback controls.¦Canlı TV oynatıcısında OK, kanalları ve programlarını gösteren bir şerit açar; görüntü oynamaya devam eder. Kapalı: OK oynatma kontrollerini gösterir.¦U plejeru TV uživo OK otvara traku s kanalima i njihovim programom, a slika se nastavlja. Isključeno: OK prikazuje kontrole reprodukcije.¦U playeru TV uživo OK otvara traku s kanalima i njihovim programom, a slika se nastavlja. Isključeno: OK prikazuje kontrole reprodukcije.¦U plejeru TV uživo OK otvara traku sa kanalima i njihovim programom, a slika se nastavlja. Isključeno: OK prikazuje kontrole reprodukcije.¦En el reproductor de TV en directo, OK abre una barra con los canales y su programación mientras la imagen sigue. Desactivado: OK muestra los controles de reproducción.¦Dans le lecteur TV en direct, OK ouvre une bande avec les chaînes et leur programme pendant que l'image continue. Désactivé : OK affiche les commandes de lecture.¦Nel lettore TV in diretta, OK apre una barra con i canali e i loro programmi mentre l'immagine continua. Disattivato: OK mostra i controlli di riproduzione.
Live-Vorschau im Schnellguide¦Live preview in the quick guide¦Hızlı rehberde canlı önizleme¦Pregled uživo u brzom vodiču¦Pregled uživo u brzom vodiču¦Pregled uživo u brzom vodiču¦Vista previa en directo en la guía rápida¦Aperçu en direct dans le guide rapide¦Anteprima in diretta nella guida rapida
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦Shows the selected channel as a muted preview after a short pause, instead of the last picture. Needs a second connection to the provider; not with "Weak device".¦Kısa bir beklemeden sonra seçili kanalı son resim yerine sessiz bir önizleme olarak gösterir. Sağlayıcıya ikinci bir bağlantı gerekir; "Zayıf cihaz" ile çalışmaz.¦Nakon kratke pauze prikazuje označeni kanal kao nečujni pregled umjesto posljednje slike. Treba drugu vezu s pružaocem; ne uz „Slab uređaj“.¦Nakon kratke stanke prikazuje označeni kanal kao nečujni pregled umjesto posljednje slike. Treba drugu vezu s pružateljem; ne uz „Slab uređaj“.¦Posle kratke pauze prikazuje označeni kanal kao nečujni pregled umesto poslednje slike. Treba druga veza sa provajderom; ne uz „Slab uređaj“.¦Tras una breve pausa muestra el canal seleccionado como vista previa sin sonido en lugar de la última imagen. Necesita una segunda conexión con el proveedor; no con «Dispositivo poco potente».¦Après une courte pause, montre la chaîne sélectionnée en aperçu sans son au lieu de la dernière image. Demande une deuxième connexion au fournisseur ; pas avec « Appareil peu puissant ».¦Dopo una breve pausa mostra il canale selezionato come anteprima senza audio invece dell'ultima immagine. Richiede una seconda connessione al provider; non con «Dispositivo poco potente».
"""

val DictT111Nl = """
Schnellguide¦Snelgids
OK öffnet den Schnellguide¦OK opent de snelgids
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦In de live-tv-speler opent OK een balk met de zenders en hun programma, terwijl het beeld doorloopt. Uit: OK toont de afspeelbediening.
Live-Vorschau im Schnellguide¦Livevoorbeeld in de snelgids
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦Toont de gekozen zender na een korte pauze als voorbeeld zonder geluid in plaats van het laatste beeld. Vraagt een tweede verbinding met de aanbieder; niet bij „Zwak apparaat”.
"""

val DictT111Ar = """
Schnellguide¦الدليل السريع
OK öffnet den Schnellguide¦زر OK يفتح الدليل السريع
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦في مشغل البث المباشر يفتح زر OK شريطًا بالقنوات وبرامجها بينما تستمر الصورة. عند الإيقاف: يعرض OK أدوات التشغيل.
Live-Vorschau im Schnellguide¦معاينة مباشرة في الدليل السريع
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦يعرض القناة المحددة بعد توقف قصير كمعاينة صامتة بدل آخر صورة. يحتاج إلى اتصال ثانٍ بالمزوّد؛ لا يعمل مع «جهاز ضعيف».
"""

val DictT111Pl = """
Schnellguide¦Szybki przewodnik
OK öffnet den Schnellguide¦OK otwiera szybki przewodnik
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦W odtwarzaczu TV na żywo OK otwiera pasek z kanałami i ich programem, a obraz leci dalej. Wyłączone: OK pokazuje sterowanie odtwarzaniem.
Live-Vorschau im Schnellguide¦Podgląd na żywo w szybkim przewodniku
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦Po krótkiej przerwie pokazuje zaznaczony kanał jako wyciszony podgląd zamiast ostatniego obrazu. Wymaga drugiego połączenia z dostawcą; nie przy „Słabe urządzenie”.
"""

val DictT111Zh = """
Schnellguide¦快速指南
OK öffnet den Schnellguide¦OK 键打开快速指南
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦在直播播放器中，OK 键打开一条显示频道及其节目的栏，画面继续播放。关闭时：OK 键显示播放控制。
Live-Vorschau im Schnellguide¦快速指南中的直播预览
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦短暂停留后，以静音预览代替最后一帧显示所选频道。需要与提供商的第二个连接；“低性能设备”模式下不可用。
"""

val DictT111Pt = """
Schnellguide¦Guia rápido
OK öffnet den Schnellguide¦OK abre o guia rápido
Im Live-TV-Player öffnet OK eine Leiste mit den Sendern und ihrem Programm, das Bild läuft weiter. Aus: OK zeigt die Wiedergabe-Steuerung.¦No leitor de TV em direto, OK abre uma barra com os canais e a sua programação enquanto a imagem continua. Desligado: OK mostra os controlos de reprodução.
Live-Vorschau im Schnellguide¦Pré-visualização em direto no guia rápido
Zeigt den markierten Sender nach kurzer Pause als stumme Vorschau statt des letzten Bildes. Braucht eine zweite Verbindung zum Anbieter; nicht bei „Schwaches Gerät“.¦Após uma breve pausa mostra o canal selecionado como pré-visualização sem som em vez da última imagem. Precisa de uma segunda ligação ao fornecedor; não com «Aparelho fraco».
"""
