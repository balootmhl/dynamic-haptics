package com.dynamicpulse.app.engine

import com.dynamicpulse.app.data.AppConfigState
import com.dynamicpulse.app.model.ContactMatchMode

data class RuleResolution(
    val patternId: String?,
    val shouldVibrate: Boolean
)

object NotificationRuleResolver {

    fun resolve(
        packageName: String,
        senderTitle: String,
        config: AppConfigState
    ): RuleResolution {
        val cleanTitle = senderTitle.trim()
        if (cleanTitle.isNotEmpty()) {
            val matchedContact = config.contactRules.firstOrNull { rule ->
                if (!rule.enabled) return@firstOrNull false
                val pkgMatches = rule.packageFilter.isNullOrBlank() || rule.packageFilter == packageName
                if (!pkgMatches) return@firstOrNull false
                val query = rule.matchQuery.trim()
                if (query.isEmpty()) return@firstOrNull false
                when (rule.matchMode) {
                    ContactMatchMode.CONTAINS -> cleanTitle.contains(query, ignoreCase = true)
                    ContactMatchMode.EXACT -> cleanTitle.equals(query, ignoreCase = true)
                }
            }
            if (matchedContact != null) {
                return RuleResolution(patternId = matchedContact.patternId, shouldVibrate = true)
            }
        }

        val appRule = config.appRules.firstOrNull { it.packageName == packageName }
        if (appRule != null) {
            return if (appRule.enabled) {
                RuleResolution(patternId = appRule.patternId, shouldVibrate = true)
            } else {
                RuleResolution(patternId = null, shouldVibrate = false)
            }
        }

        return RuleResolution(
            patternId = config.notificationSettings.defaultPatternId,
            shouldVibrate = true
        )
    }
}
