# FPK Recovery Analyzer

## Ejecución
1. Abre **Actions → FPK Recovery Analyzer → Run workflow**.
2. Deja la URL predeterminada de Resources.zip.
3. Ejecuta el workflow. El ZIP se descarga en el runner; no se añade al repositorio.
4. Descarga el artifact fpk-recovery-audit-*.

## Salidas
- REPORT.md: resumen de particiones y formatos detectados.
- inventory.csv: ruta, tamaño y clasificación de cada entrada.
- selected-configs.txt: candidatos fstab, init, VINTF, cifrado, KeyMint, Gatekeeper, TEEGRIS y USB.
- image-inspection/: imágenes candidatas y árboles EXT4/EROFS extraídos cuando sea posible.

## Seguridad y límites
El analizador no ejecuta contenido del ZIP, no toca el teléfono, no lee ni modifica /data y no genera imágenes flasheables. Las imágenes Android sparse y super.img requieren una fase posterior con simg2img/lpunpack. Los resultados son indicios para auditoría, no una validación de compatibilidad.
