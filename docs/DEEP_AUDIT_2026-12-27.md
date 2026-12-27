# FPK A35 — auditoría profunda y criterios de seguridad

Fecha: 2026-12-27  
Rama revisada: `work/fpk-integration-audit`  
Objetivo: Samsung Galaxy A35 5G SM-A356E  
Estado: **experimental; no flashear**

## Resumen ejecutivo

El material recibido y el contenido de esta rama permiten continuar el desarrollo, pero todavía no existe evidencia de un kernel FPK completo compilado, arrancado y validado en el SM-A356E. Las pruebas verdes actuales son pruebas Java del núcleo del Manager y comprobaciones estáticas; no son compilaciones del kernel.

La prioridad del proyecto es preservar el comportamiento de One UI stock y sus dependencias de seguridad. La compatibilidad bancaria, Google Wallet, biometría y Play Integrity no se puede prometer por conservar una fuente Samsung ni por añadir una firma de autoría.

## Fuentes verificadas

- Android 16: `SM-A356E_16_Opensource.zip`, SHA-256 `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751`.
- Android 17: `SM-A356E_17_Opensource.zip`, SHA-256 `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c`.
- Ambos ZIP internos pasan `unzip -t`.
- Los README_Kernel de Android 16 y 17 indican Clang `r450784d`, `PLATFORM_VERSION=13`, `TARGET_SOC=s5e8835`, `LLVM=1`, `ARCH=arm64` y el defconfig `s5e8835-a35xjvxx_defconfig`.
- La fuente Android 15 completa no está incluida en el segundo paquete recibido; el hash esperado figura en el builder, pero debe verificarse con el ZIP real antes de ejecutar ese build.

## Hallazgos del builder

1. El workflow `.github/workflows/kernel-build.yml` acepta **una sola** `source_url` por ejecución y una variante `stock` o `fpk`. No genera automáticamente los tres kernels A15/A16/A17 en una misma ejecución. Para obtener tres resultados se necesitan tres ejecuciones o una futura matriz de fuentes verificadas.
2. El builder reconoce tres hashes, pero solo se han aportado y comprobado aquí los ZIP A16 y A17.
3. Las referencias de build-tools `master-kernel-build-2022` son ramas móviles. Para reproducibilidad deben fijarse a commits después de una compilación completa exitosa y registrar esos commits.
4. El workflow instala dependencias del host y valida sintaxis, pero las acciones verdes existentes no corresponden a este workflow de kernel. No hay ejecución de kernel build confirmada.
5. El builder copia `Image`, DTB, DTBO, `.config`, `Module.symvers`, `System.map` y módulos. No construye ni valida un `boot.img`, `vendor_boot.img` ni instalador flasheable.
6. La comprobación de módulos solo verifica que haya al menos un `.ko`; no demuestra compatibilidad con `vendor_dlkm`, símbolos, CRC, ABI ni módulos exactos del firmware instalado.
7. La lista de DTBO debe verificarse como objetivos existentes en cada fuente y compararse con el DTBO/DTB del firmware exacto antes de distribuir artefactos.

## Hallazgos de FPK CPU

- `fpk_cpu.c` usa `freq_qos` y las frecuencias de la tabla de cada política; no introduce voltajes ni frecuencias fuera de tabla. Esto es una buena restricción de diseño.
- Los perfiles contienen porcentajes provisionales y no medidos. No deben anunciarse como presets de rendimiento hasta medir temperatura, consumo, estabilidad y rendimiento frente a stock.
- El nodo se crea con `__ATTR_RW(profile)`; por el modo estándar sysfs, la escritura queda restringida a root. Por tanto, la app normal no puede aplicar perfiles sin una interfaz de privilegios adicional.
- No se deben abrir permisos globales de escritura en sysfs ni conceder capacidades amplias a la app. Si se requiere control sin root, diseñar un servicio mediador mínimo con permisos SELinux explícitos y superficie de comandos cerrada; no cambiar SELinux a permissive.
- Antes de activar FPK en builds de usuario, revisar el ciclo de vida de políticas cpufreq, callbacks del notifier, desmontaje/retirada de solicitudes QoS, manejo de errores y comportamiento al crear/eliminar políticas en cada árbol 5.15.153/180/197.

## KernelSU-Next

- La rama no incluye el parche experimental `ksu-sin-ocultamiento.patch`; solo contiene documentación sobre su exclusión.
- El builder rechaza `KSU=1` si el parche no está presente. El workflow mantiene `KSU=0`.
- No integrar KernelSU-Next ni Magisk en el perfil base de One UI hasta completar una revisión de código y una matriz de compatibilidad con RKP, KDP, DEFEX, PROCA, CFI, LTO y SELinux.
- No desactivar protecciones Samsung para forzar la integración. Si la coexistencia segura no se demuestra, KSU queda como variante experimental separada y no se anuncia como compatible con el perfil stock.

## Verified Boot e integridad

La identidad de autoría `Christy Vela / FPK Kernel` puede incluirse en metadatos, documentación, banner de build y manifiesto firmado del artefacto. Esa firma de autoría no equivale a la firma OEM de arranque.

Android Verified Boot vincula el estado del dispositivo con la raíz de confianza y el estado real del bootloader. Un kernel modificado no puede convertir legítimamente un estado desbloqueado en locked/green mediante cambios en propiedades de Android. No implementar spoofing de bootloader, Play Integrity, atestación, KeyMint ni señales de seguridad para engañar aplicaciones. Mantener reportes honestos y probar compatibilidad real.

Referencias:
- https://source.android.com/docs/security/features/verifiedboot/device-state
- https://source.android.com/docs/security/features/verifiedboot/boot-flow

## Matriz de validación obligatoria

| Área | Evidencia requerida antes de marcar PASS |
|---|---|
| A15/A16/A17 | ZIP fuente verificado, commit/toolchain fijados, build completo reproducible |
| Arranque | firmware/binary coincidente, boot chain y particiones documentadas |
| Módulos | comparación con vendor_dlkm, símbolos/CRC/ABI y módulos requeridos |
| DTB/DTBO | correspondencia con firmware y revisión de overlays |
| SELinux | Enforcing; AVC revisados; sin permisos amplios |
| Biometría | HAL, TEE/KeyMint y autenticación probados en dispositivo |
| Cámara/audio/sensores | pruebas funcionales y logs |
| Seguridad Samsung | RKP/KDP/DEFEX/PROCA y mitigaciones conservadas |
| Banca/Wallet | pruebas separadas y observacionales; nunca se garantiza aceptación |
| Recuperación | método de retorno a firmware stock comprobado antes de cualquier prueba de arranque |

## Próximos pasos técnicos

1. Obtener el ZIP oficial A15 correspondiente al binary/firmware real del teléfono.
2. Confirmar el modelo exacto, número de compilación, binary de bootloader y versiones de vendor_boot/vendor_dlkm mediante un inventario no invasivo.
3. Ejecutar primero una compilación stock sin FPK y guardar logs y hashes.
4. Repetir en A16 y A17 usando fuentes independientes y toolchains fijados.
5. Comparar artefactos y módulos antes de activar FPK CPU.
6. Corregir y probar el driver FPK en cada base; mantener el modo de solo lectura del Manager mientras no exista un mediador de privilegios seguro.
7. Solo después evaluar KernelSU-Next en una rama separada, sin degradar las protecciones.
8. No crear paquetes flasheables ni releases hasta validar el formato de arranque y el procedimiento de recuperación.

## Estado de GitHub Actions observado

Las ejecuciones verdes visibles en la rama corresponden a:
- `FPK static checks`
- `FPK Manager core tests`

No se encontró una ejecución del workflow `FPK A35 kernel build`. Por tanto, no declarar el kernel compilado ni los tres artefactos generados.
