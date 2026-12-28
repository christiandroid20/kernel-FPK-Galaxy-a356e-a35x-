# Auditoría de seguridad Android multi-fabricante para FPK
Fecha: 2026-12-27
Rama: work/fpk-integration-audit
Alcance: arquitectura de arranque, root, atestación e integridad; investigación documental y revisión estática. No es una certificación de dispositivos.

## Resumen

FPK debe separar tres capas que a menudo se confunden:
1. **Estado real del bootloader y Verified Boot**, establecido por la cadena de arranque y el hardware de confianza.
2. **Integridad medida/atestada**, que puede incluir RootOfTrust, KeyMint/TEE/StrongBox y validación remota.
3. **Gestión de privilegios root**, que puede residir en ramdisk/userspace (Magisk) o integrarse en el kernel (KernelSU / KernelSU Next).

Una ROM o kernel no puede convertir de forma legítima un bootloader realmente desbloqueado en uno bloqueado cambiando propiedades de Android. FPK no debe falsificar atestación ni las señales de confianza de aplicaciones financieras. El objetivo de esta auditoría es preservar protecciones, identificar incompatibilidades y exponer un diagnóstico veraz.

## Modelo común de Android (multi-OEM)

AOSP define estados de Verified Boot:
- GREEN: bootloader bloqueado y cadena verificada con la raíz de confianza OEM.
- YELLOW: bootloader bloqueado, pero con una raíz de confianza configurada por el usuario.
- ORANGE: bootloader desbloqueado; no puede establecerse la misma cadena de confianza.
- RED: fallo de verificación.

El bootloader comunica el estado mediante bootconfig/cmdline, pero la atestación de hardware también puede describir la raíz de confianza, el estado de bloqueo, el estado verificado y el digest de vbmeta. Por eso, leer una propiedad de userspace no equivale a probar el estado que conserva el hardware seguro.

La transición de bloqueo/desbloqueo es persistente y, en dispositivos compatibles, requiere confirmación y borrado de datos. No se debe relockear un dispositivo con imágenes custom no verificadas para el modelo exacto: puede impedir el arranque y provocar pérdida de datos.

## Diferencias entre fabricantes

| Familia / ecosistema | Patrón general | Consideraciones para FPK |
|---|---|---|
| Samsung Galaxy | Boot chain y políticas OEM; integración con Knox y protecciones específicas del SoC/modelo. | RKP/KDP/DEFEX/PROCA, estado de garantía y componentes vendor deben tratarse como específicos de modelo y firmware. No asumir que una receta AOSP restaura Knox. |
| Google Pixel | Flujo fastboot y Verified Boot muy documentado; attestation refleja RootOfTrust. | Buen punto de referencia para estudiar AVB/AOSP, pero no es intercambiable con el boot chain Samsung. |
| Motorola / Lenovo | Depende del modelo, región y elegibilidad de desbloqueo; puede usar el flujo Android fastboot estándar con particularidades OEM. | Verificar el modelo y firmware exactos; no extrapolar flags ni particiones. |
| Xiaomi / Redmi / POCO | Flujo de desbloqueo y herramientas OEM propios, variables por modelo/región/versión. | El estado OEM y los tiempos/restricciones de desbloqueo no se deducen de las propiedades Android. |
| OnePlus / OPPO / realme | Comportamiento de bootloader y soporte de desbloqueo dependiente de modelo/mercado; capas de software y particiones pueden variar. | Validar AVB, particiones dinámicas, vendor_boot y módulos por variante. |
| Sony, ASUS y otros OEM | Flujos, claves, fusibles y política de soporte dependen del dispositivo. | Tratar cada producto como una implementación independiente, no como una marca uniforme. |

La parte común es el modelo de confianza de Android; la implementación concreta del bootloader, claves, fusibles, particiones, TEE y servicios OEM es específica de dispositivo. No existe un parche universal de kernel que haga equivalentes los estados de seguridad de todas las marcas.

## Root: diferencias arquitectónicas relevantes

### Magisk
La documentación oficial indica que Magisk parchea la imagen que contiene el ramdisk (boot, init_boot o vendor_boot, según el dispositivo; en ciertos casos recovery). Esto hace que su impacto inicial esté en la imagen de arranque/ramdisk y en sus componentes userspace. La imagen exacta a parchear depende del diseño de cada dispositivo.

### KernelSU
KernelSU gestiona privilegios desde el kernel. Su documentación oficial exige bootloader desbloqueado; para dispositivos no-GKI puede integrarse compilando el kernel desde sus fuentes. Su sistema de módulos/metamódulos tiene interacciones que deben validarse por versión del kernel.

### KernelSU Next
Es una implementación basada en kernel con perfiles de aplicación y módulos. Su documentación publica compatibilidad amplia de kernels, pero eso no significa compatibilidad automática con cualquier árbol OEM, política SELinux o conjunto de mitigaciones del fabricante.

### Consecuencia para FPK
No mezclar métodos de root en una misma variante hasta definir sus fronteras:
- STOCK: kernel Samsung sin capa FPK ni root integrado.
- FPK CUSTOM: capa de rendimiento/funciones FPK, root desactivado.
- FPK + KernelSU o KernelSU Next: ramas experimentales separadas, con revisión de compatibilidad y seguridad.
- Magisk: flujo separado de parcheo de ramdisk/imagen de arranque, sin asumir que es equivalente a integrar root en el kernel.

No combinar KernelSU y Magisk como si sus módulos y sistemas de montaje fueran automáticamente compatibles.

## Play Integrity y atestación

Play Integrity entrega veredictos sobre la app y el dispositivo. En Android moderno, MEETS_DEVICE_INTEGRITY puede requerir prueba respaldada por hardware de que el bootloader está bloqueado y que se ejecuta una imagen certificada del fabricante. MEETS_STRONG_INTEGRITY añade requisitos de actualización de seguridad recientes. El veredicto depende del dispositivo, la versión, la certificación y la implementación del servicio; no se puede inferir solo desde la versión Android.

Una app financiera puede aplicar políticas adicionales propias. La certificación de Play Protect no garantiza que cada app acepte un dispositivo rooteado o desbloqueado.

## Hallazgos aplicables a la rama FPK auditada

1. README declara el proyecto experimental y sin evidencia de compilación integral, paquete instalable validado o arranque probado en hardware en la fecha de esta auditoría.
2. El workflow actual ofrece perfiles STOCK/FPK y fija KSU=0; no integra Magisk, KernelSU ni KernelSU Next como opciones funcionales.
3. build.sh rechaza KSU=1 si no existe el parche esperado; ese parche no está presente en la rama. La integración KSU está, por tanto, deliberadamente deshabilitada.
4. build.sh usa por defecto refs móviles para algunos repositorios de build-tools. Para reproducibilidad, deben fijarse a commits verificados y guardar esos commits en cada artefacto.
5. El driver FPK CPU usa freq_qos y no añade frecuencias fuera de la tabla ni cambia voltajes. Sin embargo, los retornos de freq_qos_update_request no se propagan y el ciclo de vida de políticas cpufreq necesita pruebas contra cada fuente Samsung.
6. La capa FPK no contiene una implementación de GPU; cualquier UI GPU debe reportar “no disponible” hasta existir una interfaz real, documentada y probada.
7. El Manager debe mantener lectura no privilegiada por defecto. Cualquier control privilegiado futuro necesita un mediador mínimo, lista cerrada de operaciones, timeout, auditoría y política SELinux explícita; nunca SELinux permissive.
8. El paquete de build no es instalador flasheable. Antes de cualquier prueba de arranque se requiere verificar boot/vendor_boot, DTB/DTBO, vendor_dlkm, AVB, binary y recuperación stock.

Nota de consistencia: el documento FULL_REPOSITORY_AUDIT_2026-12-27 menciona una inserción Kconfig mediante sed global y una interpolación directa de source_url. En el build.sh y workflow inspeccionados en esta rama esos fragmentos ya no aparecen de esa forma: build.sh usa ensure_kconfig_source y el workflow deriva la URL de una selección fija de versiones. Esos hallazgos deben considerarse históricos hasta repetirlos contra el commit exacto auditado, no errores confirmados del archivo actual.

## Plan de trabajo FPK

1. Crear un reporte de diagnóstico read-only en FPK Manager para estado reportado de Verified Boot, AVB/verity, SELinux, root manager detectado y versión/huella del kernel. Mostrar “no disponible” si no hay una fuente fiable.
2. Registrar por separado el estado comunicado por bootloader y las propiedades visibles desde Android; no inferir uno a partir del otro.
3. Mantener STOCK y FPK CUSTOM sin root como bases de referencia.
4. Fijar commits de toolchain y conseguir una build integral reproducible antes de incorporar root.
5. Revisar KernelSU y KernelSU Next contra el árbol 5.15 Samsung y sus mitigaciones sin desactivar RKP/KDP/CFI/SELinux para forzar el build.
6. Documentar Magisk como modificación de imagen/ramdisk, con artefactos y checksums propios.
7. Ejecutar pruebas de estabilidad, recuperación, biometría, cámara, audio, conectividad y apps por separado. No prometer compatibilidad bancaria ni modificar señales de atestación.

## Fuentes primarias

- AOSP — Device state: https://source.android.com/docs/security/features/verifiedboot/device-state
- AOSP — Boot flow y comunicación del estado: https://source.android.com/docs/security/features/verifiedboot/boot-flow
- AOSP — Lock/unlock bootloader: https://source.android.com/docs/core/architecture/bootloader/locking_unlocking
- AOSP — Key and ID attestation / RootOfTrust: https://source.android.com/docs/security/features/keystore/attestation
- Android Developers — Play Integrity verdicts: https://developer.android.com/google/play/integrity/verdicts
- Android — SELinux: https://source.android.com/docs/security/features/selinux
- Magisk — Installation y boot image patching: https://topjohnwu.github.io/Magisk/install
- KernelSU — What is KernelSU: https://kernelsu.org/guide/what-is-kernelsu.html
- KernelSU — FAQ y compatibilidad: https://kernelsu.org/guide/faq
- KernelSU Next — documentación: https://github.com/KernelSU-Next/KernelSU-Next/tree/next/docs

## Estado

Investigación documental y lectura estática realizadas. Este documento no declara que se haya modificado el kernel ni que exista una nueva compilación. No se ha creado ningún parche de spoofing ni módulo para falsificar el estado de seguridad.
