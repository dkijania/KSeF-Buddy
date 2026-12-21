#!/usr/bin/env python3
"""Zakłada w GitHub etykiety, kamienie milowe i issues z IMPLEMENTATION_PLAN.md.

Wymaga zalogowanego `gh` i włączonych Issues w repozytorium. Skrypt jest idempotentny:
pomija etykiety, kamienie milowe i issues (po tytule), które już istnieją.

Użycie: python3 docs/tracking/bootstrap_issues.py [owner/repo]
"""

import json
import subprocess
import sys

REPO = sys.argv[1] if len(sys.argv) > 1 else "dkijania/KSeF-Buddy"
PLAN = "Szczegóły i kryteria odbioru: `IMPLEMENTATION_PLAN.md`, sekcja „{}”."

LABELS = {
    "etap-0": ("0e8a16", "Etap 0 — bezpieczny punkt startowy"),
    "etap-1": ("1d76db", "Etap 1 — pierwszy APK demo"),
    "etap-2": ("5319e7", "Etap 2 — terminy i płatności z XML"),
    "etap-3": ("b60205", "Etap 3 — trwałe dane i prywatność"),
    "etap-4": ("d93f0b", "Etap 4 — synchronizacja z KSeF"),
    "etap-5": ("fbca04", "Etap 5 — przypomnienia na Androidzie"),
    "etap-6": ("0052cc", "Etap 6 — prywatne wydanie"),
    "bezpieczenstwo": ("e11d21", "Prywatność, sekrety, logi"),
    "decyzja": ("c5def5", "Wymaga lub zapisuje decyzję właściciela"),
    "test-na-telefonie": ("f9d0c4", "Wymaga potwierdzenia na fizycznym telefonie"),
    "blokada": ("000000", "Zablokowane przez zależność zewnętrzną"),
}

MILESTONES = [
    ("Etap 0 — bezpieczny punkt startowy", "Osobna tożsamość debug, release bez podpisu, bezpieczne logi."),
    ("Etap 1 — pierwszy APK demo", "Ścieżka od nowej faktury do wyciszenia alarmu na danych fikcyjnych."),
    ("Etap 2 — terminy i płatności z XML", "Parser FA(3) Platnosc i reguły klasyfikacji."),
    ("Etap 3 — trwałe dane i prywatność", "Room, szyfrowanie, backup, wylogowanie i usuwanie danych."),
    ("Etap 4 — synchronizacja z KSeF", "Logowanie, HWM, stronicowanie, kolejka XML, odporność."),
    ("Etap 5 — przypomnienia na Androidzie", "WorkManager, powiadomienia, ekran blokady."),
    ("Etap 6 — prywatne wydanie", "Niepodpisany release, instrukcja podpisu, aktualizacja A→B."),
]

# (etap, tytuł, treść, dodatkowe etykiety)
ISSUES = [
    # Etap 0
    (0, "Audyt środowiska i bazowy build/testy",
     "- [ ] Zainstalować Android SDK (compileSdk 37.2) w środowisku chmurowym\n"
     "- [ ] `./gradlew --version`, `projects`, lista zadań\n"
     "- [ ] Zapisać wynik bazowego `assembleDebug`, `allTests`, `spotlessCheck` (przed zmianami)\n"
     "- [ ] Oddzielić istniejące problemy od regresji; podać dokładny podzbiór testów, jeśli iOS niedostępny",
     []),
    (0, "applicationId Buddy i etykieta „KSeF Buddy”",
     "- [ ] applicationId zgodny z wpisem w Android Developer Console, z sufiksem `.debug` dla debug\n"
     "- [ ] Bez hurtowej zmiany namespace i pakietów Kotlin\n"
     "- [ ] Sprawdzić baseline profile, FileProvider (`${applicationId}.fileprovider`), testy\n"
     "- [ ] Etykieta aplikacji „KSeF Buddy”",
     ["decyzja"]),
    (0, "Release bez podpisu i bez fallbacku na klucz debug",
     "Dziś `androidApp/build.gradle.kts` przy braku klucza podpisuje release kluczem debug.\n\n"
     "- [ ] Debug: lokalny klucz debug\n"
     "- [ ] Release: niepodpisany, bez czytania właściwości prywatnego klucza",
     ["bezpieczenstwo"]),
    (0, "Wyłączyć logowanie nagłówków i treści HTTP",
     "`KsefHttpConfig.kt` ma `LogLevel.HEADERS`, więc nagłówek `Authorization` z tokenem trafia do logcat.\n\n"
     "- [ ] Brak logowania wrażliwych żądań i odpowiedzi, także w debug\n"
     "- [ ] Osobno sprawdzić logowanie błędów i wyjątków (bez treści odpowiedzi z danymi)",
     ["bezpieczenstwo"]),
    (0, "Wyłączyć kopię zapasową (allowBackup=false) już teraz",
     "Manifest ma `allowBackup=\"true\"`, a aplikacja już zapamiętuje dane logowania. Pełne reguły "
     "`dataExtractionRules` w etapie 3.",
     ["bezpieczenstwo"]),
    (0, "Licencja: nagłówki, NOTICE i informacja o forku",
     "- [ ] Zachować LICENSE i nagłówki „Copyright KG Soft” w plikach upstreamu\n"
     "- [ ] Zmienione pliki upstreamu oznaczone informacją o modyfikacji (Apache 2.0 §4b)\n"
     "- [ ] Nowe pliki z własnym nagłówkiem Apache 2.0\n"
     "- [ ] Spotless akceptuje oba nagłówki\n"
     "- [ ] NOTICE / README: fork Open KSeF, brak powiązania z MF i z autorem upstreamu",
     ["decyzja"]),
    (0, "Wąski interfejs odczytu dla ścieżki Buddy",
     "- [ ] Ekrany i workery Buddy widzą tylko interfejs odczytu faktur (RECEIVED / Subject2)\n"
     "- [ ] Brak wystawiania i wysyłki w ścieżce Buddy: nawigacja, linki, akcje\n"
     "- [ ] Bez masowego usuwania kodu upstreamu",
     []),
    # Etap 1
    (1, "Domena: sekcje, dni do terminu w Europe/Warsaw, decyzje lokalne",
     "- [ ] Klasyfikacja: Po terminie / Do zapłaty / Do sprawdzenia / Zapłacone\n"
     "- [ ] Dni kalendarzowe w Europe/Warsaw ze wstrzykniętego zegara (nie ms/24h)\n"
     "- [ ] Decyzja lokalna (zapłacono, cofnięcie, ręczny termin) oddzielona od danych z dokumentu\n"
     "- [ ] Testy: klasyfikacja, cofnięcie, duplikat importu, zmiana daty",
     []),
    (1, "Lista Buddy z sekcjami i licznikami",
     "- [ ] Baner „Dane przykładowe” w demo\n"
     "- [ ] Sekcje z licznikami, najpilniejsze na górze\n"
     "- [ ] Wiersz: wystawca, numer, kwota z walutą, termin, „za 3 dni” / „dzisiaj” / „2 dni po terminie”\n"
     "- [ ] Bez sumowania różnych walut",
     []),
    (1, "Szczegóły: źródło terminu, oznacz/cofnij, ręczny termin",
     "- [ ] Źródło terminu i statusu\n"
     "- [ ] „Oznacz jako zapłaconą”, „Cofnij oznaczenie”, „Ustaw termin przypomnienia”\n"
     "- [ ] Cofnięcie przywraca stan z dokumentu; ręczna data nie nadpisuje daty z XML",
     []),
    (1, "Źródło demo (tylko debug): fikcyjne faktury i symulacja importu",
     "- [ ] ≥6 dokumentów względem zegara: −2 dni, dziś, +3 dni, brak terminu, opłacony, korekta\n"
     "- [ ] „Symuluj nową fakturę” i powtórny import tego samego dokumentu\n"
     "- [ ] Podmiana przez Koin, kod w `androidApp/src/debug`, bez klienta sieciowego przy starcie demo",
     []),
    (1, "Debugowa notyfikacja „Sprawdź przypomnienie”",
     "- [ ] Reguły domeny dla wybranej faktury\n"
     "- [ ] Zgoda POST_NOTIFICATIONS; odmowa nie blokuje listy\n"
     "- [ ] Kliknięcie otwiera właściwe szczegóły\n"
     "- [ ] Oznaczenie zapłaty usuwa aktywny alert",
     []),
    (1, "Testy ViewModel i kontrola, że demo nie trafia do release",
     "- [ ] Testy VM listy i szczegółów\n"
     "- [ ] Weryfikacja: klasy demo i fikcyjne faktury nieobecne w release",
     []),
    (1, "Test właściciela na telefonie (demo)",
     "Zainstaluj debug APK, włącz demo, otwórz fakturę z terminem dziś, wywołaj test przypomnienia. "
     "Dotknij alertu, oznacz płatność, wróć na listę i powtórz import. Dokument zostaje w „Zapłaconych”, "
     "alert znika. Po cofnięciu wraca do właściwej sekcji. Całość działa w trybie samolotowym.",
     ["test-na-telefonie"]),
    # Etap 2
    (2, "Parser FA(3) Platnosc: wszystkie terminy i znaczniki zapłaty",
     "- [ ] Wszystkie `TerminPlatnosci` (Termin, TerminOpis), `Zaplacono`, `DataZaplaty`, `ZnacznikZaplatyCzesciowej`\n"
     "- [ ] Domyślna przestrzeń nazw i prefiksy\n"
     "- [ ] Limity rozmiaru, głębokości i czasu; bez DTD i zasobów zewnętrznych\n"
     "- [ ] Wspólny odczyt płatności, zgodność renderowania PDF",
     ["bezpieczenstwo"]),
    (2, "Reguły klasyfikacji i kolejność decyzji",
     "- [ ] Test parsera i test decyzji dla każdego wiersza tabeli\n"
     "- [ ] Kolejność: ręczne oznaczenie → spójność/rodzaj → pełna zapłata w XML → termin\n"
     "- [ ] Błąd pobrania/parsowania: „Czekam na dane” / „Ponów pobranie” / „Nieobsługiwany format”",
     []),
    (2, "Przypadki brzegowe dat i dokumentów",
     "- [ ] Rok przestępny, granica dnia, zmiana czasu, EUR, dwa terminy w odwrotnej kolejności, zły XML\n"
     "- [ ] Awaria jednego dokumentu nie zatrzymuje listy",
     []),
    # Etap 3
    (3, "Room: nowy schemat, migracja i test migracji",
     "- [ ] Profil, faktura i terminy, decyzja lokalna, stan synchronizacji, zdarzenia powiadomień\n"
     "- [ ] Migracja z v2, eksport schematu, test migracji, bez destrukcyjnej migracji\n"
     "- [ ] Import nigdy nie nadpisuje decyzji lokalnej",
     []),
    (3, "Szyfrowanie rekordów (Tink + Android Keystore)",
     "- [ ] Zaszyfrowany ładunek, jawne tylko losowe identyfikatory\n"
     "- [ ] Deduplikacja przez kluczowany indeks równości, bez jawnego NIP/numeru\n"
     "- [ ] Transakcyjny upsert",
     ["bezpieczenstwo"]),
    (3, "Bez trwałego XML/PDF, przegląd cache i plików tymczasowych", "", ["bezpieczenstwo"]),
    (3, "Backup i transfer urządzeń, brak danych w logach i podglądzie",
     "- [ ] `dataExtractionRules` i reguły starszego Androida\n"
     "- [ ] DataStore, preferencje, klucze\n"
     "- [ ] Logi, raporty awarii, linki, nazwy zadań, podgląd w ostatnich aplikacjach",
     ["bezpieczenstwo"]),
    (3, "Zablokuj / Wyloguj / Usuń dane firmy", "", ["bezpieczenstwo"]),
    (3, "Niedostępny klucz: stan wymagający działania",
     "Bez cichego kasowania bazy i bez przejścia na jawny zapis.", ["bezpieczenstwo"]),
    # Etap 4
    (4, "Logowanie tokenem KSeF (tylko odczyt) i dostawca poświadczeń", "", []),
    (4, "Sesja: jeden proces odświeżania, wygaśnięcie, cofnięcie uprawnień", "", []),
    (4, "Wybór trybu pracy w tle (automatyczny / z potwierdzeniem)", "", ["decyzja", "bezpieczenstwo"]),
    (4, "Synchronizacja metadanych: Subject2, PermanentStorage, HWM, stronicowanie",
     "- [ ] `hasMore`, `isTruncated`, maks. zakres dat, limity\n"
     "- [ ] Stała górna granica w jednym przebiegu, rekordy brzegowe\n"
     "- [ ] Kursor nigdy z zegara telefonu", []),
    (4, "Kolejka pobierania XML: tempo, 429 Retry-After, backoff, anulowanie", "", []),
    (4, "Pierwszy import bez alarmów i rozszerzanie historii", "", []),
    (4, "Testy odporności synchronizacji",
     "Pusta strona, duplikat na dwóch stronach, powtórka granicy, opóźniony zapis, obcięcie, przerwanie, "
     "401/403/429/5xx, brak internetu, zły XML, wylogowanie w trakcie.", []),
    # Etap 5
    (5, "WorkManager: okresowa synchronizacja", "", []),
    (5, "WorkManager: przypomnienia offline (7/3/1/0 dni i po terminie, od 09:00)", "", []),
    (5, "Deduplikacja monitów i alerty zbiorcze", "", []),
    (5, "Kanały powiadomień i zgoda POST_NOTIFICATIONS", "", []),
    (5, "Ekran blokady: ogólny tekst, niezmienny PendingIntent", "", ["bezpieczenstwo"]),
    (5, "Stan synchronizacji w UI i ostrzeżenie o nieaktualnych danych", "", []),
    (5, "Testy zegarem D−7…D+1 i test z oszczędzaniem baterii", "", ["test-na-telefonie"]),
    # Etap 6
    (6, "Kontrola przedwydaniowa i build z minifikacją", "", []),
    (6, "Niepodpisany assembleRelease i wersjonowanie", "", []),
    (6, "Instrukcja podpisu dla właściciela (zipalign, apksigner)", "", []),
    (6, "Aktualizacja A→B na telefonie bez utraty danych", "", ["test-na-telefonie"]),
    (6, "Limited Distribution i instrukcja dla użytkowniczki", "", ["decyzja"]),
    (6, "Warunki przekazania aplikacji użytkowniczce", "", ["test-na-telefonie"]),
]


def gh(*args, data=None):
    cmd = ["gh", "api", *args]
    if data is not None:
        cmd += ["--input", "-"]
    out = subprocess.run(
        cmd, input=json.dumps(data) if data is not None else None,
        capture_output=True, text=True, check=True,
    )
    return json.loads(out.stdout) if out.stdout.strip() else None


def get_all(path):
    items, page = [], 1
    while True:
        sep = "&" if "?" in path else "?"
        batch = gh(f"{path}{sep}per_page=100&page={page}")
        items += batch
        if len(batch) < 100:
            return items
        page += 1


def main():
    existing_labels = {l["name"] for l in get_all(f"repos/{REPO}/labels")}
    for name, (color, desc) in LABELS.items():
        if name not in existing_labels:
            gh(f"repos/{REPO}/labels", "-X", "POST",
               data={"name": name, "color": color, "description": desc})
            print("etykieta:", name)

    milestones = {m["title"]: m["number"] for m in get_all(f"repos/{REPO}/milestones?state=all")}
    for title, desc in MILESTONES:
        if title not in milestones:
            m = gh(f"repos/{REPO}/milestones", "-X", "POST",
                   data={"title": title, "description": desc})
            milestones[title] = m["number"]
            print("kamień milowy:", title)

    existing = {i["title"] for i in get_all(f"repos/{REPO}/issues?state=all")}
    for stage, title, body, extra in ISSUES:
        full_title = f"[Etap {stage}] {title}"
        if full_title in existing:
            continue
        ms_title = MILESTONES[stage][0]
        text = (body + "\n\n" if body else "") + PLAN.format(ms_title)
        issue = gh(f"repos/{REPO}/issues", "-X", "POST", data={
            "title": full_title,
            "body": text,
            "labels": [f"etap-{stage}", *extra],
            "milestone": milestones[ms_title],
        })
        print(f"#{issue['number']} {full_title}")


if __name__ == "__main__":
    main()
