/* SPDX-License-Identifier: GPL-2.0 */
#ifndef _LINUX_CHRISTY_ISO_H
#define _LINUX_CHRISTY_ISO_H

#include <linux/errno.h>
#include <linux/types.h>

#ifdef CONFIG_CHRISTY_NAMESPACE_ISO
bool christy_iso_is_authorized_uid(void);
long christy_iso_prctl(unsigned long command, unsigned long value);
#else
static inline bool christy_iso_is_authorized_uid(void)
{
	return false;
}

static inline long christy_iso_prctl(unsigned long command, unsigned long value)
{
	return -EINVAL;
}
#endif /* CONFIG_CHRISTY_NAMESPACE_ISO */

#endif /* _LINUX_CHRISTY_ISO_H */
