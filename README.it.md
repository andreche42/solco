<div align="center">

<img src="docs/images/it/hero.webp" alt="Solco: la collezione, un vinile sul giradischi e un disco appena riconosciuto">

<br><br>

[![Build](https://github.com/andreche42/solco/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/andreche42/solco/actions/workflows/build.yml)
[![Android 8+](docs/images/badges/android.svg)](#-provala)
[![Kotlin e Compose](docs/images/badges/kotlin.svg)](app/src/main/java/io/github/andreche42/solco)
[![Material You](docs/images/badges/material.svg)](#-cosa-fa)
[![Dati di MusicBrainz](docs/images/badges/dati.svg)](https://musicbrainz.org)

**[Sito](https://andreche42.github.io/solco/)** · [English](README.md) · **Italiano**

</div>

Inquadri il codice a barre. Solco capisce **quale album è** e **se è un vinile o un CD**, trova copertina e tracce e lo mette sul tuo scaffale. Poi lo tocchi, e il disco comincia a girare.

<div align="center">
<br>
<img src="docs/images/turntable.webp" width="62%" alt="Un vinile che gira sul giradischi di Solco, con la puntina sul secondo brano">
<br><br>
</div>

## 💿 Cosa fa

<table>
<tr>
<td width="34%"><img src="docs/images/it/scan-added.webp" alt="Solco ha riconosciuto un vinile e lo ha aggiunto"></td>
<td>

### Scansiona e basta

Niente da scegliere e niente da scrivere: il disco riconosciuto entra subito nella collezione, e puoi già passare al prossimo.

- **Vinile o CD** lo capisce da solo.
- Se due edizioni diverse usano lo stesso codice, ti chiede qual è la tua.
- Se il disco ce l'hai già, te lo dice invece di aggiungerlo due volte.
- Niente codice a barre? **Cercalo per nome**, o inseriscilo a mano.

</td>
</tr>
<tr>
<td>

### Un giradischi vero

Ogni album ha il suo disco, con la copertina sull'etichetta.

- I **solchi** seguono la durata delle tracce: tocca un brano e la puntina si sposta proprio lì.
- Passi al **lato B** e il vinile si gira.
- I **CD** hanno la loro superficie stampata, i riflessi e il display con il numero della traccia.

Sotto trovi tracce, durate, etichetta, anno e numero di catalogo.

</td>
<td width="34%"><img src="docs/images/it/vinyl.webp" alt="La pagina di un vinile: giradischi, copertina, lati e tracce"></td>
</tr>
<tr>
<td width="34%"><img src="docs/images/it/home.webp" alt="La collezione, con i dischi che spuntano dalle copertine"></td>
<td>

### Il tuo scaffale

I dischi spuntano dalle copertine, neri o argentati: distingui vinili e CD a colpo d'occhio.

- Filtra per formato, cerca, ordina per artista, titolo, anno o ultimi aggiunti.
- **Material You**: i colori sono quelli del tuo sfondo, in chiaro e in scuro.
- La collezione **resta sul telefono** e si apre anche senza connessione.
- Quando esce una versione nuova ti arriva **solo una notifica**: l'app non scarica né installa niente da sola.
- In italiano e in inglese.

</td>
</tr>
</table>

<div align="center">
<img src="docs/images/it/cd.webp" width="30%" alt="Un CD sul piatto, con il display della traccia">
&nbsp;&nbsp;&nbsp;
<img src="docs/images/it/vinyl-dark.webp" width="30%" alt="La pagina di un vinile con il tema scuro">
</div>

## 📲 Provala

Serve un telefono con **Android 8** o più recente.

Solco non è ancora uscita: non c'è una versione da scaricare dal Play Store. Puoi compilarla tu, oppure prendere l'APK di prova dall'ultima [build riuscita](https://github.com/andreche42/solco/actions/workflows/build.yml?query=branch%3Amain+is%3Asuccess), in fondo alla pagina, dopo aver fatto l'accesso a GitHub.

> [!NOTE]
> Gli APK di prova possono non aggiornarsi da uno all'altro. In quel caso bisogna disinstallare quello vecchio, e la collezione si perde.

## 🔒 Privacy

La collezione sta sul telefono e nel suo backup Android. Solco non ha account, pubblicità né un suo server.

Su internet manda solo i codici a barre e i nomi che cerchi, a [MusicBrainz](https://musicbrainz.org), e chiede le copertine al [Cover Art Archive](https://coverartarchive.org). Una volta al giorno chiede a GitHub se è uscita una versione nuova: puoi spegnerlo nelle impostazioni. Le immagini della fotocamera non vengono salvate né inviate. Le legge sul telefono [ML Kit](https://developers.google.com/ml-kit) di Google, che può mandare a Google statistiche d'uso.

## 🛠️ Compilala da te

Servono un JDK 21 e l'SDK di Android. [Android Studio](https://developer.android.com/studio) li installa entrambi.

```bash
git clone https://github.com/andreche42/solco.git
cd solco
./gradlew installDebug          # la installa sul telefono collegato
./gradlew testDebugUnitTest     # esegue i test
```

<details>
<summary><b>Com'è fatta</b></summary>
<br>

| Dove | Cosa |
| --- | --- |
| [`data/MusicBrainz.kt`](app/src/main/java/io/github/andreche42/solco/data/MusicBrainz.kt) | Da un codice a barre a un album, e la scelta tra vinile e CD |
| [`data/Collection.kt`](app/src/main/java/io/github/andreche42/solco/data/Collection.kt) | La collezione, in un database Room |
| [`ui/Turntable.kt`](app/src/main/java/io/github/andreche42/solco/ui/Turntable.kt) | Giradischi, braccio e puntina |
| [`ui/DiscArt.kt`](app/src/main/java/io/github/andreche42/solco/ui/DiscArt.kt) | Vinili, CD e copertine, tutti disegnati con Compose |
| [`ui/ScanScreen.kt`](app/src/main/java/io/github/andreche42/solco/ui/ScanScreen.kt) | Fotocamera (CameraX) e lettura dei codici (ML Kit) |

Le schermate di questa pagina sono disegnate dall'app vera, in [`ScreensTest`](app/src/test/java/io/github/andreche42/solco/ScreensTest.kt).

</details>

## 🙏 Grazie a

- [MusicBrainz](https://musicbrainz.org), l'enciclopedia libera della musica, e chi la scrive. Se un tuo disco manca, [puoi aggiungerlo](https://musicbrainz.org/doc/How_to_Add_a_Release): poi lo troveranno tutti.
- [Cover Art Archive](https://coverartarchive.org) per le copertine, che appartengono ai rispettivi titolari.

Gli album in questa pagina sono inventati, copertine comprese.
