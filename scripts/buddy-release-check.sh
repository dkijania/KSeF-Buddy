#!/usr/bin/env bash
# Copyright 2026 dkijania
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
# Kontrola APK KSeF Buddy przed podpisem i po podpisie. Tylko czyta plik: niczego nie podpisuje,
# nie wysyła i nie zna żadnego hasła.
#
#   scripts/buddy-release-check.sh APK                 # niepodpisany release prosto z Gradle
#   scripts/buddy-release-check.sh --signed APK        # po podpisaniu, przed przekazaniem
#   scripts/buddy-release-check.sh --signed --previous POPRZEDNI.apk APK
#                                                      # aktualizacja: ten sam pakiet i klucz,
#                                                      # wyższy versionCode
#
# Wymaga Android SDK build-tools (aapt2, apksigner, zipalign) w $ANDROID_HOME albo $ANDROID_SDK_ROOT.
set -euo pipefail

signed=false
previous=""
while [[ $# -gt 1 ]]; do
    case "$1" in
        --signed) signed=true; shift ;;
        --previous) previous="$2"; shift 2 ;;
        *) break ;;
    esac
done
apk="${1:?Podaj ścieżkę do APK}"
[[ -f "$apk" ]] || { echo "Brak pliku: $apk" >&2; exit 2; }

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
[[ -n "$sdk" ]] || { echo "Ustaw ANDROID_HOME (Android SDK)." >&2; exit 2; }
bt="$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)"
aapt2="$bt/aapt2"; apksigner="$bt/apksigner"; zipalign="$bt/zipalign"

failures=0
ok() { echo "  OK    $*"; }
bad() { echo "  BŁĄD  $*"; failures=$((failures + 1)); }

# Upstream Open KSeF: właściciel musi wpisać własny identyfikator z Android Developer Console.
UPSTREAM_ID="com.kgurgul.openksef"
# Napisy wyłącznie z lokalnego demo (build debug). W release nie może ich być.
DEMO_MARKERS=("Hurtownia Papiernicza" "Nowy Dostawca Demo" "DEMO-0000000000" "Dostawca Nieczytelny" "DemoInvoiceSource")

badging="$("$aapt2" dump badging "$apk")"
package="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$badging")"
version_code="$(sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p" <<<"$badging")"
version_name="$(sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p" <<<"$badging")"
label="$(sed -n "s/^application-label:'\(.*\)'$/\1/p" <<<"$badging")"

echo "APK: $apk"
echo "  pakiet $package, versionCode $version_code, versionName $version_name, etykieta „$label”"
echo "Konfiguracja:"
if [[ "$package" == "$UPSTREAM_ID" ]]; then
    bad "applicationId to identyfikator upstreamu ($UPSTREAM_ID): wpisz własny w androidApp/buddy-release.properties"
elif [[ "$package" == *.debug ]]; then
    bad "applicationId ma sufiks .debug: to build debug, nie release"
else
    ok "applicationId $package"
fi
[[ "$label" == "KSeF Buddy" ]] && ok "etykieta" || bad "etykieta „$label” (oczekiwano „KSeF Buddy”)"
grep -q "^application-debuggable" <<<"$badging" && bad "aplikacja ma android:debuggable" || ok "bez debuggable"
grep -q "testOnly" <<<"$badging" && bad "aplikacja ma android:testOnly" || ok "bez testOnly"

echo "Zawartość:"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
unzip -q -o "$apk" 'classes*.dex' -d "$tmp"
# grep bezpośrednio na plikach: grep -q w potoku z pipefail dawałby fałszywy wynik.
demo_found=0
for marker in "${DEMO_MARKERS[@]}"; do
    if grep -aqF "$marker" "$tmp"/classes*.dex; then
        bad "w kodzie są dane demo: „$marker”"
        demo_found=1
    fi
done
[[ $demo_found -eq 0 ]] && ok "brak lokalnego demo i danych testowych"
# R8 zmienia nazwy klas aplikacji: pełna nazwa silnika synchronizacji znika z dex.
if grep -aqF "Lcom/kgurgul/openksef/buddy/data/ksef/KsefSyncEngine;" "$tmp"/classes*.dex; then
    bad "kod nie jest zminifikowany (R8 wyłączony?)"
else
    ok "kod zminifikowany przez R8"
fi

echo "Wyrównanie:"
if "$zipalign" -c -P 16 4 "$apk" >/dev/null 2>&1; then
    ok "zipalign (4 B, biblioteki natywne 16 KB)"
else
    bad "APK niewyrównany: zipalign -P 16 -f 4 WEJŚCIE WYJŚCIE (przed podpisem)"
fi

echo "Podpis:"
verify="$("$apksigner" verify --verbose --print-certs "$apk" 2>&1 || true)"
if [[ "$signed" == false ]]; then
    if grep -q "^Verified using" <<<"$verify"; then
        bad "APK jest już podpisany (oczekiwano niepodpisanego releasu z Gradle)"
    else
        ok "niepodpisany (podpisuje właściciel lokalnie, poza buildem)"
    fi
else
    if ! grep -q "^Verifies" <<<"$verify"; then
        bad "podpis nie przechodzi apksigner verify"
    else
        ok "apksigner verify"
        grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" <<<"$verify" \
            && ok "schemat podpisu v2" || bad "brak podpisu v2"
        if grep -qi "CN=Android Debug" <<<"$verify"; then bad "podpisany kluczem debug"; else ok "nie klucz debug"; fi
        # Format zależy od wersji apksigner („Signer #1 …” albo „V3.0 Signer: …”).
        digest="$(sed -n 's/^.*[Ss]igner.* certificate SHA-256 digest: //p' <<<"$verify" | head -1)"
        echo "  SHA-256 certyfikatu: $digest"
        echo "  Porównaj z odciskiem w Android Developer Console."
    fi
fi

if [[ -n "$previous" ]]; then
    echo "Aktualizacja względem $previous:"
    prev_badging="$("$aapt2" dump badging "$previous")"
    prev_package="$(sed -n "s/^package: name='\([^']*\)'.*/\1/p" <<<"$prev_badging")"
    prev_code="$(sed -n "s/^package: .*versionCode='\([^']*\)'.*/\1/p" <<<"$prev_badging")"
    [[ "$prev_package" == "$package" ]] && ok "ten sam applicationId" \
        || bad "inny applicationId ($prev_package → $package): telefon zainstaluje osobną aplikację"
    (( version_code > prev_code )) && ok "versionCode $prev_code → $version_code" \
        || bad "versionCode nie rośnie ($prev_code → $version_code): Android odrzuci aktualizację"
    prev_digest="$("$apksigner" verify --verbose --print-certs "$previous" 2>/dev/null \
        | sed -n 's/^.*[Ss]igner.* certificate SHA-256 digest: //p' | head -1)"
    if [[ -n "$prev_digest" && "$prev_digest" == "${digest:-}" ]]; then
        ok "ten sam klucz podpisu"
    else
        bad "inny klucz podpisu: aktualizacja się nie zainstaluje"
    fi
fi

echo
if [[ $failures -eq 0 ]]; then echo "Wynik: OK"; else echo "Wynik: $failures błąd(y)"; exit 1; fi
