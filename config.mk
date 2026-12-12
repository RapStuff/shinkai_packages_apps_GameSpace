# SPDX-License-Identifier: Apache-2.0

ifneq ($(strip $(SHINKAI_BYPASS_CHARGE_NODE)),)
ifeq ($(filter /sys/%,$(SHINKAI_BYPASS_CHARGE_NODE)),)
$(error SHINKAI_BYPASS_CHARGE_NODE must be an absolute sysfs path)
endif
ifneq ($(words $(SHINKAI_BYPASS_CHARGE_NODE)),1)
$(error SHINKAI_BYPASS_CHARGE_NODE must contain one path)
endif
ifneq ($(words $(SHINKAI_BYPASS_CHARGE_ENABLE)),1)
$(error SHINKAI_BYPASS_CHARGE_ENABLE must contain one value)
endif
ifneq ($(words $(SHINKAI_BYPASS_CHARGE_DISABLE)),1)
$(error SHINKAI_BYPASS_CHARGE_DISABLE must contain one value)
endif
ifeq ($(strip $(SHINKAI_BYPASS_CHARGE_ENABLE)),$(strip $(SHINKAI_BYPASS_CHARGE_DISABLE)))
$(error SHINKAI_BYPASS_CHARGE_ENABLE and SHINKAI_BYPASS_CHARGE_DISABLE must differ)
endif

PRODUCT_SYSTEM_EXT_PROPERTIES := $(PRODUCT_SYSTEM_EXT_PROPERTIES) \
    ro.shinkai.bypass_charge.node=$(strip $(SHINKAI_BYPASS_CHARGE_NODE)) \
    ro.shinkai.bypass_charge.enable=$(strip $(SHINKAI_BYPASS_CHARGE_ENABLE)) \
    ro.shinkai.bypass_charge.disable=$(strip $(SHINKAI_BYPASS_CHARGE_DISABLE))
endif

SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS := $(SYSTEM_EXT_PRIVATE_SEPOLICY_DIRS) packages/apps/GameSpace/sepolicy/private
