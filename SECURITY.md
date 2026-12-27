# Security policy

## Scope

This repository targets the Samsung Galaxy A35 5G (SM-A356E). It is experimental software and must not be treated as a validated kernel or installer.

## Non-negotiable safeguards

- Preserve Samsung security options from the matching official source unless a change is separately reviewed, justified, and tested.
- Do not disable RKP, KDP, SELinux, CFI, module-signature protections, AVB, or rollback protections to make an optional feature compile.
- Do not add voltage controls, overclocking, thermal-limit overrides, or undocumented hardware writes.
- Do not publish private signing keys, test keystores, tokens, or device-identifying dumps.
- Never label an artifact flashable until its boot image format, partition mapping, AVB behavior, module ABI, DTB/DTBO pairing, and recovery procedure have been verified on the exact firmware.

## Reporting

Open a private security advisory through GitHub if the repository exposes that feature. Otherwise contact the repository owner without publishing exploit details.
