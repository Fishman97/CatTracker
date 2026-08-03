# CatTracker Android

Applicazione Android locale per monitorare un numero variabile di tracker sulla
stessa rete Wi-Fi del server.

## Funzioni

- Crea automaticamente una scheda per ogni `trackerId` restituito dal server.
- Visualizza la mappa servita dal Mac.
- Avvia e arresta il monitoraggio con uno switch.
- Usa un servizio in primo piano, quindi il controllo prosegue con l'app in
  secondo piano o con lo schermo spento.
- Riproduce l'allarme di sistema quando un tracker non produce un nuovo record
  per più di 10 secondi.
- Riproduce l'allarme quando la distanza tra il GPS del telefono e un tracker
  supera 20 metri.

Per evitare falsi allarmi di distanza, il confronto viene eseguito soltanto
quando la precisione dichiarata dal GPS del telefono è entro 25 metri. Lo stato
degli aggiornamenti continua invece a essere controllato sempre.

## Server locale

L'indirizzo è configurato in:

```text
app/src/main/java/it/pierami/cattracker/AppConfig.java
```

Valore attuale:

```text
http://192.168.1.100:8000
```

Il Mac e il telefono devono essere collegati alla stessa rete locale, il
container del server deve essere attivo e il Mac non deve essere in sospensione.

## Compilazione

Aprire la cartella `android-app` con Android Studio oppure eseguire:

```bash
./gradlew assembleDebug
```

In questo workspace è disponibile anche una compilazione locale leggera che non
usa Gradle:

```bash
./build-debug-apk.sh
```

L'APK già pronto viene generato in:

```text
app/build/outputs/apk/debug/CatTracker-debug.apk
```
