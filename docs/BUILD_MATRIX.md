# FPK A35 — matriz de compilación

El workflow `.github/workflows/kernel-build.yml` usa casillas booleanas para permitir seleccionar varias versiones Android y varios perfiles en una sola ejecución manual. La matriz es el producto cartesiano de las selecciones, sin combinaciones duplicadas.

## Entradas de GitHub Actions

### Versiones Android (selección múltiple)
- Android 15 / One UI 7 / Linux 5.15.153
- Android 16 / One UI 8 / Linux 5.15.180
- Android 17 / One UI 9 / Linux 5.15.197

### Perfiles (selección múltiple)
- `fpk-stock`: base FPK, sin MGLRU ni ZRAM LZ4 opcional.
- `fpk-mglru`: MGLRU habilitado; conserva el codec ZRAM de la fuente.
- `fpk-performance`: MGLRU + selección predeterminada ZRAM LZ4.

### SUSFS y motor de superusuario
- `susfs`: `0` o `1`. El selector se valida contra el manifest correspondiente a cada Android. Los tres ports están actualmente `port_pending`, por lo que SUSFS=1 se rechaza antes de compilar.
- `root_engine`: `clean`, `kernelsu-next`, `apatch` o `magisk`. Por ahora solo `clean` pasa el preflight. Los otros motores se rechazan hasta completar su integración y revisión independientes frente a RKP/KDP/DEFEX/PROCA/CFI/SELinux. No se desactivan protecciones Samsung para forzar una compilación.

## Matriz y ejemplos

Cada combinación Android × perfil genera un job independiente:

| Selección | Resultado |
|---|---:|
| Android 15 + los tres perfiles | 3 kernels |
| Las tres versiones + Performance | 3 kernels |
| Las tres versiones + los tres perfiles | 9 kernels |

El workflow limita el paralelismo a 3 jobs. Cada artefacto identifica Android, perfil, SUSFS y motor. Las fuentes Samsung se descargan desde el release `samsung-sources` y se verifican con SHA-256 antes de extraerlas.

## Validaciones de selección y artefactos

- `tools/create_build_matrix.py` valida las casillas, crea la matriz y rechaza selecciones vacías, motores no validados y SUSFS pendiente.
- `tools/verify_build_selection.py` compara las opciones solicitadas con `.config`, `source.txt` y `susfs-integration-report.json` después de compilar.
- El instalador AnyKernel3 y el bundle diagnóstico vuelven a comprobar que la selección SUSFS coincida con el reporte real.
- Cada job publica checkpoint crudo, ZIP AnyKernel3, SHA-256, bundle de verificación y logs diagnósticos en caso de error.

## Estado de las integraciones

- SUSFS tiene auditoría de compatibilidad, selector fail-closed y manifests por fuente. A15/A16/A17 siguen `port_pending`; no se afirma que SUSFS esté integrado.
- Clean es el único motor de superusuario construible actualmente (sin root).
- KernelSU-Next, APatch y Magisk requieren integración y validación independientes.
- Los tres perfiles conservan las asignaciones de configuración verificadas por el builder.

## Validación pendiente

- [ ] Ejecutar GitHub Actions en esta rama con Android 15 + fpk-stock + SUSFS=0 + Clean.
- [ ] Ejecutar la matriz 3×3 sin SUSFS para comprobar los nueve jobs.
- [ ] Portar y revisar SUSFS en cada fuente Samsung antes de habilitar SUSFS=1.
- [ ] Integrar y validar cada motor de superusuario antes de permitir su build.
- [ ] Comparar logs, configuración, DTB/DTBO, módulos y hashes de las tres fuentes.
- [ ] Validar arranque y estabilidad en hardware real.
