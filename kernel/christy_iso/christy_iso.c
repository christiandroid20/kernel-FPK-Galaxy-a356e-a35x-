// SPDX-License-Identifier: GPL-2.0
/*
 * Christy ISO: narrowly scoped manager authorization and diagnostics.
 *
 * This code intentionally does not conceal processes, modify ordinary
 * procfs output, interfere with ptrace, or bypass Samsung security hooks.
 */
#include <linux/capability.h>
#include <linux/cred.h>
#include <linux/init.h>
#include <linux/kernel.h>
#include <linux/list.h>
#include <linux/mutex.h>
#include <linux/proc_fs.h>
#include <linux/rculist.h>
#include <linux/rcupdate.h>
#include <linux/seq_file.h>
#include <linux/slab.h>
#include <linux/user_namespace.h>
#include <linux/nsproxy.h>
#include <linux/mnt_namespace.h>
#include <linux/uidgid.h>

#include "christy_iso.h"

struct christy_iso_uid {
	struct list_head node;
	struct rcu_head rcu;
	kuid_t uid;
};

static LIST_HEAD(christy_iso_uids);
static DEFINE_MUTEX(christy_iso_uids_lock);
static atomic64_t christy_iso_checks = ATOMIC64_INIT(0);
static atomic64_t christy_iso_denials = ATOMIC64_INIT(0);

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

	atomic64_inc(&christy_iso_checks);
	if (!allowed)
		atomic64_inc(&christy_iso_denials);
	return allowed;
}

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

static int christy_iso_diag_show(struct seq_file *m, void *v)
{
	struct nsproxy *nsp;
	unsigned int mnt_inum = 0;

	if (!christy_iso_is_authorized_uid())
		return -EACCES;

	rcu_read_lock();
	nsp = task_nsproxy(current);
	if (nsp && nsp->mnt_ns)
		mnt_inum = nsp->mnt_ns->ns.inum;
	rcu_read_unlock();

	seq_puts(m, "component=ChristyISO\n");
	seq_puts(m, "policy=restricted-manager-access\n");
	seq_printf(m, "mount_namespace=%u\n", mnt_inum);
	seq_printf(m, "authorization_checks=%lld\n",
		   (long long)atomic64_read(&christy_iso_checks));
	seq_printf(m, "authorization_denials=%lld\n",
		   (long long)atomic64_read(&christy_iso_denials));
	return 0;
}

static int christy_iso_diag_open(struct inode *inode, struct file *file)
{
	if (!christy_iso_is_authorized_uid())
		return -EACCES;
	return single_open(file, christy_iso_diag_show, NULL);
}

static const struct proc_ops christy_iso_diag_ops = {
	.proc_open = christy_iso_diag_open,
	.proc_read = seq_read,
	.proc_lseek = seq_lseek,
	.proc_release = single_release,
};

static int __init christy_iso_init(void)
{
	if (!proc_create("christy_iso_diag", 0444, NULL,
			 &christy_iso_diag_ops))
		return -ENOMEM;
	pr_info("ChristyISO: restricted manager diagnostics enabled\n");
	return 0;
}
late_initcall(christy_iso_init);
