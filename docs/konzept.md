# Konzept der Risikobewertungslogik und des Prototyps (F3)

Version 0.1 · Grundlage: Ist-Analyse F1 (v0.2), Anforderungskatalog F2 (v0.2)

> Dieses Dokument ist zugleich Grundlage für die Umsetzung und für das Kapitel
> „Konzept der Risikobewertungslogik und Beschreibung des Prototyps“ der Bachelorarbeit.
> Markierungen **[ABSTIMMEN]** kennzeichnen Entscheidungen, die mit dem Betreuer besprochen werden sollten.

---

## 1. Ziel

Der Prototyp bewertet jede Woche das Risiko aller laufenden Projekte eines (fiktiven) mittelständischen
IT-Dienstleisters, stuft sie in Warnstufen ein, erzeugt Alerts und erklärt jede Bewertung über die
Beiträge einzelner Frühindikatoren. Die Bewertung ist **datenbasiert** (Gewichte werden aus historischen
Projekten gelernt), **nachvollziehbar** (lineares Modell, exakte Beiträge) und **konfigurierbar**
(Schwellen und Gewichtsanpassungen).

## 2. Überblick (Verarbeitungskette)

```
CSV-Daten ──► Import + Datenqualitätsprüfung ──► Frühindikatoren ──► Standardisierung
   │                                                                     │
   │                          Modell (logistische Regression, Version)  ◄┘
   │                                         │
   │                          Risikowert 0–100 + Beiträge je Indikator
   │                                         │
   │                 Warnstufe (Schwellen) ─► Alert bei Stufenwechsel / Trend
   │                                         │
   └─────────────► Dashboard: Portfolio · Projektdetail · Alerts · Konfiguration
                   Evaluation: Vergleich mit regelbasiertem Ampelverfahren (H1–H4)
```

## 3. Datenmodell

**Project**: id, name, client (fiktiv), startDate, plannedEndDate, budget (EUR), plannedEffortHours.

**WeeklySnapshot** (eine Zeile je Projekt und Kalenderwoche):

| Feld | Bedeutung |
|---|---|
| projectId, week | Schlüssel |
| plannedProgress | geplanter Fertigstellungsgrad (0–1) laut Plan |
| actualProgress | tatsächlicher Fertigstellungsgrad (0–1) |
| actualCost | bisher angefallene Kosten (EUR) |
| openDefects | offene Fehler-Tickets |
| newDefects, closedDefects | in dieser Woche eröffnet / geschlossen |
| changeRequests | in dieser Woche neu aufgenommene Änderungsanforderungen |
| roleDemand[role] | benötigte Stunden je Rolle (Entwicklung, Test, Architektur, Betrieb) |
| manualRiskRating | Eintrag im Risikoregister in dieser Woche: niedrig/mittel/hoch, leer = **nicht gepflegt** (optionale CSV-Spalte; FA-17, Vergleichsverfahren „bisheriges Vorgehen“ bei H3). Kein Messwert, wird daher nicht fortgeschrieben; „nicht gepflegt“ wird nie als „niedrig“ behandelt. Festgelegt 2026-10-26 (vorher ein Wert je Projekt) |
| dataSource, importedAt | Herkunft und Zeitstempel (FA-21) |

**RoleCapacity**: role, week, availableHours (gesamter Pool, nicht personenbezogen).

**Wochen** (festgelegt 2026-10-26):
- `week` ist eine fortlaufende Woche des Datensatzes, gemeinsam für alle Projekte und Kapazitäten.
- Woche 1 wird aus Projektstart und erster Datenwoche eines Projekts abgeleitet.
- Die Oberfläche zeigt die Datensatzwoche als ISO-Kalenderwoche („KW 21/2026“) und je Projekt als
  „Projektwoche 12 von 30“.

**Alert**, **ModelVersion**, **ConfigVersion**, **AuditEntry**, **MeasureDecision**: siehe Abschnitte 6–8.

Fehlende Werte werden **nicht** durch 0 ersetzt, sondern mit dem letzten bekannten Wert fortgeschrieben
und als „ersetzt“ markiert; fehlt ein Wert länger als 2 Wochen, wird der Indikator als „unbekannt“
geführt und die Bewertung erhält eine Datenqualitätswarnung (TA-03, FA-21).

**Datenqualitätsprüfung beim Import** (Stand 2026-10-26):
- **Ungültige Werte** behandelt die Prüfung wie fehlende Werte. Ungültig sind keine Zahl, Werte
  außerhalb des Wertebereichs (z. B. Fertigstellungsgrad > 1, negative Kosten oder Anzahlen) und
  0 verfügbare Stunden.
- **Unplausible Werte** werden ebenfalls verworfen. Unplausibel ist ein kumulierter Wert (bisherige
  Kosten, tatsächlicher Fertigstellungsgrad), der kleiner ist als der vorherige gelieferte Wert.
  Verglichen wird mit dem zuletzt gelieferten gültigen Wert, auch wenn dieser selbst verworfen wurde.
  So wird ein einzelner Ausreißer verworfen, eine dauerhafte Korrektur nach unten aber nur in der
  ersten Woche.
- Verworfene Werte werden mit dem letzten bekannten Wert fortgeschrieben und als „ersetzt“ markiert.
  Der Hinweis nennt den **Grund** (z. B. „unplausibel“) und den **ursprünglichen Wert**, damit nichts
  stillschweigend passiert.
- Wochenzeilen, die im Import fehlen, werden aufgefüllt; alle ihre Werte gelten als fehlend.

## 4. Frühindikatoren (FA-02)

Die Indikatoren lehnen sich an die Earned-Value-Analyse an und werden je Projekt und Woche berechnet.
Fachliche Bezeichnungen (für die Oberfläche) in Klammern.

| Code | Indikator | Berechnung | Dimension |
|---|---|---|---|
| SPI | Terminleistung („Terminverzug“) | actualProgress / plannedProgress | Termin |
| SPI_TREND | Terminentwicklung („Terminleistung fällt“) | Steigung des SPI über die letzten 4 Wochen (lineare Regression) | Termin |
| CPI | Kostenleistung („Kostenüberschreitung“) | (actualProgress × budget) / actualCost | Kosten |
| BURN | Budgetverbrauch vs. Fortschritt („Budget schneller verbraucht als Fortschritt“) | (actualCost / budget) − actualProgress | Kosten |
| DEFECT_BACKLOG | Fehlerrückstau („offene Fehler steigen“) | openDefects / max(1, Mittelwert openDefects der ersten 4 Wochen) | Qualität |
| DEFECT_NET | Fehler-Nettozugang („mehr neue als behobene Fehler“) | Mittelwert (newDefects − closedDefects) der letzten 3 Wochen | Qualität |
| SCOPE_CHANGE | Änderungsdruck („viele Änderungsanforderungen“) | Summe changeRequests der letzten 4 Wochen | Umfang |
| ROLE_LOAD | Ressourcenengpass („gemeinsam genutzte Rolle überlastet“) | max über Rollen des Projekts: Gesamtnachfrage aller Projekte / availableHours | Ressourcen |

ROLE_LOAD bildet die **projektübergreifende Abhängigkeit** ab (Ist-Analyse S8, I3): Ist eine Rolle
überlastet, steigt der Indikator bei **allen** Projekten, die diese Rolle benötigen (FA-14).

Vor der Modellbewertung werden alle Indikatoren **standardisiert** (z-Wert mit Mittelwert und
Standardabweichung aus den Trainingsdaten), damit ihre Beiträge vergleichbar sind. Die
Standardisierungsparameter gehören zur Modellversion.

**Richtung:** Indikatoren werden so orientiert, dass höhere Werte ein höheres Risiko bedeuten
(SPI und CPI gehen daher als 1 − SPI bzw. 1 − CPI ein, SPI_TREND mit umgekehrtem Vorzeichen; in der
Oberfläche heißt das „Terminleistung fällt“).

**Datenqualität der Indikatoren** (festgelegt 2026-10-26):
- Es werden nur Daten bis zur bewerteten Woche verwendet.
- Beruht ein Indikator auf einem **unbekannten** Wert, ist er selbst unbekannt (nie 0).
- Beruht er auf **ersetzten** Werten, wird das am Indikator mit Hinweis vermerkt (FA-21).
- **Projektanfang:** Zeitfenster (SPI_TREND, DEFECT_NET, SCOPE_CHANGE, Basis von DEFECT_BACKLOG) werden
  auf die vorhandenen Wochen verkürzt und vermerkt. SPI_TREND braucht mindestens 2 Wochen.
  - Ist ein Indikator deshalb nicht berechenbar, gilt er als **„zu wenig Historie“**.
  - Das ist ein Hinweis, **keine Datenlücke**, und löst keine Datenqualitätswarnung aus.
- **Basis von DEFECT_BACKLOG:** Sie wird aus den bekannten Werten der ersten 4 Projektwochen gebildet.
  Fehlen dort Werte, wird das als „ersetzt“ vermerkt. Erst wenn kein Basiswert bekannt ist, ist der
  Indikator unbekannt.
- **ROLE_LOAD:** Fehlt der Rollenbedarf eines Projekts, wird dessen letzter bekannter Bedarf an der
  Rolle fortgeschrieben, und der Indikator gilt als „ersetzt“. Das gilt für das eigene Projekt und für
  andere Projekte, die die Rolle nutzen.
  - Liegt für ein Projekt noch gar kein Bedarfswert vor (z. B. Lücke in der ersten Projektwoche), wird
    es nicht mitgezählt. ROLE_LOAD ist dann eine **Untergrenze** und gilt als „ersetzt“ mit Hinweis
    (festgelegt 2026-10-26).
  - Unbekannt ist ROLE_LOAD nur, wenn die Kapazität der Rolle unbekannt ist.

## 5. Bewertungslogik (FA-06, FA-08, TA-04)

### 5.1 Zielgröße
Gelernt wird, ob ein Projekt **innerhalb der nächsten 4 Wochen in einen kritischen Zustand gerät**.
Kritisch ist ein Projekt, wenn mindestens eine Bedingung zutrifft:
SPI < 0,80 · CPI < 0,80 · DEFECT_BACKLOG > 2,0 (Werte konfigurierbar). **[ABSTIMMEN]**

### 5.2 Modell
Logistische Regression, selbst implementiert:

- Logit: `z = b0 + Σ wᵢ · xᵢ` (xᵢ = standardisierte Indikatoren)
- Risikowert: `score = 100 · σ(z)` mit σ(z) = 1 / (1 + e^(−z))
- Training: Gradientenabstieg mit L2-Regularisierung, feste Startwerte (0), feste Iterationszahl
  und Lernrate → **deterministisch** (FA-06). Klassengewichte für unausgewogene Daten.
- Trainingsdaten: synthetische **historische Projekte** (Abschnitt 7), Aufteilung 70/30 Training/Test.
- Ergebnis wird als **ModelVersion** gespeichert: Gewichte, Achsenabschnitt, Standardisierungsparameter,
  Trainingsdatum, Seed, Gütemaße (AUC, Recall, Precision auf Testdaten).

**Umsetzung und Festlegungen** (2026-10-26):
- **Beobachtungen:** Eine Beobachtung ist ein Projekt in einer Woche t. Label = 1, wenn criticalWeek
  in t+1 … t+4 liegt. Wochen ab criticalWeek werden nicht verwendet.
- **Aufteilung:** 70/30 nach **Projekten**, geschichtet nach Szenario, Seed 42. Die Zuordnung wird mit
  der ModelVersion gespeichert (Grundlage für H3).
- **Standardisierung:** Mittelwert und Standardabweichung kommen nur aus den Trainingsdaten. Nicht
  bewertbare Indikatoren (unbekannt / zu wenig Historie) erhalten z = 0; das wird gezählt.
- **Training:** Lernrate 0,1, 3000 Iterationen. Ausgeglichene Klassengewichte n / (2 · n_Klasse).
  L2-Regularisierung ohne b0. Alle Werte sind konfigurierbar (`app.model.*`) und werden mit der
  ModelVersion gespeichert.
- **Warum L2 = 0,1:** SPI, CPI und BURN sind stark korreliert (SPI/CPI 0,68, CPI/BURN 0,70), weil bei
  Terminverzug der Aufwand weiterläuft und damit auch die Kostenleistung sinkt.
  - Mit schwacher Regularisierung (L2 = 0 bzw. 0,01) erhält SPI ein **negatives** Gewicht. Ein
    Terminverzug würde das Risiko dann scheinbar senken, und Terminprobleme würden über Kostenfaktoren
    erklärt.
  - L2 = 0,1 verteilt das Gewicht auf die korrelierten Indikatoren, alle Gewichte sind ≥ 0.
  - Die Trennschärfe bleibt praktisch gleich (AUC 0,869 statt 0,871). Bei der Schwelle 70 sinkt der
    Recall von 0,63 auf 0,57, die Precision steigt von 0,51 auf 0,61.
  - Begründung: Fachlich stimmige Gewichte sind eine Anforderung an die **Erklärbarkeit** (H2, TA-04),
    nicht an die Vorhersagegüte. Ausgerichtete Indikatoren dürfen das Risiko nicht senken.
  - Das Training protokolliert eine deutliche Warnung, wenn ein Gewicht negativ ist.
  - Vergleichstabelle: `eval/l2_comparison.csv`.
- **Aktualität der Modellversion** (festgelegt 2026-10-26): Beim Start wird eine neue
  ModelVersion trainiert, wenn die neueste Version abweicht. Geprüft werden
  - die Einstellungen (`app.model.*`),
  - der Prüfwert (SHA-256) der Trainingsdateien und
  - die Version der Indikator- und Trainingslogik.

  Alte Versionen bleiben erhalten. So kann kein veraltetes Modell unbemerkt weiterlaufen (TA-05).

### 5.3 Erklärung
Beitrag eines Indikators: `cᵢ = wᵢ · xᵢ` (in Logit-Punkten).
Es gilt **exakt** `z = b0 + Σ cᵢ` → lokale Genauigkeit / Fidelity = 1 (FA-08).
Für die Anzeige werden Beiträge zusätzlich in **Risikopunkte** übersetzt:
`Punkteᵢ = cᵢ × (score − Basiswert) / (z − b0)`, Basiswert = 100 · σ(b0).
- Die Punkte haben das Vorzeichen des Beitrags: Ein Faktor, der das Risiko senkt, hat negative Punkte.
- Sie summieren sich **exakt** zu score − Basiswert.
- Ist z = b0, sind alle Punkte 0.
- Geändert am 2026-10-26: Die ursprüngliche Formel |cᵢ| / Σ|cⱼ| × (score − Basiswert) gab senkenden
  Faktoren positive Punkte.

- Standardansicht: die **max. 5 größten** Beiträge, mit fachlicher Bezeichnung, Richtung (erhöht/senkt)
  und Rohwert, plus Angabe „erklärt X % der Abweichung vom Basiswert“ (FA-10).
- Detailansicht: alle Beiträge, Datenstand, Datenquelle, ersetzte/fehlende Werte (FA-21).

### 5.4 Konfigurierbare Gewichte (FA-07, H4)
Fachliche Anpassung der gelernten Gewichte über **Faktoren** je Indikator (Standard 1,0, Bereich 0–2):
`w'ᵢ = faktorᵢ · wᵢ`. Jede Änderung erzeugt eine neue **ConfigVersion** (TA-05).
Jede Bewertung speichert ModelVersion **und** ConfigVersion → reproduzierbar.

**Umsetzung** (2026-10-26): Ansicht „Konfiguration“.
- **Einstellbar:** Schwellen Gelb/Rot, Trend-Regel (1–10 Wochen, Mindestanstieg 0–100) und je
  Indikator ein Faktor (0–2 in Schritten von 0,1).
- **Prüfung** mit deutschen Meldungen, z. B. Gelb < Rot.
- **Vorschau** für die aktuellste Woche, ohne zu speichern: Projekte je Stufe alt → neu und die
  Projekte, die die Stufe wechseln.
- **Speichern** verlangt eine Rolle und eine Begründung (mindestens 10 Zeichen). Es entsteht eine neue
  ConfigVersion mit Audit-Eintrag, danach werden alle Projekte neu bewertet.
- **Wiederherstellen** einer früheren Version legt eine neue Version mit deren Werten an; keine Version
  wird überschrieben oder gelöscht.
- `application.properties` liefert nur die **Startwerte**. Eine Version daraus entsteht nur, wenn sich
  die Properties seit der letzten daraus angelegten Version geändert haben.
- **Transparenz:** Ein Faktor ≠ 1 erscheint in Erklärung und Faktorenliste (z. B. „Gewicht per
  Konfiguration auf 50 % reduziert“). Faktor 0 erscheint als „per Konfiguration ausgeschaltet“; das
  ist keine Unsicherheit.
- Das Modell selbst (Neutraining) bleibt außerhalb der Oberfläche.

## 6. Warnstufen, Alerts, Trend (FA-03, FA-04, FA-05, FA-16)

| Stufe | Bedingung (Standard, konfigurierbar) |
|---|---|
| Grün – unauffällig | score < 40 |
| Gelb – beobachten | 40 ≤ score < 70 |
| Rot – Warnung | score ≥ 70 |

- **Alert** bei Wechsel in eine höhere Stufe (Grün→Gelb, Gelb→Rot, Grün→Rot).
- **Trend-Kennzeichen**, wenn der Score 3 Wochen in Folge steigt und insgesamt um ≥ 10 Punkte
  zugenommen hat – auch ohne Stufenwechsel (FA-05).
- Alert-Status: offen → bestätigt / verworfen (Begründung Pflicht) / kommentiert. Das System löst
  **keine Maßnahmen** aus (FA-16, Human in the Loop). Alle Aktionen ins Audit-Log (TA-06).
- **Bearbeitung** (festgelegt 2026-10-26):
  - Bestätigen und Verwerfen gehen nur bei offenen Alerts. Verwerfen erfordert eine Begründung mit
    mindestens 10 Zeichen.
  - Bestätigte oder verworfene Alerts können **wieder geöffnet** werden, ebenfalls mit Begründung.
  - Kommentare sind jederzeit möglich, auch mehrere.
  - Statt eines Namens wird nur eine **Rolle** gespeichert (PMO, Projektleitung, Bereichsleitung;
    TA-10). Es gibt keine Anmeldung.
  - Jede Aktion erzeugt genau einen Eintrag im Verlauf des Alerts und genau einen Audit-Eintrag.
- **Datenqualitätswarnung**, wenn ein Indikator „unbekannt“ ist: Bewertung wird angezeigt, aber
  deutlich als unsicher markiert (TA-03). „Zu wenig Historie“ am Projektanfang ist keine Datenlücke
  und löst keine Datenqualitätswarnung aus; es wird nur als Hinweis angezeigt.
- **Abgleich mit Risikoregister** (FA-17, teilw.): Der Abgleich erfolgt je gewählter Woche.
  - Weicht der Registereintrag dieser Woche um ≥ 2 Stufen von der Systemstufe ab, wird das Projekt
    markiert.
  - Ist das Register nicht gepflegt, wird das ausdrücklich angezeigt.
  - Im Verlaufsdiagramm erscheint der Registereintrag als Stufenlinie (niedrig = 20, mittel = 55,
    hoch = 85; nur zur Darstellung).

**Speicherung und Alerts** (festgelegt 2026-10-26):
- Jede Bewertung (Projekt, Woche) wird gespeichert, zusammen mit
  - ModelVersion und ConfigVersion,
  - Score, Stufe und Trend-Kennzeichen,
  - Unsicherheit und Datenqualitätswarnung,
  - Stufe des Referenzverfahrens (Abschnitt 8),
  - Datenstand und Quelle.
- Die Erklärung wird nicht gespeichert. Sie ist aus Wochenständen, Modell- und Konfigurationsversion
  jederzeit identisch reproduzierbar (FA-06).
- Ist schon die **erste Bewertung** eines Projekts Gelb oder Rot, gilt das als Wechsel von „keine
  Bewertung“ und erzeugt einen Alert.
- Schwellen, Trend-Regel (Anzahl Anstiege in Folge, Mindestanstieg) und Gewichtsfaktoren sind
  konfigurierbar (`app.config.*`). Weicht die Konfiguration von der neuesten ConfigVersion ab, wird
  eine neue angelegt.

**Neuimport und Erhalt von Alerts** (festgelegt 2026-10-26):
- Ein CSV-Import ersetzt Projekte, Wochenstände und Rollenkapazitäten vollständig; danach werden die
  Bewertungen für **alle Wochen** neu berechnet (FA-01).
- **Alerts, Alert-Entscheidungen** (bestätigt / verworfen mit Begründung, Kommentare) und das
  **Audit-Log** werden beim Import **nicht** gelöscht.
- Alerts sind über **(projectId, week, Warnstufe)** eindeutig: Erzeugt die Neubewertung einen bereits
  vorhandenen Alert, wird kein Duplikat angelegt, und die bestehenden Entscheidungen bleiben erhalten.

**Jede Projektwoche nur einmal** (festgelegt 2026-10-26): Für jede Projektwoche entstehen
Alerts genau einmal, mit der dann gültigen Konfiguration. Welche Wochen schon ausgewertet wurden, hält
die Tabelle `AlertEvaluation` fest.
- **Import:** Alerts nur für noch nie ausgewertete Projektwochen. Ein erneuter Import alter Wochen
  erzeugt keine rückwirkenden Alerts.
- **Konfigurationsänderung:**
  - Alerts nur für die **aktuellste Woche** und nur, wenn ein Projekt dort durch die Änderung eine
    höhere Stufe erreicht als vorher (gleiche Woche vor/nach der Änderung, wie in der Vorschau).
  - Kennzeichnung „durch Konfigurationsänderung“.
  - Vergangene Wochen erhalten keine neuen Alerts.
- **Neuaufbau der Datenbank:** Wird die Datenbank gelöscht und neu aufgebaut, entstehen die Alerts für
  alle Wochen mit der dann gültigen Konfiguration.

**KI-Prognose** (festgelegt 2026-11-25; TA-04, FA-10, FA-05): Die Oberfläche macht
sichtbar, dass ein gelerntes Modell die Bewertung erzeugt.

- **Was sie ist:** eine andere Darstellung des gespeicherten Risikowerts, keine zusätzliche Berechnung. Der
  Risikowert ist die Ausgabe des Modells für die Frage „Wird das Projekt in den nächsten 1–4 Wochen kritisch?“
  (Abschnitt 5.1).
  - **Prognosestufe:** „geringes / erhöhtes / hohes Risiko, in den nächsten 4 Wochen kritisch zu werden“. Die
    Grenzen sind die Gelb- und Rot-Schwelle der Konfiguration. Die Prognosestufe entspricht daher immer der
    Warnstufe. Deshalb gibt es im Portfolio keine eigene Spalte (festgelegt 2026-11-25): Die Spalte
    „Warnstufe“ heißt „KI-Warnstufe (Prognose 4 Wochen)“ und trägt das KI-Symbol mit dem Tooltip „Vom KI-Modell
    vorhergesagt: Wird das Projekt in den nächsten 4 Wochen kritisch?“.
  - **Treiber:** die zwei Faktoren mit den meisten positiven Risikopunkten aus der Erklärung (Abschnitt 5.3).
  - **Trendfortschreibung:** nur bei gesetztem Trend-Kennzeichen und unterhalb der Rot-Schwelle. Die Steigung der
    Regressionsgeraden durch die letzten 3 Risikowerte wird bis zur Rot-Schwelle verlängert: „bei
    gleichbleibendem Trend Rot in ca. N Wochen“, N aufgerundet, angezeigt nur bei N ≤ 8. Sie ist als einfache
    Fortschreibung beschriftet, nicht als KI.
- **Was sie nicht ist:**
  - keine kalibrierte Wahrscheinlichkeit, deshalb keine Prozentangabe (ausgeglichene Klassengewichte,
    Abschnitt 5.2);
  - keine Entscheidung: Das System schlägt Maßnahmen nur vor und löst nichts automatisch aus. Die Entscheidung
    liegt bei der Projektleitung bzw. beim PMO (FA-16);
  - keine Änderung an Risikowert, Gewichten, Schwellen, Alerts oder Evaluation. Die Ergebnisse von H1–H4 bleiben
    gleich.
- **Darstellung:**
  - Karte „KI-Prognose“ in der Projektdetailansicht;
  - Spalte „KI-Warnstufe (Prognose 4 Wochen)“ im Portfolio (bisherige Spalte „Warnstufe“, Filter unverändert);
  - Ansicht „So arbeitet die KI“ mit Trainingsdaten, Zielgröße, Modell, AUC, gelernten Gewichten, Modellversion
    und Trainingsdatum. Alle Werte werden aus der aktiven ModelVersion gelesen.
  - Ergebnisse des Modells (Risikowert, Warnstufe, Haupttreiber, Erklärung, Verlauf) sind mit „vom KI-Modell
    berechnet“ gekennzeichnet.
- **Kein Audit-Eintrag:** Die Prognose wird nicht gespeichert, sondern bei der Anzeige aus der gespeicherten
  Bewertung abgeleitet.

**Maßnahmenvorschläge** (festgelegt 2026-11-25; Prozessschritt P4 Risikobehandlung; FA-16, FA-10,
TA-06, TA-10):
- **Katalog:** `src/main/resources/massnahmenkatalog.json`, ohne Programmänderung anpassbar (wirkt nach einem
  Neustart). Über `app.measures.catalog` kann auch eine Datei außerhalb des JARs angegeben werden.
  - Je Eintrag: Code, Indikator, Strategie nach PMBOK (vermeiden, übertragen, mindern, akzeptieren, eskalieren),
    Text, Mindeststufe (GELB oder ROT) und optional die Quelle (`quelle`), die in der Oberfläche klein unter der
    Maßnahme steht („Quelle: PMI (2025, S. 196 f.)“).
  - Ein fehlerhafter Eintrag verhindert den Start mit einer deutschen Meldung; nichts wird stillschweigend
    übersprungen.
  - Inhalt (ausgetauscht 2026-11-30): 20 quellenbasierte Einträge M01–M20 aus
    `docs/massnahmenkatalog_quellenbasiert.json`, je Indikator 2–3, alle mit Quelle PMI (2025).
  - Entscheidungen zu Codes des früheren Katalogs (z. B. „CPI-2“) bleiben gespeichert und lesbar, weil Indikator,
    Strategie und Text bei der Entscheidung mitgespeichert werden. Sie erscheinen unter „Weitere Entscheidungen“;
    neue Entscheidungen sind nur zu Codes des aktuellen Katalogs möglich.
- **Auswahl** (`MeasureSuggester`):
  - Bei Grün gibt es keine Vorschläge.
  - Ab Gelb werden die zwei stärksten risikoerhöhenden Treiber der Erklärung genommen, dieselben wie in der Karte
    „KI-Prognose“. Nicht bewertbare und per Konfiguration ausgeschaltete Indikatoren (Gewichtsfaktor 0) werden
    übersprungen.
  - Je Treiber werden die Katalogeinträge gezeigt, deren Mindeststufe die Warnstufe erreicht.
- **Entscheidung** (`MeasureDecision`):
  - „Übernehmen“ mit optionalem Kommentar oder „Verwerfen“ mit Begründung (≥ 10 Zeichen), jeweils mit Rolle, wie
    bei Alerts.
  - Je (Projekt, Woche, Katalogcode) ist eine Entscheidung möglich. Sie gilt für die gewählte Woche; in einer
    späteren Woche erscheint derselbe Vorschlag wieder offen.
  - Indikator, Strategie und Text werden mitgespeichert, damit die Entscheidung auch nach einer Katalogänderung
    lesbar bleibt.
  - Entschiedene Vorschläge zeigen Status, Rolle, Zeitpunkt und Begründung. Entscheidungen zu Maßnahmen, die in
    der Woche nicht mehr vorgeschlagen werden (z. B. nach einer Konfigurationsänderung), werden darunter
    aufgelistet.
  - Jede Entscheidung erzeugt einen Audit-Eintrag in der Kategorie „Nutzeraktion“. Eine eigene Kategorie gibt es
    bewusst nicht: H2 speichert Enum-Spalten als festen Wertebereich, eine neue Kategorie würde einen Neuaufbau
    der Datenbank erfordern.
- **Was das System nicht tut:** Es löst keine Maßnahme aus und plant oder verfolgt keine Umsetzung (FA-16).
  „Übernehmen“ hält nur die Entscheidung fest.
- Risikowert, Gewichte, Schwellen, Alerts und Evaluation bleiben unverändert; die Ergebnisse von H1–H4 sind
  gleich.

## 7. Synthetische Daten (TA-11)

Ein **Datengenerator** (fester Seed) erzeugt zwei Datensätze:

1. **Historische Projekte** (Standard 300) zum Training und Testen des Modells.
2. **Aktuelles Portfolio** (Standard 25 parallele Projekte, 20 Wochen) für das Dashboard.

Projekte haben 16–40 Wochen Laufzeit, Budget 50.000–800.000 EUR und benötigen 2–4 Rollen aus einem
gemeinsamen Pool. Jedes Projekt folgt einem **Szenario**; bei Problemszenarien ist die
**Eintrittswoche** bekannt (Grundwahrheit für H3):

| Szenario | Muster |
|---|---|
| NORMAL | Fortschritt nahe Plan, kleines Rauschen |
| SCHEDULE_DRIFT | schleichender Terminverzug ab Woche t₀ |
| COST_OVERRUN | Kosten steigen schneller als Fortschritt ab t₀ |
| QUALITY_ISSUE | Fehleranstieg ab t₀, später Terminverzug |
| SCOPE_CREEP | gehäufte Änderungsanforderungen ab t₀, danach Termin- und Kostenabweichung |
| RESOURCE_BOTTLENECK | Rolle im Pool überlastet ab t₀ → Verzug bei allen Projekten mit dieser Rolle |

Zusätzlich werden zufällig ~2 % fehlende Werte und einzelne Ausreißer erzeugt, um die
Datenqualitätsprüfung zu testen. Ausgabe als CSV unter `./data/generated/`.

**Ressourcenengpass** (festgelegt 2026-10-26): RESOURCE_BOTTLENECK ist ein **Pool-Ereignis**. Die
verfügbare Kapazität einer Rolle bricht ab t₀ für einige Wochen ein. **Alle** aktiven Projekte mit
dieser Rolle erhalten weniger Stunden, als sie benötigen. Der Fehlbedarf wird nach dem **Anteil des
Projekts an der Rollennachfrage** verteilt: Große Abnehmer tragen den Engpass überproportional,
kleine werden eher bedient. Dadurch sind nicht alle Projekte gleich stark betroffen.
- Historische Projekte: Der Einbruch trifft eine zufällige Rolle außer Entwicklung.
- Aktuelles Portfolio (festgelegt 2026-10-26): Architektur ist eine **Spezialrolle**. Der Einbruch
  trifft diese Rolle. Ziel sind etwa 6–9 betroffene und mindestens 10 unauffällige Projekte, damit das
  Dashboard nicht überwiegend Engpassfälle zeigt.
  - Im kleinen Portfolio werden feste Anzahlen statt Wahrscheinlichkeiten verwendet: genau
    round(0,37 · n) Projekte mit projektbezogenem Szenario (bei 25: 9) und genau 24 % mit der
    Spezialrolle (bei 25: 6).
  - Damit bleiben für **jeden** Seed mindestens 25 − 9 − 6 = 10 unauffällige Projekte. Die vorherige
    Wahl von 30 % (8 Projekte) erfüllte das nur bei günstigem Zufall.

**Grundwahrheit** (festgelegt 2026-10-26, Datei `scenarios.csv` je Datensatz). Für jedes Projekt
werden zwei Wochen festgehalten:
- **triggerWeek** = t₀ des auslösenden Ereignisses. Bei RESOURCE_BOTTLENECK ist das die erste Woche,
  in der das Projekt vom Kapazitätseinbruch betroffen ist. Bei NORMAL bleibt das Feld leer.
- **criticalWeek** = erste Woche, in der das Projekt tatsächlich den kritischen Zustand laut 5.1
  erreicht (SPI < 0,80 oder CPI < 0,80 oder DEFECT_BACKLOG > 2,0, berechnet auf den fehlerfreien
  simulierten Werten). Geprüft wird ab der 5. Projektwoche, weil DEFECT_BACKLOG die ersten 4 Wochen
  als Basis nutzt. Wird der Zustand nie erreicht, bleibt das Feld leer.

Für H3 gilt:
- Als **Problemfall** zählt ein Projekt nur, wenn criticalWeek gesetzt ist. Die Vorlaufzeit wird
  gegen criticalWeek gemessen.
- Projekte mit Problemszenario (inkl. Engpass), die nie kritisch werden, gelten als
  **„betroffen, nicht kritisch“**. Sie werden in der Evaluation gesondert ausgewiesen, weder als
  Falschalarm noch als Treffer.
- Der **Anteil der Problemfälle** soll insgesamt bei **ca. 40 %** liegen.

**Risikoregister** (festgelegt 2026-10-26): Der Generator erzeugt je Projekt und Woche
einen Registereintrag. Er simuliert das bisherige manuelle Vorgehen laut Ist-Analyse:
- Die Einschätzung folgt dem tatsächlichen Zustand mit **2 Wochen Verzug**. In den ersten beiden
  Wochen gilt der Zustand der ersten Woche.
- Stufen: hoch, wenn der Zustand kritisch ist (5.1); mittel, wenn SPI < 0,9, CPI < 0,9 oder
  Fehlerrückstau > 1,5; sonst niedrig.
- In **25 %** der Wochen ist die Einschätzung subjektiv um eine Stufe verschoben, in **15 %** fehlt
  sie („nicht gepflegt“).
- Die Zufallszahlen dafür stammen aus einem eigenen Strom (siehe „Zufallsströme“).

**Zufallsströme** (festgelegt 2026-10-26): Jeder Teil des Generators zieht aus einem **eigenen
Zufallsstrom**. Dessen Seed wird aus dem Seed des Datensatzes und einer Strom-Kennung abgeleitet
(SplitMix64-Mischung). Die Ströme sind:
- Projekteckdaten,
- Szenario-Zuordnung (je Projekt),
- Stundenbedarf (je Projekt),
- Rollenpool,
- Wochensimulation (je Projekt),
- Risikoregister (je Projekt),
- fehlende Werte, Ausreißer und Kapazitätslücken (je ein Strom).

Änderungen an einem Teil, etwa am Einbau der Datenfehler, verschieben so die übrigen Daten nicht. Ein
Test belegt das. Der historische Datensatz nutzt den Seed, das Portfolio Seed + 1.

**Grenze:** Die Szenarien sind an typische Muster angelehnt (Ist-Analyse, Literatur), aber nicht
empirisch kalibriert. Das wird in der Arbeit als Limitation diskutiert.

## 8. Regelbasiertes Referenzverfahren (Vergleich für H1, H3, H4)

Simuliert das übliche Ampelverfahren:
Rot, wenn SPI < 0,85 **oder** CPI < 0,85 **oder** DEFECT_BACKLOG > 1,8;
Gelb, wenn SPI < 0,95 **oder** CPI < 0,95 **oder** DEFECT_BACKLOG > 1,3; sonst Grün.
Keine Gewichte, kein Trend, keine projektübergreifenden Indikatoren. **[ABSTIMMEN]**
- Grundlage sind die Rohwerte SPI, CPI und DEFECT_BACKLOG.
- Löst ein bekannter Wert bereits Rot aus, ist das Ergebnis **Rot**, auch wenn ein anderer Wert
  unbekannt ist.
- Sonst gilt: Ist einer der drei Werte unbekannt, gibt das Verfahren **„nicht bewertbar“** aus, nie
  „Grün“, denn der unbekannte Wert könnte Gelb oder Rot auslösen (gleiches Prinzip wie TA-03).
  Festgelegt 2026-10-26; fairer für den Vergleich in H3.
- Das Ergebnis wird je Projekt und Woche neben der Systembewertung gespeichert.

## 9. Bausteine des Prototyps

| Baustein | Inhalt | Anforderungen |
|---|---|---|
| Projektgerüst | `pom.xml` mit Spring Boot, Vaadin, H2, JPA, JUnit; leere Startseite „Frühwarnsystem“; `.gitignore` (u. a. `target/`, `data/*.db`) | TA-07 |
| Datenmodell und Import | Domänenmodell (Abschnitt 3) + CSV-Import + Datenqualitätsprüfung mit Tests | TA-01, TA-02, TA-03, FA-21 |
| Datengenerator | Synthetischer Datengenerator (Abschnitt 7), aufrufbar per Maven-Profil oder Startparameter; Tests auf Reproduzierbarkeit | TA-10, TA-11 |
| Indikatoren | Indikatorberechnung (Abschnitt 4) mit Unit-Tests je Indikator | FA-02, FA-14 |
| Logistische Regression | Training, Speicherung als ModelVersion, Bewertung, Erklärung; Tests: Determinismus, Σ Beiträge = Logit | FA-06, FA-08, TA-04, TA-05, FA-20 |
| Warnstufen und Alerts | Warnstufen, Alerts, Trend, Datenqualitätswarnung, Referenzverfahren; automatische Neubewertung nach Import | FA-01, FA-03, FA-04, FA-05 |
| Portfolio | Ansicht **Portfolio**: Tabelle aller Projekte (Stufe, Score, Trend, Haupttreiber, offene Alerts), Sortierung/Filter, Rollenengpässe | FA-12, FA-14 |
| Projektdetail | Ansicht **Projektdetail**: Score-Verlauf (Diagramm), Beiträge (Balkendiagramm), Indikatoren, Datenstand, Alerts, Abgleich Risikoregister | FA-05, FA-10, FA-13, FA-17, FA-21 |
| Alerts | Ansicht **Alerts**: bestätigen / verwerfen mit Begründung / kommentieren; Audit-Log | FA-16, TA-06 |
| Konfiguration | Ansicht **Konfiguration**: Schwellen und Gewichtsfaktoren, Versionsliste, Neubewertung | FA-07, TA-05 |
| Evaluation | **Evaluation** H1–H4 (Abschnitt 10), Ausgabe CSV nach `./eval/` | TA-11, TA-08 |
| README | Start und Ablauf, Datengenerierung, Evaluation; Neuaufbau der Datenbank nach Änderungen am Datenmodell (`data/fruehwarnsystem.*.db` löschen, danach entstehen Alerts für alle Wochen mit der dann gültigen Konfiguration); Produktionsbuild mit `./mvnw -Pproduction package` ohne Entwicklungsmodus-Hinweise | – |
| Maßnahmenvorschläge | Katalog als JSON, Auswahl über die Haupttreiber, Übernehmen/Verwerfen mit Rolle, Entität MeasureDecision, Audit-Log (Abschnitt 6) | FA-16, FA-10, TA-06, TA-10 |
| KI-Prognose | Karte im Projektdetail, Spalte „KI-Warnstufe (Prognose 4 Wochen)“ im Portfolio, Ansicht „So arbeitet die KI“, Kennzeichnung der Modellergebnisse; Bewertung und Evaluation unverändert (Abschnitt 6) | TA-04, FA-10, FA-05 |

## 10. Evaluationsdesign (H1–H4)

Alle Läufe mit festen Seeds; Ergebnisse als CSV, damit Tabellen/Grafiken in der Arbeit erstellt werden können.

**H1 – Konsistenz.** **[ABSTIMMEN]**
(a) *Wiederholbarkeit:* dieselbe Situation 100× bewerten → Streuung muss 0 sein (Systemeigenschaft).
(b) *Robustheit:* Eingaben mit kleinem Messrauschen (±2 %) 100× bewerten → Standardabweichung des
Scores und Anteil der Stufenwechsel; Vergleich mit dem Referenzverfahren, dessen harte Schwellen bei
kleinen Änderungen springen.
(c) *Vergleich mit manueller Einschätzung:* simulierte Einschätzungen mehrerer „Bewerter:innen“ mit
individueller Verzerrung und Rauschen (Modell der subjektiven Bewertung aus F1); Übereinstimmung
(z. B. Cohens/Fleiss’ Kappa) zwischen Bewerter:innen vs. Systembewertung.
- **Vorschlag für (c), mit Betreuer abzustimmen** (eingetragen 2026-10-27, noch nicht umgesetzt):
  - *Simulierte Bewerter:innen:* z. B. 5 Personen. Jede sieht die Projektlage verzerrt und verzögert, so wie
    es die Ist-Analyse beschreibt: subjektiv, optimistisch, verspätet und unterschiedlich streng.
  - *Parameter mit Standardwerten:*
    - Wahrnehmungsrauschen σ = 0,1 auf SPI, CPI und Fehlerrückstau.
    - Optimismus-Verschiebung +0,05.
    - Verzögerung 1–3 Wochen.
    - Strenge: eigene Schwellen je Person, gestreut um die Ampelschwellen.
    - Wahrgenommene Größen: SPI, CPI, Fehlerrückstau und der Eindruck von Rollenengpässen.
  - *Messung:*
    - Fleiss' Kappa zwischen den Bewerter:innen.
    - Gewichtetes Kappa jeder Person gegenüber der Grundwahrheit (Stufe aus der Szenariophase).
    - Dasselbe gewichtete Kappa für das System, dazu die Wiederholbarkeit des Systems (immer 1).
  - *Sensitivitätsanalyse:* jeden Parameter einzeln variieren und zeigen, ab wann das System konsistenter ist.
  - *Ehrlicher Hinweis:* Das Ergebnis hängt stark von diesen Annahmen ab. Es zeigt, unter welchen Bedingungen
    das System konsistenter wäre, beweist aber nicht, dass es das in der Praxis ist.

**H2 – Erklärungsqualität als Akzeptanz-Proxy.**
*Fidelity:* Abweichung zwischen Σ Beiträge + b0 und Logit (erwartet 0).
*Stabilität:* Rangkorrelation (Spearman) der Top-5-Faktoren bei kleinen Eingabestörungen.
*Sparsamkeit:* Anzahl Faktoren, die 80 % der absoluten Beiträge erklären.
Hinweis: Die Kriterien stützen sich auf Badhon u. a. (2025, S. 12), nicht auf Dwivedi u. a. (2023).

**H3 – Zeit bis zur Risikoerkennung.**
In Szenarien mit bekannter Eintrittswoche: Vorlaufzeit = Eintrittswoche − Woche des ersten roten
Alerts (bzw. gelb, als Variante). Vergleich mit dem Referenzverfahren: mittlere Vorlaufzeit,
Erkennungsrate (Recall), Falschalarmrate.
- **Datenbasis (festgelegt 2026-10-26):** Die H3-Hauptauswertung läuft **ausschließlich auf den
  historischen Testprojekten**, also den 30 %, die nicht ins Training eingehen. So wird das Modell nicht
  auf bekannten Daten bewertet.
- Als Eintrittswoche gilt **criticalWeek** (Abschnitt 7): Vorlaufzeit = criticalWeek − Woche des
  ersten Alerts.
- Projekte, die betroffen, aber nicht kritisch sind, werden gesondert ausgewiesen.
- Das aktuelle Portfolio dient nur der Veranschaulichung. Wird es ergänzend ausgewertet, zählen nur
  Projekte mit criticalWeek ≤ letzter beobachteter Woche.
- **Mehrere Seeds** (festgelegt 2026-10-26):
  - Die Evaluation läuft über mehrere Seeds, Standard **10**, konfigurierbar.
  - Je Seed werden Daten erzeugt, das Modell trainiert und alle Kennzahlen berechnet.
  - Berichtet werden je Kennzahl **Mittelwert und Streuung** (Standardabweichung sowie Min/Max).
  - Ergebnisse einzelner Seeds werden zusätzlich als CSV abgelegt, damit Ausreißer nachvollziehbar sind.
- **Unabhängig von gespeicherten Alerts** (festgelegt 2026-10-26):
  - Die Evaluation (insbesondere H3 und die Sensitivitätsanalyse der Schwellen bei H4) berechnet die
    Stufenwechsel für jede untersuchte Konfiguration selbst aus den Bewertungen (`AlertGenerator`).
  - Die gespeicherten Alerts der Anwendung werden dafür nicht verwendet. Sie hängen davon ab, wann
    welche Konfiguration galt („jede Woche nur einmal“).
- **Zwei Vergleichsverfahren** (festgelegt 2026-10-26):
  - Das regelbasierte **Ampelverfahren** (Abschnitt 8).
  - Das **Risikoregister** als „bisheriges Vorgehen“ laut Ist-Analyse.
- Für das Risikoregister gilt:
  - Erkannt ist ein Problemfall, sobald der Registereintrag vor criticalWeek „hoch“ ist; als Variante
    zählt auch „mittel“.
  - Die Vorlaufzeit wird wie beim System gegen criticalWeek gemessen.
  - Wochen ohne gepflegten Eintrag zählen nicht als Warnung.
- **Variante „ab Problembeginn“** (festgelegt 2026-10-27): Erkennungsrate und Vorlaufzeit werden zusätzlich
  nur mit Warnungen ab triggerWeek (Beginn des Szenarios) berechnet und neben der Hauptvariante ausgewiesen.
  So zählen zufällige frühere Warnungen nicht als Erkennung.

**H4 – Praxistauglichkeit konfigurierbarer Parameter.**
Sensitivitätsanalyse: Schwellen (z. B. Rot 50–90 in 5er-Schritten) und Gewichtsfaktoren (0,5/1,0/1,5)
variieren → Erkennungsrate, Falschalarmrate, Vorlaufzeit je Konfiguration (Kurven/Tabellen).

**TA-08:** Laufzeit der Neubewertung für 50 Projekte messen.

## 11. Offene Punkte für die Besprechung mit dem Betreuer
1. Definition „kritischer Zustand“ (5.1) und Schwellen des Referenzverfahrens (8).
2. Operationalisierung von H1 – insbesondere die Simulation manueller Einschätzungen (10 c).
3. Umfang der synthetischen Daten und deren Grenzen; gibt es öffentliche Projektdatensätze als Ergänzung?
4. KI-Verordnung: Durch gelernte Gewichte ist der Prototyp ein KI-System i. S. v. Art. 3 Nr. 1;
   da er Projekte und keine Personen bewertet, ist er nach derzeitiger Einschätzung kein Hochrisiko-System.
