# Frühwarnsystem – Prototyp

Prototyp eines **KI-gestützten, erklärbaren Frühwarnsystems** für das Risikomanagement in parallel laufenden
IT-Dienstleistungsprojekten. Teil der Bachelorarbeit von Katharina Schattner (FH Technikum Wien,
Wirtschaftsinformatik). Der Prototyp bewertet Projekte wöchentlich mit einer selbst implementierten logistischen
Regression, erklärt jeden Risikowert über die Beiträge der Frühindikatoren und meldet Wechsel in höhere
Warnstufen als Alerts. Er arbeitet ausschließlich mit **synthetischen Daten** auf Ebene von **Rollen**, nicht
von Personen (TA-10).

Fachliche Grundlage: [`docs/konzept.md`](docs/konzept.md).

## Voraussetzungen

- **JDK 21**
- Maven ist nicht nötig, der Maven Wrapper (`./mvnw`, unter Windows `mvnw.cmd`) liegt bei.
- Beim ersten Build Internetzugang: Maven-Abhängigkeiten, außerdem lädt Vaadin Node.js und die Frontend-Pakete.

Technik: Java 21, Spring Boot, Vaadin Flow (nur freie Komponenten), H2, Spring Data JPA, Apache Commons CSV,
Chart.js (WebJar), JUnit 5 und AssertJ.

## Starten

```bash
./mvnw spring-boot:run
```

Danach im Browser **http://localhost:8080** öffnen. Ein anderer Port geht mit
`./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.port=8081`.

Beim Start läuft automatisch:

1. Fehlen die synthetischen Daten unter `data/generated/`, werden sie erzeugt.
2. Passt das neueste Modell nicht zu Einstellungen, Trainingsdaten oder Logikversion, wird ein neues trainiert
   (70 % der historischen Projekte, Seed 42).
3. Aus `app.config.*` wird eine Konfigurationsversion angelegt, falls die Werte von der neuesten abweichen.
4. Das Portfolio wird importiert, geprüft und neu bewertet. Alerts entstehen nur für Wochen, die noch nicht
   ausgewertet wurden.

Ansichten (Navigation links):

| Ansicht | Inhalt |
|---|---|
| Portfolio | alle Projekte einer Woche mit KI-Warnstufe (Prognose 4 Wochen), Risikowert, Trend, Haupttreibern und offenen Alerts; sortier- und filterbar; Engpässe gemeinsam genutzter Rollen |
| Projektdetail | Karte „KI-Prognose“, Maßnahmenvorschläge (übernehmen oder verwerfen), Verlauf des Risikowerts, Beiträge der Faktoren, Indikatoren, Datenstand, Alerts, Abgleich mit dem Risikoregister |
| Alerts | bestätigen, mit Begründung verwerfen, wieder öffnen, kommentieren |
| Konfiguration | Schwellen und Gewichtsfaktoren mit Vorschau, Versionsliste, Wiederherstellen einer Version |
| Audit-Log | Bewertungen, Alerts, Konfigurationsänderungen und Nutzeraktionen |
| So arbeitet die KI (`/ki-modell`, verlinkt aus Portfolio und Projektdetail) | Trainingsdaten, Zielgröße, Modell, AUC und gelernte Gewichte der aktiven Modellversion |

### KI-Prognose

Die Oberfläche zeigt, dass ein gelerntes Modell die Bewertung erzeugt.

- **Was sie ist:** Der Risikowert ist die Ausgabe des Modells für die Frage „Wird das Projekt in den nächsten
  1–4 Wochen kritisch?“. Die KI-Prognose zeigt ihn als Stufe an: „geringes / erhöhtes / hohes Risiko, in den
  nächsten 4 Wochen kritisch zu werden“. Die Grenzen sind die Gelb- und Rot-Schwelle der Konfiguration. Dazu
  kommen die zwei stärksten Treiber aus der Erklärung. Weil die Stufe damit immer der Warnstufe entspricht, heißt
  die Spalte im Portfolio „KI-Warnstufe (Prognose 4 Wochen)“ statt einer eigenen Prognose-Spalte.
- **Was sie nicht ist:**
  - keine Wahrscheinlichkeit in Prozent: Wegen der ausgeglichenen Klassengewichte ist der Wert nicht kalibriert;
  - keine Entscheidung: Das System schlägt Maßnahmen nur vor und löst nichts automatisch aus. Die Entscheidung
    liegt bei der Projektleitung bzw. beim PMO;
  - keine zusätzliche Berechnung: Risikowert, Gewichte, Schwellen, Alerts und Evaluation bleiben unverändert.
- **Trendfortschreibung:** Ist das Trend-Kennzeichen gesetzt, schreibt eine einfache lineare Rechnung (keine KI)
  die letzten 3 Risikowerte fort: „bei gleichbleibendem Trend Rot in ca. N Wochen“, nur bei N ≤ 8.
- Die Prognose wird bei der Anzeige abgeleitet und nicht gespeichert, deshalb gibt es keinen eigenen Audit-Eintrag.
  Details: Konzept Abschnitt 6.

### Maßnahmenvorschläge

Im Projektdetail steht direkt unter der KI-Prognose der Bereich „Maßnahmenvorschläge“ (Prozessschritt P4
Risikobehandlung):

- **Auswahl:** Ab Gelb werden zu den zwei stärksten risikoerhöhenden Treibern die passenden Einträge aus dem
  Maßnahmenkatalog gezeigt. Einträge mit Mindeststufe ROT erscheinen erst bei Rot. Bei Grün gibt es keine
  Vorschläge.
- **Katalog:** `src/main/resources/massnahmenkatalog.json` (20 Einträge M01–M20, quellenbasiert nach PMI 2025),
  je Eintrag Code, Indikator, Strategie nach PMBOK (vermeiden, übertragen, mindern, akzeptieren, eskalieren), Text,
  Mindeststufe (GELB, ROT) und optional `quelle`; die Quelle steht klein unter jeder Maßnahme. Änderungen wirken
  nach einem Neustart. Eine Datei außerhalb des JARs geht mit `--app.measures.catalog=file:./massnahmenkatalog.json`.
- **Entscheidung:** „Übernehmen“ (Kommentar optional) oder „Verwerfen“ (Begründung mit mindestens 10 Zeichen),
  jeweils mit Rolle statt Namen. Die Entscheidung gilt für die gewählte Woche, wird gespeichert und im Audit-Log
  als Nutzeraktion protokolliert.
- **Grenze:** Das System löst keine Maßnahme aus, es hält nur die Entscheidung fest.

## Synthetische Daten erzeugen

Die Daten werden beim ersten Start automatisch erzeugt. Neu erzeugen und importieren:

```bash
./mvnw spring-boot:run -Pgenerate-data
```

Der Generator ist deterministisch: Gleicher Seed (`app.seed`, Standard 42) und gleiche Einstellungen
(`app.generator.*` in `application.properties`) ergeben immer dieselben Daten. Ausgabe:

| Verzeichnis | Inhalt |
|---|---|
| `data/generated/historical/` | 300 abgeschlossene Projekte für Training und Evaluation |
| `data/generated/portfolio/` | 25 laufende Projekte für das Dashboard |

Jedes Verzeichnis enthält die CSV-Dateien `projects.csv`, `snapshots.csv` (Wochenstände, optional mit
Risikoregister-Eintrag) und `role_capacity.csv`. Dazu kommen die Grundwahrheit `scenarios.csv` und
`injected_errors.csv`, die absichtlich eingebauten Datenfehler zur Prüfung der Datenqualitätsprüfung.

## Datenbank neu aufbauen

Die Datenbank ist eine H2-Datei unter `data/` (`fruehwarnsystem.mv.db`, ggf. `fruehwarnsystem.trace.db`).
So baust du sie neu auf:

1. Die Anwendung beenden. Die Datei ist gesperrt, solange sie läuft.
2. `data/fruehwarnsystem.*.db` löschen.
3. Neu starten. Modell, Konfiguration und Bewertungen entstehen wie beim ersten Start.

**Wann nötig:** nach jeder Änderung am Datenmodell, also an gespeicherten Entitäten oder Enums (z. B. umbenannte
Enum-Werte, geänderte Spalten). `spring.jpa.hibernate.ddl-auto=update` ergänzt neue Spalten, bereinigt aber
keine alten Werte.

**Folgen:**

- Alerts entstehen danach für **alle Wochen** des Portfolios, und zwar mit der Konfiguration, die beim
  Neuaufbau gilt (Regel „jede Projektwoche wird nur einmal ausgewertet“).
- Alert-Entscheidungen, Kommentare, Entscheidungen über Maßnahmenvorschläge, in der Oberfläche gespeicherte
  Konfigurationsversionen und das Audit-Log gehen verloren.
- Die Startwerte der Konfiguration kommen dann wieder aus `application.properties`.

## Production-Build (z. B. für Screenshots)

Im Entwicklungsmodus blendet Vaadin Hinweise ein. Für saubere Screenshots den Production-Build verwenden:

```bash
./mvnw -Pproduction package
java -jar target/fruehwarnsystem-0.1.0-SNAPSHOT.jar
```

Das JAR aus dem Projektverzeichnis starten, damit es dieselben Pfade (`./data`, `./eval`) verwendet.
Es nutzt dieselbe Datenbankdatei und denselben Port wie `./mvnw spring-boot:run`. Deshalb nicht gleichzeitig mit
einer laufenden Entwicklungsinstanz starten, oder einen anderen Port und eine andere Datenbank angeben:
`--server.port=8081 --spring.datasource.url=jdbc:h2:file:./data/screenshots`.

## Evaluation (H1–H4, TA-08)

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--app.evaluation.run=true
# oder mit dem JAR
java -jar target/fruehwarnsystem-0.1.0-SNAPSHOT.jar --app.evaluation.run=true
```

In IntelliJ genügt `--app.evaluation.run=true` als Programmargument der Startkonfiguration.

Mit diesem Parameter startet die Anwendung im Profil `evaluation` (`application-evaluation.properties`):

- ohne Webserver und mit einer eigenen Datenbank im Arbeitsspeicher;
- ohne Import und ohne Training beim Start;
- sie beendet sich nach der Evaluation von selbst (Dauer etwa 20 Sekunden).

Eine laufende Instanz und ihre Daten bleiben unberührt. Die Evaluation nutzt weder die Oberfläche noch
gespeicherte Bewertungen oder Alerts.

Ablauf (Konzept Abschnitt 10): Für jeden von 10 Seeds (42–51) werden eigene historische Daten erzeugt, ein Modell
auf 70 % der Projekte trainiert und auf den 30 % Testprojekten ausgewertet. Ergebnisse unter `eval/`:

| Datei | Inhalt |
|---|---|
| `zusammenfassung.md` | alle Kennzahlen als Tabellen (Mittelwert ± Std, Min–Max über die Seeds) |
| `zusammenfassung.csv` | dieselben Kennzahlen maschinenlesbar |
| `h1_wiederholbarkeit.csv`, `h1_robustheit.csv` | H1 (a) wiederholte Bewertung, H1 (b) Messrauschen ±2 % (System und Ampel) |
| `h2_erklaerung.csv`, `h2_sparsamkeit_verteilung.csv`, `h2_l2.csv` | H2 Fidelity, Stabilität, Sparsamkeit, L2-Vergleich |
| `h3_erkennung.csv`, `h3_szenarien.csv` | H3 Erkennungsrate, Vorlaufzeit, Falschalarme je Verfahren, auch nach Szenario |
| `h4_schwellen.csv`, `h4_empfehlung.csv`, `h4_faktoren.csv` | H4 Rot-Schwelle 50–90, empfohlene Schwelle, Gewichtsfaktoren |
| `ta08_laufzeit.csv` | Laufzeit der Neubewertung von 50 Projekten (20 Läufe) |

Die CSV-Dateien enthalten eine Zeile je Seed und Variante. Sie beginnen mit Metadatenzeilen (`# …`): Datum,
Seeds, Modell- und Konfigurationseinstellungen sowie Git-Commit. Trennzeichen ist `;`, Dezimaltrennzeichen der
Punkt.

Einstellungen (Präfix `app.evaluation`, als Startparameter oder in `application.properties`):
`seeds` (10), `first-seed` (42), `robustness-sample` (500), `robustness-runs` (100), `noise` (0.02),
`runtime-projects` (50), `runtime-runs` (20) und weitere, siehe `EvaluationSettings`.

Zusätzlich gibt es den L2-Vergleich auf dem historischen Datensatz des Dashboards (`eval/l2_comparison.csv`).
Er läuft mit `--app.evaluation.l2-comparison=true` und lässt sich mit `--app.evaluation.run=true` kombinieren.

## Tests

```bash
./mvnw test
```

Nach Änderungen am Produktivcode besser `./mvnw clean test`, damit keine veralteten Klassen verwendet werden.

## Konfiguration

`src/main/resources/application.properties` enthält die **Startwerte**:

| Präfix | Inhalt |
|---|---|
| `app.seed` | gemeinsamer Seed (Standard 42) |
| `app.generator.*` | Datengenerator |
| `app.model.*` | Training: Lernrate, Iterationen, L2, Horizont, Testanteil |
| `app.config.*` | Gelb- und Rot-Schwelle, Trend, Gewichtsfaktoren je Indikator |
| `app.startup.*` | Datenerzeugung, Import und Training beim Start |
| `app.evaluation.*` | Evaluation |
| `app.measures.catalog` | Maßnahmenkatalog (Standard `classpath:massnahmenkatalog.json`) |

Im Betrieb werden Schwellen und Gewichtsfaktoren in der Ansicht **Konfiguration** geändert und versioniert,
ohne Programmänderung (FA-07). Jede Bewertung speichert Modell- und Konfigurationsversion (TA-05).

## Paketaufbau

Basispaket `at.technikum.wi23b097.fruehwarnsystem`:

| Paket | Inhalt |
|---|---|
| `domain` | Entitäten und Repositories: Projekt, Wochenstand, Rollenkapazität, Bewertung, Alert, Modell- und Konfigurationsversion, Audit-Eintrag |
| `data` | CSV-Import und Datenqualitätsprüfung, Datenladen beim Start |
| `data.generator` | synthetischer Datengenerator mit Szenarien und Grundwahrheit |
| `indicator` | Berechnung der Frühindikatoren (Termin, Kosten, Qualität, Umfang, Ressourcen) |
| `scoring` | logistische Regression, Training, Bewertung, Erklärung der Beiträge |
| `reference` | regelbasiertes Ampelverfahren (Vergleichsverfahren) |
| `alert` | Alerts bei Wechsel in höhere Warnstufe, Trend-Erkennung, Bearbeitung von Alerts |
| `config` | Schwellen, Gewichtsfaktoren, Versionierung, Vorschau |
| `audit` | Audit-Log |
| `portfolio` | Logik der Portfolio- und Projektdetailansicht (ohne Vaadin, unit-getestet) |
| `measure` | Maßnahmenkatalog, Auswahl der Maßnahmenvorschläge, Entscheidungen |
| `evaluation` | Evaluation H1–H4 und TA-08, Ausgabe nach `./eval` |
| `ui` | Vaadin-Ansichten |

## Hinweise

- Alle Daten sind synthetisch. Ressourcen werden nur als Rollen geführt (z. B. „Entwicklung“, „Test“), nie als
  Personen.
- Gleiche Eingaben und gleiche Konfiguration ergeben dasselbe Ergebnis (FA-06). Alle Zufallszahlen hängen an
  festen Seeds.
- Das System löst keine Maßnahmen automatisch aus. Über Alerts entscheiden Menschen (FA-16).
