# Resumen de hitos recibidos

Este documento conserva el estado que aparece en los informes del paquete entregado. No convierte los hitos en aprobaciones de producción.

| Hito | Área | Estado reportado |
|---|---|---|
| 1 | Auditoría de fuente Android 15 | Informe estático; firmware exacto del teléfono pendiente |
| 2 | Kernel stock | Preparado, pero compilación completa pendiente |
| 3 | GitHub Actions | Workflow preparado; ejecución integral no documentada |
| 4 | KernelSU-Next | Integración experimental y análisis de riesgo RKP/KDP; no enlazado como Image |
| 5 | CPU FPK | Código freq_qos compilado como subconjunto; porcentajes sin medir |
| 6 | GPU Mali | Auditoría; sin cambios en el driver |
| 7 | Pantalla | Auditoría de modos existentes; controles de app no validados |
| 8 | Perfiles | Perfiles preliminares; sin mediciones de rendimiento/consumo |
| 9 | Manager | APK 0.2 experimental; no probado en emulador ni dispositivo |
| 10 | GSI | Investigación; ninguna GSI probada |
| 11 | One UI / Binary | Investigación; requiere confirmar firmware y bootloader exactos |
| 12 | Paquete | Empaquetador de artefactos de compilación; no produce ZIP flasheable |

## Hallazgos técnicos preservados

- Defconfig base: `s5e8835-a35xjvxx_defconfig`.
- GPU activa descrita en la auditoría: Mali Valhall r38p1. Las ramas r32p1 y r44p0 del árbol no se deben activar por suposición.
- Los DTBO del A35 se solicitan explícitamente en el builder porque el build general no los generaba en las pruebas recibidas.
- MODVERSIONS y TRIM_UNUSED_KSYMS obligan a comparar CRC y símbolos de los módulos del firmware exacto.
- Las tablas DT de CPU/GPU no demuestran que el dispositivo tenga margen de overclock. Este proyecto no habilita overclock ni cambios de voltaje.
- El kernel por sí solo no actualiza Vulkan/GLES: las bibliotecas userspace pertenecen al firmware.

## Limitaciones de esta importación

Se importó el prototipo del Manager, el código FPK CPU, el builder, las herramientas de diagnóstico y los informes de estado. Se excluyeron los ZIP binarios de Samsung (fuentes externas de gran tamaño), las claves de firma y el parche privado de integración KernelSU-Next. Los registros extensos y los paquetes históricos de cada hito permanecen en los archivos originales entregados; no se afirma que todos se hayan replicado byte por byte en Git.
