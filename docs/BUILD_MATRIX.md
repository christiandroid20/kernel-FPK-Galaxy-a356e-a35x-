# FPK A35 — compilación por base Android

El workflow `.github/workflows/kernel-build.yml` permite compilar de forma independiente las fuentes Samsung Android 15, 16 y 17. En una sola ejecución manual se pueden proporcionar una, dos o las tres URL; cada fuente se ejecuta en un job separado.

## Entradas

- `source_url_a15`: URL HTTPS del ZIP oficial Samsung SM-A356E Android 15.
- `source_url_a16`: URL HTTPS del ZIP oficial Samsung SM-A356E Android 16.
- `source_url_a17`: URL HTTPS del ZIP oficial Samsung SM-A356E Android 17.
- `variant`: `stock` o `fpk`.

El builder verifica el SHA-256 del archivo descargado contra la lista permitida de `build.sh`. Por tanto, una URL HTTPS arbitraria no basta: el contenido debe corresponder exactamente a una fuente conocida. La matriz confirma además que la versión detectada coincida con la entrada del job.

## Qué genera

Cada job produce artefactos de compilación separados, identificados por Android y variante. Incluyen Image, configuración final, System.map, Module.symvers, DTB/DTBO, módulos y hashes.

**No son imágenes flasheables ni instaladores.** No contienen una combinación validada de boot/vendor_boot, ramdisk, AVB, vbmeta ni recuperación. No se deben instalar.

## Dependencias que aún requieren cierre

El builder conserva referencias de Clang y herramientas Android; los refs móviles de build-tools deben quedar fijados a commits inmutables y contrastados con la receta Samsung exacta antes de declarar la compilación reproducible. El código FPK CPU debe compilarse y probarse por separado en cada árbol. La variante inicial recomendada para establecer baseline es `stock`, sin FPK ni KernelSU.

## Estado

- [x] Separación de entradas A15/A16/A17.
- [x] Jobs independientes con ejecución paralela.
- [x] Validación HTTPS y SHA-256 de fuente.
- [x] Comprobación de versión detectada.
- [x] Artefactos separados por base y variante.
- [ ] Ejecutar con los ZIP oficiales exactos.
- [ ] Comparar logs, configuración, DTB/DTBO y módulos.
- [ ] Fijar los commits exactos de todos los build tools.
- [ ] Validar el driver FPK CPU en las tres fuentes.
- [ ] Crear empaquetado instalable solo después de identificar y verificar las particiones y la ruta de recuperación del firmware exacto.

## Paquete de verificación automático

Después de validar los artefactos, cada job crea un ZIP separado llamado
`FPK-A35-VERIFY-...`. Es un paquete **NO FLASHEABLE** que incluye los artefactos
crudos, `manifest.json`, hashes por archivo y el resultado de comprobaciones
sobre la cabecera ARM64, módulos, DTBO, fuente Android, variante FPK y KSU
desactivado. También se publica como un segundo artifact de Actions junto a los
artefactos de compilación originales.

Este paquete facilita auditorías y comparación entre builds; no es un recovery
ZIP, AnyKernel, boot.img, Odin TAR ni TAR.MD5. Una ejecución exitosa no certifica
que el kernel arranque en el firmware instalado.
