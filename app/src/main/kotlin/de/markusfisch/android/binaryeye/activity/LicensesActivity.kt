package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.annotation.RawRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.systemBarListViewScrollListener

class LicensesActivity : AbstractBaseActivity() {
	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_licenses)
		setTitle(R.string.open_source_licenses)

		val listView = findViewById<ListView>(R.id.libraries)
		listView.adapter = LibrariesAdapter()
		listView.setOnScrollListener(systemBarListViewScrollListener)
		listView.setOnItemClickListener { _, _, position, _ ->
			showLicense(libraries[position])
		}
		listView.setPaddingFromWindowInsets()
	}

	private fun showLicense(library: Library) {
		val license = resources.openRawResource(library.licenseResId)
			.bufferedReader()
			.use { it.readText() }
		MaterialAlertDialogBuilder(this)
			.setTitle(library.name)
			.setMessage(listOfNotNull(library.notice, license).joinToString("\n\n"))
			.setPositiveButton(android.R.string.ok) { _, _ -> }
			.setNeutralButton(R.string.source_code) { _, _ ->
				openUrl(library.url)
			}
			.show()
	}

	private inner class LibrariesAdapter : ArrayAdapter<Library>(
		this,
		R.layout.row_library,
		R.id.name,
		libraries
	) {
		override fun getView(
			position: Int,
			convertView: View?,
			parent: ViewGroup
		): View {
			val view = super.getView(position, convertView, parent)
			val library = libraries[position]
			view.findViewById<TextView>(R.id.name).text = library.name
			view.findViewById<TextView>(R.id.license).text = library.license
			view.findViewById<TextView>(R.id.url).text =
				library.url.removePrefix("https://")
			return view
		}
	}
}

internal data class Library(
	val name: String,
	val license: String,
	val url: String,
	@param:RawRes val licenseResId: Int,
	// Contents of the NOTICE file, if there is one. The Apache License
	// requires to pass it on.
	val notice: String? = null
)

// Open source libraries that are essential for what this app does. Leaves
// out the Android and Kotlin standard libraries and their dependencies.
// Zint and libzueci are part of the native code in ZXing-C++.
internal val libraries = listOf(
	Library(
		"ZXing-C++",
		"Apache License 2.0",
		"https://github.com/zxing-cpp/zxing-cpp",
		R.raw.license_apache_2_0
	),
	Library(
		"Zint",
		"BSD 3-Clause License",
		"https://github.com/zint/zint",
		R.raw.license_zint
	),
	Library(
		"libzueci",
		"BSD 3-Clause License",
		"https://sourceforge.net/projects/libzueci/",
		R.raw.license_libzueci
	),
	Library(
		"VdsTools",
		"Apache License 2.0",
		"https://github.com/tsenger/vdstools",
		R.raw.license_apache_2_0,
		notice = "VdsTools\nCopyright 2023-2026 Tobias Senger info@tsenger.de"
	),
	Library(
		"Bouncy Castle",
		"MIT License",
		"https://github.com/bcgit/bc-java",
		R.raw.license_bouncy_castle
	),
	Library(
		"cryptography-kotlin",
		"Apache License 2.0",
		"https://github.com/whyoleg/cryptography-kotlin",
		R.raw.license_apache_2_0
	),
	Library(
		"XmlUtil",
		"Apache License 2.0",
		"https://github.com/pdvrieze/xmlutil",
		R.raw.license_apache_2_0
	),
	Library(
		"Okio",
		"Apache License 2.0",
		"https://github.com/lysine-dev/okio",
		R.raw.license_apache_2_0
	),
	Library(
		"ScalingImageView",
		"The Unlicense",
		"https://github.com/markusfisch/ScalingImageView",
		R.raw.license_unlicense
	)
)
