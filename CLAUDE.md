# Project

Open KSeF is a simple multiplatform app which will display information from KSeF (Krajowy Systeme
e-Faktur) - the Polish National System of e-Invoices. It is built using Kotlin Multiplatform and
Jetpack Compose, and it runs on Android, iOS and desktop. The app fetches data from the KSeF API.
Api documentation: https://api-test.ksef.mf.gov.pl/docs/v2/index.html

# Commands

- Run tests: `./gradlew allTests`

# Code style

- Use 4 spaces for indentation
- From VM expose data as StateFlow using single UiState
- For events use Channel<Event>(Channel.BUFFERED) and observe them in compose with ObserveAsEvents
- In VM use `on` prefix for callback functions like `onEvent`, `onClick` etc.
- For navigation use Navigation 3 library
- To VM layer pass data as NavKey and expose UiState as combined StateFlow created via
  `.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())` and observed via
  `collectAsStateWithLifecycle()`
- Always add unit tests for VM layer nad rest of domain
# Śledzenie projektu (KSeF Buddy)

- Plan prac: `IMPLEMENTATION_PLAN.md` (etapy 0–6 z kryteriami odbioru).
- Stan prac: GitHub Issues w `dkijania/KSeF-Buddy`. Każdy etap to kamień milowy „Etap N”, każdy
  punkt planu to osobne issue z etykietą `etap-N`. Issues są źródłem prawdy, nie checkboxy w planie.
- Na początku sesji: `gh api "repos/dkijania/KSeF-Buddy/issues?state=open&per_page=100"` i
  sprawdź w kodzie, co faktycznie zrobiono, zanim zaczniesz kolejny punkt.
- Po skończonym punkcie: komentarz w issue z listą zmienionych plików, wykonanymi komendami i ich
  wynikiem oraz rodzajem weryfikacji (test jednostkowy / kompilacja / emulator / telefon). Zamknij
  issue tylko, gdy kryterium jest sprawdzone. Test na telefonie zostaw otwarty z etykietą
  `test-na-telefonie`, dopóki właściciel go nie potwierdzi.
- Decyzje właściciela zapisuj w issue z etykietą `decyzja`, żeby nie trzeba ich było powtarzać.
- Repozytorium jest publiczne: nigdy nie commituj prawdziwych danych firmy, faktur, tokenów KSeF ani
  kluczy podpisu. Tylko dane fikcyjne.
