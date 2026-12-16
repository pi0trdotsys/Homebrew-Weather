# Changelog

## [0.6.0-beta.28](https://github.com/pi0trdotsys/Homebrew-Weather/compare/v0.6.0-beta.27...v0.6.0-beta.28) (2026-12-16)


### Features

* ikona pogody w ruchu na tle live i pikselowy spinner odświeżania zamiast systemowego ([de6d69d](https://github.com/pi0trdotsys/Homebrew-Weather/commit/de6d69d5e35d90400fa94b0d13c0a77e1e275426))

## [0.6.0-beta.27](https://github.com/pi0trdotsys/Homebrew-Weather/compare/v0.6.0-beta.26...v0.6.0-beta.27) (2026-12-16)


### Features

* dziennik diagnostyczny na urządzeniu, błędy źródeł bez adresów i współrzędnych, do skopiowania z ustawień ([ebb1700](https://github.com/pi0trdotsys/Homebrew-Weather/commit/ebb17002b3d3fd6ec6d62d957bde2cf7ef5daf4b))
* eksport i import ustawień oraz zapisanych miejsc jako tekst, bez chmury ([77f1678](https://github.com/pi0trdotsys/Homebrew-Weather/commit/77f16782c43f999974ee90f28a1b16cc49a211dd))
* krzywa z wypełnieniem, przerywane prowadnice od słońca i poświata punktu teraz ([69b742c](https://github.com/pi0trdotsys/Homebrew-Weather/commit/69b742c5b93d4e51278e48197a77a2069f317fd0))
* opcjonalny retro ekran na widgecie, linie skanowania i ciemniejszy brzeg, wyłączony w wysokim kontraście ([d98c2a8](https://github.com/pi0trdotsys/Homebrew-Weather/commit/d98c2a84eb868ec8495c3c53d5c8e7b2520270f5))
* przełączanie miejsc dotknięciem prawej strony widgetów 1x1 i paska ([3a8f1ea](https://github.com/pi0trdotsys/Homebrew-Weather/commit/3a8f1ea4ad6276381393d2f41b2781c07663afad))
* większa cyfra temperatury z poświatą w układzie pionowym, w granicach szerokości solvera ([3606825](https://github.com/pi0trdotsys/Homebrew-Weather/commit/360682514ff208e72d4b6279bef371fb806881df))


### Bug Fixes

* test dziennika diagnostycznego zgodny z ucinaniem adresu razem z dwukropkiem ([1554814](https://github.com/pi0trdotsys/Homebrew-Weather/commit/15548140fc76dfeb37bca1524499f11dd2a83b79))

## [0.6.0-beta.26](https://github.com/pi0trdotsys/Homebrew-Weather/compare/v0.6.0-beta.25...v0.6.0-beta.26) (2026-12-16)


### Features

* alert smogowy z najbliższej stacji, raz dziennie w sezonie grzewczym ([68915b2](https://github.com/pi0trdotsys/Homebrew-Weather/commit/68915b203c9ee89a279bb5a1199a5233ef31af53))
* dolny pasek odczytów z hierarchią, najwyżej dwa kolorowe, ostrzeżenia zawsze głośne ([f28f119](https://github.com/pi0trdotsys/Homebrew-Weather/commit/f28f1193363bbf49be29220532076e99a86ee40f))
* ekran kondycji widgetu w ustawieniach, wiek odświeżenia, bateria, powiadomienia, autostart producenta ([18790c2](https://github.com/pi0trdotsys/Homebrew-Weather/commit/18790c2eb3fa3bf72d34a5f3a8a955ac06b41fa2))
* oś czasu pyłków w aplikacji, kiedy dziś będzie najgorzej, z progiem wysokiego stężenia ([0690c92](https://github.com/pi0trdotsys/Homebrew-Weather/commit/0690c92910308fe3eee946c489311e0d4af1e4c3))
* temperatura w układzie pionowym pikselowym fontem, jak w pozostałych układach ([26fb35a](https://github.com/pi0trdotsys/Homebrew-Weather/commit/26fb35ac7c359cf37d68522bfc3889f89de5363d))
* tło radarowe widgetu, gdzie teraz pada wokół miasta, włączane osobno dla każdego widgetu ([58a602c](https://github.com/pi0trdotsys/Homebrew-Weather/commit/58a602c94a6ae7162e694ad706d4c2daff5db5c2))

## [0.6.0-beta.25](https://github.com/pi0trdotsys/Homebrew-Weather/compare/v0.6.0-beta.24...v0.6.0-beta.25) (2026-12-16)


### Features

* czytelniejszy widget: kolory pomocnicze min. 4,5:1, jedno źródło powietrza w rogu, sync tylko przy nieświeżych danych ([eafcd4f](https://github.com/pi0trdotsys/Homebrew-Weather/commit/eafcd4f88e4d8be7668591ff51e27cf11be56895))
* radar opadów w aplikacji, ostatnie dwie godziny z animacją, suwakiem i zoomem ([f697d92](https://github.com/pi0trdotsys/Homebrew-Weather/commit/f697d92f9fc48a52f382f39494349a0c22c6300c))


### Bug Fixes

* **deps:** bump zod to 4.6.x (GHSA-mrhx-c7xc-m3w5) ([#17](https://github.com/pi0trdotsys/Homebrew-Weather/issues/17)) ([cbf84c4](https://github.com/pi0trdotsys/Homebrew-Weather/commit/cbf84c409777359a1fb748b9fa357b28e19280b8))
* etykieta minimum na krzywej nie nachodzi już na koniec linii ([be84f3b](https://github.com/pi0trdotsys/Homebrew-Weather/commit/be84f3b09b1dbbb6ef907d9b24e3c6df1eb9b3d1))
