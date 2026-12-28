package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.CardListAdapter
import de.markusfisch.android.binaryeye.adapter.CardRow
import de.markusfisch.android.binaryeye.content.openUrl

class LicensesActivity : AbstractListActivity() {
	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setListContentView(R.string.open_source_licenses)
		setList(
			CardListAdapter(this, libraries, rowFor = {
				CardRow(
					R.drawable.ic_section_hex,
					it.name,
					"${it.license}\n${it.url.removePrefix("https://")}"
				)
			})
		)
		listView.setOnItemClickListener { _, _, position, _ ->
			openUrl(libraries[position].url)
		}
	}
}

internal data class Library(
	val name: String,
	val license: String,
	val url: String
)

// Open source libraries that are essential for what this app does. Leaves
// out the Android and Kotlin standard libraries and dependencies of other
// libraries.
internal val libraries = listOf(
	Library(
		"ZXing-C++",
		"Apache License 2.0",
		"https://github.com/zxing-cpp/zxing-cpp"
	),
	Library(
		"VdsTools",
		"Apache License 2.0",
		"https://github.com/tsenger/vdstools"
	),
	Library(
		"Bouncy Castle",
		"MIT License",
		"https://github.com/bcgit/bc-java"
	),
	Library(
		"ScalingImageView",
		"The Unlicense",
		"https://github.com/markusfisch/ScalingImageView"
	)
)
