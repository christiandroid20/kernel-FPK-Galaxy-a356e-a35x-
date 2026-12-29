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
