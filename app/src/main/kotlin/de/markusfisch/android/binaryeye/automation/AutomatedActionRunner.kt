package de.markusfisch.android.binaryeye.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.content.startIntentOrToast
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.widget.toast

fun Context.runAutomatedActions(scan: Scan): Boolean {
	val content = scan.text
	if (content.isEmpty()) {
		return false
	}
	val actions = prefs.automatedActions
	if (actions.isEmpty()) {
		return false
	}
	for (action in actions) {
		if (action.enabled && action.matches(content, scan.format.name)) {
			return when (action.type) {
				AutomatedAction.Type.Intent -> {
					val url = action.urlTemplate?.buildUrl(scan)
					if (url.isNullOrEmpty()) {
						toast(R.string.automated_action_invalid_url)
						false
					} else {
						openUrl(url)
					}
				}

				AutomatedAction.Type.CustomIntent ->
					execCustomIntent(action, scan)
			}
		}
	}
	return false
}

private fun Context.execCustomIntent(
	action: AutomatedAction,
	scan: Scan
): Boolean {
	val template = action.intentUriTemplate
	if (template.isNullOrEmpty()) {
		toast(R.string.automated_action_intent_uri_required)
		return false
	}
	val intentUri = template.buildIntentUri(scan)
	val intent = try {
		Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME)
	} catch (_: Exception) {
		toast(R.string.automated_action_intent_uri_invalid)
		return false
	}
	val target = intent.selector ?: intent
	if (targetsPrivateActivity(target) ||
		(target !== intent && targetsPrivateActivity(intent))
	) {
		toast(R.string.cannot_resolve_action)
		return false
	}
	return startIntentOrToast(intent)
}

private fun Context.targetsPrivateActivity(intent: Intent): Boolean {
	val component = intent.component
	if (component != null) {
		return component.packageName == packageName && try {
			!packageManager.getActivityInfo(component, 0).exported
		} catch (_: PackageManager.NameNotFoundException) {
			true
		}
	}
	return packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).any {
		it.activityInfo.packageName == packageName && !it.activityInfo.exported
	}
}
