# Handoff: ripresentare De Salute Commentarius su F-Droid (1 marzo 2027)

Sei una sessione nuova, avviata da un'attività programmata. Non hai il contesto della chat
precedente: qui c'è tutto quello che serve. **Rispondi in italiano.** Il tuo messaggio finale viene
inviato all'utente per email, quindi deve essere autosufficiente: cosa hai trovato, file pronti e
comandi da copiare.

## Contesto

- App: **De Salute Commentarius**, diario Android offline (GPL-3.0). Repository GitHub
  `SpikeTheDragon40k/De-Salute-Commentarius`, application ID `dev.spike.desalute`.
  Le regole del progetto sono in `CLAUDE.md`: leggile.
- Release: Actions › Build › Run workflow (oppure tag `vX.Y.Z`). L'APK pubblicato si chiama
  `de-salute-commentarius-vX.Y.Z.apk`.
- Certificato di firma, SHA-256:
  `f4c58fc26ea983abef610492ac72e972c5ec45c36f2ddd914de9303e5ada7c4b`.
  Il nome completo nel certificato è una scelta voluta: non proporre di cambiarlo.
- Testi dello store: `fastlane/metadata/android/{en-US,it}/`. Ogni release deve avere
  `changelogs/<versionCode>.txt` in entrambe le lingue (massimo 500 caratteri).

## Cosa è successo

- 30/11/2026: aperta la merge request https://gitlab.com/fdroid/fdroiddata/-/merge_requests/59901,
  dal ramo `dev.spike.desalute` del fork https://gitlab.com/adriano.inghi/fdroiddata.
  - La pipeline era **tutta verde**, compresa la build riproducibile ("compared built binary to
    supplied reference binary successfully").
  - È stata **chiusa** perché il progetto era troppo giovane: primo commit 27/11/2026, e F-Droid
    vuole almeno 3 mesi di manutenzione.
- Ultima ricetta inviata (per la 1.6.1, versionCode 9):

```yaml
Categories:
  - Sports & Health
License: GPL-3.0-only
AuthorName: SpikeTheDragon40k
SourceCode: https://github.com/SpikeTheDragon40k/De-Salute-Commentarius
IssueTracker: https://github.com/SpikeTheDragon40k/De-Salute-Commentarius/issues
Changelog: https://github.com/SpikeTheDragon40k/De-Salute-Commentarius/releases

AutoName: De Salute Commentarius

RepoType: git
Repo: https://github.com/SpikeTheDragon40k/De-Salute-Commentarius.git
Binaries: 
  https://github.com/SpikeTheDragon40k/De-Salute-Commentarius/releases/download/v%v/de-salute-commentarius-v%v.apk

Builds:
  - versionName: 1.6.1
    versionCode: 9
    commit: 150725a087b862309549461b980f04f764a8e837
    subdir: app
    sudo:
      - echo "deb https://deb.debian.org/debian trixie main" > /etc/apt/sources.list.d/trixie.list
      - apt-get update
      - apt-get install -y -t trixie openjdk-21-jdk-headless
      - update-alternatives --auto java
    gradle:
      - yes

AllowedAPKSigningKeys: f4c58fc26ea983abef610492ac72e972c5ec45c36f2ddd914de9303e5ada7c4b

AutoUpdateMode: Version
UpdateCheckMode: Tags ^v[0-9.]+$
CurrentVersion: 1.6.1
CurrentVersionCode: 9
```

Due cose che la pipeline di F-Droid controlla alla lettera:
- dopo `Binaries:` c'è **uno spazio**, e l'URL va sulla riga dopo con due spazi di rientro
  (lo richiede `fdroid rewritemeta`);
- `commit` è l'hash **completo**, non il tag.

## Cosa fare

1. **Ultima release.** Leggi l'ultima release con `gh api repos/SpikeTheDragon40k/De-Salute-Commentarius/releases`
   (usa solo `gh api` REST: GraphQL e `gh release` non funzionano). Annota:
   - tag e versione;
   - `versionCode`, da `app/build.gradle.kts` al commit del tag;
   - hash completo del commit del tag (`git rev-parse vX.Y.Z^{commit}`);
   - elenco delle release uscite da novembre 2026, con le date.
2. **Note di versione.** Controlla che `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`
   e `.../it/changelogs/<versionCode>.txt` esistano al commit del tag. Se mancano, segnalalo:
   F-Droid funziona lo stesso, ma la scheda resterà senza note.
3. **Build riproducibile.** Clona il repo in una cartella temporanea, fai checkout del tag ed
   esegui `./gradlew assembleRelease` (senza variabili di firma). Poi confronta il risultato con
   l'APK della release, scaricato con
   `gh api -H "Accept: application/octet-stream" repos/<owner>/<repo>/releases/assets/<id>`.
   - Confronto: con Python `zipfile`, tutte le voci tranne `META-INF/*.SF|RSA|MANIFEST.MF` devono
     avere SHA-256 uguali, nello stesso ordine e con la stessa compressione.
   - Maven Central a volte risponde 404 a intermittenza: in quel caso usa la cache Gradle esistente.
   - Se il confronto fallisce, indica quali file differiscono e non preparare la ricetta.
4. **Ricetta aggiornata.** Prepara `metadata/dev.spike.desalute.yml` con i valori nuovi in
   `versionName`, `versionCode`, `commit`, `CurrentVersion` e `CurrentVersionCode`. Validala con
   `python3 -c "import yaml; yaml.safe_load(open(...))"`. Mettila per intero nel messaggio finale,
   in un blocco di codice.
5. **Comandi per l'utente**, da lanciare sul suo PC. Il clone è già in `~/fdroiddata`, ramo
   `dev.spike.desalute`:
   ```bash
   cd ~/fdroiddata
   git switch dev.spike.desalute
   git fetch https://gitlab.com/fdroid/fdroiddata.git master
   git merge --no-edit FETCH_HEAD        # solo per allinearsi; niente rebase
   # sostituisci metadata/dev.spike.desalute.yml con la ricetta qui sotto
   git add metadata/dev.spike.desalute.yml
   git commit -m "New app: De Salute Commentarius"
   git push
   ```
   Spiega anche come procedere dopo:
   - riaprire la merge request !59901 con **Reopen**, oppure aprirne una nuova dal ramo
     `dev.spike.desalute` verso `fdroid/fdroiddata` › `master`;
   - titolo: `New app: De Salute Commentarius`;
   - aspettare che la pipeline sia verde.
6. **Descrizione della merge request.** Preparala in inglese, partendo da quella del 30/11/2026:
   - riassunto dell'app (non è un dispositivo medico, nessun permesso internet, SQLCipher con
     Keystore, FLAG_SECURE, backup cifrato);
   - checklist spuntata;
   - "Notes for reviewers": SQLCipher da Maven Central con libreria nativa precompilata, licenza
     BSD; JDK 21, AGP 9.5, Gradle 9.9.2, compileSdk 37.2;
   - una frase nuova: *"Resubmitted after the requested 3-month maintenance period; releases
     since November 2026:"* seguita dall'elenco delle release con le date.

## Limiti

- **Non hai accesso in scrittura a GitLab**, e non devi chiedere token. Il push e la merge request
  li fa l'utente.
- Non fare push su `main`, non creare tag e non avviare release.
- Non modificare il repository. Se serve una correzione, per esempio note di versione mancanti,
  descrivila nel messaggio finale.
- Non scrivere email, nomi reali o altri dati personali in file o richieste verso servizi
  esterni.

## Messaggio finale

In italiano, in quest'ordine:
1. una riga di stato: pronto per ripresentare / cosa blocca;
2. versione trovata ed esito della build riproducibile;
3. eventuali problemi, per esempio note di versione mancanti;
4. la ricetta in un blocco `yaml`;
5. i comandi in un blocco `bash`;
6. la descrizione della merge request in un blocco `markdown`.
