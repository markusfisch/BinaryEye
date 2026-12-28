package de.markusfisch.android.binaryeye.adapter

import android.content.Context
import android.database.MatrixCursor
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.google.android.material.shape.MaterialShapeDrawable
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.PIX
import de.markusfisch.android.binaryeye.content.PIX_MERCHANT
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.database.Database
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class ScansAdapterTest {
	private val context: Context = ContextThemeWrapper(
		RuntimeEnvironment.getApplication(),
		R.style.AppTheme
	)
	private val plain = "01095060001343521726123110LOT-7\u001d21SERIAL-9"
	private val hri = "(01)09506000134352(17)261231(10)LOT-7(21)SERIAL-9"
	private val dateTime = "2026-11-15 12:00:00"
	private val columns = arrayOf(
		Database.SCANS_ID,
		Database.SCANS_PINNED,
		Database.SCANS_DATETIME,
		Database.SCANS_NAME,
		Database.SCANS_TEXT,
		Database.SCANS_RAW,
		Database.SCANS_CONTENT_TYPE,
		Database.SCANS_FORMAT
	)

	@Test
	fun showsGtinForGs1TextAndPreservesStoredContent() {
		for (text in listOf(plain, hri)) {
			cursor(text, ParsedContentType.GS1_DATA, raw = text.toByteArray()).use { cursor ->
				val adapter = ScansAdapter(context, cursor) { _, _ -> }
				val view = bind(adapter, cursor)

				assertEquals("09506000134352", view.findViewById<TextView>(R.id.content).text.toString())
				assertEquals(text, adapter.getContent(0))
			}
		}
	}

	@Test
	fun recognizesGs1InLegacyUnknownHistoryEntries() {
		for (text in listOf(plain, hri)) {
			cursor(text, ParsedContentType.UNKNOWN, raw = ByteArray(0)).use { cursor ->
				val adapter = ScansAdapter(context, cursor) { _, _ -> }
				val view = bind(adapter, cursor)

				assertEquals("09506000134352", view.findViewById<TextView>(R.id.content).text.toString())
				assertEquals(
					context.getString(R.string.scan_meta_data, context.getString(R.string.parsed_type_gs1_data), "Data Matrix"),
					view.findViewById<TextView>(R.id.format).text.toString()
				)
				assertEquals(text, adapter.getContent(0))
			}
		}
	}

	@Test
	fun keepsLabelsAheadOfGs1Preview() {
		val label = "My medicine"
		for (type in listOf(ParsedContentType.GS1_DATA, ParsedContentType.UNKNOWN)) {
			cursor(hri, type, label).use { cursor ->
				val adapter = ScansAdapter(context, cursor) { _, _ -> }
				val view = bind(adapter, cursor)

				assertEquals(label, view.findViewById<TextView>(R.id.content).text.toString())
			}
		}
	}

	@Test
	fun showsNameOfContact() {
		val name = "John Doe"
		val vCard = "BEGIN:VCARD\nVERSION:3.0\nTEL:511\nFN:$name\nEND:VCARD"
		cursor(vCard, ParsedContentType.CONTACT_CARD, raw = null).use { cursor ->
			val adapter = ScansAdapter(context, cursor) { _, _ -> }
			val view = bind(adapter, cursor)

			assertEquals(name, view.findViewById<TextView>(R.id.content).text.toString())
			assertEquals(vCard, adapter.getContent(0))
		}
	}

	@Test
	fun showsPayeeOfPaymentCode() {
		cursor(PIX, ParsedContentType.EMV_PAYMENT, raw = null).use { cursor ->
			val view = bind(ScansAdapter(context, cursor) { _, _ -> }, cursor)

			assertEquals(PIX_MERCHANT, view.findViewById<TextView>(R.id.content).text.toString())
		}
	}

	@Test
	fun preservesOtherTextAndBinaryPreviews() {
		val url = "https://example.com/path"
		for ((text, raw, expected) in listOf(
			Triple(url, ByteArray(0), url),
			Triple("", byteArrayOf(0, 1, 2), "000102")
		)) {
			cursor(text, ParsedContentType.UNKNOWN, raw = raw).use { cursor ->
				val adapter = ScansAdapter(context, cursor) { _, _ -> }
				val view = bind(adapter, cursor)

				assertEquals(expected, view.findViewById<TextView>(R.id.content).text.toString())
			}
		}
	}

	@Test
	fun keepsSelectionOfScansThatAreStillThere() {
		val kept = 2L
		val moved = 3L
		val removed = 4L
		// The scans are in a different order now, and one is gone.
		MatrixCursor(columns).apply {
			for (id in listOf(moved, 1L, kept)) {
				addRow(arrayOf<Any?>(
					id, 0, dateTime, null, "$id", null,
					ParsedContentType.UNKNOWN.name, "QRCode"
				))
			}
		}.use { cursor ->
			val adapter = ScansAdapter(context, cursor) { _, _ -> }
			adapter.select(listOf(kept, moved, removed))
			assertEquals(setOf(kept, moved), adapter.getSelectedIds().toSet())
			// The positions must be the ones in the new order.
			val separator = "\n"
			assertEquals(
				setOf("$kept", "$moved"),
				adapter.getSelectedContent(separator).split(separator).toSet()
			)
		}
	}

	@Test
	fun keepsSelectedScansReadable() {
		// Required by WCAG 2 for normal text.
		val minimumContrast = 4.5
		cursor(plain, ParsedContentType.GS1_DATA).use { cursor ->
			val view = bind(ScansAdapter(context, cursor) { _, _ -> }, cursor)
			val ripple = view.findViewById<View>(R.id.card).background as RippleDrawable
			val fill = (ripple.getDrawable(0) as MaterialShapeDrawable).fillColor!!
			val selected = fill.getColorForState(
				intArrayOf(android.R.attr.state_activated),
				fill.defaultColor
			)
			assertNotEquals(fill.defaultColor, selected)
			for (id in listOf(R.id.content, R.id.format, R.id.meta)) {
				val contrast = ColorUtils.calculateContrast(
					view.findViewById<TextView>(id).currentTextColor,
					selected
				)
				assertTrue("$contrast", contrast >= minimumContrast)
			}
		}
	}

	@Test
	fun groupsPinnedScansAndDays() {
		val days = listOf("2020-11-15", "2020-11-14")
		val format = DateFormat.getDateInstance(DateFormat.LONG)
		assertEquals(
			days.map { format.format(isoDay.parse(it)!!) },
			dayHeadlines(days)
		)
	}

	@Test
	fun namesRecentDays() {
		val now = System.currentTimeMillis()
		// Robolectric has a clock of its own.
		SystemClock.setCurrentTimeMillis(now)
		val yesterday = Calendar.getInstance().apply {
			timeInMillis = now
			add(Calendar.DAY_OF_MONTH, -1)
		}
		assertEquals(
			listOf("Today", "Yesterday"),
			dayHeadlines(listOf(now, yesterday.timeInMillis).map(isoDay::format))
		)
	}

	private val isoDay = SimpleDateFormat("yyyy-MM-dd", Locale.US)

	// Returns the headlines of two days after checking that there are
	// none in between.
	private fun dayHeadlines(days: List<String>): List<String?> {
		val (laterDay, earlierDay) = days
		return MatrixCursor(columns).apply {
			listOf(
				Pair(1, laterDay),
				Pair(0, laterDay),
				Pair(0, laterDay),
				Pair(0, earlierDay)
			).forEachIndexed { index, (isPinned, day) ->
				addRow(arrayOf<Any?>(
					index, isPinned, "$day 12:00:00", null, "$index", null,
					ParsedContentType.UNKNOWN.name, "QRCode"
				))
			}
		}.use { cursor ->
			val adapter = ScansAdapter(context, cursor) { _, _ -> }
			val parent = FrameLayout(context)
			val headlines = (0 until cursor.count).map { position ->
				val headline = adapter.getView(position, null, parent)
					.findViewById<TextView>(R.id.group_headline)
				headline.text.toString().takeIf { headline.visibility == View.VISIBLE }
			}
			assertEquals(context.getString(R.string.pinned_scans), headlines[0])
			assertNull(headlines[2])
			listOf(headlines[1], headlines[3])
		}
	}

	private fun bind(adapter: ScansAdapter, cursor: MatrixCursor): View {
		cursor.moveToFirst()
		val view = adapter.newView(context, cursor, FrameLayout(context))!!
		adapter.bindView(view, context, cursor)
		return view
	}

	private fun cursor(
		text: String,
		type: ParsedContentType,
		name: String? = null,
		raw: ByteArray? = plain.toByteArray()
	) = MatrixCursor(columns).apply {
		addRow(arrayOf(1L, 0, dateTime, name, text, raw, type.name, "DataMatrix"))
	}
}
