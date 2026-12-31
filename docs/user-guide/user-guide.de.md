# Fintrax-Benutzerhandbuch

Fintrax speichert Ihre Finanzdaten lokal auf Ihrem Computer. Diese Anleitung behandelt Einrichtung, Bankdaten, Transaktionsorganisation und Datenschutz.

## 1. Fintrax installieren und Profil wählen

Laden Sie das neueste Paket von [GitHub Releases](https://github.com/markusblock/fintrax/releases/latest) herunter. Wählen Sie das Paket für Ihr Betriebssystem und Ihren Prozessor. Java 21 ist in Fintrax enthalten und muss nicht separat installiert werden.

Alle Pakete sind unsigniert; macOS-Pakete sind nicht notariell beglaubigt. Ihr Betriebssystem kann vor einem unbekannten Herausgeber oder einer nicht verifizierbaren App warnen. Fahren Sie nur fort, wenn Sie das Paket von der offiziellen Fintrax-Seite bei GitHub Releases heruntergeladen haben und der Quelle vertrauen.

### Windows x64

1. Laden Sie `fintrax-VERSION-windows-x64.exe` herunter und starten Sie die Datei. Der Installer richtet Fintrax für Ihr Benutzerkonto ein und erstellt einen Startmenüeintrag sowie eine Desktop-Verknüpfung.
2. Zeigt Windows SmartScreen **Der Computer wurde durch Windows geschützt** an, prüfen Sie die Downloadquelle. Wählen Sie nur dann **Weitere Informationen → Trotzdem ausführen**, wenn Sie fortfahren möchten.
3. Starten Sie Fintrax über das Startmenü oder die Desktop-Verknüpfung.

Zum Aktualisieren schließen Sie Fintrax, laden die neueste EXE herunter und starten sie. Dadurch wird die vorhandene Installation aktualisiert. Zum Deinstallieren öffnen Sie **Einstellungen → Apps → Installierte Apps** und entfernen Fintrax.

### macOS Intel und Apple silicon

1. Laden Sie `fintrax-VERSION-macos-x64.dmg` für Intel oder `fintrax-VERSION-macos-arm64.dmg` für Apple silicon herunter.
2. Öffnen Sie das DMG und ziehen Sie `Fintrax.app` in **Programme**.
3. Meldet macOS einen nicht identifizierten Entwickler, prüfen Sie die Downloadquelle. Wenn Sie fortfahren möchten, klicken Sie mit gedrückter Ctrl-Taste auf `Fintrax.app`, wählen **Öffnen** und bestätigen Sie anschließend **Öffnen**.

Zum Aktualisieren beenden Sie Fintrax, öffnen das neueste passende DMG und ziehen die App in **Programme**. Wählen Sie beim Ersetzen **Ersetzen**. Zum Deinstallieren verschieben Sie `Fintrax.app` aus Programme in den Papierkorb.

### Linux x64

1. Laden Sie `fintrax-VERSION-linux-x64.AppImage` herunter.
2. Machen Sie die Datei ausführbar und starten Sie sie:

   ```sh
   chmod +x fintrax-VERSION-linux-x64.AppImage
   ./fintrax-VERSION-linux-x64.AppImage
   ```

Ihr Dateimanager kann eine Vertrauensbestätigung verlangen. Für AppImage kann das FUSE-2-Kompatibilitätspaket Ihrer Distribution erforderlich sein. Zum Aktualisieren schließen Sie Fintrax und ersetzen die alte AppImage-Datei durch die neueste.

Installation, Aktualisierung oder Deinstallation von Fintrax verschiebt oder löscht Ihre persönlichen Daten und Sicherungen nicht. Diese liegen getrennt von der App.

### Erster Start: persönliches Profil oder Demo-Profil

Wählen Sie beim ersten Start **Persönliches Profil erstellen**, um Fintrax für sich einzurichten. Wenn bereits ein persönliches Profil vorhanden ist, öffnet Fintrax dieses. Mit **Fintrax im Demomodus ausprobieren** erkunden Sie stattdessen fiktive Beispielkonten und -umsätze. Das Demo-Profil ist von Ihren persönlichen Daten getrennt; die Demo-Synchronisierung läuft lokal simuliert, ohne Bankkontakt und ohne Bankzugangsdaten. Sie können die Demo auch unter **Einstellungen → Demo-Profil** starten.

![Allgemeine Einstellungen im isolierten Demo-Profil mit sichtbarem Demo-Hinweis](images/de/01-first-launch.png)

## 2. Konten einrichten, Daten importieren und synchronisieren

Öffnen Sie **Bankkonten** und wählen Sie **Konto hinzufügen**. Für eine Online-Verbindung ergänzen Sie die Bankdaten und die von Ihrer Bank verlangte FinTS-Benutzerkennung. Eine gültige deutsche IBAN kann zur Suche der FinTS-Serveradresse dienen; prüfen oder ergänzen Sie die Adresse bei Bedarf. Ihr Bankpasswort oder Ihre PIN wird beim Synchronisieren abgefragt und von Fintrax nicht gespeichert. Tragen Sie es nicht in Notizen oder andere Felder ein.

Zum Import vorhandener Daten öffnen Sie **Einstellungen → Import und Export → Hibiscus-Daten importieren** und wählen ein Hibiscus-XML-Backup. Es kann Konten, Transaktionen, Kategorien und Regeln enthalten. Für die vollständige Kategoriehierarchie ist ein vollständiger Hibiscus-Kategorieexport erforderlich. Prüfen Sie die Importoptionen und das Ergebnis. Fintrax kann dort außerdem einen Fintrax-Regel-Export (`.zip` oder `.json`) importieren; diese Datei enthält Regeln und ist kein vollständiges Datenbackup.

Wählen Sie ein Konto und anschließend **Synchronisieren** oder wählen Sie **Alle synchronisieren** für geeignete Konten. Fintrax verbindet sich über FinTS und importiert die bei Ihrer Bank verfügbaren Transaktionen. Prüfen Sie anschließend das Konto und den Synchronisierungsbericht. Im Demomodus nutzt die Synchronisierung einen lokalen Simulator und fügt ausschließlich fiktive Umsätze hinzu.

![Fiktive Demo-Bankkonten mit Synchronisierungsaktionen](images/de/02-accounts-sync.png)

## 3. Transaktionen prüfen und organisieren

Öffnen Sie **Transaktionen**, um importierte und synchronisierte Einträge zu prüfen. Mit Konto-, Datums- und weiteren Filtern grenzen Sie die Liste ein. Wählen Sie die Kategorie oder Labels einer Transaktion, um sie zuzuweisen oder zu ändern. Unter **Kategorien & Labels** können Sie Kategorien und Labels verwalten.

Mit **Regeln** ordnen Sie Transaktionen anhand passender Details automatisch einer Kategorie und/oder Labels zu. Prüfen Sie Bedingungen und Aktionen vor dem Speichern. Beim Anwenden auf bestehende Transaktionen sehen Sie zuerst eine Vorschau der vorgeschlagenen Änderungen. Prüfen Sie diese, bevor Sie sie übernehmen. Neue Importe und Synchronisierungen wenden Regeln nicht automatisch an; nutzen Sie die Prüf- und Anwendefunktion, wenn Regeln sie organisieren sollen.

![Fiktive Transaktionen mit Kategorien und Labels](images/de/03-review-transactions.png)

## 4. Lokale Daten und Sicherungen schützen

Standardmäßig liegen die Datenbank unter `~/.fintrax/data`, Sicherungen unter `~/.fintrax/backups` und die Konfiguration unter `~/.fintrax/fintrax.properties`. Unter Windows steht `~` für Ihr Windows-Benutzerprofil. Unter **Einstellungen → Daten** oder **Einstellungen → Sicherungen** können Sie andere Speicherorte wählen; Änderungen werden nach einem Neustart von Fintrax wirksam. Im Demomodus wird der getrennte Ordner `~/.fintrax-demo` verwendet.

Fintrax pflegt eine fortlaufende Sicherungskopie und erstellt bei jedem Start einen vollständigen Snapshot. Die 30 neuesten abgeschlossenen Snapshots bleiben erhalten. Der Standard-Sicherungsordner liegt auf derselben Festplatte wie Ihre Datenbank. Wählen Sie zum Schutz vor einem Festplattenausfall ein anderes Laufwerk oder einen anderen Speicherort. Kopieren Sie aktive Speicherordner nicht, während Fintrax läuft.

Installation, Aktualisierung und Deinstallation der App löschen weder Datenbank noch Sicherungen.

### Daten aus einer vollständigen Sicherung wiederherstellen

Kann Fintrax Ihre Daten nicht öffnen, erscheint beim Start ein Fehlerdialog. Wählen Sie **Sicherung wiederherstellen...** und anschließend eine abgeschlossene vollständige Sicherung. Fintrax kopiert sie in einen separaten Ordner und überprüft die Kopie, bevor sie aktiviert wird. Die Erfolgsmeldung zeigt, wo der vorherige Datenspeicher und die fortlaufende Sicherungskopie aufbewahrt wurden.

Prüfen Sie Ihre wiederhergestellten Konten und Umsätze, bevor Sie eines der aufbewahrten Verzeichnisse löschen. Der vorherige Datenordner enthält den ursprünglichen Datenspeicher, den Fintrax nicht öffnen konnte; er bleibt zur Fehleranalyse erhalten und wird nach der Wiederherstellung nicht verwendet. Der archivierte kontinuierliche Spiegel kann Änderungen enthalten, die neuer als die gewählte Sicherung sind. Behalten Sie beide Ordner, bis Sie die wiederhergestellten Daten geprüft haben und nichts mehr aus den Archiven benötigen. Danach können Sie die in der Erfolgsmeldung angezeigten archivierten Ordner löschen. Löschen Sie niemals den aktiven Datenordner oder den aktuellen Ordner `continuous`, und kopieren oder ersetzen Sie den aktiven Datenspeicher nicht, während Fintrax läuft.

Werden keine Sicherungen angezeigt, wählen Sie **Sicherungsordner ändern...**, wählen Sie den Ordner mit Ihren Sicherungen, starten Sie Fintrax neu und versuchen Sie es erneut.

![Sicherungseinstellungen im fiktiven Demo-Profil](images/de/04-protect-data.png)
