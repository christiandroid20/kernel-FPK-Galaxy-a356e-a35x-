// SPDX-License-Identifier: GPL-2.0
/*
 * FPK CPU Policy Layer.
 * Solo pide mínimos y máximos por freq_qos: el kernel combina estas peticiones
 * con las térmicas y las de Samsung. No toca voltajes ni añade frecuencias.
 */
#include <linux/cpu.h>
#include <linux/cpufreq.h>
#include <linux/init.h>
#include <linux/kobject.h>
#include <linux/module.h>
#include <linux/mutex.h>
#include <linux/pm_qos.h>
#include <linux/slab.h>
#include <linux/sysfs.h>

/* Porcentaje del máximo de cada política. 0 = sin petición.
 * Valores PROVISIONALES: falta medir contra stock. */
struct fpk_profile {
	const char *name;
	unsigned int floor_pct;
	unsigned int cap_pct;
};

static const struct fpk_profile profiles[] = {
	{ "balanced",    0,   0 },
	{ "interactive", 40,  0 },
	{ "gaming",      50, 90 },
	{ "powersave",   0,  70 },
	{ "performance", 70,  0 },
};

struct fpk_policy {
	struct list_head node;
	struct cpufreq_policy *policy;
	struct freq_qos_request min_req, max_req;
};

static LIST_HEAD(fpk_policies);
static DEFINE_MUTEX(fpk_lock);
static unsigned int active;

static s32 fpk_pick(struct cpufreq_policy *policy, unsigned int pct, bool cap)
{
	unsigned int target = policy->cpuinfo.max_freq / 100 * pct;
	unsigned int below = 0, above = UINT_MAX;
	struct cpufreq_frequency_table *pos;

	if (!pct || !policy->freq_table)
		return cap ? FREQ_QOS_MAX_DEFAULT_VALUE :
			     FREQ_QOS_MIN_DEFAULT_VALUE;

	cpufreq_for_each_valid_entry(pos, policy->freq_table) {
		if (pos->frequency <= target && pos->frequency > below)
			below = pos->frequency;
		if (pos->frequency >= target && pos->frequency < above)
			above = pos->frequency;
	}

	if (cap)
		return below ? below : policy->cpuinfo.min_freq;
	return above != UINT_MAX ? above : policy->cpuinfo.max_freq;
}

static void fpk_apply(struct fpk_policy *p)
{
	const struct fpk_profile *prof = &profiles[READ_ONCE(active)];

	freq_qos_update_request(&p->min_req,
				fpk_pick(p->policy, prof->floor_pct, false));
	freq_qos_update_request(&p->max_req,
				fpk_pick(p->policy, prof->cap_pct, true));
}

static void fpk_add(struct cpufreq_policy *policy)
{
	struct fpk_policy *p = kzalloc(sizeof(*p), GFP_KERNEL);

	if (!p)
		return;

	p->policy = policy;
	if (freq_qos_add_request(&policy->constraints, &p->min_req,
				 FREQ_QOS_MIN, FREQ_QOS_MIN_DEFAULT_VALUE) < 0)
		goto free;

	if (freq_qos_add_request(&policy->constraints, &p->max_req,
				 FREQ_QOS_MAX, FREQ_QOS_MAX_DEFAULT_VALUE) < 0)
		goto remove_min;

	mutex_lock(&fpk_lock);
	list_add(&p->node, &fpk_policies);
	fpk_apply(p);
	mutex_unlock(&fpk_lock);
	return;

remove_min:
	freq_qos_remove_request(&p->min_req);
free:
	kfree(p);
}

static void fpk_remove(struct cpufreq_policy *policy)
{
	struct fpk_policy *p, *tmp;

	mutex_lock(&fpk_lock);
	list_for_each_entry_safe(p, tmp, &fpk_policies, node) {
		if (p->policy != policy)
			continue;
		freq_qos_remove_request(&p->max_req);
		freq_qos_remove_request(&p->min_req);
		list_del(&p->node);
		kfree(p);
	}
	mutex_unlock(&fpk_lock);
}

static int fpk_notify(struct notifier_block *nb, unsigned long event, void *data)
{
	if (event == CPUFREQ_CREATE_POLICY)
		fpk_add(data);
	else if (event == CPUFREQ_REMOVE_POLICY)
		fpk_remove(data);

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
	struct fpk_policy *p;
	unsigned int i;

	for (i = 0; i < ARRAY_SIZE(profiles); i++) {
		if (!sysfs_streq(buf, profiles[i].name))
			continue;

		mutex_lock(&fpk_lock);
		WRITE_ONCE(active, i);
		list_for_each_entry(p, &fpk_policies, node)
			fpk_apply(p);
		mutex_unlock(&fpk_lock);
		return count;
	}

	return -EINVAL;
}

static ssize_t capabilities_show(struct kobject *k, struct kobj_attribute *a,
				 char *buf)
{
	int i;
	int len = sysfs_emit(buf, "api=1\ncpu_profiles=");

	for (i = 0; i < ARRAY_SIZE(profiles); i++)
		len += sysfs_emit_at(buf, len, "%s%s", i ? "," : "",
				     profiles[i].name);

	return len + sysfs_emit_at(buf, len, "\n");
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
	int ret;

	/* El driver cpufreq del Exynos puede registrar políticas después. */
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

	return 0;

put_kobject:
	kobject_put(fpk_kobj);
	fpk_kobj = NULL;
unregister_notifier:
	cpufreq_unregister_notifier(&fpk_nb, CPUFREQ_POLICY_NOTIFIER);
	return ret;
}
core_initcall(fpk_cpu_init);
