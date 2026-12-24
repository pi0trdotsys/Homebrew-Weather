<div align="center">

<img src="android/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" alt="">

# Homebrew Weather

**Pikselowy widget pogody na Androida, który odzywa się tylko wtedy, gdy niebo ma coś do powiedzenia.**

[🇬🇧 English](README.md) · 🇵🇱 Polski

[![CI](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml/badge.svg)](https://github.com/pi0trdotsys/Homebrew-Weather/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/pi0trdotsys/Homebrew-Weather?include_prereleases)](https://github.com/pi0trdotsys/Homebrew-Weather/releases)
![Android 7+](https://img.shields.io/badge/Android-7%2B-3DDC84?logo=android&logoColor=white)
[![License](https://img.shields.io/github/license/pi0trdotsys/Homebrew-Weather)](LICENSE)
[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/Homebrew-Weather)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/Homebrew-Weather)

[**Pobierz**](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest) · [Lista zmian](CHANGELOG.md) · [Dla deweloperów](docs/DEVELOPMENT.md) · [Zgłoś problem](https://github.com/pi0trdotsys/Homebrew-Weather/issues)

</div>

Prognoza bez szumu. W spokojny dzień widget to temperatura i najbliższe dni. Gdy za dwadzieścia minut spadnie deszcz, idzie
burza albo pyłki są wysoko, dopisuje o tym jedną linijkę, a potem znowu milknie. Wygląda jak stary terminal, z pikselowymi
ikonami i poświatą CRT, a do kompletu ma aplikację po polsku i po angielsku.

```
01  ─  cichy z natury              w spokojny dzień liczba i cztery dni, nic więcej
02  ─  trzy rozmiary               4×2 · pasek 4×1 · temperatura 1×1
03  ─  odzywa się, gdy trzeba      deszcz za 20 min. burza. wysokie pyłki. i znowu cisza
04  ─  miło na niego patrzeć       terminal, papier, miasto za liczbami, pogoda w ruchu
05  ─  tylko twój                  bez konta, bez reklam, bez śledzenia, bez chmury
06  ─  sam się aktualizuje         jeśli chcesz: informacja o nowej wersji i instalacja jednym dotknięciem
```

## Zrzuty ekranu

<div align="center">

<img src="docs/img/hero.png" width="92%" alt="Widgety Homebrew Weather w trzech rozmiarach: 4×2 z prognozą na cztery dni i krzywą 24 godzin, paski 4×1 oraz temperatury 1×1" />

<sub>4×2, pasek 4×1 i 1×1, w wyglądzie terminala i papieru</sub>

</div>

## Funkcje

- **Trzy rozmiary widgetu**: 4×2 z prognozą na cztery dni, pasek 4×1 i temperatura 1×1. Każdy można swobodnie rozciągać.
- **Deszcz co do minuty**: „deszcz za ok. 20 min” z prognozy rozpisanej co 15 minut i odliczanie w pasku stanu.
- **Ostrzeżenia, gdy są potrzebne**: burza, grad, wichura, upał, złe powietrze, wysokie pyłki, silne słońce i oficjalne ostrzeżenia IMGW.
- **Radar opadów**: ostatnie dwie godziny nad twoim miejscem jako zapętlona pikselowa mapa w aplikacji albo delikatnie w tle widgetu.
- **Dwa wyglądy**: jasny „papier” i ciemny terminal, do tego opcjonalne ruchome tła, kolory Material You i tryb wysokiego kontrastu.
- **Alerty dla każdego miejsca**: do pięciu miejsc na jednym widgecie, poranne podsumowanie i ciche godziny. Każdy alert można wyłączyć.
- **Aplikacja do kompletu**: wykres 24 godzin, po którym można przesuwać palcem, i prognoza na siedem dni, po polsku lub po angielsku.
- **Ostatnia linijka po twojemu**: żart, dobra rada albo wydarzenie, które przypada w tym dniu.
- **Aktualizacje z wnętrza aplikacji**: powiadomienie wymienia zmiany, a jedno dotknięcie pobiera nową wersję, sprawdza ją i przekazuje Androidowi.
- **Prywatność od początku**: bez konta, reklam, śledzenia i własnego serwera.

## Jak zacząć

### Instalacja

1. Pobierz **APK** z [najnowszego wydania](https://github.com/pi0trdotsys/Homebrew-Weather/releases/latest) i otwórz go na telefonie (Android 7 lub nowszy).
2. Przytrzymaj ekran główny → **Widżety** → **Homebrew Weather** i wybierz rozmiar. Możesz też dotknąć **dodaj widget** w **./settings**.
3. Wybierz miasto i wygląd. To wszystko, dalej odświeża się sam.

Chcesz mieć kilka miejsc na jednym widgecie? Otwórz jego ustawienia, włącz *dodaj jako kolejne miejsce* i od tej pory
dotknięcie nazwy miasta przełącza między nimi.

### Aktualizacja

Aplikacja najwyżej dwa razy dziennie zagląda na publiczną listę wydań tego projektu, także w tle i bez
widgetu na ekranie. Gdy wyjdzie nowa wersja, dostajesz jedno powiadomienie z listą zmian i przyciskiem **Zaktualizuj**. W **./settings → aktualizacje** jedno dotknięcie pobiera ją, sprawdza i przekazuje Androidowi, który prosi
o potwierdzenie (za pierwszym razem także o zgodę na instalowanie z tej aplikacji). Sprawdzanie jest domyślnie włączone
i tam można je wyłączyć; przycisk działa nadal.

> **Aktualizujesz z wersji beta.11 lub starszej?** Raz odinstaluj starą wersję i zainstaluj nową: beta.12 jest podpisana
> nowym kluczem, a Android nie podmieni aplikacji podpisanej innym. Od beta.12 nowe wersje instalują się na wierzch,
> a widgety zostają na miejscu.

### Sprawdzenie pobranego pliku

Wydania zbudowane po v0.6.0-beta.24 mają poświadczenie pochodzenia pliku APK (kto go zbudował, z którego commita i jakim
workflow). Z [GitHub CLI](https://cli.github.com/) 2.49.0 lub nowszym pobierz APK i uruchom:

```bash
gh attestation verify homebrew-weather-vX.Y.Z.apk --repo pi0trdotsys/Homebrew-Weather
```

Powodzenie oznacza, że plik jest co do bajtu tym, co zbudował workflow wydań tego repozytorium. Spis składników (SBOM CycloneDX)
obok niego (`homebrew-weather-vX.Y.Z.sbom.cdx.json`) jest dołączony jako zwykły plik i nie ma poświadczenia. Więcej
w [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md#verify-a-release) (po angielsku).

### Budowanie ze źródeł

Potrzebny jest [Bun](https://bun.sh/), a do aplikacji na Androida także JDK 21 i Android SDK.

```bash
bun install
bun run dev:bun                             # aplikacja w przeglądarce

bun run build:capacitor                     # aplikacja na Androida
bunx cap sync android
cd android && ./gradlew assembleDebug
```

## Cisza, dopóki nie ma powodu

Spokojny dzień to temperatura i najbliższe dni. W poziomie szeroki widget dodaje krzywą kolejnych 24 godzin i własną
linijkę na dole. Kolejny wiersz pojawia się dopiero wtedy, gdy sobie na to zasłuży: **deszcz za dwadzieścia minut**,
**burza**, **wysokie pyłki**, **ostrzeżenie** służb meteorologicznych. Potem znowu jest cisza.

<div align="center">

<img src="docs/img/quiet.png" width="92%" alt="Dwa widgety 4×2 obok siebie: jeden zapowiada deszcz za około 25 minut, drugi pokazuje zwykły słoneczny dzień w jasnym wyglądzie papieru" />

<sub>zapowiedź deszczu &nbsp;·&nbsp; zwykły słoneczny dzień</sub>

</div>

```
deszcz co do minuty           „deszcz za ok. 20 min” z prognozy rozpisanej co 15 minut
deszcz przy swoim dniu        dzisiejszy u góry, kolejne dni pod swoją kolumną: ▽ 7–19
ile, a nie tylko czy          „ulewa 15–19” albo „mżawka”, razem z milimetrami
następne 24 godziny           jedna linia: temperatura, deszcz, noc, wschód i zachód słońca
ostrzeżenia, nie żarty        burza, grad, wichura, upał: rzeczowo i od razu
oficjalne ostrzeżenia         z IMGW, obok tych wyliczonych z prognozy
wieczorem na jutro            mróz, upał, silny wiatr albo burza
gołoledź i mgła               mokre drogi, które zamarzną, i mglisty poranek
powietrze, pyłki, UV, porywy  tylko gdy są na tyle wysokie, że mają znaczenie
słońce                        „zachód za 40 min”, tylko w ostatniej godzinie przed nim
na tle normy                  „o 8° cieplej niż zwykle”, „pierwszy przymrozek sezonu”
powietrze zmierzone           indeks z najbliższej stacji państwowej, w Polsce, gdy robi się zły
nocne niebo                   pełnia i nów oraz pogodna, ciemna noc, na którą warto spojrzeć
dobre okno                    „dobre okno na bieganie: 18-19” (bieganie, rower, suszenie prania)
w drodze                      ostrzeżenie półtorej godziny przed wybraną trasą; w drodze powrotnej też
radar                         ostatnie dwie godziny deszczu nad twoim miejscem jako zapętlona pikselowa mapa w aplikacji
radar w tle                   gdzie pada wokół miasta, delikatnie za widgetem (włączane osobno dla każdego widgetu)
kondycja widgetu              czy się odświeża, bateria, powiadomienia, autostart, z przyciskami do właściwych ekranów
oś czasu pyłków               kiedy dziś będzie najgorzej, dla każdego gatunku, z linią wysokiego stężenia
```

## Trzy rozmiary

Wybierz ten, który pasuje do ekranu, i rozciągaj go swobodnie.

```
4×2   cały obraz            dziś, kolejne dni, krzywa 24 godzin, wyjątki   (minimal · standard · full)
4×1   pasek                 ikona, temperatura, miejsce, niebo i następne 24 godziny
1×1   sama liczba           temperatura w swoim kolorze (od błękitu przez bursztyn do czerwieni) i jedna linijka, gdy trzeba
```

Temperatura ma wszędzie tę samą skalę kolorów: na widgecie, na krzywej i w aplikacji, więc jeden rzut oka odróżnia zimno
od ciepła, zanim przeczytasz cyfrę. Dotknięcie widgetu otwiera aplikację na jego mieście, a na 4×2 dotknięcie dnia pokazuje jego
godziny.

## Miło na niego patrzeć

<div align="center">

<img src="docs/img/looks.png" width="92%" alt="Sześć widgetów 4×2: jasny wygląd papieru, burza ze smugami deszczu, złoty zachód słońca, pogodna noc z gwiazdami i księżycem, słoneczny dzień i panorama miasta za liczbami" />

<sub>papier &nbsp;·&nbsp; burza &nbsp;·&nbsp; zachód słońca &nbsp;·&nbsp; pogodna noc &nbsp;·&nbsp; słoneczny dzień &nbsp;·&nbsp; miasto w tle</sub>

</div>

```
papier albo terminal      jasny „papier” do jasnej tapety, ciemny terminal albo papier za dnia i ciemny nocą
miasto za liczbami        poziomice terenu wokół ciebie, a na równinie pikselowa panorama
pogoda w ruchu            deszcz pada, burza błyska, śnieg wiruje, słońce lśni, chmury i mgła płyną, gwiazdy migoczą
Material You              kolory akcentu twojego telefonu, od Androida 12
wysoki kontrast           jaśniejszy tekst pomocniczy, w aplikacji i na widgecie
```

Ruchome tła włącza się osobno dla każdego widgetu, więc spokojny ekran główny zostaje spokojny.

## W pasku stanu

<div align="center">

<img src="docs/img/notifications.png" width="62%" alt="Znacznik w pasku stanu odliczający do deszczu i dwa powiadomienia: deszcz za około 15 minut oraz aktualna temperatura" />

</div>

```
odliczanie do deszczu       „deszcz za ok. 10 min”, samo tyka, dopóki nie przestanie padać
                            od Androida 16 to powiadomienie na żywo ze znacznikiem w pasku stanu
temperatura w pasku stanu   mała pikselowa liczba na górze, jeśli chcesz (domyślnie wyłączona)
kafelek szybkich ustawień   temperatura oraz dzisiejsze maksimum i minimum, jedno przesunięcie palcem
zapowiedź deszczu           przed opadem, a także tuż przed końcem dłuższego deszczu
poranne podsumowanie        jedno zamiast pięciu alertów; jeśli chcesz, wieczorem także jutro w jednej linijce
ciche godziny               alerty dnia czekają do rana; deszcz, burze i ostrzeżenia dzwonią zawsze
```

Alerty dotyczą każdego miejsca, które ma widget, a nie tylko tego na wierzchu. Każdy można wyłączyć w **./settings**.
Ostrzeżenia o burzy, gradzie, wichurze i upale są zawsze rzeczowe i przychodzą od razu.

## Aplikacja

<div align="center">

<img src="docs/img/app.png" width="34%" alt="Ekran główny aplikacji: zapisane miasta, jeden stopień i zapowiedź śniegu od 16:00 oraz wykres 24 godzin z zacienioną nocą i zaznaczonym śniegiem" />
&nbsp;
<img src="docs/img/app-forecast.png" width="34%" alt="Dalsza część ekranu głównego: prognoza na siedem dni i szczegóły bieżącej pogody wypisane jak wynik polecenia w terminalu" />

</div>

Dom widgetu. Wykres 24 godzin, po którym można przesuwać palcem, z zacienioną nocą oraz wschodem i zachodem słońca, prognoza na
siedem dni, a w tle, jeśli chcesz, panorama albo teren twojego miasta. Niżej: weekend z najlepszymi godzinami na bieganie,
rower i pranie, trafność prognozy i ostatnie 12 miesięcy w pogodzie. W **./settings** wybierasz język (polski lub english),
ton, godzinę podsumowania i czułość alertów.

## Linijka po twojemu

Ostatnia linijka widgetu należy do ciebie:

```
żart               grzeczny albo sigma: setki linijek w każdym tonie, a żadna nie wraca, dopóki nie pokaże wszystkich
                   (ton chamski zostawia linijki sigma, a powiadomienia pisze celowo chamsko)
dobra rada         szklanka wody, cień, rozciąganie, dopasowane do pogody
w tym dniu         prawdziwe wydarzenie z historii, z Wikipedii
```

Upały, mrozy, poniedziałki, piątki i weekendy mają własne linijki.

## Prywatność

Bez konta, bez reklam, bez śledzenia, bez własnego serwera i bez kopii w chmurze. Lokalizacja jest opcjonalna, wystarczy nazwa
miasta. Aplikacja łączy się tylko z tymi usługami:

| Usługa | Po co | Co dostaje |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/) | pogoda, jakość powietrza, pyłki, klimat, teren, wyszukiwanie miast | współrzędne twoich miejsc i nazwę miasta, którego szukasz |
| RainViewer | radar opadów | numery kafelków mapy, czyli z grubsza okolicę |
| OpenStreetMap | mapa pod radarem; Nominatim: nazwa miejsca albo powiat do ostrzeżeń IMGW | numery kafelków mapy; współrzędne zaokrąglone do ok. 5 km |
| GIOŚ | smog, w Polsce | identyfikatory najbliższych stacji |
| IMGW | oficjalne ostrzeżenia, w Polsce | bez lokalizacji |
| Wikipedia | „w tym dniu” | bez lokalizacji |
| GitHub | nowe wersje | bez lokalizacji |

Na telefonie nazwę miejsca, w którym jesteś, podaje sam Android.

## Technologie

- **Aplikacja**: TanStack Start, React 19, Tailwind v4 i Capacitor
- **Widget, odświeżanie w tle, powiadomienia i aktualizacje**: natywny Kotlin
- **Dane pogodowe**: Open-Meteo
- **Narzędzia**: Bun oraz GitHub Actions do CI i wydań

## Dla deweloperów

```bash
bun test                                          # aplikacja
cd android && ./gradlew testDebugUnitTest         # widget
```

- `src/`: aplikacja (ekran główny, radar, ustawienia)
- `android/app/src/main/java/dev/pi0trdotsys/homebrewweather/`: widget, alerty i aktualizacje w Kotlinie
- `testdata/parity/`: przypadki, które czytają oba zestawy testów, żeby aplikacja i widget trzymały się tych samych reguł
- [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md): jak to wszystko działa, podpisywanie i wydania (po angielsku)

Pull requesty są mile widziane; [CONTRIBUTING.md](CONTRIBUTING.md) opisuje, co sprawdzić i jaki ma być format tytułu.
Problemy z bezpieczeństwem zgłaszaj zgodnie z [SECURITY.md](SECURITY.md).

## Status projektu

Projekt jest aktywnie rozwijany. Wersja jest wciąż poniżej 1.0, więc zdarzają się niedoróbki;
[docs/STABLE.md](docs/STABLE.md) wymienia, co musi być spełnione przed wydaniem stabilnym.

## Licencja

MIT, zobacz [LICENSE](LICENSE).
