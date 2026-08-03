# Firmware dei tracker

Ogni dispositivo utilizza uno sketch Arduino specifico creato a partire da
`TrackerExample/TrackerExample.ino`.

Entrambi utilizzano la stessa implementazione contenuta in
`sketch_aug3a/sketch_aug3a.ino`. Ogni sketch specifico contiene il nome del
tracker, le credenziali Wi-Fi, l'indirizzo del server e il token API.

I file reali dei tracker sono esclusi da Git perché contengono credenziali.
`TrackerExample/TrackerExample.ino` mostra tutte le impostazioni
necessarie senza includere dati privati. Per aggiungere un nuovo tracker,
duplica la cartella di esempio, rinomina cartella e file `.ino` con lo stesso
nome e modifica le cinque costanti iniziali.

Aprire uno dei due file nell'Arduino IDE, selezionare `XIAO_ESP32C3` e caricarlo
sulla scheda corrispondente. Nel monitor seriale, all'avvio, viene mostrato il
nome del tracker per permettere di verificare di aver caricato la variante
corretta.
