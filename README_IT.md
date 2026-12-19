# De Salute Commentarius

🇬🇧 [English README](README.md)

Un diario della salute Android, privato e offline, per le tue misurazioni: **glicemia**,
**pressione** con **pulsazioni** e **peso**, con una nota facoltativa. Scegli tu quali vuoi ogni
settimana; tutte le altre restano facoltative. In
italiano e in inglese.

> **Non è un dispositivo medico.** L'app non sostituisce il medico. Conserva solo i valori che
> inserisci e te li mostra; non li valuta, non li segnala e non dà consigli. Vedi
> [Avvertenze](#avvertenze).

- Tabella del diario, dalla più recente. Le settimane senza le misurazioni che hai segnato come
  obbligatorie sono indicate come mancanti (una settimana conta quando un giorno le ha tutte); se non
  ne segni nessuna, tutto resta facoltativo
- Misurazioni extra in qualsiasi momento: glicemia (a digiuno, prima o dopo un pasto, prima di
  dormire, altro), pressione con pulsazioni, peso
- Aggiunta, modifica ed eliminazione delle misurazioni, con controlli che intercettano gli errori
  di battitura
- Farmaci: i tuoi orari per ciascuno (ore, giorni, unità per dose), ogni dose registrata come
  presa o saltata, unità rimaste con un avviso quando è ora di riordinarlo. Le dosi degli ultimi
  7 giorni senza registrazione, per esempio mentre il telefono era spento, si possono registrare dopo.
  Notifiche puntuali a ogni orario di dose (più farmaci alla stessa ora ne condividono una); ti
  riportano solo nell'app, dove registri la dose, e una quando un farmaco potrebbe essere in
  esaurimento. I nomi sono nascosti, a meno che tu scelga di mostrarli
- Scatole in casa: un riepilogo delle scatole che hai (quelle piene e quella aperta), come elenco o
  come mensole di un armadietto con le ante che si aprono, con il nome del farmaco su ogni scatola
  (si sceglie nelle Impostazioni)
- Promemoria settimanale, nei giorni che scegli (es. lun, mer, ven) oppure ogni giorno, alla stessa
  ora o con un orario diverso per ogni giorno
- Andamento: un grafico per ogni misurazione negli ultimi 3 mesi, nell'ultimo anno o da sempre
  (glicemia a digiuno come linea, le altre glicemie come punti, sistolica e diastolica insieme). I
  grafici uniscono solo i valori che hai inserito; niente è segnato come buono o cattivo
- Report PDF da mostrare al medico e CSV per un foglio di calcolo, condivisi con il menu di
  condivisione di Android, anche con una pagina di grafici e con i farmaci (una pagina di riepilogo
  nel PDF, tutte le dosi in un secondo CSV)
- Backup cifrato con passphrase e ripristino
- Temi chiaro, scuro e Dracula (o come il sistema)

Software libero con licenza [GNU GPL v3.0](LICENSE). Nessun account, nessuna pubblicità, nessun
tracciamento. Informativa sulla privacy: [PRIVACY.md](PRIVACY.md).

## Privacy

- **Nessun permesso internet.** L'app non può accedere alla rete. La build fallisce se
  `android.permission.INTERNET` compare nel manifest finale, anche se lo aggiunge una libreria.
  Allo stesso modo vengono controllati i componenti esportati (solo l'avvio dell'app), il backup di
  Android e il permesso `ACCESS_NETWORK_STATE` di WorkManager.
- **Cifrato sul telefono.** Il diario è un database SQLCipher con una chiave casuale a 256 bit.
  Quella chiave è salvata solo cifrata da una chiave dell'Android Keystore (in hardware, StrongBox
  se disponibile), utilizzabile solo subito dopo lo sblocco con impronta o blocco schermo. L'app non
  si configura su un telefono senza blocco schermo.
- **Si blocca da sola.** Dopo 1 minuto in background (oppure subito o dopo 5 minuti); il database
  viene chiuso e i dati sullo schermo cancellati.
- **Anche le impostazioni** sono cifrate, con un'altra chiave del Keystore. Contengono solo
  preferenze.
- **Niente backup di Android né trasferimento tra dispositivi** (`allowBackup="false"` e regole di
  estrazione che escludono tutto). Usa il backup cifrato dell'app.
- **Niente screenshot né anteprima tra le app recenti** (`FLAG_SECURE`), e la tastiera è invitata a
  non imparare ciò che scrivi.
- **I promemoria non dicono nulla.** La notifica dice solo che è ora della misurazione settimanale
  (o "È ora di una misurazione" se arriva in più giorni). I promemoria dei farmaci dicono solo che
  è l'ora di un farmaco, a meno che tu attivi i nomi; la schermata di blocco non li mostra mai.
- **Le esportazioni sono gli unici file non cifrati.** Vengono create quando le condividi, nella
  cache privata dell'app, e cancellate alla successiva esportazione o all'avvio. Cosa condividi lo
  decidi tu.

Limiti: un telefono con root o compromesso è fuori dal modello. I campi di testo tengono in memoria
una copia di ciò che scrivi finché la schermata è aperta.

## Installazione

Serve Android 13 o successivo.

Gli APK firmati sono su [GitHub Releases](../../releases). Il modo più semplice per installare e
aggiornare l'app è [Obtainium](https://github.com/ImranR98/Obtainium): aggiungi l'URL di questo
repository come fonte. Puoi anche scaricare l'APK e aprirlo sul telefono (consenti l'installazione
dal browser o dal file manager quando richiesto). Ogni release riporta lo SHA-256 dell'APK.
Lo SHA-256 del certificato di firma è
`f4c58fc26ea983abef610492ac72e972c5ec45c36f2ddd914de9303e5ada7c4b`.

Al primo avvio l'app spiega cosa fa, crea il diario cifrato (confermi con impronta o blocco
schermo) e ti fa scegliere giorno e ora del promemoria.

## Backup e ripristino

I backup sono facoltativi ma vivamente consigliati: **se il telefono viene perso o resettato, o se
togli il blocco schermo, senza un backup il diario non si può recuperare.** Le impostazioni
mostrano un avviso finché non hai un backup, o se l'ultimo ha più di tre mesi.

- **Creare:** Impostazioni › Backup › Crea backup. Scegli dove salvare
  `desalute-backup-AAAA-MM-GG.dsc` (memoria del telefono, chiavetta USB, cartella di un'app cloud),
  poi scegli una passphrase di almeno 12 caratteri. La passphrase non viene mai salvata: conservala
  in un posto sicuro.
- **Ripristinare:** Impostazioni › Backup › Ripristina, scegli il file e inserisci la passphrase.
  L'app mostra quante misurazioni e quanti farmaci contiene e sostituisce il diario e i farmaci
  attuali solo dopo la tua conferma. Se la chiave è andata persa, crea un nuovo diario e ripristina lì il backup.

Formato del file (`DSC1`): identificativo, versione, sale di 16 byte, numero di iterazioni
PBKDF2-HMAC-SHA256 (600.000), IV di 12 byte, poi AES-256-GCM su un documento JSON con tutte le
misurazioni, i farmaci, le dosi e le preferenze. L'intestazione è autenticata, quindi un file modificato o troncato
viene rifiutato, e ogni valore viene ricontrollato durante il ripristino.

## Compilazione e release

Le istruzioni per compilare, verificare le dipendenze e pubblicare una release sono nel
[README inglese](README.md#building).

## Avvertenze

- **Non è un dispositivo medico** e non sostituisce il medico. L'app non diagnostica, non cura e
  non previene nulla. Gli intervalli di controllo (per esempio glicemia 20–600 mg/dL) servono solo a
  intercettare errori di battitura: non sono obiettivi medici, e un valore al loro interno non è
  "buono".
- **Farmaci:** l'app ripete solo gli orari, le dosi e le scorte che inserisci. Non controlla dosi
  né interazioni e non dà consigli. Segui sempre le indicazioni del medico o del farmacista.
- **Fornita così com'è**, senza alcuna garanzia (GPL-3.0, sezioni 15–16). Controlla i valori che
  inserisci. Gli autori non rispondono di dati persi o errati.
- **Senza un backup i dati non si possono recuperare** se il telefono viene perso o resettato o se
  togli il blocco schermo.

## Licenza

GNU General Public License v3.0, vedi [LICENSE](LICENSE). Componenti di terze parti:

| Componente | Licenza |
|---|---|
| AndroidX, Jetpack Compose, Kotlin, Okio | Apache License 2.0 |
| SQLCipher for Android (© Zetetic LLC) | BSD a 3 clausole; include SQLite e LibTomCrypt (pubblico dominio) |
| Carattere Cinzel, usato da un tema facoltativo | SIL Open Font License 1.1 ([third_party/Cinzel-OFL.txt](third_party/Cinzel-OFL.txt)) |

Il testo completo di ogni licenza è nell'app in Impostazioni › Informazioni › Licenze open source.
