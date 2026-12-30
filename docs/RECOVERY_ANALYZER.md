# FPK Recovery Analyzer

## Ejecución
1. Abre **Actions → FPK Recovery Analyzer → Run workflow**.
2. Deja la URL predeterminada de `Resources.zip`.
3. Ejecuta el workflow y espera a que terminen las dos pasadas.
4. Descarga el artifact `fpk-recovery-audit-*`.

## Paso 1 — inventario inicial
- `REPORT.md`: resumen del ZIP, candidatos de partición y primera detección de formatos.
- `inventory.csv`: rutas, tamaños y clasificación de entradas.
- `selected-configs.txt`: candidatos de configuración identificados por nombre.

## Paso 2 — inspección Samsung
- `REPORT-step2.md`: formatos detectados después de descomprimir LZ4 y resumen de componentes.
- `inventory-step2.csv`: inventario de entradas y contenedores internos.
- `selected-configs-step2.txt`: textos recuperados de archivos ZIP/TAR internos que coinciden con fstab, init, VINTF, cifrado, KeyMint, Gatekeeper, TEEGRIS, USB/OTG y recovery.
- `SHA256.txt`: huella del archivo fuente.

El paso 2 reconoce imágenes Android boot, sparse, EXT4, EROFS y F2FS, además de contenedores ZIP/TAR. Los archivos binarios descomprimidos se mantienen temporalmente en el runner y se eliminan antes de publicar el artifact; el artifact contiene informes ligeros, no imágenes completas.

## Seguridad y límites
El análisis es estático: no ejecuta binarios ni scripts del firmware, no accede al teléfono, no toca `/data`, no manipula credenciales ni claves, y no flashea ni construye recovery. Detectar una partición o servicio no demuestra que sea compatible. La interpretación de cifrado Samsung, ODE, KeyMint/Gatekeeper y TEEGRIS requiere correlacionar los hallazgos de kernel, ramdisk, vendor y servicios de usuario.


## Paso 3 — inspección binaria de boot images y ramdisks

El paso 3 añade `tools/fpk_recovery_step3.py` y se ejecuta después de los pasos 1 y 2. Examina las entradas exactas `boot.img.lz4`, `recovery.img.lz4`, `init_boot.img.lz4` y `vendor_boot.img.lz4` del ZIP original. Las entradas faltantes o duplicadas se informan y no se sustituyen por suposiciones.

### Herramienta AOSP fijada

Se utiliza `unpack_bootimg.py` del proyecto AOSP `platform/system/tools/mkbootimg`, descargada desde el commit inmutable:

- Commit: `c40a04c0620c5a0dab87497857805b8d9b8a827a`
- Blob Git: `a3f1a508796b5af54216397b05637f1f5e692a3d`
- Origen: https://android.googlesource.com/platform/system/tools/mkbootimg/+/c40a04c0620c5a0dab87497857805b8d9b8a827a/unpack_bootimg.py

El workflow verifica el blob Git antes de ejecutar la herramienta y registra la ayuda de CLI. La herramienta identifica y desempaqueta Android Boot Images (`ANDROID!`) y Vendor Boot Images (`VNDRBOOT`), respetando las versiones de encabezado que soporta esa revisión AOSP.

### Formatos y ramdisks

El analizador identifica firmas conocidas como `ANDROID!`, `VNDRBOOT`, `AVB0`, Android sparse, CPIO newc/crc, GZIP, LZ4 frame/legacy, XZ, LZMA y ZSTD. La firma desconocida se informa como desconocida, no como imagen dañada.

Los ramdisks CPIO se recorren en memoria. Se validan longitudes, tamaños y alineación de encabezados; se rechazan rutas absolutas y traversal. No se escriben rutas del CPIO en el sistema de archivos, no se siguen enlaces simbólicos y no se ejecutan scripts o binarios. Los límites actuales son 2 GiB por imagen descomprimida, 1 GiB por ramdisk y 4 GiB acumulados de ramdisks.

### Artefacto

El workflow publica `fpk-recovery-audit-step3-<run_number>` con los informes de pasos anteriores y estos archivos:

- `REPORT-step3.md`
- `boot-images.csv`
- `ramdisk-inventory.csv`
- `ramdisk-init-files.txt`
- `ramdisk-fstab-comparison.txt`
- `security-dependencies.txt`
- `usb-host-audit.txt`
- `kernel-config-audit.txt`
- `ramdisk-module-audit.txt`: módulos `.ko` y archivos `modules.dep`, `modules.alias`, `modules.load*` encontrados dentro de los ramdisks.
- `ramdisk-module-elf-audit.txt`: metadatos ELF y `modinfo` de módulos recuperables desde CPIO, incluyendo `vermagic`, dependencias, `srcversion` y metadatos públicos de firma; no carga ni ejecuta módulos.
- `SHA256.txt`
- `TOOLCHAIN-INFO.txt`

Los binarios de imágenes, kernels y ramdisks permanecen en el directorio temporal del runner y se eliminan antes de publicar. No se publican datos de userdata, credenciales ni claves.

### Límites de interpretación

La presencia de un archivo `.rc`, ejecutable, módulo o referencia en un ramdisk no prueba que un servicio pueda arrancar en recovery. El análisis de seguridad y USB es evidencia estática; no demuestra desbloqueo de datos, disponibilidad de TEE ni funcionamiento real de USB Host/OTG. La auditoría de kernel se limita a configuraciones y módulos que existan en el checkout del repositorio. Si no hay `.config` o módulos, se registra como pendiente. Los módulos empaquetados en los ramdisks se inventarían por separado en `ramdisk-module-audit.txt`; la presencia en CPIO o en una lista de carga no demuestra compatibilidad ABI ni carga exitosa.

El workflow verifica el SHA-256 esperado de `Resources.zip`. Si se usa otra URL, también debe proporcionarse el hash esperado correspondiente. No modifica ni flashea imágenes, no modifica bootloader, metadata ni userdata, y no construye un recovery.

### Ejecución

En GitHub, abre **Actions → FPK Recovery Analyzer → Run workflow**, conserva la URL y SHA-256 predeterminados para el firmware de referencia y ejecuta. Descarga el artefacto `fpk-recovery-audit-step3-*` al finalizar.
