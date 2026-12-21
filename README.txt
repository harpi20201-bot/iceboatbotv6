ICE BOAT BOT - mod Fabric (klient) na Minecraft 1.21.4

=== SPOSOB 1: .jar budowany na GitHubie (bez instalowania czegokolwiek) ===
1. Zaloz konto na github.com i utworz nowe repozytorium (Create new repository).
2. Rozpakuj ten zip. Wejdz do repo -> "uploading an existing file" i przeciagnij
   ZAWARTOSC folderu IceBoatBot (razem z ukrytym folderem .github), potem "Commit changes".
3. Zakladka "Actions" -> workflow "build" -> poczekaj ok. 3-5 min na zielony znaczek.
   (jesli nie ruszy sam: Run workflow)
4. Kliknij ukonczony przebieg -> na dole "Artifacts" -> IceBoatBot-1.21.4-jar -> pobierz zip,
   w srodku jest iceboatbot-1.0.0.jar.

=== SPOSOB 2: lokalnie ===
Java 21 + Gradle 8.12 zainstalowane, w folderze projektu:  gradle build
Plik: build/libs/iceboatbot-1.0.0.jar  (NIE ten z "-sources")

=== INSTALACJA W GRZE ===
Do folderu .minecraft/mods wrzuc:
  - iceboatbot-1.0.0.jar
  - Fabric API 0.119.4+1.21.4 (lub nowszy pod 1.21.4)
Uruchom profil Fabric Loader 1.21.4 (loader 0.16.10+).

=== GUI I KLAWISZE (zmienisz w Opcje > Sterowanie > Ice Boat Bot) ===
  Prawy Shift - otwiera GUI
  K           - start/stop bota
  J           - wymus start jazdy (gdy siedzisz w lodce)

=== USTAWIENIA JAZDY (plik .minecraft/config/iceboatbot.json, powstaje po pierwszym zapisie GUI) ===
  lookAhead  - ile blokow do przodu skanuje tor (domyslnie 40)
  clearance  - zapas po bokach lodki w blokach (0.85); wieksze = dalej od scian
  turnGain   - agresywnosc skrecania (0.2); maxYawRate - maks. obrot st./tick (6)
  leadGain   - wyprzedzenie skretu na lodzie (2.5)
  maxSpeed   - limit predkosci blok/tick (0 = bez limitu)
  debug      - true = na actionbarze pokazuje dane jazdy (do strojenia)
Przy kazdym skrecie lodka na lodzie sie slizga - jesli bot za pozno skreca, zwieksz leadGain
albo ustaw maxSpeed (np. 1.5); jesli lodka sie "trzesie" na prostej, zmniejsz turnGain.
