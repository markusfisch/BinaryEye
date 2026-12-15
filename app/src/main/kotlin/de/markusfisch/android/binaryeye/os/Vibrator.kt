package de.markusfisch.android.binaryeye.os

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RequiresApi

private const val DURATION_IN_MS = 250L

private val beforeO = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
private val errorPatternTimings = longArrayOf(
	50L, 100L, 50L, 100L, 50L
)
private val errorPatternAmplitudes = intArrayOf(
	255, 0, 255, 0, 255
)

// On SDK 31 and better, we should ask the `VIBRATOR_MANAGER_SERVICE`
// for the default vibrator. This was implemented here before:
/*fun Context.getVibrator(): Vibrator = if (
	Build.VERSION.SDK_INT < Build.VERSION_CODES.S
) {
	@Suppress("DEPRECATION")
	getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
} else {
	(getSystemService(
		Context.VIBRATOR_MANAGER_SERVICE
	) as VibratorManager).defaultVibrator
}*/
// But for reasons beyond my interests, using `VIBRATOR_MANAGER_SERVICE`
// leads to a very cryptic `java.lang.VerifyError: r0/b` on Android 4.
// This is probably a Proguard/R8 issue, but I don't want to waste more
// time just to get rid of the deprecation warning. So let's use the old
// `VIBRATOR_SERVICE` and wait for Google to fix their stuff.
fun Context.getVibrator(): Vibrator = getSystemService(
	Context.VIBRATOR_SERVICE
) as Vibrator

fun Vibrator.vibrate() {
	if (beforeO) {
		@Suppress("DEPRECATION")
		vibrate(DURATION_IN_MS)
	} else {
		vibrateEffect(
			VibrationEffect.createOneShot(
				DURATION_IN_MS,
				VibrationEffect.DEFAULT_AMPLITUDE
			)
		)
	}
}

fun Vibrator.error() {
	if (beforeO) {
		@Suppress("DEPRECATION")
		vibrate(errorPatternTimings, -1)
	} else {
		vibrateEffect(
			VibrationEffect.createWaveform(
				errorPatternTimings,
				errorPatternAmplitudes,
				-1
			)
		)
	}
}

@RequiresApi(Build.VERSION_CODES.O)
private fun Vibrator.vibrateEffect(effect: VibrationEffect) {
	if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
		vibrate(effect)
	} else {
		vibrateAsMedia(effect)
	}
}

// Without a usage, some systems block the vibration while the camera
// is open (e.g. OriginOS) or treat it as touch feedback, which may be
// disabled. A scan is not touch feedback, and MEDIA is for "interactive
// media that isn't for touch feedback specifically".
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun Vibrator.vibrateAsMedia(effect: VibrationEffect) {
	vibrate(
		effect,
		VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)
	)
}
