package de.markusfisch.android.binaryeye.adapter

import android.content.Context
import android.database.Cursor
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CursorAdapter
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.content.Gs1MedicationParser
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.contentKind
import de.markusfisch.android.binaryeye.content.getContentPreview
import de.markusfisch.android.binaryeye.content.parsedContentTypeFromName
import de.markusfisch.android.binaryeye.database.Database
import de.markusfisch.android.binaryeye.database.contentBytes
import de.markusfisch.android.binaryeye.view.setGroupBackground
import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The text of these is hard to read.
private val previewedTypes = setOf(
	ParsedContentType.EMV_PAYMENT,
	ParsedContentType.SWISS_QR_BILL,
	ParsedContentType.GS1_DATA,
	ParsedContentType.GS1_PRODUCT,
	ParsedContentType.BOARDING_PASS,
	ParsedContentType.GERMAN_RECEIPT,
	ParsedContentType.MEDICATION_PLAN,
	ParsedContentType.ESIM,
	ParsedContentType.EASY_CONNECT,
	ParsedContentType.OTP_EXPORT,
	ParsedContentType.AUSTRIAN_RECEIPT,
	ParsedContentType.PORTUGUESE_INVOICE,
	ParsedContentType.CZECH_PAYMENT,
	ParsedContentType.SERBIAN_PAYMENT,
	ParsedContentType.UPI_PAYMENT,
	ParsedContentType.BITCOIN_PAYMENT,
	ParsedContentType.NANO_PAYMENT,
	ParsedContentType.TWO_D_DOC,
	ParsedContentType.PHARMACY_PRODUCT,
	ParsedContentType.CONTACT_CARD
)

class ScansAdapter(
	context: Context,
	cursor: Cursor,
	private val onPinClick: (Long, Boolean) -> Unit
) :
	CursorAdapter(context, cursor, false) {
	private val idIndex = cursor.getColumnIndex(Database.SCANS_ID)
	private val pinnedIndex = cursor.getColumnIndex(Database.SCANS_PINNED)
	private val quantityIndex = cursor.getColumnIndex(Database.SCANS_QUANTITY)
	private val timeIndex = cursor.getColumnIndex(Database.SCANS_DATETIME)
	private val nameIndex = cursor.getColumnIndex(Database.SCANS_NAME)
	private val textIndex = cursor.getColumnIndex(Database.SCANS_TEXT)
	private val rawIndex = cursor.getColumnIndex(Database.SCANS_RAW)
	private val contentTypeIndex = cursor.getColumnIndex(Database.SCANS_CONTENT_TYPE)
	private val formatIndex = cursor.getColumnIndex(Database.SCANS_FORMAT)
	private val selections = mutableMapOf<Long, Int>()
	fun select(view: View, id: Long, position: Int) {
		view.select(
			if (selections[id] == null) {
				selections[id] = position
				true
			} else {
				selections.remove(id)
				false
			}
		)
	}

	// Selects the scans with the given ids that are still there, for
	// example to keep the selection of a previous adapter. Positions may
	// have changed.
	fun select(ids: Collection<Long>) {
		if (ids.isEmpty()) {
			return
		}
		val cursor = cursor ?: return
		for (position in 0 until cursor.count) {
			if (cursor.moveToPosition(position)) {
				val id = cursor.getLong(idIndex)
				if (id in ids) {
					selections[id] = position
				}
			}
		}
	}

	fun clearSelection() {
		selections.clear()
	}

	fun forSelection(callback: (Long, Int) -> Unit) {
		selections.forEach {
			callback.invoke(it.key, it.value)
		}
	}

	fun getSelectedIds(): List<Long> = mutableListOf<Long>().apply {
		forSelection { id, _ ->
			add(id)
		}
	}

	fun getSelectedContent(separator: String): String {
		val sb = StringBuilder()
		forSelection { _, position ->
			getContent(position)?.let {
				if (sb.isNotEmpty()) {
					sb.append(separator)
				}
				sb.append(it)
			}
		}
		return sb.toString()
	}

	fun getName(
		position: Int
	) = (getItem(position) as Cursor?)?.getString(nameIndex)

	fun getContent(
		position: Int
	) = (getItem(position) as Cursor?)?.getString(textIndex)

	override fun newView(
		context: Context,
		cursor: Cursor,
		parent: ViewGroup
	): View? = LayoutInflater.from(parent.context).inflate(
		R.layout.row_scan, parent, false
	)

	override fun bindView(
		view: View,
		context: Context,
		cursor: Cursor
	) {
		val id = cursor.getLong(idIndex)
		val pinned = cursor.getInt(pinnedIndex) != 0
		val format = cursor.getString(formatIndex)
		val storedContentType = parsedContentTypeFromName(
			cursor.getString(contentTypeIndex)
		)
		val text = cursor.getString(textIndex)
		val raw = contentBytes(text.orEmpty(), cursor.getBlob(rawIndex))
		val medication = if (storedContentType == ParsedContentType.UNKNOWN ||
			storedContentType == ParsedContentType.GS1_DATA
		) {
			Gs1MedicationParser.parse(text ?: "", raw, format)
		} else {
			null
		}
		val contentType = if (medication != null) {
			ParsedContentType.GS1_DATA
		} else {
			storedContentType
		}
		getViewHolder(view).apply {
			val group = cursor.group()
			val first = group != cursor.groupAt(cursor.position - 1)
			val last = group != cursor.groupAt(cursor.position + 1)
			headlineView.visibility = if (first) View.VISIBLE else View.GONE
			headlineView.text = if (pinned) {
				context.getString(R.string.pinned_scans)
			} else {
				formatDay(group)
			}
			cardView.setGroupBackground(first, last)
			// The day is in the headline, but not for pinned scans.
			val dateTime = formatDateTime(cursor.getString(timeIndex), pinned)
			val quantity = if (quantityIndex > -1) cursor.getInt(quantityIndex) else 1
			metaView.text = if (quantity > 1) {
				context.getString(R.string.scan_quantity, dateTime, quantity)
			} else {
				dateTime
			}
			val kind = contentKind(
				contentType,
				// Only decides if there's no type.
				if (contentType == ParsedContentType.UNKNOWN) {
					ActionRegistry.getAction(text.orEmpty().toByteArray(), format)
				} else {
					ActionRegistry.DEFAULT_ACTION
				},
				text.orEmpty(),
				format
			)
			formatView.text = context.getString(
				R.string.scan_meta_data,
				context.getString(kind.titleResId),
				format.prettifyFormatName()
			)
			kindIconView.setImageResource(kind.iconResId)
			val name = cursor.getString(nameIndex)
			var icon = 0
			contentView.text = when {
				name?.isNotEmpty() == true -> {
					icon = R.drawable.ic_label
					name
				}

				medication != null -> medication.gtin

				text.isNullOrEmpty() || contentType in previewedTypes ->
					getContentPreview(
						context,
						text ?: "",
						raw,
						format
					)

				else -> text
			}
			contentView.setCompoundDrawablesWithIntrinsicBounds(
				icon, 0, 0, 0
			)
			pinView.apply {
				setImageResource(
					if (pinned) {
						R.drawable.ic_action_pin
					} else {
						R.drawable.ic_action_pin_outline
					}
				)
				contentDescription = context.getString(
					if (pinned) {
						R.string.unpin_item
					} else {
						R.string.pin_item
					}
				)
				setOnClickListener {
					onPinClick(id, !pinned)
				}
			}
		}
		val selected = selections[id] != null
		view.post {
			// Needs to be put on the queue to work.
			view.select(selected)
		}
	}

	// Pinned scans come first, all others are grouped by day.
	private fun Cursor.group(): String = if (getInt(pinnedIndex) != 0) {
		PINNED
	} else {
		getString(timeIndex).take(DAY_LENGTH)
	}

	private fun Cursor.groupAt(neighbor: Int): String? {
		val current = position
		val group = if (moveToPosition(neighbor)) group() else null
		moveToPosition(current)
		return group
	}

	private fun View.select(selected: Boolean) {
		isActivated = selected
		refreshDrawableState()
	}

	private fun getViewHolder(
		view: View
	): ViewHolder = view.tag as ViewHolder? ?: ViewHolder(
		view.findViewById(R.id.group_headline),
		view.findViewById(R.id.card),
		view.findViewById(R.id.kind_icon),
		view.findViewById(R.id.meta),
		view.findViewById(R.id.format),
		view.findViewById(R.id.content),
		view.findViewById(R.id.pin)
	).also {
		view.tag = it
	}

	private data class ViewHolder(
		val headlineView: TextView,
		val cardView: View,
		val kindIconView: ImageView,
		val metaView: TextView,
		val formatView: TextView,
		val contentView: TextView,
		val pinView: ImageButton
	)

	companion object {
		private const val PINNED = "pinned"
		private const val DAY_LENGTH = DAY_PATTERN.length
	}
}

private val formatWordBoundary =
	"(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|(?<=[A-Za-z])(?=\\d)|(?<=\\d)(?=[A-Za-z])".toRegex()

fun Context.setupFormatSpinner(spinner: Spinner): List<String> {
	val names = resources.getStringArray(
		R.array.barcode_formats_names
	).toMutableList().apply {
		add(0, getString(R.string.all_formats))
	}
	val values = resources.getStringArray(
		R.array.barcode_formats_values
	).toMutableList().apply {
		add(0, "")
	}
	spinner.adapter = ArrayAdapter(
		this,
		R.layout.spinner_field,
		names
	).apply {
		setDropDownViewResource(
			android.R.layout.simple_spinner_dropdown_item
		)
	}
	return values
}

fun String.prettifyFormatName() = replace("_", " ")
	.replace(formatWordBoundary, " ")

fun String.toFormatDescriptionResId(): Int = when (this) {
	"Aztec" -> R.string.format_description_aztec
	"Codabar" -> R.string.format_description_codabar
	"Code39",
	"Code39Std" -> R.string.format_description_code39

	"Code39Ext" -> R.string.format_description_code39ext
	"Code32" -> R.string.format_description_code32
	"PZN" -> R.string.format_description_pzn
	"Code93" -> R.string.format_description_code93
	"Code128" -> R.string.format_description_code128
	"DataBar" -> R.string.format_description_databar
	"DataBarOmni" -> R.string.format_description_databar_omni
	"DataBarStk" -> R.string.format_description_databar_stk
	"DataBarLtd" -> R.string.format_description_databar_ltd
	"DataBarExp" -> R.string.format_description_databar_exp
	"DataBarExpStk" -> R.string.format_description_databar_exp_stk
	"DataMatrix" -> R.string.format_description_data_matrix
	"DXFilmEdge" -> R.string.format_description_dx_film_edge
	"EAN8" -> R.string.format_description_ean8
	"EAN13" -> R.string.format_description_ean13
	"ITF" -> R.string.format_description_itf
	"MaxiCode" -> R.string.format_description_maxicode
	"PDF417" -> R.string.format_description_pdf417
	"Telepen" -> R.string.format_description_telepen
	"TelepenAlpha" -> R.string.format_description_telepen_alpha
	"TelepenNumeric" -> R.string.format_description_telepen_numeric
	"QRCode" -> R.string.format_description_qr_code
	"MicroQRCode" -> R.string.format_description_micro_qr_code
	"RMQRCode" -> R.string.format_description_rmqr_code
	"UPCA" -> R.string.format_description_upca
	"UPCE" -> R.string.format_description_upce
	else -> 0
}

private const val DAY_PATTERN = "yyyy-MM-dd"

private fun parseDate(date: String, pattern: String): Date? = try {
	SimpleDateFormat(pattern, Locale.US).parse(date)
} catch (_: ParseException) {
	null
}

private fun formatDay(day: String): String {
	// Noon, so adding a day also works when the clocks change.
	val noon = parseDate("$day 12", "$DAY_PATTERN HH")?.time ?: return day
	val isRecent = DateUtils.isToday(noon) ||
			DateUtils.isToday(noon + DateUtils.DAY_IN_MILLIS)
	return if (isRecent) {
		DateUtils.getRelativeTimeSpanString(
			noon,
			System.currentTimeMillis(),
			DateUtils.DAY_IN_MILLIS
		).toString().replaceFirstChar { it.titlecase() }
	} else {
		DateFormat.getDateInstance(DateFormat.LONG).format(noon)
	}
}

private fun formatDateTime(rfc: String, withDay: Boolean): String {
	val date = parseDate(rfc, "$DAY_PATTERN HH:mm:ss") ?: return rfc
	return if (withDay) {
		DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
	} else {
		DateFormat.getTimeInstance(DateFormat.SHORT)
	}.format(date)
}
