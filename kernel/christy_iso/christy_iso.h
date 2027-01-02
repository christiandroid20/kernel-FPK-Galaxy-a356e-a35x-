/* SPDX-License-Identifier: GPL-2.0 */
#ifndef _CHRISTY_ISO_H
#define _CHRISTY_ISO_H

#include <linux/types.h>

#define PR_CHRISTY_ISO 0x43524953UL
#define CHRISTY_ISO_CHECK 0UL
#define CHRISTY_ISO_ADD_UID 1UL
#define CHRISTY_ISO_DEL_UID 2UL

long christy_iso_prctl(unsigned long command, unsigned long value);
bool christy_iso_is_authorized_uid(void);

#endif
