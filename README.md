# Sugar Client (Fabric, Minecraft 1.21.11) - Version 0.3.0

## Bauen ohne Programme auf dem PC (GitHub)
1. Kostenloses Konto auf github.com anlegen, neues Repository erstellen.
2. ZIP entpacken und den Inhalt hochladen ("uploading an existing file").
   Der Ordner .github muss dabei sein. Fehlt er: "Add file > Create new file",
   Name `.github/workflows/build.yml`, Inhalt aus der Datei hineinkopieren.
3. Reiter "Actions" > neuester Lauf > unten "sugar-mod" herunterladen.
   Bei rotem Kreuz: den roten Fehlertext kopieren und an Claude schicken.

## Installieren
1. Fabric Loader fuer 1.21.11 installieren (fabricmc.net).
2. Fabric API fuer 1.21.11 und `sugar-client-0.3.0.jar` in den Ordner `.minecraft/mods` legen.
3. Im Spiel die RECHTE UMSCHALTTASTE druecken (in den Steuerungen aenderbar).

## Chat anpassen
In `.minecraft/config/sugarclient.json`:
- `clanCommand`: Befehl fuer den Clan-Chat ohne / (Standard: cc, noch nicht geprueft)
- `clanRegex`: Erkennung der Clan-Nachrichten (noch nicht geprueft)

## Clan-Liste
/clan oeffnen und einen Clan anklicken. Die Mod speichert, was sie lesen kann.
Bleibt "Members" leer, schick Claude die Datei `.minecraft/config/sugar-scan.txt`
(beim NoRisk Launcher im config-Ordner des Profils).
