# Auto Weather

Weather for drivers: live conditions, a 60-minute rain forecast, a rain radar and short driving hints. It runs as a web app, an Android phone app with home screen widgets, and an Android Auto app. The interface is in English and Polish, chosen by the device language.

**[Open the web app](https://nikarmo.github.io/Auto-Weather/)** · **[Get the Android app](#android-app)**

<p>
  <img src="docs/now.png" width="260" alt="Phone screen with current weather, a thunderstorm watch and a wet road hint">
  <img src="docs/forecast.png" width="260" alt="Phone screen with the hourly rain and temperature forecast">
</p>

![Preview of the Android Auto screen with current weather, rain in the next hour and the next five hours](docs/android-auto.png)

<sub>Screenshots use sample data. The car screen is the preview built into the web app.</sub>

## Features

- **Rain:** when it starts or stops within the next hour, and an animated radar map
- **Driving hints:** storm and hail risk, road surface, sun glare, fogged windows, morning frost, and driver fatigue linked to weather
- **Best time to leave:** the next 12 hours rated for rain, ice, visibility and wind
- **Forecast:** hourly and 7-day, plus good days for a car wash
- **Air quality**
- **Warnings for Poland:** official IMGW warnings matched to your county
- **Voice alerts:** spoken weather alerts, and an optional spoken briefing written by Gemini
- **Android widgets:** four sizes for the home screen

![Three of the four Android home screen widgets](docs/widgets.png)

## Web app

The [hosted version](https://nikarmo.github.io/Auto-Weather/) needs no account or API key, and you can install it from the browser. It is a static site without a server, so the Gemini briefing and the OpenWeather and Google providers are not available there. They work when you run the server yourself.

### Run it locally

You need Node.js 22 and [Bun](https://bun.sh) or npm.

```bash
git clone https://github.com/nikarmo/Auto-Weather.git
cd Auto-Weather
bun install        # or: npm install
npm run dev        # http://localhost:3000
```

API keys are optional. To use them, copy `.env.example` to `.env`:

| Variable | Enables |
| --- | --- |
| `GEMINI_API_KEY` | Spoken Gemini briefing |
| `OPENWEATHER_API_KEY` | OpenWeather as a data source |
| `GOOGLE_MAPS_API_KEY` | Google Weather as a data source |

Leave a variable empty if you don't have a key for it.

| Command | What it does |
| --- | --- |
| `npm test` | Runs the tests |
| `npm run lint` | Checks types |
| `npm run build` | Builds the web app into `dist/` |

## Android app

Requires Android 8.0 or newer.

Download the [newest APK](https://nikarmo.github.io/Auto-Weather/AutoWeather.apk) on your phone and open it to install.

The app checks for a new version when you open it, at most every 12 hours, and shows an **Update** button. You can also check under **Places**. Android always asks you to confirm the installation.

These are debug builds meant for testing, signed with a key that is public in this repository, so download them only from the link above. Android Auto hides apps installed this way by default; [the Android guide](android-auto/README.md#testing-on-android-auto) explains how to test in a car or on a simulator, and how to build the app yourself.

## Project layout

| Path | Contents |
| --- | --- |
| `src/` | Web app (React, TypeScript, Tailwind) |
| `server.ts`, `server/` | Express server: data proxy, IMGW warnings, Gemini briefing |
| `android-auto/` | Android phone app, widgets and Android Auto app (Kotlin) |
| `tests/` | Tests for the web app and server |

Every push to `main` builds a new APK, then publishes it together with the web app.

## Data sources

[Open-Meteo](https://open-meteo.com/) (forecast and air quality), [RainViewer](https://www.rainviewer.com/) and [IMGW-PIB](https://danepubliczne.imgw.pl/) (radar), IMGW-PIB (warnings and stations), [GIOŚ](https://powietrze.gios.gov.pl/) (air quality in Poland), Esri (base map), and [OpenStreetMap](https://www.openstreetmap.org/copyright) and BigDataCloud (place names).

Driving hints are estimates based on weather data. Always judge the road for yourself.
