package de.markusfisch.android.binaryeye.net

import junit.framework.TestCase.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BinaryEyeDeeplinkTest {

    @Test
    fun isScanDeeplinkTests() {
        // Test for binaryeye://scan
        assertEquals(true, isScanDeeplink(SCAN_APP))
        assertEquals(true, isScanDeeplink("$SCAN_APP?param=value"))
        
        // Test for http://markusfisch.de/BinaryEye
        assertEquals(true, isScanDeeplink(SCAN_HTTP))
        assertEquals(true, isScanDeeplink("$SCAN_HTTP?param=value"))
        
        // Test for https://markusfisch.de/BinaryEye
        assertEquals(true, isScanDeeplink(SCAN_HTTPS))
        assertEquals(true, isScanDeeplink("$SCAN_HTTPS?param=value"))
        
        // Negative tests
        assertEquals(false, isScanDeeplink(ENCODE_APP))
        assertEquals(false, isScanDeeplink(ENCODE_HTTP))
        assertEquals(false, isScanDeeplink(ENCODE_HTTPS))
        assertEquals(false, isScanDeeplink(OTHER_URL))
        assertEquals(false, isScanDeeplink(""))
    }

    @Test
    fun isContinuousScanDeeplinkTests() {
        assertEquals(true, isContinuousScanDeeplink("$SCAN_APP?continuous=true"))
        assertEquals(true, isContinuousScanDeeplink("$SCAN_HTTPS?continuous=true"))
        assertEquals(false, isContinuousScanDeeplink(SCAN_APP))
        assertEquals(false, isContinuousScanDeeplink("$SCAN_APP?continuous=false"))
        assertEquals(false, isContinuousScanDeeplink("$SCAN_APP?continuous=1"))
        assertEquals(false, isContinuousScanDeeplink("$ENCODE_APP?continuous=true"))
    }

    @Test
    fun acceptsOnlyHttpCallbackEndpoints() {
        assertEquals(true, isHttpCallback("https://example.com/scan?session=123"))
        assertEquals(true, isHttpCallback("http://192.168.1.2:8080/scan"))
        assertEquals(false, isHttpCallback("javascript:alert(1)"))
        assertEquals(false, isHttpCallback(SCAN_APP))
        assertEquals(false, isHttpCallback("https:///scan"))
        assertEquals(false, isHttpCallback("https://user:password@example.com/scan"))
        assertEquals(false, isHttpCallback("https://example.com/scan#fragment"))
        assertEquals(false, isHttpCallback("https://example.com:99999/scan"))
        assertEquals(false, isHttpCallback(""))
    }

    @Test
    fun returnTargetLabelTests() {
        val host = "example.com"
        val scheme = "myapp"
        assertEquals(host, returnTargetLabel("https://$host:8443/?q={RESULT}"))
        assertEquals(host, returnTargetLabel("https://$host/?t=a b|c&q={RESULT}"))
        assertEquals("evil.com", returnTargetLabel("https://good.com@evil.com/{RESULT}"))
        assertEquals("{CODE}.$host", returnTargetLabel("https://{CODE}.$host/"))
        assertEquals("münchen.de", returnTargetLabel("https://münchen.de/{RESULT}"))
        assertEquals("scan_result", returnTargetLabel("$scheme://scan_result?c={CODE}"))
        assertEquals(scheme, returnTargetLabel("$scheme:scan?c={CODE}"))
        assertEquals(scheme, returnTargetLabel("$scheme:///scan?c={CODE}"))
        assertEquals(null, returnTargetLabel(""))
    }

    @Test
    fun isEncodeDeeplinkTests() {
        // Test for binaryeye://encode
        assertEquals(true, isEncodeDeeplink(ENCODE_APP))
        assertEquals(true, isEncodeDeeplink("$ENCODE_APP?param=value"))
        
        // Test for http://markusfisch.de/encode
        assertEquals(true, isEncodeDeeplink(ENCODE_HTTP))
        assertEquals(true, isEncodeDeeplink("$ENCODE_HTTP?param=value"))
        
        // Test for https://markusfisch.de/encode
        assertEquals(true, isEncodeDeeplink(ENCODE_HTTPS))
        assertEquals(true, isEncodeDeeplink("$ENCODE_HTTPS?param=value"))
        
        // Negative tests
        assertEquals(false, isEncodeDeeplink(SCAN_APP))
        assertEquals(false, isEncodeDeeplink(SCAN_HTTP))
        assertEquals(false, isEncodeDeeplink(SCAN_HTTPS))
        assertEquals(false, isEncodeDeeplink(OTHER_URL))
        assertEquals(false, isEncodeDeeplink(""))
    }

    @Test
    fun createEncodeDeeplinkTests() {
        val format = "QRCode"
        // Basic test
        assertEquals(
            "$ENCODE_HTTPS?format=$format&content=test",
            createEncodeDeeplink(format, "test")
        )
        
        // Test with special characters in content
        assertEquals(
            "$ENCODE_HTTPS?format=$format&content=test%20with%20spaces",
            createEncodeDeeplink(format, "test with spaces")
        )
        
        // Test with different barcode format
        assertEquals(
            "$ENCODE_HTTPS?format=Code128&content=123456",
            createEncodeDeeplink("Code128", "123456")
        )
    }
}

private const val SCAN_APP = "binaryeye://scan"
private const val SCAN_HTTP = "http://markusfisch.de/BinaryEye"
private const val SCAN_HTTPS = "https://markusfisch.de/BinaryEye"
private const val ENCODE_APP = "binaryeye://encode"
private const val ENCODE_HTTP = "http://markusfisch.de/encode"
private const val ENCODE_HTTPS = "https://markusfisch.de/encode"
private const val OTHER_URL = "http://example.com"
