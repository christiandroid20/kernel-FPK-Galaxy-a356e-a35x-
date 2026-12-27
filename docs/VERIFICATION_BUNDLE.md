# FPK A35 — paquete de verificación

El builder produce un **paquete ZIP de diagnóstico NO FLASHEABLE** por cada combinación Android/variante.

## Qué incluye

- Artefactos crudos de compilación (Image ARM64, .config, DTB/DTBO, módulos y símbolos).
- `manifest.json` con dispositivo objetivo, versión de fuente, variante, commit, ID de ejecución, checks, tamaños y SHA-256 por archivo.
- `README-NOT-FLASHABLE.txt` dentro del ZIP y suma SHA-256 externa.

## Validaciones automáticas

- Presencia de los archivos requeridos.
- Cabecera ARM64 de Image.
- Verificación de SHA256SUMS producido por el builder.
- Al menos un módulo .ko y un DTBO.
- Coincidencia entre Android/variante seleccionados y source.txt.
- KernelSU desactivado.

## Limitaciones explícitas

Este ZIP **no es** un instalador de recovery, AnyKernel, boot.img, Odin TAR ni TAR.MD5. No debe flashearse. La compilación correcta no demuestra que el kernel arranque en el firmware instalado. El manifiesto deja explícito que falta confirmar el PDA/build exacto y la compatibilidad de la cadena de arranque.

No se generan imágenes de arranque, no se modifica el firmware ni se afirma compatibilidad con TWRP, Fuchs, Black Pitch o SHRP sin pruebas independientes.
