# CatTracker

Sistema locale per monitorare due tracker GPS indossabili basati su Seeed
Studio XIAO ESP32C3 e Grove GPS Air530Z.

Il progetto contiene:

- `firmware/`: firmware Arduino condiviso e configurazione di esempio;
- `server/`: API, database SQLite e interfaccia web eseguibili con Docker;
- `android-app/`: applicazione Android che mostra dinamicamente i tracker
  restituiti dal server e segnala posizioni mancanti o troppo distanti.

Le configurazioni reali dei tracker, contenenti SSID, password Wi-Fi e token,
sono escluse da Git. Per crearne una, copia
`firmware/TrackerExample/TrackerExample.ino`, assegna lo stesso nome alla
cartella e al file `.ino`, quindi sostituisci i valori di esempio.

Le istruzioni specifiche si trovano nei README delle singole cartelle.
