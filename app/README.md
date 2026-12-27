# FPK Kernel Manager 0.3.0-dev

Aplicación Android Java nativa de inventario y diagnóstico sin root. El objetivo inicial es funcionar en Samsung One UI y ROMs AOSP/LineageOS/GSI sin exigir privilegios ni modificar el sistema.

## Alcance de esta etapa

- Apertura y diagnóstico sin root.
- Detección de versión Android, modelo, kernel e interfaces FPK CPU/GPU disponibles.
- Lectura de batería y frecuencia de pantalla mediante APIs Android.
- Registro local y selector de apariencia.
- Tema estándar neutral predeterminado y tema Christy Retro opcional.
- No requiere ni ejecuta su; no escribe en sysfs, Settings Provider ni particiones.
- No registra servicios de arranque ni aplica perfiles automáticamente.

## Compatibilidad

El Manager puede ejecutarse como aplicación de diagnóstico en One UI y ROMs no propietarias desde Android 8.0 (API 26). La disponibilidad de cada lectura depende de permisos y de lo que expongan el kernel y la ROM. Detectar una interfaz no demuestra que sea seguro escribir en ella.

Los controles de CPU/GPU, ajustes de pantalla, instalación del kernel y operaciones privilegiadas quedan fuera de esta versión hasta disponer de interfaces versionadas, validación por dispositivo, restauración comprobada y consentimiento explícito. No se promete compatibilidad bancaria ni con Google Wallet.

## Compilación

El prototipo usa Java y Android SDK. La compilación/firma de distribución debe migrarse a Gradle y Android Gradle Plugin con versiones fijadas. No distribuir APK firmado con claves efímeras de CI como actualización estable.

## Identidad

Maintainer: Christy Vela. La identidad de autoría no altera ni suplanta Verified Boot, Play Integrity ni la certificación del fabricante.
