# KSeF Buddy: instrukcja dla użytkowniczki

KSeF Buddy pobiera z KSeF faktury zakupowe Twojej firmy i przypomina o terminach płatności.
Aplikacja **tylko czyta** faktury: niczego nie wysyła do KSeF i nie płaci za Ciebie. Przelew
robisz jak zawsze w banku, a w Buddy oznaczasz fakturę jako zapłaconą.

## 1. Instalacja

1. Otwórz plik `ksef-buddy-….apk`, który dostałaś od osoby konfigurującej aplikację.
2. Jeśli telefon zapyta, pozwól na instalację z tego źródła (tylko dla tego pliku).
3. Po instalacji otwórz „KSeF Buddy” (ikona ze smokiem).
4. Przy pierwszym uruchomieniu smok Skarbek zapyta, jak ma się do Ciebie zwracać, i czy wolisz
   widzieć faktury jako listę czy w kalendarzu. Oba ustawienia zmienisz później w zakładce
   „Profil”, a widok także przełącznikiem nad listą.

## 2. Powiadomienia

Bez powiadomień przypomnienia nie dotrą.

1. Na liście faktur kliknij „Włącz powiadomienia” i zezwól.
2. Godziny i dni przypomnień ustawisz w zakładce „Powiadomienia”.
3. Na ekranie blokady powiadomienie nie pokazuje kwoty, nazwy kontrahenta, NIP ani numeru faktury.
   Szczegóły zobaczysz po odblokowaniu telefonu.

## 3. Podłączenie firmy

1. Przygotuj token KSeF z uprawnieniem **tylko do przeglądania faktur**. W aplikacji kliknij
   „Jak zdobyć token KSeF?”, żeby zobaczyć kroki.
2. Na ekranie logowania wpisz NIP firmy i token. Ta wersja łączy się tylko z produkcyjnym KSeF,
   czyli z prawdziwymi fakturami firmy. Nie ma tu trybów testowych ani przykładowych danych.
3. Token wpisuj tylko na swoim telefonie. Nie wysyłaj go mailem ani komunikatorem i nie rób mu zrzutu
   ekranu.

## 4. Pierwsze pobranie

Buddy pobiera faktury z ostatnich 30 dni. Przy pierwszym pobraniu nie wysyła powiadomień.

1. Przejrzyj listę i oznacz faktury już zapłacone: przesuń kafelek w prawo. Przesunięcie w lewo
   oznacza „ignoruj”.
2. Kliknij „Przejrzane, włącz przypomnienia”. Od tej chwili Buddy przypomina o terminach.
3. Starsze faktury dociągniesz przyciskiem „Pobierz starsze faktury”.

## 5. Czy synchronizacja działa?

Pod podsumowaniem na liście faktur zobaczysz:

- **„Ostatnie odświeżenie”**: kiedy ostatnio udało się sprawdzić KSeF. Jeśli nie ma nowych faktur,
  data i tak się zmienia. To znaczy, że wszystko działa, tylko nic nowego nie przyszło.
- **„Ostatnia próba”** i komunikat na czerwono: próba się nie udała, np. brak internetu albo KSeF
  poprosił o przerwę. Buddy dokończy później. Dane na telefonie i przypomnienia działają dalej.
- **„Połącz ponownie”**: token wygasł albo został cofnięty. Zaloguj się nowym tokenem.

Domyślnie Buddy sprawdza KSeF, gdy otwierasz aplikację. W zakładce „Profil” możesz świadomie
włączyć „Synchronizację w tle”. Wtedy telefon sam sprawdza KSeF mniej więcej co godzinę, gdy ma
internet. Przy oszczędzaniu baterii Android może to opóźnić.

## 6. Twoje decyzje zostają na telefonie

Oznaczenie „zapłacona”, „ignoruj”, notatki i ręczne terminy są zapisane tylko na tym telefonie, w
zaszyfrowanej bazie. KSeF nie ma statusu zapłaty dla nabywcy.

- „Wyloguj” zachowuje te dane, a po ponownym zalogowaniu na tę samą firmę wracają.
- „Usuń dane z telefonu” kasuje je na stałe.
- Po odinstalowaniu aplikacji albo zmianie telefonu dane przepadają (kopie zapasowe są wyłączone).

Faktury „Do sprawdzenia” (bez terminu, raty, korekty, zapłata częściowa) wymagają Twojej decyzji.
W szczegółach faktury możesz ustawić termin ręcznie albo oznaczyć ją jako zapłaconą.

## 7. Aktualizacja bez utraty danych

1. Otwórz nowy plik APK od osoby konfigurującej i wybierz „Aktualizuj”.
2. **Nie odinstalowuj** starej wersji przed aktualizacją: kasuje to wszystkie oznaczenia i notatki.
3. Jeśli telefon pokaże „Aplikacja nie została zainstalowana”, nie usuwaj starej wersji, tylko daj
   znać osobie konfigurującej. Zwykle oznacza to inny podpis albo starszy numer wersji.
4. Po aktualizacji w zakładce „O aplikacji” (ikona „i” u góry) sprawdź numer wersji.

## Gdy coś nie działa

Otwórz „O aplikacji” i kliknij „Kopiuj raport diagnostyczny”. Raport nie zawiera NIP, numerów faktur,
nazw kontrahentów ani kwot, więc możesz go bezpiecznie wysłać osobie konfigurującej.
