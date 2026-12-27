# KernelSU-Next patch status

The source package supplied for the audit contained an experimental patch named `ksu-sin-ocultamiento.patch`. It is intentionally not imported into this initial Git integration because its interaction with Samsung RKP/KDP has not been validated and the patch has not received a complete source review here.

The kernel builder therefore rejects `KSU=1` unless that reviewed patch is explicitly present. The GitHub Actions kernel workflow always sets `KSU=0`. Do not copy an unreviewed patch into this directory or disable Samsung security options to force a build.
