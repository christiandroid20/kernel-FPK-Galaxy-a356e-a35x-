// SPDX-License-Identifier: GPL-2.0
/*
 * Christy ISO: narrowly scoped manager authorization interface.
 *
 * This code does not conceal processes, modify procfs, interfere with ptrace,
 * or bypass Samsung security hooks.
 */
#include <linux/capability.h>
#include <linux/cred.h>
#include <linux/export.h>
#include <linux/kernel.h>
#include <linux/list.h>
#include <linux/mutex.h>
#include <linux/rculist.h>
#include <linux/rcupdate.h>
#include <linux/slab.h>
#include <linux/uidgid.h>

#include "christy_iso.h"

struct christy_iso_uid {
	struct list_head node;
	struct rcu_head rcu;
	kuid_t uid;
};

static LIST_HEAD(christy_iso_uids);
static DEFINE_MUTEX(christy_iso_uids_lock);

bool christy_iso_is_authorized_uid(void)
{
	const struct cred *cred = current_cred();
	struct christy_iso_uid *entry;
	bool allowed = uid_eq(cred->uid, GLOBAL_ROOT_UID) ||
		       uid_eq(cred->uid, make_kuid(&init_user_ns, 1000));

	rcu_read_lock();
	if (!allowed) {
		list_for_each_entry_rcu(entry, &christy_iso_uids, node) {
			if (uid_eq(cred->uid, entry->uid)) {
				allowed = true;
				break;
			}
		}
	}
	rcu_read_unlock();

	return allowed;
}

EXPORT_SYMBOL_GPL(christy_iso_is_authorized_uid);

static int christy_iso_add_uid(kuid_t uid)
{
	struct christy_iso_uid *entry;

	mutex_lock(&christy_iso_uids_lock);
	list_for_each_entry(entry, &christy_iso_uids, node) {
		if (uid_eq(entry->uid, uid)) {
			mutex_unlock(&christy_iso_uids_lock);
			return -EEXIST;
		}
	}
	entry = kzalloc(sizeof(*entry), GFP_KERNEL);
	if (!entry) {
		mutex_unlock(&christy_iso_uids_lock);
		return -ENOMEM;
	}
	entry->uid = uid;
	list_add_rcu(&entry->node, &christy_iso_uids);
	mutex_unlock(&christy_iso_uids_lock);
	return 0;
}

static int christy_iso_del_uid(kuid_t uid)
{
	struct christy_iso_uid *entry, *found = NULL;

	mutex_lock(&christy_iso_uids_lock);
	list_for_each_entry(entry, &christy_iso_uids, node) {
		if (uid_eq(entry->uid, uid)) {
			found = entry;
			list_del_rcu(&entry->node);
			break;
		}
	}
	mutex_unlock(&christy_iso_uids_lock);
	if (!found)
		return -ENOENT;
	synchronize_rcu();
	kfree(found);
	return 0;
}

long christy_iso_prctl(unsigned long command, unsigned long value)
{
	kuid_t uid;

	if (!christy_iso_is_authorized_uid())
		return -EINVAL;

	if (command == CHRISTY_ISO_CHECK)
		return christy_iso_is_authorized_uid() ? 1 : 0;

	if (command != CHRISTY_ISO_ADD_UID && command != CHRISTY_ISO_DEL_UID)
		return -EINVAL;
	if (!capable(CAP_SYS_ADMIN))
		return -EPERM;

	uid = make_kuid(current_user_ns(), (uid_t)value);
	if (!uid_valid(uid))
		return -EINVAL;

	if (command == CHRISTY_ISO_ADD_UID)
		return christy_iso_add_uid(uid);
	return christy_iso_del_uid(uid);
}

