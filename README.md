# Local Weather

An Android weather app with prayer times and adhan alerts.

Hourly and daily forecast, current conditions, air quality (US AQI), Hijri date, moon phase,
a 4x1 home-screen widget, up to ten saved places plus the current location, and photographic
sky backgrounds that follow the weather.

- Package: `com.tahsinbakr.weather`
- Minimum Android: 8.0 (API 26), target SDK 34
- Language: Java, plain Android framework
- No Gradle, no third-party libraries, no Google Play Services, no Firebase, no analytics SDK

## Download

The app is distributed as a direct APK from its own page, in Arabic and English:

- https://local-weather-bhl.pages.dev (Arabic)
- https://local-weather-bhl.pages.dev/en/ (English)

There is no Google Play listing. The APK there is signed with a key that is not in this
repository; a build made from this source is unsigned until you sign it yourself (see
below).

## Screenshots

![Home screen](fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg)
![Hourly forecast](fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg)
![Saved places](fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg)
![Prayer times](fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg)
![Settings](fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg)

## Building

Requirements: JDK 17 and an Android SDK with build-tools 34.0.0 and platform 34.

```sh
ANDROID_HOME=/path/to/android-sdk ./build.sh
```

This writes `dist/LocalWeather-<version>-unsigned.apk`. The build runs aapt2, javac, d8 and
zipalign directly; it downloads nothing and needs no network.

To sign with your own key:

```sh
ANDROID_HOME=/path/to/android-sdk \
KEYSTORE=/path/to/key.p12 KEY_ALIAS=weather KS_PASS_FILE=/path/to/password.txt \
./build.sh
```

Overrides: `BUILD_TOOLS` (default `34.0.0`), `PLATFORM` (default `android-34`).

`res/raw/azan.mp3` is optional. Without it the app uses the phone's own alarm tone, so a
distribution can leave the audio file out and still build.

## Layout

```
AndroidManifest.xml
build.sh                  the whole build
res/                      resources, including 67 sky photographs and the fonts
src/com/tahsinbakr/weather/
LICENSES/                 licences of bundled assets
fastlane/metadata/        store metadata (title, descriptions, icon)
```

## Data sources

- Forecast and air quality: [Open-Meteo](https://open-meteo.com) (ECMWF, DWD ICON, NOAA GFS,
  Météo-France models; CAMS for air quality). No API key.
- Place search: Open-Meteo geocoding.
- Street names: the device geocoder, OpenStreetMap Nominatim, or BigDataCloud.
- Moon map: NASA Scientific Visualization Studio.

## Network use

The app talks only to those services. It also sends an anonymous "the app was opened" counter: at most one empty request a day
per install to the developer's own site. It carries no identifier, no location, no advertising
or device id, and the site keeps only a count. There is no switch for it since 3.09: the line
in the About block that used to turn it on was removed.

## Licence

GPL-3.0-or-later. See `LICENSE`. Bundled assets keep their own licences; see `CREDITS.md`.
