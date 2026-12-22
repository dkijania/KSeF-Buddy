# KSeF Buddy: reguły R8 dla wydania. Biblioteki (Ktor, kotlinx.serialization, Koin, Room) dostarczają
# własne reguły konsumenckie; tutaj dopisujemy tylko to, czego build z minifikacją faktycznie wymaga.
# Plik nie istniał w upstreamie, przez co :androidApp:assembleRelease kończył się błędem.

# Logi diagnostyczne (verbose/debug) usuwane z wydania. Ostrzeżenia i błędy zostają: zawierają tylko
# typ błędu (toSafeLogDescription), bez NIP, numerów faktur ani tokenów.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
