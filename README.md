# M3E Player

**RU:** Музыкальный плеер для Android в стиле **Material 3 Expressive** (Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer). Автоматически подтягивает обложки (единую обложку на весь альбом) и синхронизированные тексты песен, собирает коллекции артистов и альбомов и динамически адаптирует цвета интерфейса под обложку трека или системную палитру Material You.

**EN:** An Android music player designed with **Material 3 Expressive** (Kotlin + Jetpack Compose + Material 3 + Media3 ExoPlayer). Automatically fetches cover art (applying a single unified album cover to all tracks in an album) and synchronized LRC lyrics, organizes music into Artist and Album collections, and dynamically adapts interface colors to the playing track's artwork or Android Material You system colors.

---

## 🇷🇺 Возможности

- **Material 3 Expressive UI** (`MaterialExpressiveTheme`, `MotionScheme.expressive()`):
  - Пружинные анимации, органические формы `MaterialShapes`, индикатор `ContainedLoadingIndicator` и компактная навигация `ShortNavigationBar`.
  - Интерактивный волнистый ползунок прогресса (плавная синусоидальная волна во время воспроизведения и выравнивание на паузе).
  - Морфирующая кнопка Play/Pause (плавное изменение формы между кругом и скруглённым прямоугольником).
- **Динамическая цветовая палитра (переключатель в настройках)**:
  - **Из обложки песни** — извлечение палитры из обложки текущего трека (`QuantizerCelebi` + `Score` + HCT-схемы `SPEC_2025`: *Expressive*, *Яркая*, *Тональная*). Если обложка не найдена — автоматически используется стандартная палитра.
  - **Цвета системы (Material You)** — системная динамическая палитра Android 12+ из обоев устройства.
  - **Стандартный цвет** — фирменная палитра Material 3 Expressive.
  - Светлая, тёмная и системная темы оформления.
- **Автозагрузка обложек и синхронизированных текстов**:
  - **Единая обложка на альбом** — все песни одного альбома используют один ключ обложки (`artworkKey == albumKey`), поэтому ко всем трекам альбома применяется одна и та же обложка.
  - Поиск обложек по названию и исполнителю (iTunes Search API → Deezer API → MusicBrainz / Cover Art Archive) и портретов артистов с кэшированием в Room.
  - Поиск синхронизированных LRC-текстов (LRCLIB + локальные `.lrc` + резервный Lyrics.ovh) с автопрокруткой, подсветкой активной строки и перемоткой по нажатию на строку.
- **Коллекции, папки, язык и ручное редактирование**:
  - Автоматические коллекции **Альбомы** и **Артисты** с фильтрацией служебных папок (`Download`, `Music` и др.).
  - Выбор папок для импорта музыки в настройках (галочки по найденным папкам устройства + добавление произвольных папок через системный выбор папок SAF и импорт отдельных аудиофайлов).
  - Ручное редактирование названий песен, исполнителей, альбомов и выбор собственных обложек из галереи (с автоматическим применением единой обложки ко всему альбому и обновлением динамической палитры).
  - Переключение языка интерфейса в настройках (**Система / Русский / Английский**) с мгновенным применением без перезапуска.
  - Фоновое воспроизведение на базе Media3 `ExoPlayer` и `MediaSessionService`, компактный переключатель «Плеер / Текст», не прокручиваемый экран плеера с кнопками **Перемешать** и **Повтор одного трека**, свайп мини-плеера вниз для полного закрытия очереди и уведомления, очередь воспроизведения и обложка на экране блокировки.

---

## 🇬🇧 Features

- **Material 3 Expressive UI** (`MaterialExpressiveTheme`, `MotionScheme.expressive()`):
  - Spring-driven motion, expressive `MaterialShapes` polygons, `ContainedLoadingIndicator`, and `ShortNavigationBar`.
  - Interactive wavy progress scrubber (animated sine wave while playing, flattening smoothly when paused).
  - Morphing Play/Pause hero button transitioning smoothly between a circle and a rounded squircle.
- **Dynamic Interface Theming (Configurable in Settings)**:
  - **From Track Cover Art** — extracts a full Material 3 Expressive (`SPEC_2025`) color scheme from the active track's artwork via `QuantizerCelebi` + `Score` + HCT (*Expressive*, *Vibrant*, or *Tonal Spot*). Automatically falls back to the default palette when no cover is found.
  - **System Colors (Material You)** — uses Android 12+ wallpaper-based system dynamic colors.
  - **Default Palette** — always uses the curated Material 3 Expressive palette.
  - Supports System, Light, and Dark appearance modes.
- **Automatic Artwork, Unified Album Covers & Synced Lyrics**:
  - **Unified Album Artwork** — every track belonging to the same album shares a single `artworkKey == albumKey`, guaranteeing the exact same album cover across all songs in that album.
  - Automatic cover art lookup by title & artist (iTunes Search API → Deezer API → MusicBrainz / Cover Art Archive) plus artist portraits, cached locally with Room.
  - Automatic time-synced LRC lyrics via LRCLIB (plus local `.lrc` sidecars and Lyrics.ovh fallback) with live auto-scrolling, highlighted active line, and tap-to-seek.
- **Collections, Folder Selection, Language Switcher & Manual Editing**:
  - Automatically organizes local audio into **Albums** and **Artists** collections while filtering out generic OS folders (`Download`, `Music`, etc.).
  - Configurable music import folders in Settings (per-folder checkboxes for MediaStore folders + custom folder picker via SAF `OpenDocumentTree` and individual file import).
  - Manual editing of track titles, artists, album names, and custom cover art from gallery (automatically applying album covers across all songs in an album and refreshing dynamic colors).
  - In-app language switcher in Settings (**System / Russian / English**) with instant switching without restarting.
  - Background playback via Media3 `ExoPlayer` & `MediaSessionService`, snug Player/Lyrics pill switcher, non-scrollable Now Playing layout with bottom **Shuffle** and **Repeat-One** buttons, swipe-down mini-player dismissal (clearing queue and status bar media notification), live queue management, and lockscreen artwork controls.

---

## 📥 Скачать APK / Download APK

- **Релиз / Release:** [M3E Player v1.2.0](https://github.com/kulykp47/m3e_player/releases/tag/v1.2.0)
- **Прямая загрузка / Direct APK download:** [m3e-player-v1.2.0.apk](https://github.com/kulykp47/m3e_player/raw/v1.2.0/releases/m3e-player-v1.2.0.apk) (Android 8.0+, подписанный APK / signed APK, 4.0 MB)

## 🛠 Сборка / Build

Требуется Android SDK 36 и JDK 17+ / Requires Android SDK 36 and JDK 17+:

```bash
./gradlew testDebugUnitTest assembleRelease
```

Готовый подписанный APK / Signed release APK: `app/build/outputs/apk/release/app-release.apk`.
