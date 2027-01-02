package de.markusfisch.android.binaryeye.view

import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.SealStatus
import de.markusfisch.android.binaryeye.content.SealVerification

private const val OUTLINE_WIDTH = 2f

// Official and own signers must not look alike, because everybody can call
// themselves whatever they want.
// The message tells what happens to the master list, if it's needed.
fun View.showSealStatus(
	status: SealStatus?,
	masterListMessageResId: Int?,
	loadMasterList: (() -> Unit)?,
	addCertificate: () -> Unit
) {
	isVisible = status != null
	val verification = status?.verification ?: return
	val isMissing = verification == SealVerification.SIGNER_MISSING ||
			verification == SealVerification.ISSUER_UNKNOWN
	val waitsForMasterList = isMissing && masterListMessageResId != null
	val shape = MaterialShapeDrawable(
		ShapeAppearanceModel.builder()
			.setAllCornerSizes(resources.getDimension(R.dimen.group_corner))
			.build()
	)

	fun attr(id: Int) = MaterialColors.getColor(this, id)
	fun color(id: Int) = ContextCompat.getColor(context, id)
	var background = attr(
		com.google.android.material.R.attr.colorSurfaceContainerHigh
	)
	var foreground = attr(com.google.android.material.R.attr.colorOnSurface)
	var iconResId = R.drawable.ic_seal_unknown
	var title = context.getString(R.string.seal_unverifiable)
	var summary = context.getString(
		masterListMessageResId.takeIf { waitsForMasterList }
			?: verification.labelResId
	)
	when (verification) {
		SealVerification.VERIFIED -> {
			background = color(R.color.seal_official)
			foreground = color(R.color.on_seal_official)
			iconResId = R.drawable.ic_seal_verified
			title = context.getString(R.string.seal_official)
			summary = context.getString(R.string.seal_official_summary)
		}

		SealVerification.VERIFIED_BY_ADDED_KEY -> {
			shape.setStroke(
				OUTLINE_WIDTH * resources.displayMetrics.density,
				attr(com.google.android.material.R.attr.colorOutline)
			)
			iconResId = R.drawable.ic_certificate
			title = summary
			summary = context.getString(
				R.string.seal_verified_by_added_key_summary,
				status.keyName
			)
		}

		SealVerification.SIGNATURE_INVALID,
		SealVerification.SIGNER_INVALID -> {
			background = attr(
				com.google.android.material.R.attr.colorErrorContainer
			)
			foreground = attr(
				com.google.android.material.R.attr.colorOnErrorContainer
			)
			iconResId = R.drawable.ic_seal_invalid
			title = summary
			summary = context.getString(
				if (verification == SealVerification.SIGNER_INVALID) {
					R.string.seal_signer_invalid_summary
				} else {
					R.string.seal_invalid_summary
				}
			)
		}

		else -> Unit
	}
	shape.fillColor = ColorStateList.valueOf(background)
	this.background = shape
	findViewById<ImageView>(R.id.seal_icon).apply {
		setImageResource(iconResId)
		imageTintList = ColorStateList.valueOf(foreground)
	}
	mapOf(R.id.seal_title to title, R.id.seal_summary to summary)
		.forEach { (id, value) ->
			findViewById<TextView>(id).apply {
				text = value
				setTextColor(foreground)
			}
		}
	findViewById<View>(R.id.load_master_list).apply {
		isVisible = waitsForMasterList && loadMasterList != null
		setOnClickListener { loadMasterList?.invoke() }
	}
	findViewById<View>(R.id.add_certificate).apply {
		// Nobody knows yet if there's something missing.
		isVisible = isMissing &&
				!(waitsForMasterList && loadMasterList == null)
		setOnClickListener { addCertificate() }
	}
}
