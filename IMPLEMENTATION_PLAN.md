# KSeF Buddy — plan wdrożenia dla Claude Code

**Repozytorium** [dkijania/KSeF-Buddy](https://github.com/dkijania/KSeF-Buddy) · **Platforma** Android · **Język aplikacji** polski  
**Punkt odniesienia** [ecc0a0c](https://github.com/dkijania/KSeF-Buddy/tree/ecc0a0cfc50b8848f53a97c776410de82685d007) · Plan z 21 grudnia 2026 r.

> **Śledzenie postępu:** każdy punkt planu ma swoje issue na GitHubie, pogrupowane w kamienie milowe
> „Etap N”. Stan faktyczny prac jest w issues, nie w tym pliku. Zasady pracy z issues opisuje
> sekcja „Śledzenie projektu” w `CLAUDE.md`.

## Polecenie startowe

> Przeczytaj istniejący CLAUDE.md, ten plan i instrukcje repozytorium. Porównaj stan bieżącej gałęzi z mapą kodu poniżej. Wykonaj etapy 0 i 1, włącznie z implementacją, uruchomieniem dostępnych testów i zbudowaniem debug APK. Pracuj lokalnie, na fikcyjnych danych, bez dostępu do produkcji i prywatnych kluczy. Na końcu podaj ścieżkę do APK, instrukcję testu na telefonie, wyniki i pozostałe blokery. Nie publikuj zmian. Zatrzymaj się po pierwszej działającej wersji demonstracyjnej.

Kolejne sesje można uruchamiać poleceniem „Wykonaj etap N z IMPLEMENTATION_PLAN.md zgodnie z kryteriami odbioru”. Przed wznowieniem sprawdź, co faktycznie zostało zaimplementowane. Kolejność etapów odzwierciedla zależności.

## Co ma dostać użytkowniczka

Po jednorazowym podłączeniu firmy aplikacja sama sprawdza faktury zakupowe. Użytkowniczka widzi, co wymaga uwagi, może sprawdzić źródło terminu i jednym kliknięciem oznaczyć dokument jako zapłacony. Po zapłacie przypomnienia znikają. Wszystkie funkcje są dostępne bez abonamentu. Telefon komunikuje się bezpośrednio z KSeF. Nie budujemy własnego serwera.

**Ważna granica funkcjonalności.** Dane z faktury mówią, co wystawca zadeklarował w dokumencie. Aplikacja nie widzi późniejszych przelewów. Brak potwierdzenia oznacza „do sprawdzenia”, a nie pewny dług. „Oznacz jako zapłaconą” zapisuje decyzję lokalnie. Nie wykonuje przelewu ani nie zmienia faktury w KSeF.

**Zakres pierwszego wydania**

- Jedna aktywna firma na instalację. Wyłącznie faktury otrzymane w roli nabywcy. Lista offline, szczegóły, terminy, statusy, synchronizacja ręczna i okresowa, powiadomienia lokalne.
- Osobne dane na każdym telefonie. Oznaczenie zapłaty na urządzeniu testowym nie zmienia statusu na telefonie użytkowniczki. Przed usunięciem danych wyjaśnij, że ponowny import nie odtworzy ręcznych decyzji.
- Poza zakresem pozostają wystawianie i wysyłka, integracja bankowa, chmura, konta rodzinne, web, nowe funkcje iOS i desktop, reklamy, analityka oraz automatyczne aktualizacje APK. Zachowaj możliwość kompilacji pozostałych platform.
- Zbierz ustawienia w jednym miejscu. Proponuję historię 30 dni, kontrolę mniej więcej co godzinę i przypomnienia od 09:00 czasu polskiego na 7, 3 i 1 dzień przed terminem, w terminie i raz dziennie po nim. To założenia projektowe. Nie traktuj ich jako wymagań MF.

## Mapa istniejącego kodu

Sprawdź różnice względem wskazanego commitu. Ścieżki bez prefiksu modułu są względem `shared/src/commonMain/kotlin/com/kgurgul/openksef/`. Wykorzystaj istniejące KMP, Compose, Koin, Room, Ktor, modele pieniędzy i testy. Nie generuj nowego projektu.

| Miejsce | Co istnieje i jak to wykorzystać |
| --- | --- |
| `CLAUDE.md` | Zachowaj instrukcje. Stosuj 4 spacje, pojedynczy UiState, StateFlow, zdarzenia przez Channel, Navigation 3 i testy domeny oraz ViewModel. |
| `androidApp/build.gradle.kts` | ID upstreamu, sufiks `.debug`, VERSION_CODE i VERSION_NAME. Konfiguracja release może sięgnąć po klucz debug. Usuń ten fallback przed przygotowaniem APK do dystrybucji. |
| `androidApp/src/main/AndroidManifest.xml` | Włączony backup. Zmień reguły przed zapisaniem danych firmy. Dodaj zgodę na notyfikacje. |
| `ui/invoices/InvoiceListViewModel.kt`, `data/repository/KsefRepository.kt` | Domyślnie ISSUED. W ścieżce Buddy jawnie używaj RECEIVED, czyli Subject2. Obecne getInvoices używa daty Invoicing. Nie używaj filtra widoku jako kursora synchronizacji. |
| `data/remote/model/ApiModels.kt` | Istnieją pola permanentStorageDate, permanentStorageHwmDate, restrictToPermanentStorageHwmDate i isTruncated. Zachowaj je w nowej ścieżce synchronizacji. |
| `domain/pdf/InvoiceXmlParser.kt`, `InvoiceDocument.kt` w tym samym katalogu | parsePayment odczytuje pierwszy termin i Zaplacono. Wydziel wspólne odczytywanie danych płatności i zachowaj zgodność renderowania PDF. |
| `data/local/db/AppDatabase.kt` | Room w wersji 2 zawiera szablony i konfigurację sprzedawcy. Dodaj migrację z aktualnej wersji, test migracji i eksport schematu zgodnie z projektem. |
| `ui/login/LoginViewModel.kt`, `data/local/TokenStore.kt`, `data/SessionHolder.kt` | Są już sesje, środowiska, zapamiętywanie danych i biometria. Sprawdź androidowy AndroidSecureTokenStorage oraz sposób odtworzenia sesji po zabiciu procesu. |
| `data/remote/KsefHttpConfig.kt` | Ustawione logowanie HEADERS. Wyłącz logowanie wrażliwych żądań i odpowiedzi, także w debug. Sprawdź oddzielnie błędy i wyjątki. |
| `.github/workflows/android_release.yml` | Upstream przewiduje publikację artefaktów. Nie uruchamiaj go, nie twórz tagów ani sekretów CI. |

## Etap 0 — bezpieczny punkt startowy

- [ ] Sprawdź `git status --short`, HEAD, instrukcje, wersje JDK i Android SDK, Gradle Wrapper, moduły i dostępne zadania. Zachowaj zmiany właściciela. Nie resetuj gałęzi ani nie odczytuj zawartości prywatnych plików konfiguracyjnych.
- [ ] Zapisz wynik bazowego builda i testów. Oddziel istniejące problemy od regresji. Przy braku SDK nadal wykonaj możliwe testy i podaj konkretną brakującą zależność.
- [ ] Ustal Android applicationId. Robocza propozycja `pl.kijania.ksefbuddy` wymaga porównania z wpisem w Android Developer Console przed wydaniem. Jeśli zarejestrowano inny identyfikator, dopasuj się do wpisu. Zachowaj `.debug`. Nie zmieniaj hurtowo namespace ani pakietów Kotlin. Sprawdź testy, baseline profile, dostawców plików i etykietę „KSeF Buddy”.
- [ ] Oddziel debug od release. Użyj lokalnego klucza debug SDK dla testów. Release ma powstawać bez podpisu i bez czytania właściwości prywatnego klucza. Zachowaj licencję i informacje o autorach. Oznacz zmienione pliki zgodnie z licencją projektu.
- [ ] Zablokuj w ścieżkach Buddy wystawianie i wysyłkę również przez nawigację, linki oraz akcje. Udostępnij ekranom i workerom wąski interfejs odczytu. Nie usuwaj masowo kodu upstreamu.

Przykładowe polecenia w środowisku Unix lub WSL, po potwierdzeniu nazw zadań. Windows może używać gradlew.bat.

```bash
./gradlew --version
./gradlew projects
./gradlew :shared:tasks --all
./gradlew :androidApp:assembleDebug
./gradlew allTests
./gradlew spotlessCheck
```

**Odbiór.** Aplikacja debug ma osobną tożsamość. Do jej kompilacji nie są potrzebne żadne dane użytkownika. Jeśli pełne allTests wymaga niedostępnej platformy, wykonaj działający podzbiór i podaj jego dokładną nazwę.

## Etap 1 — pierwszy APK do sprawdzenia na telefonie

Cel tej sesji to działająca ścieżka od nowej faktury do wyciszenia alarmu. Dodaj tryb demonstracyjny dostępny wyłącznie w debug. Zastosuj tę samą domenę, obliczenia dat i widoki co w wersji docelowej. Podmień źródło faktur przez DI. W demo wystarczy pamięć procesu. Nie uruchamiaj prawdziwego klienta sieciowego przy starcie demo.

- [ ] Na górze ekranu pokaż „Dane przykładowe”. Pod spodem sekcje „Po terminie”, „Do zapłaty”, „Do sprawdzenia” i „Zapłacone” z licznikami. Najpilniejsze dokumenty umieść na górze. Na wierszu wyświetl wystawcę, numer, kwotę z walutą, termin i opis „za 3 dni”, „dzisiaj” albo „2 dni po terminie”. Nie sumuj kwot różnych walut.
- [ ] Szczegóły mają pokazywać źródło terminu i statusu. Dodaj „Oznacz jako zapłaconą”, „Cofnij oznaczenie” i „Ustaw termin przypomnienia”. Cofnięcie przywraca stan wynikający z dokumentu. Zmiana daty przypomnienia nie nadpisuje daty z XML.
- [ ] Przygotuj co najmniej sześć fikcyjnych dokumentów względem wstrzykniętego zegara. Uwzględnij termin sprzed dwóch dni, termin na dziś, termin za trzy dni, brak terminu, dokument opłacony oraz korektę. Dzień ustalaj według czasu w Warszawie. Dodaj przycisk „Symuluj nową fakturę” i możliwość powtórzenia importu tego samego dokumentu.
- [ ] Dodaj debugową akcję „Sprawdź przypomnienie” korzystającą z reguł domeny dla wybranej faktury. Pokaż prawdziwą lokalną notyfikację dla dokumentu z terminem dziś po uzyskaniu zgody. Kliknięcie prowadzi do właściwych szczegółów. Oznaczenie zapłaty usuwa aktywny alert. Odmowa zgody nie blokuje listy.
- [ ] Dodaj testy klasyfikacji, cofnięcia, duplikatu, zmiany daty i ViewModel. Sprawdź, że funkcje demo i sztuczne faktury nie trafią do release.

**Test właściciela na telefonie.** Zainstaluj debug APK, włącz demo, otwórz fakturę z terminem dziś i wywołaj test przypomnienia. Dotknij alertu, oznacz płatność, wróć na listę i powtórz import. Dokument zostaje w „Zapłaconych”, alert znika. Po cofnięciu dokument wraca do właściwej sekcji. W trybie samolotowym cała ścieżka działa.

**Koniec pierwszej sesji.** Zwróć faktyczną ścieżkę wygenerowanego APK. Nie deklaruj testu na urządzeniu, jeśli wykonano tylko kompilację lub testy jednostkowe.

## Etap 1b — przypomnienia, kalendarz i powitanie (dodane przez właściciela)

Dodane 21.12.2026 po pierwszym demo. Przypomnienia są główną funkcją aplikacji. Interpretacja i
otwarte pytania: issue z etykietą `decyzja` w kamieniu milowym „Etap 1b” (#44).

- Ustawienia przypomnień: godzina (domyślnie 09:00), dni przed terminem, dzień terminu, częstotliwość
  po terminie, faktury do sprawdzenia, główny wyłącznik; podgląd najbliższych przypomnień (#45).
- Pojedyncza faktura: własne przypomnienia z datą i godziną, wyłączenie automatycznych tylko dla niej
  (#46).
- Widok kalendarza: tydzień / 2 tygodnie / miesiąc, terminy i przypomnienia w dniach, na górze
  nieopłacone poza widokiem (#47).
- Ekran powitalny „KSeF Buddy” (#48) i przewodnik po tokenie z zaleceniem uprawnienia tylko do
  przeglądania faktur (#49).

Kryterium: testy domeny i VM; test właściciela na telefonie (#50). Dostarczanie przypomnień w tle o
wybranej godzinie należy do etapu 5 i wymaga trwałego zapisu z etapu 3.

## Etap 2 — terminy i stan płatności z prawdziwej struktury XML

Rozszerz parser na podstawie oficjalnego FA(3). Testuj na syntetycznych XML zgodnych ze schemą, w tym z domyślną przestrzenią nazw i prefiksami. Zachowaj testy dotychczasowego PDF. Nie wyciągaj danych z wizualizacji PDF ani za pomocą wyrażeń regularnych. Ogranicz rozmiar, głębokość i czas parsowania. Nie obsługuj DTD ani odwołań do zewnętrznych zasobów.

### Reguły klasyfikacji

Przetwarzaj węzeł `Fa/Platnosc`. Odczytaj **wszystkie** wystąpienia `TerminPlatnosci`. Rozdziel datę wystawienia, termin płatności, datę rzeczywistej zapłaty podaną na fakturze i czas oznaczenia przez użytkownika.

| Dane lub zdarzenie | Jak reaguje aplikacja |
| --- | --- |
| Jedna poprawna data `TerminPlatnosci/Termin` dla zwykłej faktury bez informacji o pełnej zapłacie | Ustaw termin jako LocalDate i włącz harmonogram. Pokaż „Brak potwierdzenia zapłaty”. |
| Brak daty, sam `TerminOpis`, błędna data albo kilka różnych terminów | Pokaż wszystkie dostępne daty i opisy w „Do sprawdzenia”. Pozwól wybrać jeden lokalny termin przypomnienia. Nie zakładaj automatycznie 14 dni ani pierwszej raty. |
| `Zaplacono=1` lub `ZnacznikZaplatyCzesciowej=2` przy spójnych danych | „Zapłacono według faktury”. Zapisz dostępne daty oraz źródło. Nie wysyłaj monitów o płatność. |
| `ZnacznikZaplatyCzesciowej=1` | „Częściowo zapłacona”. Przy jednoznacznym terminie przypominaj o sprawdzeniu pozostałej kwoty. Nie przedstawiaj całego brutto jako salda. |
| Korekta, zaliczka lub rozliczenie o niejasnym saldzie, kwota niedodatnia, sprzeczne znaczniki, nieobsługiwany format | „Do sprawdzenia”. Nie twórz automatycznie nowego długu, nie zamykaj pierwotnej faktury. Przy jednoznacznym powiązaniu pokaż odnośnik do dokumentu. |
| Błąd pobierania lub parsowania | Zachowaj metadane. Rozróżnij „Czekam na dane”, „Ponów pobranie” i „Nieobsługiwany format”. Brak XML nie jest równoznaczny z brakiem terminu. |

**Kolejność decyzji.** Ręczne oznaczenie wyłącza przypomnienia. Potem sprawdź spójność i rodzaj dokumentu, następnie pełną zapłatę w XML, na końcu termin. Przy ręcznie wybranej dacie pokazuj obie wartości. Dla dokumentów niejednoznacznych użytkownik może włączyć przypomnienie „Sprawdź dokument”. Nie opisuj go jako zaległości. Dla dokumentu opłaconego według XML cofnięcie lokalnego oznaczenia nie uruchamia alertów.

**Odbiór.** Dla każdego wiersza tabeli istnieje test parsera i test decyzji. Dodatkowo pokryj rok przestępny, granicę dnia, zmianę czasu, fakturę w EUR, dwa terminy w odwrotnej kolejności i niepoprawny XML. Awaria jednego dokumentu nie zatrzymuje listy.

## Etap 3 — trwałe dane, prywatność i obsługa offline

Użyj istniejącego Room i interfejsów repozytorium. Dla małej lokalnej bazy rozsądnym wariantem jest zaszyfrowany ładunek rekordu i jawne wyłącznie losowe identyfikatory techniczne. Odszyfruj potrzebne rekordy w pamięci, a następnie sortuj i filtruj. Alternatywny sterownik szyfrowanej bazy wymaga potwierdzenia zgodności z aktualnym Room KMP. Unikaj dwóch równoległych mechanizmów magazynowania tych samych faktur.

| Dane logiczne | Zawartość i zasada zapisu |
| --- | --- |
| Profil firmy | Losowy identyfikator, środowisko, kontekst firmy, ustawienia i tryb pracy w tle. Separuj TEST, DEMO i PRODUCTION. |
| Faktura i terminy | Unikalność logiczna według środowiska, firmy i numeru KSeF. Zapisz niezbędne dane listy, rodzaj, terminy, źródło statusu, wersję parsera i stan pobierania. |
| Decyzja lokalna | Osobny zapis pod kluczem faktury. Oznaczenie zapłaty, czas oznaczenia, opcjonalna rzeczywista data zapłaty, ręczny termin. Import nigdy nie aktualizuje tych wartości. |
| Stan synchronizacji | Profil, rola, granica HWM, stan pierwszego importu, ostatnia próba, ostatni sukces, kolejka dokumentów oczekujących na XML. |
| Powiadomienia | Logiczny klucz zdarzenia, stabilny identyfikator Androida, dzień lokalny, stan wysyłki i ewentualne anulowanie. Bez danych faktury w WorkManager Data. |

- [ ] Wykorzystaj sprawdzone biblioteki szyfrujące i ochronę klucza przez Android Keystore. Zapewnij transakcyjny upsert i deduplikację bez jawnego NIP ani numeru faktury w indeksach. Przy zaszyfrowanym ładunku można użyć lokalnego kluczowanego indeksu równości. Nie twórz własnych algorytmów kryptograficznych.
- [ ] Nie przechowuj surowego XML ani PDF na stałe, jeśli do działania wystarczają wybrane pola. Ponowne otwarcie pełnej wizualizacji może wymagać internetu. Sprawdź pamięć podręczną, pliki tymczasowe i eksport. Nie wysyłaj XML do zewnętrznych konwerterów ani zdalnych stron.
- [ ] Ustaw `allowBackup=false` i odpowiednie wykluczenia w `dataExtractionRules` oraz regułach starszego Androida dla backupu i transferu urządzeń. Sprawdź również DataStore, preferencje i klucze. Nie umieszczaj danych w logach, raportach awarii, adresach linków, nazwach zadań czy podglądzie aplikacji.
- [ ] Rozdziel „Zablokuj”, „Wyloguj” i „Usuń dane firmy”. Blokada ukrywa UI. Wylogowanie zatrzymuje pracę w tle, usuwa dane uwierzytelniające i aktywne alerty. Ponownie udostępnij historię wyłącznie po poprawnym uwierzytelnieniu w tym samym profilu. Usunięcie danych po potwierdzeniu czyści też kolejki, pliki, bazę profilu i powiązane klucze.
- [ ] Przy niedostępnym kluczu wyświetl stan wymagający działania. Nie usuwaj po cichu bazy i nie przechodź na jawny zapis. Nie używaj destrukcyjnej migracji.

**Odbiór.** Statusy i ręczny termin przetrwają restart procesu, ponowny import i migrację. Zmiana firmy lub środowiska nie ujawnia innych dokumentów. Test na fikcyjnych danych potwierdza brak jawnych danych faktury w plikach aplikacji i logach.

## Etap 4 — połączenie z KSeF i synchronizacja odporna na przerwanie

Najpierw wykonaj testy z podstawionymi odpowiedziami Ktor. Następnie udostępnij tryb TEST z syntetycznymi danymi. DEMO KSeF to zewnętrzne środowisko MF, odrębne od lokalnego trybu demonstracyjnego. Nie wysyłaj prawdziwych danych firmy do środowisk testowych.

### Sesja i uprawnienia

- [ ] Użyj istniejącego logowania tokenem, po sprawdzeniu bieżącego kontraktu API i dostępności tej metody dla wybranego środowiska. Wymagaj wyłącznie dostępu do odczytu faktur. Oddziel dostawcę poświadczeń od logiki synchronizacji, aby w przyszłości dało się dodać certyfikat uwierzytelniający KSeF typu 1.
- [ ] Nie myl długoterminowego tokenu KSeF z accessToken i refreshToken sesji. Obsłuż odświeżenie, pojedynczą ponowną autoryzację, wygaśnięcie i cofnięcie uprawnień. Zapewnij jeden proces odświeżania sesji. Przy trwałym błędzie wstrzymaj synchronizację i poproś o ponowne połączenie.
- [ ] Daj użytkowniczce świadomy wybór trybu. W trybie automatycznym po pierwszym odblokowaniu urządzenia praca w tle ma dostęp do chronionego materiału potrzebnego do synchronizacji. Biometria może niezależnie blokować interfejs. W trybie wymagającym potwierdzenia każdego dostępu do klucza odświeżaj dane po odblokowaniu aplikacji. Jeśli blokada obejmuje również bazę, wyjaśnij ograniczenie przypomnień offline. Nigdy nie omijaj ustawionej ochrony.
- [ ] Dane uwierzytelniające wprowadza właściciel wyłącznie na urządzeniu. Plik .p12 do podpisywania APK nie bierze udziału w logowaniu KSeF.

### Algorytm pobierania

1. Uruchom jedną synchronizację dla aktywnego profilu, wspólną dla odświeżania ręcznego i automatycznego. Sprawdź generację profilu przed każdym zapisem i alertem. Stary worker nie może przywrócić danych po wylogowaniu.
2. Pierwszy import pobiera domyślnie ostatnie 30 dni według trwałego zapisu. Pokaż zakres i opcję rozszerzenia historii. Starsze zaległości mogą być poza zakresem. Dla kolejnych przebiegów zacznij od ostatniej kompletnej granicy z uwzględnieniem powtarzających się rekordów brzegowych.
3. Dla niewielkiej liczby faktur użyj zapytania o metadane `POST /invoices/query/metadata` z `Subject2`, `PermanentStorage`, sortowaniem rosnącym i ograniczeniem do HWM zgodnie z bieżącym OpenAPI. HWM oznacza granicę kompletności danych potwierdzoną przez KSeF. Zachowaj pełną precyzję czasu i ustal stałą górną granicę dla kolejnych stron jednego przebiegu.
4. Obsłuż `hasMore`, `isTruncated`, maksymalny zakres dat i limity API. Przy obcięciu zawęź okno zgodnie z kontraktem i zacznij stronicowanie tego okna od nowa. Obsłuż wiele dokumentów z tym samym czasem. Gdy nie da się wykazać kompletności lub brakuje postępu, zachowaj poprzedni kursor i zgłoś błąd. Nigdy nie przesuwaj go na zegar telefonu.
5. Zapisz metadane i trwałe zadania pobrania brakujących XML w jednej transakcji. Po przetworzeniu wszystkich stron przesuń kursor najwyżej do potwierdzonej i pokrytej granicy. Jeśli XML jeszcze czeka, pokaż liczbę brakujących terminów. Po przerwaniu procesu ponów kolejkę niezależnie od kursora metadanych.
6. Pobieraj XML przez istniejące `getInvoice(ksefNumber)` z ograniczeniem tempa. Dla 429 respektuj Retry-After, dla problemów sieciowych i 5xx stosuj narastający odstęp. Nie ponawiaj bez końca 403 ani błędnego dokumentu. Propaguj anulowanie korutyny. Zachowaj lokalną listę oraz działanie przypomnień podczas awarii sieci.
7. Pierwszy import i ręczne rozszerzenie historii wykonaj bez alarmów o nowych fakturach. Oznacz źródło importu trwale, również przy wznowieniu. Pokaż podsumowanie i pozwól przejrzeć starsze dokumenty przed włączeniem monitów. Kolejny import tworzy zdarzenie wyłącznie dla nowego numeru w danym profilu.

**Odbiór.** Testy obejmują pustą stronę, dwie strony z duplikatem, powtórkę granicy, opóźniony zapis, obcięcie, przerwanie między stronami i po zapisie metadanych, 401/403/429/5xx, brak internetu, zły XML oraz wylogowanie podczas pobierania. Po wznowieniu nie ma brakujących dokumentów ani podwójnych alertów. Widok rozróżnia czas ostatniego sukcesu i czas ostatniej próby.

## Etap 5 — automatyczne przypomnienia na Androidzie

Rozdziel dwa unikalne zadania okresowe WorkManager. Rejestruj je idempotentnie. Nie wymagaj stale otwartego ekranu, usługi pierwszoplanowej ani uprawnienia do dokładnych alarmów.

- [ ] **Synchronizacja** wymaga sieci. Domyślnie co około godzinę oraz na żądanie. Po imporcie aktualizuje listę i zgłasza nowe dokumenty. Przy kilku fakturach wystarczy jedno zbiorcze powiadomienie.
- [ ] **Przypomnienia** nie wymagają sieci. Sprawdzaj je okresowo oraz po uruchomieniu, odblokowaniu, zmianie terminu i imporcie. Obliczaj różnicę między datami kalendarzowymi w Europe/Warsaw. Po 09:00 wybierz dokumenty z 7, 3, 1 lub 0 dni do terminu i wszystkie po terminie. Nie licz dni przez dzielenie milisekund przez 24 godziny.
- [ ] Dla jednego dokumentu najwyżej jeden monit o płatność w danym dniu. Po kilku dniach przerwy wyślij bieżące podsumowanie, bez serii zaległych alarmów. Gdy nowa faktura od razu wymaga uwagi, połącz komunikaty. Dla wielu pozycji użyj zbiorczego alertu z wejściem na filtrowaną listę.
- [ ] Przed wysłaniem ponownie sprawdź profil, stan zapłaty, zgodę i wyciszenie. Zapisuj zdarzenia z unikalnym kluczem i ponawiaj z tym samym identyfikatorem powiadomienia, aby ograniczyć duplikaty po awarii. Użyj onlyAlertOnce przy aktualizacji. Zapłata, zmiana terminu i wylogowanie od razu anulują lub aktualizują aktywne alerty.
- [ ] Dodaj kanały „Nowe faktury”, „Terminy płatności” i „Problemy z połączeniem”. Na Androidzie 13+ poproś o POST_NOTIFICATIONS po wyjaśnieniu korzyści. Przy odmowie lub wyłączonym kanale pokaż komunikat i skrót do ustawień. Nie zapisuj zablokowanego alertu jako doręczonego.
- [ ] Zablokowany ekran ma pokazywać ogólny tekst np. „Masz faktury do sprawdzenia”. Bez kwot, nazw, NIP i numerów. Kliknięcie prowadzi po odblokowaniu do właściwego widoku. Użyj niezmiennego PendingIntent i sprawdź uprawnienie do profilu. Oznaczenie zapłaty dostępne tylko wewnątrz aplikacji.
- [ ] Pokaż stan „Ostatnia synchronizacja”, „Oczekujące dokumenty” i ostrzeżenie o nieaktualnych danych. Android może opóźniać zadania. Po wymuszonym zatrzymaniu aplikacji poinformuj przy następnym otwarciu, kiedy nastąpiło ostatnie odświeżenie. Nie obiecuj doręczenia o konkretnej minucie.

**Odbiór.** Przetestuj zegarem testowym D−7, D−3, D−1, D, D+1 oraz dzień bez alertu, gdzie D to termin faktury. Sprawdź wielokrotne uruchomienie tego samego dnia, zakaz powiadomień, start po restarcie i odblokowaniu telefonu, wygasłą sesję, brak sieci oraz zamknięcie aplikacji z ekranu ostatnich zadań. Uwzględnij test z włączonym oszczędzaniem baterii na fizycznym urządzeniu.

## Etap 6 — prywatne wydanie i aktualizacja APK

**Granica odpowiedzialności.** Claude przygotowuje i testuje kod, buduje niepodpisany release oraz spisuje kroki. Właściciel sam podpisuje APK poza środowiskiem agenta. Nie szukaj pliku .p12, nie żądaj hasła, tokenu, certyfikatu firmy ani dostępu do konsoli. Nie kopiuj klucza do repozytorium, katalogu współdzielonego z agentem, logów, CI ani rozmowy.

- [ ] Przed wydaniem sprawdź applicationId, brak sufiksu debug, brak lokalnego demo i testowych danych, wyłączone wrażliwe logi, nazwę oraz właściwy wariant. Przetestuj build z minifikacją. Środowisko produkcyjne wymaga świadomego wyboru osoby konfigurującej aplikację.
- [ ] Uruchom testy i `./gradlew :androidApp:assembleRelease`. Wskaż faktyczną ścieżkę niepodpisanego APK. Sprawdź, że nie ma podpisu debug. Przy każdej aktualizacji zwiększ VERSION_CODE i przypisz czytelne VERSION_NAME.
- [ ] W instrukcji dla właściciela opisz sprawdzenie wyrównania przez zipalign przed podpisaniem, lokalny podpis narzędziem apksigner z interaktywnym hasłem i kontrolę `apksigner verify --verbose --print-certs`. Porównaj SHA-256 certyfikatu podpisu z wpisem w konsoli. Po podpisaniu nie modyfikuj APK.
- [ ] Na telefonie właściciela sprawdź instalację podpisanej wersji A i aktualizację do wersji B z tym samym applicationId i kluczem oraz wyższym versionCode. Użyj danych testowych. Nie odinstalowuj A. Sprawdź zachowanie ręcznych statusów, dat, ustawień i brak zdublowanych zadań w tle. Debug i release są oddzielnymi instalacjami.
- [ ] Po pomyślnym teście właściciel potwierdza w Android Developer Console przypisanie docelowego urządzenia w Limited Distribution i przekazuje podpisany APK prywatnie. Przygotuj krótką polską instrukcję instalacji, włączenia powiadomień, podłączenia firmy, sprawdzenia synchronizacji oraz aktualizacji bez kasowania danych. Nie publikuj APK automatycznie.

### Warunki przekazania aplikacji użytkowniczce

- [ ] Próbna faktura zakupowa pojawia się raz, a ponowne pobranie nie odwraca oznaczenia zapłaty.
- [ ] Zapisany termin uruchamia lokalny monit bez sieci. Na ekranie blokady nie widać danych firmy.
- [ ] Brak terminu, raty, korekty i zapłata częściowa mają czytelne opisy oraz bezpieczną ścieżkę ręcznej decyzji.
- [ ] Użytkowniczka potrafi odróżnić brak nowych dokumentów od awarii synchronizacji i wie, że sama potwierdza przelew.
- [ ] Na fizycznym telefonie potwierdzono poprawne powiadomienia w tle oraz aktualizację bez utraty danych. Nieprzeprowadzone testy oznacz jako oczekujące.

## Raport Claude Code po każdym etapie

Wymień zmienione pliki i zachowanie widoczne na telefonie. Podaj wykonane komendy z wynikami, pominięte testy i przyczynę, ścieżkę do artefaktu, jeśli powstał, oraz najkrótszy test ręczny. Odznaczaj tylko sprawdzone punkty. Rozróżnij wynik testu jednostkowego, kompilacji, emulatora i urządzenia fizycznego. Nie wykonuj publikacji APK, operacji na kontach ani wysyłki do produkcji. (Aktualizacja: właściciel zgodził się na push na gałąź robocze `claude/...`.)

## Dokumentacja do weryfikacji przy implementacji

- [API KSeF 2.0 TEST](https://api-test.ksef.mf.gov.pl/docs/v2/index.html) oraz [dokumentacja integratora MF](https://github.com/CIRFMF/ksef-api).
- [Pobieranie faktur](https://github.com/CIRFMF/ksef-api/blob/main/pobieranie-faktur/pobieranie-faktur.md) i [granica kompletności HWM](https://github.com/CIRFMF/ksef-api/blob/main/pobieranie-faktur/hwm.md).
- [Struktura FA(3)](https://ksef.podatki.gov.pl/informacje-ogolne-ksef-20/struktura-logiczna-fa-3/) oraz [broszura MF, sekcja Platnosc](https://ksef.podatki.gov.pl/media/jknpcymf/broszura-informacyjna-dotyczaca-struktury-logicznej-fa-3-04032026.pdf#page=109).
- [Aktualne pytania i odpowiedzi MF o tokenach](https://ksef.podatki.gov.pl/pytania-i-odpowiedzi-ksef-20/?query=token).
- [WorkManager](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work), [uprawnienia do powiadomień](https://developer.android.com/develop/ui/compose/notifications/notification-permission), [Android Keystore](https://developer.android.com/privacy-and-security/keystore) i [reguły kopii zapasowych](https://developer.android.com/identity/data/autobackup).
- [Budowanie z wiersza poleceń](https://developer.android.com/build/building-cmdline), [zipalign](https://developer.android.com/tools/zipalign) i [apksigner](https://developer.android.com/tools/apksigner).
