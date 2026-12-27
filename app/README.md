# FPK Kernel Manager 0.2 — prototipo

Aplicación Android Java experimental. No es una interfaz final ni una herramienta validada para uso general.

## Funciones presentes en el prototipo

- Lectura de modelo, kernel, batería, frecuencias y zonas térmicas disponibles.
- Detección de las interfaces FPK CPU y GPU.
- Perfiles CPU/GPU provisionales, modo personalizado y restauración.
- Ajustes de refresco de One UI marcados como experimentales.
- Aplicación opcional al arranque y registro local.
- Selector de apariencia: tema estándar neutral predeterminado y tema Christy Retro opcional.

## Limitaciones importantes

- Para escribir en nodos protegidos se requiere Root. Sin Root, la app debe permanecer en modo lectura.
- Los perfiles no están medidos en el SM-A356E.
- Los nodos GPU y los ajustes de pantalla deben detectarse y validarse en el firmware exacto antes de mostrarse como controles.
- No hay compatibilidad demostrada con One UI, AOSP, LineageOS ni GSI.
- El APK generado por `build.sh` usa una clave efímera y no sirve para actualizaciones persistentes.

## Compilación de desarrollo

El script `build.sh` requiere Android SDK platform 23, JDK, `aapt`, `apksigner`, `zipalign` y `dalvik-exchange`. Puede indicarse otro Android JAR con `ANDROID_JAR=/ruta/android.jar`.

El APK es únicamente un artefacto experimental. No distribuirlo como versión estable.
