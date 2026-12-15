# Privacy policy

*De Salute Commentarius — last updated 15 December 2026*

🇮🇹 La versione italiana è più in basso.

## In short

The app collects nothing. It has no internet permission, so it cannot send anything anywhere.
There is no account, no analytics, no crash reporting and no advertising.

## What the app stores, and where

- **Your entries** (glucose, blood pressure, pulse, weight, notes, dates) **and medications**
  (names, schedules, units left, doses taken or skipped) are stored only on your phone, in a
  database encrypted with a key protected by the Android Keystore.
- **Your preferences** (reminder, theme, language, optional name for the PDF) are stored only on
  your phone, encrypted.
- **Medication reminder times** (and the medication names, only if you turn on "Show medication
  names in notifications"), and the day each medication is expected to run low, are copied into a
  separate encrypted file each time you unlock the diary, so reminders can fire while it is
  locked.
- Nothing is stored anywhere else. The developers cannot see, access or recover your data.

## When data leaves the app

Only when you decide:

- **Export (PDF, CSV):** the file is created in the app's private cache and handed to the app you
  pick in Android's share sheet. What happens next depends on that app. The temporary file is
  deleted at the next export or app start.
- **Backup:** you choose where to save the file. It is encrypted with your passphrase, which is
  never stored.

Android's own cloud backup and device-to-device transfer are turned off for this app.

## Permissions

- **Notifications:** for the reminders. Their text never contains your values; medication names
  appear only if you turn that on, and never on the lock screen.
- **Alarms & reminders** (exact alarms): so medication reminders come at the time you set. You
  grant it in Android's settings; without it they can come a few minutes late.
- **Run at startup:** to keep the reminders scheduled after the phone restarts.
- **Keep awake** and **foreground service:** added by Android's WorkManager library, which runs
  the reminder in the background.
- **Biometric / screen lock:** to unlock the diary. The app never sees your fingerprint or PIN;
  Android only tells it whether unlocking succeeded.

## Your rights

All data is on your device and under your control: you can view, edit, export or delete any entry,
or delete everything by uninstalling the app. Since no data reaches the developers, there is
nothing for them to hand over or erase.

## Contact

Questions: open an issue on the project's GitHub page.

---

# Informativa sulla privacy (italiano)

## In breve

L'app non raccoglie nulla. Non ha il permesso di accedere a internet, quindi non può inviare
niente. Nessun account, nessuna statistica d'uso, nessun report degli errori, nessuna pubblicità.

## Cosa conserva l'app e dove

- **Le tue misurazioni** (glicemia, pressione, pulsazioni, peso, note, date) **e i farmaci**
  (nomi, orari, unità rimaste, dosi prese o saltate) sono salvati solo sul telefono, in un database
  cifrato con una chiave protetta dall'Android Keystore.
- **Le preferenze** (promemoria, tema, lingua, nome facoltativo sul PDF) sono salvate solo sul
  telefono, cifrate.
- **Gli orari dei promemoria dei farmaci** (e i nomi dei farmaci, solo se attivi "Mostra i nomi
  dei farmaci nelle notifiche"), e il giorno in cui ogni farmaco dovrebbe essere in esaurimento,
  vengono copiati in un file cifrato separato a ogni sblocco del diario, così i promemoria possono
  suonare anche a diario bloccato.
- Nient'altro è salvato altrove. Gli sviluppatori non possono vedere, leggere o recuperare i tuoi
  dati.

## Quando i dati escono dall'app

Solo quando lo decidi tu:

- **Esportazione (PDF, CSV):** il file viene creato nella cache privata dell'app e passato all'app
  che scegli nel menu di condivisione di Android. Cosa succede dopo dipende da quell'app. Il file
  temporaneo viene cancellato alla successiva esportazione o all'avvio dell'app.
- **Backup:** scegli tu dove salvarlo. È cifrato con la tua passphrase, che non viene mai salvata.

Il backup su cloud di Android e il trasferimento tra dispositivi sono disattivati per questa app.

## Permessi

- **Notifiche:** per i promemoria. Il testo non contiene mai i tuoi valori; i nomi dei farmaci
  compaiono solo se lo attivi, e mai sulla schermata di blocco.
- **Sveglie e promemoria** (sveglie esatte): perché i promemoria dei farmaci arrivino all'ora
  impostata. Lo concedi nelle impostazioni di Android; senza, possono arrivare qualche minuto in
  ritardo.
- **Avvio all'accensione:** per mantenere i promemoria dopo il riavvio del telefono.
- **Mantenere attivo il dispositivo** e **servizio in primo piano:** aggiunti dalla libreria
  WorkManager di Android, che esegue il promemoria in background.
- **Biometria / blocco schermo:** per sbloccare il diario. L'app non vede mai l'impronta o il PIN;
  Android le dice solo se lo sblocco è riuscito.

## I tuoi diritti

Tutti i dati sono sul tuo dispositivo e sotto il tuo controllo: puoi vedere, modificare, esportare
o cancellare ogni misurazione, oppure cancellare tutto disinstallando l'app. Poiché nessun dato
arriva agli sviluppatori, non c'è nulla che possano consegnare o cancellare.

## Contatti

Per domande: apri una issue sulla pagina GitHub del progetto.
