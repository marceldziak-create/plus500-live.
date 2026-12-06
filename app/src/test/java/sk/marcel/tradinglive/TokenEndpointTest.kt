package sk.marcel.tradinglive

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenEndpointTest {
    @Test fun acceptsOnlyTheExpectedSecureLiveKitHost() {
        assertTrue(isTrustedLiveKitServer("wss://plus500-rijgecqy.livekit.cloud"))
        assertTrue(isTrustedLiveKitServer("wss://plus500-rijgecqy.livekit.cloud:443"))
        for (invalid in listOf("http://plus500-rijgecqy.livekit.cloud", "wss://other.example", "wss://plus500-rijgecqy.livekit.cloud.evil.example", "wss://user@plus500-rijgecqy.livekit.cloud", "wss://plus500-rijgecqy.livekit.cloud?secret=x", "wss://plus500-rijgecqy.livekit.cloud:444", "not a URL")) {
            assertFalse(invalid, isTrustedLiveKitServer(invalid))
        }
    }
}
