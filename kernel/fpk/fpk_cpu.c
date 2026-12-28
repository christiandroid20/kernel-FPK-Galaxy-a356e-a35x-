// SPDX-License-Identifier: GPL-2.0
/*
 * ChristyKernel FPK CPU policy layer.
 *
 * Profiles submit freq_qos requests against frequencies already present in
 * each cpufreq policy table. This does NOT add OPPs, change voltages, alter
 * governors, or enable overclocking. Thermal and vendor QoS requests remain
 * independent constraints and are combined by the cpufreq core.
 */
#include <linux/cpu.h>
#include <linux/cpufreq.h>
#include <linux/errno.h>
#include <linux/init.h>
#include <linux/kernel.h>
#include <linux/kobject.h>
#include <linux/math64.h>
#include <linux/mutex.h>
#include <linux/pm_qos.h>
#include <linux/slab.h>
#include <linux/sysfs.h>

struct fpk_profile {
	const char *name;
	unsigned int floor_pct;
	unsigned int cap_pct;
};

/*
 * Percentages are mapped to the valid frequency table of EACH policy.
 * They are generic initial presets, not A35 silicon calibration. Final
 * tuning requires measurements on the SM-A356E and remains separate from OC.
 */
static const struct fpk_profile profiles[] = {
	{ "balanced",    0,   0 },
	{ "interactive", 40,  0 },
	{ "gaming",      50,  0 },
	{ "powersave",   0,  70 },
	{ "performance", 70,  0 },
};

struct fpk_policy {
	struct list_head node;
	struct cpufreq_policy *policy;
	struct freq_qos_request min_req;
	struct freq_qos_request max_req;
	s32 min_value;
	s32 max_value;
};

struct fpk_change {
	struct fpk_policy *entry;
	s32 old_min;
	s32 old_max;
	s32 new_min;
	s32 new_max;
};

static LIST_HEAD(fpk_policies);
static DEFINE_MUTEX(fpk_lock);
static unsigned int active;

static int fpk_pick(struct cpufreq_policy *policy, unsigned int pct,
		    bool cap, s32 *result)
{
	struct cpufreq_frequency_table *pos;
	unsigned int min_freq = UINT_MAX, max_freq = 0, target;
	unsigned int selected = 0;

	if (!pct) {
		*result = cap ? FREQ_QOS_MAX_DEFAULT_VALUE :
				FREQ_QOS_MIN_DEFAULT_VALUE;
		return 0;
	}

	if (pct > 100 || !policy->freq_table)
		return -EINVAL;

	cpufreq_for_each_valid_entry(pos, policy->freq_table) {
		unsigned int freq = pos->frequency;

		if (policy->cpuinfo.min_freq && freq < policy->cpuinfo.min_freq)
			continue;
		if (policy->cpuinfo.max_freq && freq > policy->cpuinfo.max_freq)
			continue;

		min_freq = min(min_freq, freq);
		max_freq = max(max_freq, freq);
	}

	if (!max_freq || min_freq == UINT_MAX)
		return -ENODATA;

	target = (unsigned int)div_u64((u64)max_freq * pct, 100);
	target = clamp(target, min_freq, max_freq);

	/*
	 * A minimum request rounds UP to a supported OPP; a maximum request
	 * rounds DOWN. Never request a frequency absent from this policy table.
	 */
	cpufreq_for_each_valid_entry(pos, policy->freq_table) {
		unsigned int freq = pos->frequency;

		if (freq < min_freq || freq > max_freq)
			continue;

		if (!cap) {
			if (freq >= target && (!selected || freq < selected))
				selected = freq;
		} else {
			if (freq <= target && freq > selected)
				selected = freq;
		}
	}

	if (!selected)
		selected = cap ? min_freq : max_freq;

	*result = (s32)selected;
	return 0;
}

static int fpk_profile_values(struct cpufreq_policy *policy,
			      const struct fpk_profile *profile,
			      s32 *min_value, s32 *max_value)
{
	int ret;

	ret = fpk_pick(policy, profile->floor_pct, false, min_value);
	if (ret)
		return ret;

	ret = fpk_pick(policy, profile->cap_pct, true, max_value);
	if (ret)
		return ret;

	if (*min_value != FREQ_QOS_MIN_DEFAULT_VALUE &&
	    *max_value != FREQ_QOS_MAX_DEFAULT_VALUE &&
	    *min_value > *max_value)
		return -ERANGE;

	return 0;
}

/* Caller holds fpk_lock. Values are committed only after both QoS updates. */
static int fpk_set_values(struct fpk_policy *p, s32 min_value, s32 max_value)
{
	s32 old_min = p->min_value;
	int ret, rollback;

	ret = freq_qos_update_request(&p->min_req, min_value);
	if (ret < 0)
		return ret;
	p->min_value = min_value;

	ret = freq_qos_update_request(&p->max_req, max_value);
	if (ret < 0) {
		/*
		 * Keep software state synchronized with the min request even if
		 * rollback fails, so the caller can retry restoring the old pair.
		 */
		rollback = freq_qos_update_request(&p->min_req, old_min);
		if (rollback < 0) {
			pr_err("fpk_cpu: failed to roll back min QoS for policy%d: %d\n",
			       p->policy->cpu, rollback);
		} else {
			p->min_value = old_min;
		}
		return ret;
	}

	p->max_value = max_value;
	return 0;
}

/* Best-effort rollback: restore both requests even if one update fails. */
static int fpk_restore_values(struct fpk_policy *p, s32 min_value,
			      s32 max_value)
{
	int min_ret, max_ret;

	min_ret = freq_qos_update_request(&p->min_req, min_value);
	if (min_ret >= 0)
		p->min_value = min_value;

	max_ret = freq_qos_update_request(&p->max_req, max_value);
	if (max_ret >= 0)
		p->max_value = max_value;

	if (min_ret < 0)
		return min_ret;
	if (max_ret < 0)
		return max_ret;
	return 0;
}

/* Caller holds fpk_lock. All policies change together or are rolled back. */
static int fpk_apply_profile(unsigned int profile_index)
{
	struct fpk_policy *p;
	struct fpk_change *changes;
	unsigned int count = 0, i = 0;
	int ret = 0;

	list_for_each_entry(p, &fpk_policies, node)
		count++;

	if (!count) {
		WRITE_ONCE(active, profile_index);
		return 0;
	}

	changes = kcalloc(count, sizeof(*changes), GFP_KERNEL);
	if (!changes)
		return -ENOMEM;

	/* Validate every policy before changing any request. */
	list_for_each_entry(p, &fpk_policies, node) {
		changes[i].entry = p;
		changes[i].old_min = p->min_value;
		changes[i].old_max = p->max_value;
		ret = fpk_profile_values(p->policy, &profiles[profile_index],
					 &changes[i].new_min,
					 &changes[i].new_max);
		if (ret)
			goto out;
		i++;
	}

	for (i = 0; i < count; i++) {
		ret = fpk_set_values(changes[i].entry,
				     changes[i].new_min,
				     changes[i].new_max);
		if (ret)
			goto rollback;
	}

	WRITE_ONCE(active, profile_index);
	goto out;

rollback:
	/* Restore the failing policy too if its min request changed partially. */
	if (i < count &&
	    (changes[i].entry->min_value != changes[i].old_min ||
	     changes[i].entry->max_value != changes[i].old_max)) {
		int rollback_ret = fpk_restore_values(changes[i].entry,
						  changes[i].old_min,
						  changes[i].old_max);
		if (rollback_ret)
			pr_err("fpk_cpu: partial profile rollback failed for policy%d: %d\n",
			       changes[i].entry->policy->cpu, rollback_ret);
	}
	while (i > 0) {
		int rollback_ret;

		i--;
		rollback_ret = fpk_restore_values(changes[i].entry,
					      changes[i].old_min,
					      changes[i].old_max);
		if (rollback_ret)
			pr_err("fpk_cpu: profile rollback failed for policy%d: %d\n",
			       changes[i].entry->policy->cpu, rollback_ret);
	}
out:
	kfree(changes);
	return ret;
}

/* Caller holds fpk_lock. Duplicate CREATE_POLICY notifications are harmless. */
static int fpk_add(struct cpufreq_policy *policy)
{
	struct fpk_policy *p;
	s32 new_min, new_max;
	int ret;

	list_for_each_entry(p, &fpk_policies, node) {
		if (p->policy == policy)
			return 0;
	}

	p = kzalloc(sizeof(*p), GFP_KERNEL);
	if (!p)
		return -ENOMEM;

	p->policy = policy;
	p->min_value = FREQ_QOS_MIN_DEFAULT_VALUE;
	p->max_value = FREQ_QOS_MAX_DEFAULT_VALUE;

	ret = freq_qos_add_request(&policy->constraints, &p->min_req,
				   FREQ_QOS_MIN, p->min_value);
	if (ret < 0)
		goto free_entry;

	ret = freq_qos_add_request(&policy->constraints, &p->max_req,
				   FREQ_QOS_MAX, p->max_value);
	if (ret < 0)
		goto remove_min;

	ret = fpk_profile_values(policy, &profiles[READ_ONCE(active)],
				 &new_min, &new_max);
	if (ret)
		goto remove_both;

	/*
	 * The requests currently hold defaults; apply the selected profile
	 * before publishing this entry to readers and profile_store().
	 */
	ret = fpk_set_values(p, new_min, new_max);
	if (ret)
		goto remove_both;

	list_add(&p->node, &fpk_policies);
	return 0;

remove_both:
	freq_qos_remove_request(&p->max_req);
remove_min:
	freq_qos_remove_request(&p->min_req);
free_entry:
	kfree(p);
	return ret;
}

static void fpk_remove(struct cpufreq_policy *policy)
{
	struct fpk_policy *p, *tmp;

	mutex_lock(&fpk_lock);
	list_for_each_entry_safe(p, tmp, &fpk_policies, node) {
		if (p->policy != policy)
			continue;

		list_del(&p->node);
		freq_qos_remove_request(&p->max_req);
		freq_qos_remove_request(&p->min_req);
		kfree(p);
	}
	mutex_unlock(&fpk_lock);
}

static int fpk_notify(struct notifier_block *nb, unsigned long event,
		      void *data)
{
	struct cpufreq_policy *policy = data;
	int ret = 0;

	if (event == CPUFREQ_CREATE_POLICY) {
		mutex_lock(&fpk_lock);
		ret = fpk_add(policy);
		mutex_unlock(&fpk_lock);
		if (ret)
			pr_err("fpk_cpu: could not attach to policy%d: %d\n",
			       policy->cpu, ret);
	} else if (event == CPUFREQ_REMOVE_POLICY) {
		fpk_remove(policy);
	}

	/*
	 * FPK is optional and must never veto creation of a cpufreq policy
	 * when its own allocation or QoS setup fails.
	 */
	return NOTIFY_OK;
}

static struct notifier_block fpk_nb = {
	.notifier_call = fpk_notify,
};

static ssize_t profile_show(struct kobject *k, struct kobj_attribute *a,
			    char *buf)
{
	return sysfs_emit(buf, "%s\n", profiles[READ_ONCE(active)].name);
}

static ssize_t profile_store(struct kobject *k, struct kobj_attribute *a,
			     const char *buf, size_t count)
{
	unsigned int i;
	int ret = -EINVAL;

	for (i = 0; i < ARRAY_SIZE(profiles); i++) {
		if (!sysfs_streq(buf, profiles[i].name))
			continue;

		mutex_lock(&fpk_lock);
		ret = fpk_apply_profile(i);
		mutex_unlock(&fpk_lock);

		return ret ? ret : count;
	}

	return ret;
}

static ssize_t capabilities_show(struct kobject *k, struct kobj_attribute *a,
				 char *buf)
{
	int i;
	int len = sysfs_emit(buf, "api=1\ncpu_profiles=");

	for (i = 0; i < ARRAY_SIZE(profiles); i++)
		len += sysfs_emit_at(buf, len, "%s%s", i ? "," : "",
				     profiles[i].name);

	return len + sysfs_emit_at(buf, len,
				   "\ncontrol=freq_qos\noverclock=disabled\n");
}

static struct kobj_attribute profile_attr = __ATTR_RW(profile);
static struct kobj_attribute capabilities_attr = __ATTR_RO(capabilities);
static struct attribute *fpk_attrs[] = {
	&profile_attr.attr,
	&capabilities_attr.attr,
	NULL,
};
static const struct attribute_group fpk_group = {
	.attrs = fpk_attrs,
};

static struct kobject *fpk_kobj;

static int __init fpk_cpu_init(void)
{
	int ret, cpu;

	/*
	 * Register first so policies created during the initial scan are not
	 * missed. fpk_add() de-duplicates scan results and notifier callbacks.
	 */
	ret = cpufreq_register_notifier(&fpk_nb, CPUFREQ_POLICY_NOTIFIER);
	if (ret)
		return ret;

	fpk_kobj = kobject_create_and_add("fpk", kernel_kobj);
	if (!fpk_kobj) {
		ret = -ENOMEM;
		goto unregister_notifier;
	}

	ret = sysfs_create_group(fpk_kobj, &fpk_group);
	if (ret)
		goto put_kobject;

	/*
	 * Keep the online CPU set stable while taking the initial snapshot.
	 * The notifier covers policy creation after this read-side section.
	 */
	cpus_read_lock();
	for_each_online_cpu(cpu) {
		struct cpufreq_policy *policy = cpufreq_cpu_get(cpu);

		if (!policy)
			continue;

		mutex_lock(&fpk_lock);
		ret = fpk_add(policy);
		mutex_unlock(&fpk_lock);
		cpufreq_cpu_put(policy);

		if (ret) {
			pr_err("fpk_cpu: initial policy scan failed on cpu%d: %d\n",
			       cpu, ret);
			break;
		}
	}
	cpus_read_unlock();
	if (ret)
		goto remove_policies;

	pr_info("fpk_cpu: initialized; profile=%s\n",
		profiles[READ_ONCE(active)].name);
	return 0;

remove_policies:
	/* Stop callbacks before draining the list to prevent late additions. */
	cpufreq_unregister_notifier(&fpk_nb, CPUFREQ_POLICY_NOTIFIER);
	for (;;) {
		struct fpk_policy *p;

		mutex_lock(&fpk_lock);
		if (list_empty(&fpk_policies)) {
			mutex_unlock(&fpk_lock);
			break;
		}
		p = list_first_entry(&fpk_policies, struct fpk_policy, node);
		list_del(&p->node);
		freq_qos_remove_request(&p->max_req);
		freq_qos_remove_request(&p->min_req);
		kfree(p);
		mutex_unlock(&fpk_lock);
	}
	sysfs_remove_group(fpk_kobj, &fpk_group);
	kobject_put(fpk_kobj);
	fpk_kobj = NULL;
	return ret;
put_kobject:
	kobject_put(fpk_kobj);
	fpk_kobj = NULL;
unregister_notifier:
	cpufreq_unregister_notifier(&fpk_nb, CPUFREQ_POLICY_NOTIFIER);
	return ret;
}
core_initcall(fpk_cpu_init);
