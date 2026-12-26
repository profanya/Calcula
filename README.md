# Калькула

Нативный Android-калькулятор на Kotlin + Jetpack Compose + Material 3 Expressive.
Тёмно-зелёная тема, 8 цветовых схем, анимации «круг ↔ квадрат», плавающая нижняя панель,
история, память, научный режим, нативный C++/JNI движок.

## Возможности

- Простой и научный режимы
- История до 100 записей
- Память MC/MR/M+/M- и константы π, e, ANS
- 8 цветовых тем и режим углов DEG/RAD
- Плавающая панель с пилюлей, тапом и свайпами
- Нативный движок C++/JNI + CMake

## Скриншоты

| Файл | Экран |
|---|---|
| screenshots/simple.png | Простой |
| screenshots/scientific.png | Научный |
| screenshots/history.png | История |
| screenshots/memory.png | Память |
| screenshots/settings.png | Настройки |

## Сборка

Требования: JDK 17+, Android SDK 37.2 (preview), NDK, CMake 3.22.1, Gradle 9.x.

```powershell
gradle assembleDebug
gradle assembleRelease
```

## Технологии

- Kotlin 2.x, Jetpack Compose
- Material 3 Expressive 1.6.0-alpha03
- AGP 9.x (built-in Kotlin, new DSL)
- CMake + NDK (C++/JNI)

## Лицензия

MIT
