# Pubblicazione su F-Droid

Questa cartella contiene tutto quello che serve per proporre l'app a F-Droid. Va copiata nel
repository [`fdroiddata`](https://gitlab.com/fdroid/fdroiddata) su GitLab: l'app non la usa e non
deve finire in `main`.

```
fdroid/metadata/
  dev.spike.desalute.yml                 ricetta di build
  dev.spike.desalute/
    en-US/ title, short_description, full_description, changelogs/8.txt, images/icon.png
    it/    title, short_description, full_description, changelogs/8.txt
```

## Build riproducibile: verificata

L'APK compilato dal tag `v1.6.0` in un'altra cartella e con un altro JDK 21 (OpenJDK di Ubuntu
invece di Temurin) è identico, file per file, a quello pubblicato su GitHub. Mancano solo le firme.
Con `Binaries` e `AllowedAPKSigningKeys` F-Droid compila l'app, verifica che coincida e pubblica
**il tuo APK con la tua firma**. Così si passa da Obtainium a F-Droid e viceversa senza
reinstallare.

## Passi

1. Crea un account su <https://gitlab.com> e fai il **fork** di
   <https://gitlab.com/fdroid/fdroiddata>.
2. Nel fork crea un ramo, per esempio `dev.spike.desalute`.
3. Copia il contenuto di `fdroid/metadata/` nella cartella `metadata/` del fork. Dal browser va
   bene la Web IDE di GitLab: tasto "Edit" › "Web IDE", poi trascina i file.
4. Fai il commit con il messaggio `New app: De Salute Commentarius`.
5. Apri una **merge request** verso `fdroid/fdroiddata`, ramo `master`, e compila il modulo
   ("App inclusion"). Cose utili da scrivere:
   - nessun permesso internet, nessun tracciamento, nessuna dipendenza proprietaria;
   - build riproducibile verificata sul tag `v1.6.0`;
   - SQLCipher arriva da Maven Central (`net.zetetic:sqlcipher-android`, licenza BSD).
6. La pipeline del fork esegue `fdroid lint` e `fdroid build`. Se qualcosa fallisce, incolla qui
   l'errore e lo sistemiamo.
7. Un revisore controlla e unisce la richiesta. I tempi vanno da qualche settimana a un paio di
   mesi.

## Dopo l'inclusione

Non c'è altro da fare. Per ogni nuovo tag `vX.Y.Z` con `versionCode` più alto, F-Droid aggiunge la
versione da solo, di solito entro qualche giorno, a due condizioni:

- l'APK su GitHub mantiene il nome `de-salute-commentarius-vX.Y.Z.apk`;
- l'APK è firmato con lo stesso certificato.

Le note di versione vanno in `metadata/dev.spike.desalute/<lingua>/changelogs/<versionCode>.txt`.
In alternativa, più avanti, si possono spostare nel repository dell'app sotto `fastlane/`.

## Possibili richieste dei revisori

- **JDK 21:** le righe `sudo` lo installano da Debian trixie. Se il server di build lo ha già, il
  revisore può toglierle.
- **compileSdk 37.2, AGP 9.5, Gradle 9.9.2:** versioni molto recenti; se il server non le ha
  ancora, si aspetta o si aggiunge un passo alla ricetta.
- **SQLCipher:** la parte nativa è già compilata. Di solito è accettata da Maven Central; se
  chiedono di compilarla dal sorgente, è il lavoro più lungo.
- **Categoria:** `Sports & Health`, il revisore può cambiarla.
- **Screenshot:** facoltativi. `FLAG_SECURE` impedisce di farli sul telefono, quindi per ora non
  ci sono. Si possono aggiungere più avanti in `en-US/images/phoneScreenshots/`.
