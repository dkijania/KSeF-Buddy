# KSeF Buddy: wydanie prywatnego APK (dla właściciela)

Instrukcja dla osoby, która buduje, podpisuje i przekazuje aplikację. Claude przygotowuje kod i
niepodpisany APK. **Podpis wykonujesz wyłącznie Ty, na swoim komputerze.** Klucz `.p12` i jego hasło
nie trafiają do repozytorium, CI, czatu ani katalogu współdzielonego z agentem.

Plik `.p12` służy tylko do podpisania APK. Nie ma nic wspólnego z logowaniem do KSeF: tam używasz
tokenu, który wpisujesz na telefonie.

## 0. Jednorazowo: identyfikator aplikacji

W `androidApp/buddy-release.properties` wpisz `applicationId` dokładnie taki, jak w Android Developer
Console. Ten identyfikator musi być taki sam w każdym wydaniu: jego zmiana oznacza dla telefonu nową
aplikację bez danych. Do czasu zmiany skrypt kontrolny zgłasza błąd „identyfikator upstreamu”.

## 1. Numer wersji

W tym samym pliku zwiększ `versionCode` o 1 i ustaw czytelną `versionName` (np. `0.2.0`). Android
instaluje aktualizację na istniejącą aplikację tylko wtedy, gdy `versionCode` jest wyższy.

## 2. Testy i niepodpisany build

```bash
./gradlew allTests :androidApp:testDebugUnitTest :androidApp:lintDebug spotlessCheck
```

```bash
./gradlew :androidApp:assembleRelease
```

Wynik: `androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk`. Build jest
zminifikowany przez R8, nie zawiera lokalnego demo ani danych testowych i nie jest podpisany.

## 3. Kontrola przed podpisem

```bash
scripts/buddy-release-check.sh androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk
```

Skrypt sprawdza identyfikator (bez `.debug` i bez identyfikatora upstreamu), etykietę „KSeF Buddy”,
brak `debuggable` i `testOnly`, brak danych demo, minifikację, wyrównanie (także 16 KB dla bibliotek
natywnych) i brak podpisu. Wymaga `ANDROID_HOME` wskazującego Android SDK z build-tools.

## 4. Wyrównanie i podpis (na Twoim komputerze)

Narzędzia są w `$ANDROID_HOME/build-tools/<wersja>/`. Plik wyjściowy nazwij wersją.

```bash
zipalign -P 16 -f 4 androidApp-release-unsigned.apk buddy-aligned.apk
```

```bash
apksigner sign --ks /ścieżka/do/klucza.p12 --out ksef-buddy-0.2.0.apk buddy-aligned.apk
```

`apksigner` zapyta o hasło. **Nie podawaj hasła w poleceniu** (`--ks-pass pass:…`), bo trafi do
historii powłoki. Jeśli plik `.p12` ma kilka kluczy, dodaj `--ks-key-alias NAZWA`.

Zawsze najpierw `zipalign`, potem `apksigner`. Po podpisaniu nie zmieniaj pliku (żadnego `zipalign`,
kompresji ani edycji), bo podpis przestanie być ważny.

## 5. Kontrola podpisu

```bash
apksigner verify --verbose --print-certs ksef-buddy-0.2.0.apk
```

```bash
scripts/buddy-release-check.sh --signed ksef-buddy-0.2.0.apk
```

Porównaj wypisany **SHA-256 certyfikatu** z odciskiem zapisanym w Android Developer Console. Muszą
być identyczne. Przy aktualizacji porównaj też z poprzednim wydaniem:

```bash
scripts/buddy-release-check.sh --signed --previous ksef-buddy-0.1.0.apk ksef-buddy-0.2.0.apk
```

Skrypt potwierdzi ten sam `applicationId`, wyższy `versionCode` i ten sam klucz.

## 6. Test aktualizacji A→B na Twoim telefonie (przed przekazaniem)

Używaj konta TEST z danymi fikcyjnymi. Wersje debug („KSeF Buddy (debug)”) i release są osobnymi
aplikacjami. Testuj release.

1. Zainstaluj podpisaną wersję A. Zaloguj się do TEST, oznacz jedną fakturę jako zapłaconą, jedną
   zignoruj, dodaj notatkę i ręczny termin, zmień godzinę przypomnień.
2. **Nie odinstalowuj A.** Zainstaluj B (ten sam klucz, wyższy `versionCode`) na A.
3. Sprawdź, że po aktualizacji zostały: oznaczenia, notatka, ręczny termin, ustawienia przypomnień,
   imię i kolor. „O aplikacji” pokazuje nową wersję.
4. Sprawdź, że przypomnienie przychodzi raz (bez zdublowanych powiadomień).

Na emulatorze sprawdzono już mechanikę: A→B się instaluje, A na B jest odrzucane (obniżenie
wersji), B innym kluczem jest odrzucane, a po aktualizacji każde zadanie w tle występuje raz. Test na
telefonie nadal jest potrzebny.

## 7. Przekazanie

1. W Android Developer Console potwierdź, że telefon użytkowniczki jest przypisany w Limited
   Distribution.
2. Przekaż podpisany APK prywatnie, np. osobiście albo przez prywatny folder. Nie publikuj go
   w repozytorium ani w wydaniach GitHub.
3. Dołącz `docs/buddy/INSTRUKCJA.md`.

Workflow `android_release.yml` pochodzi z upstreamu i tworzy tagi oraz publikuje artefakty. Nie
używaj go do prywatnych wydań KSeF Buddy.
