# ANASKRZYNKA BOT 0.1 — test odczytu
Minecraft 1.21.4, Fabric, Java 21. Projekt nie był kompilowany w środowisku autora.

## GitHub
Rozpakuj ZIP. Utwórz repozytorium i umieść w jego głównym katalogu wszystkie pliki, w tym ukryty katalog `.github`. Najpewniejsza metoda to GitHub Desktop lub git. W Actions wybierz Build Fabric mod, uruchom workflow, pobierz artefakt anaskrzynka-bot. Rozpakuj artefakt i umieść zwykły JAR (nie sources) w mods wraz z Fabric API dla 1.21.4.

## Test
Wejdź na serwer, ręcznie wpisz /gift i kliknij skrzynkę. Mod odczytuje opis prezentów w oknie Gift - Odbiór i wypisuje lokalnie ID, nadawcę, nazwę oraz ilość albo kwotę. Wyniki są też w logs/latest.log. Nie klika, nie odbiera, nie realizuje czeków, nie łączy się z Supabase. Nie przesyłaj publicznie logów zawierających prywatne dane. Obsługa formatowania kwot i tytułów wymaga sprawdzenia na serwerze. Shulkery są tylko raportowane, nie odbierane. Przed automatyzacją sprawdź regulamin serwera i kwestie prawne.
