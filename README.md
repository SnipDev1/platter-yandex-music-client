# Platter

Кроссплатформенный виниловый клиент Яндекс Музыки на **Kotlin Multiplatform + Compose Multiplatform** для **Android**, **Windows** и **Linux** с единой кодовой базой.

## Возможности
- **Интерактивный виниловый проигрыватель**:
  - Живой свайп треков: свайп справа налево выдвигает следующий диск справа, слева направо — предыдущий.
  - Короткое удержание (~180 мс) + вращение диска: инерционная перемотка с гибридным скраббингом реального аудио (`ScrubAudioBuffer` + PCM-семплы).
  - Нажатие на тонарм: снятие/постановка иглы (пауза/пуск), настраиваемый виниловый треск и клик иглы.
- **Синхронизация Яндекс Музыки и совместное прослушивание**:
  - Вход через Яндекс ID (WebView OAuth / встроенный Chromium JCEF на десктопе или токен); хранение токена в Android KeyStore, Windows DPAPI или Linux Secret Service / AES-GCM.
  - Моя волна (`/rotor/session/*` с тонкой настройкой), «Мне нравится», подборки, плейлисты, альбомы, страница исполнителя, глобальный поиск, синхронизированные тексты (LRC), Lossless (FLAC) и офлайн-кеширование.
  - Совместные комнаты прослушивания и синхронизация устройств (Ynison).
- **Интеграция с ОС**:
  - **Android**: Media3, системная медиа-карточка на экране блокировки, Material You.
  - **Windows + Linux**: встроенный FFmpeg 7.1, HTTP range-кеш, локальная музыка по выбранным папкам (`jaudiotagger`), MPRIS2 D-Bus (Linux), глобальные медиа-клавиши, системный трей, одиночный инстанс для deep-link, горячие клавиши (`Space`, `←`/`→`, `Shift+←`/`→`, `Ctrl+L`, `Esc`).
- **Интерфейс и статистика**: Liquid Glass и живое пламя на AGSL/SkSL-шейдерах, динамический фон под обложку, итоги прослушивания и экспорт PNG-постера.
- **Автообновления**: проверка и скачивание новых сборок из GitHub Releases.

## Сборка

### Тесты и компиляция всех таргетов
```bash
./gradlew :shared:testDebugUnitTest :shared:desktopTest :app:compileDebugKotlin :desktopApp:compileKotlin
```

### Android
```bash
./gradlew :app:assembleRelease
```
Для подписи APK задайте `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` в `local.properties` или переменных окружения.

### Desktop (Windows / Linux)
```bash
# Запуск в dev-режиме
./gradlew :desktopApp:run

# UberJAR под текущую ОС или универсальный (Windows + Linux)
./gradlew :desktopApp:packageUberJarForCurrentOS
./gradlew :desktopApp:packageUberJarForCurrentOS -Pplatter.desktopTarget=all

# Нативные пакеты текущей ОС (.deb, .rpm, .AppImage на Linux; .exe, .msi на Windows)
./gradlew :desktopApp:packageDistributionForCurrentOS
```

## CI / Релизы (GitHub Actions)
- [ci.yml](.github/workflows/ci.yml) — автоматические тесты и компиляция Android + Desktop при push/PR в `main`.
- [release.yml](.github/workflows/release.yml) — при теге `v*` (или ручном запуске `workflow_dispatch`) собирает Android APK, Windows (`.exe`, `.msi`, `-portable.zip`, `.jar`), Linux (`.deb`, `.rpm`, `.AppImage`, `-portable.tar.gz`, `.jar`) и универсальный `.jar`, публикуя всё в GitHub Release.
  - Для подписи Android APK в CI добавьте секреты репозитория: `ANDROID_KEYSTORE_BASE64`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.
