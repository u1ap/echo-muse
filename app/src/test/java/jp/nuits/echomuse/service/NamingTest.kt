package jp.nuits.echomuse.service

import jp.nuits.muse.protocol.CommandFailure
import jp.nuits.muse.protocol.GadgetStateStore
import jp.nuits.muse.protocol.SavedPairing
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.io.path.createTempDirectory

class NamingTest {
    private fun code(raw: String, taken: List<String> = emptyList()) =
        assertThrows(CommandFailure::class.java) { Naming.check(raw, taken) }.code

    @Test fun namesAreCleanedAndChecked() {
        assertEquals("おばあちゃん", Naming.check(" 「おばあちゃん」 ", listOf("たろう")))
        assertEquals("a".repeat(32), Naming.check("a".repeat(32), emptyList()))
        for (bad in listOf("", "「」", "a".repeat(33), "a\nb", "a\u202eb")) assertEquals("invalid_params", code(bad))
        assertEquals("duplicate_name", code("papa", listOf("Papa")))
    }

    @Test fun theUserSpeaksOnlyAfterTheQuestion() {
        val asking = Naming(NamingKind.ADD_VOICE, step = NamingStep.ASKING)
        assertEquals(Turn.MUSE, asking.turn(EchoMuseUiState(callPhase = CallPhase.IDLE)))
        assertEquals(Turn.MUSE, asking.turn(EchoMuseUiState(callPhase = CallPhase.CONNECTING, soundEffectActive = true)))
        assertEquals(Turn.WAIT, asking.turn(EchoMuseUiState(callPhase = CallPhase.CONNECTING)))
        val listening = EchoMuseUiState(callPhase = CallPhase.LISTENING)
        assertEquals(Turn.GO, asking.turn(listening))
        for (step in NamingStep.entries - NamingStep.ASKING) {
            assertFalse(step.name, asking.copy(step = step).turn(listening).speakNow)
        }
    }

    @Test fun namingNeverOpensTheCallScreen() {
        val state = EchoMuseUiState(hasSdkToken = true, isPaired = true, callPhase = CallPhase.LISTENING)
        assertEquals(ScreenStage.CALL, state.effectiveStage)
        assertEquals(ScreenStage.STANDBY, state.copy(naming = Naming(NamingKind.NEW_CHAT)).effectiveStage)
    }

    @Test fun newChatNamingRejectsQuotedReservedNamesWithCleanedDuplicate() {
        val dir = createTempDirectory().toFile()
        val store = GadgetStateStore(dir)
        val record = SavedPairing(
            "access", "refresh", "device", "", "", "", "", 0, "none", "gadget-123abc",
            pairingId = "pair-1",
        )
        store.saveNewPairing(record)
        EchoMuseRuntime.attachStoreForTest(
            store,
            dir,
            EchoMuseUiState(
                isPaired = true,
                pairedOwnerKey = record.pairingId,
                naming = Naming(NamingKind.NEW_CHAT, step = NamingStep.ASKING, id = 1L),
            ),
        )
        try {
            val err = assertThrows(CommandFailure::class.java) {
                EchoMuseRuntime.executeDeviceCommand("name.set", JSONObject().put("name", "「メイン」"), record.pairingId)
            }
            assertEquals("duplicate_name", err.code)
            assertEquals("メイン", EchoMuseRuntime.state.value.naming?.duplicate)
        } finally {
            EchoMuseRuntime.attachStoreForTest(null, initialState = EchoMuseUiState())
            dir.deleteRecursively()
        }
    }
}
