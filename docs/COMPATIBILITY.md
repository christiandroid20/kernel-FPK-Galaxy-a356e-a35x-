# Matriz de compatibilidad

No se afirma compatibilidad por número de Android ni por nombre de ROM. Cada fila requiere comprobar la versión exacta de firmware, binary/bootloader, ABI de módulos, DTB/DTBO, vendor_boot, vendor_dlkm y AVB.

| Plataforma | Estado |
|---|---|
| Samsung One UI / Android 15 | Objetivo de referencia; sin arranque probado |
| Samsung One UI / Android 16 | Fuente auditada; sin arranque probado |
| Samsung One UI / Android 17 | Fuente auditada; sin arranque probado |
| AOSP | Sin probar |
| LineageOS | Sin probar |
| GSI basada en AOSP | Sin probar |
| GSI derivada de One UI | Sin probar |

## Regla de selección

La base debe corresponder al firmware instalado y al binary del dispositivo. Un kernel construido desde una fuente de otra versión puede no ser compatible aunque el número mayor de Android parezca cercano. No se intenta evadir anti-rollback.
